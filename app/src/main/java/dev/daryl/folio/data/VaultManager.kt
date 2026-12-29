package dev.daryl.folio.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class VaultAuthType { NONE, PIN, PATTERN }

data class VaultEntry(
    val id: String,
    val name: String,
    val originalPath: String,
    val size: Long,
    val lastModified: Long,
    val category: FileCategory,
    val addedAt: Long,
)

class VaultManager(private val context: Context) {

    private val prefs = context.getSharedPreferences("cabinet_vault", Context.MODE_PRIVATE)
    private val vaultDir: File get() = File(context.filesDir, "vault").apply { if (!exists()) mkdirs() }
    private val tempDir: File get() = File(context.cacheDir, "vault_session").apply { if (!exists()) mkdirs() }
    private val indexFile: File get() = File(vaultDir, "index.vlt")

    val authType: VaultAuthType
        get() = runCatching { VaultAuthType.valueOf(prefs.getString("auth_type", null)!!) }
            .getOrDefault(VaultAuthType.NONE)

    val isConfigured: Boolean get() = authType != VaultAuthType.NONE

    val biometricEnabled: Boolean
        get() = prefs.getBoolean("biometric_enabled", false) && canUseBiometrics(context)

    val lockoutRemainingMs: Long
        get() = (prefs.getLong("lockout_until", 0L) - System.currentTimeMillis()).coerceAtLeast(0L)

    // ---- Credentials (PBKDF2-HMAC-SHA256) --------------------------------------------------

    fun configureAuth(type: VaultAuthType, secret: String, enableBiometric: Boolean) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hashSecret(secret, salt)
        prefs.edit()
            .putString("auth_type", type.name)
            .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("hash", Base64.encodeToString(hash, Base64.NO_WRAP))
            .putBoolean("biometric_enabled", enableBiometric && canUseBiometrics(context))
            .putInt("failed_attempts", 0)
            .putLong("lockout_until", 0L)
            .apply()
    }

    fun verify(secret: String): Boolean {
        if (lockoutRemainingMs > 0L) return false
        val saltB64 = prefs.getString("salt", null) ?: return false
        val hashB64 = prefs.getString("hash", null) ?: return false
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expected = Base64.decode(hashB64, Base64.NO_WRAP)
        val actual = hashSecret(secret, salt)
        val ok = MessageDigest.isEqual(expected, actual)
        if (ok) {
            resetLockout()
        } else {
            val attempts = prefs.getInt("failed_attempts", 0) + 1
            val delaySec = when {
                attempts < 5 -> 0L
                attempts == 5 -> 30L
                attempts == 6 -> 60L
                attempts == 7 -> 120L
                else -> 300L
            }
            prefs.edit()
                .putInt("failed_attempts", attempts)
                .putLong("lockout_until", if (delaySec > 0) System.currentTimeMillis() + delaySec * 1000L else 0L)
                .apply()
        }
        return ok
    }

    fun resetLockout() {
        prefs.edit().putInt("failed_attempts", 0).putLong("lockout_until", 0L).apply()
    }

    private fun hashSecret(secret: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(secret.toCharArray(), salt, 65_536, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    // ---- Android Keystore AES-256-GCM ------------------------------------------------------

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    private fun encryptStream(input: java.io.InputStream, output: java.io.OutputStream) {
        // Chunked AES-256-GCM ("CVLT" magic + repeated [4-byte plain+tag len][12-byte IV][ciphertext+tag])
        // Avoids Android CipherInputStream/Conscrypt GCM buffering bugs on large files.
        val dos = java.io.DataOutputStream(output)
        dos.write(CHUNK_MAGIC)
        val key = getOrCreateKey()
        val buf = ByteArray(CHUNK_SIZE)
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv // 12 bytes
            val encrypted = cipher.doFinal(buf, 0, n)
            dos.writeInt(encrypted.size)
            dos.write(iv)
            dos.write(encrypted)
        }
        dos.writeInt(0) // EOF marker
        dos.flush()
    }

    private fun decryptStream(input: java.io.InputStream, output: java.io.OutputStream) {
        val header = ByteArray(4)
        var hr = 0
        while (hr < 4) {
            val n = input.read(header, hr, 4 - hr)
            if (n < 0) throw IOException("Corrupted vault file")
            hr += n
        }
        val key = getOrCreateKey()
        if (header.contentEquals(CHUNK_MAGIC)) {
            val dis = java.io.DataInputStream(input)
            val iv = ByteArray(12)
            while (true) {
                val len = dis.readInt()
                if (len == 0) break
                if (len < 16 || len > CHUNK_SIZE + 64) throw IOException("Invalid vault chunk")
                dis.readFully(iv)
                val enc = ByteArray(len)
                dis.readFully(enc)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                val plain = cipher.doFinal(enc)
                output.write(plain)
            }
        } else {
            // Backwards-compatible legacy format: [12-byte IV][ciphertext+tag]
            // Avoid CipherInputStream by invoking cipher.doFinal() directly.
            val restOfIv = ByteArray(8)
            var r = 0
            while (r < 8) {
                val n = input.read(restOfIv, r, 8 - r)
                if (n < 0) throw IOException("Corrupted vault file")
                r += n
            }
            val iv = header + restOfIv
            val ciphertext = input.readBytes()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            output.write(cipher.doFinal(ciphertext))
        }
    }

    // ---- Encrypted metadata index ----------------------------------------------------------

    fun listEntries(): List<VaultEntry> {
        if (!indexFile.isFile) return emptyList()
        val json = runCatching {
            val out = ByteArrayOutputStream()
            indexFile.inputStream().use { decryptStream(it, out) }
            out.toString(Charsets.UTF_8.name())
        }.getOrNull() ?: return emptyList()

        val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isEmpty() || !File(vaultDir, "$id.vlt").isFile) continue
                add(
                    VaultEntry(
                        id = id,
                        name = o.optString("name"),
                        originalPath = o.optString("originalPath"),
                        size = o.optLong("size"),
                        lastModified = o.optLong("lastModified"),
                        category = runCatching { FileCategory.valueOf(o.optString("category")) }
                            .getOrDefault(FileCategory.OTHER),
                        addedAt = o.optLong("addedAt"),
                    )
                )
            }
        }.sortedByDescending { it.addedAt }
    }

    private fun saveEntries(entries: List<VaultEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("name", e.name)
                    put("originalPath", e.originalPath)
                    put("size", e.size)
                    put("lastModified", e.lastModified)
                    put("category", e.category.name)
                    put("addedAt", e.addedAt)
                }
            )
        }
        val tmp = File(vaultDir, "index.tmp")
        tmp.outputStream().use { os ->
            encryptStream(ByteArrayInputStream(arr.toString().toByteArray(Charsets.UTF_8)), os)
        }
        if (!tmp.renameTo(indexFile)) {
            tmp.copyTo(indexFile, overwrite = true)
            tmp.delete()
        }
    }

    // ---- Vault file operations -------------------------------------------------------------

    suspend fun moveToVault(sources: List<File>, progress: ProgressListener): Int {
        val files = sources.flatMap { src ->
            if (src.isDirectory) src.walkTopDown().filter { it.isFile }.toList() else listOf(src)
        }.filter { it.isFile && it.canRead() }
        if (files.isEmpty()) throw IOException("No readable files to move to Safe Vault")

        val entries = listEntries().toMutableList()
        var moved = 0
        files.forEachIndexed { index, file ->
            currentCoroutineContext().ensureActive()
            progress(file.name, index.toFloat() / files.size)
            val id = UUID.randomUUID().toString()
            val dest = File(vaultDir, "$id.vlt")
            try {
                file.inputStream().use { input ->
                    dest.outputStream().use { output ->
                        encryptStream(input, output)
                    }
                }
            } catch (e: Throwable) {
                dest.delete()
                throw e
            }
            entries += VaultEntry(
                id = id,
                name = file.name,
                originalPath = file.absolutePath,
                size = file.length(),
                lastModified = file.lastModified(),
                category = FileTypes.category(file, isDir = false),
                addedAt = System.currentTimeMillis(),
            )
            saveEntries(entries)
            file.delete()
            moved++
        }
        // Clean up empty source folders if whole folders were moved
        sources.filter { it.isDirectory }.forEach { dir ->
            if (dir.walkTopDown().none { it.isFile }) dir.deleteRecursively()
        }
        progress("", 1f)
        return moved
    }

    suspend fun restore(toRestore: List<VaultEntry>, progress: ProgressListener): List<File> {
        val entries = listEntries().toMutableList()
        val restored = mutableListOf<File>()
        toRestore.forEachIndexed { index, entry ->
            currentCoroutineContext().ensureActive()
            progress(entry.name, index.toFloat() / toRestore.size)
            val enc = File(vaultDir, "${entry.id}.vlt")
            if (!enc.isFile) return@forEachIndexed
            val origFile = File(entry.originalPath)
            val parent = origFile.parentFile?.apply { if (!exists()) mkdirs() }
                ?: android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
            val target = FileOperations.uniqueTarget(parent, entry.name)
            try {
                enc.inputStream().use { input ->
                    target.outputStream().use { output ->
                        decryptStream(input, output)
                    }
                }
                target.setLastModified(entry.lastModified)
            } catch (e: Throwable) {
                target.delete()
                throw e
            }
            enc.delete()
            entries.removeAll { it.id == entry.id }
            saveEntries(entries)
            restored += target
        }
        progress("", 1f)
        return restored
    }

    fun delete(toDelete: List<VaultEntry>) {
        val ids = toDelete.map { it.id }.toSet()
        toDelete.forEach { File(vaultDir, "${it.id}.vlt").delete() }
        val remaining = listEntries().filterNot { it.id in ids }
        saveEntries(remaining)
    }

    /** Decrypts a single vaulted file to a temporary session cache for viewing/opening. */
    fun decryptToSession(entry: VaultEntry): File {
        val enc = File(vaultDir, "${entry.id}.vlt")
        if (!enc.isFile) throw IOException("Vault file not found")
        val out = File(tempDir, "${entry.id}_${entry.name}")
        if (out.isFile && out.length() > 0) return out
        val tmp = File(tempDir, "${entry.id}.tmp")
        try {
            enc.inputStream().use { input ->
                tmp.outputStream().use { output ->
                    decryptStream(input, output)
                }
            }
            if (tmp.length() == 0L) throw IOException("Decrypted file was empty")
            if (!tmp.renameTo(out)) {
                tmp.copyTo(out, overwrite = true)
                tmp.delete()
            }
        } catch (e: Throwable) {
            tmp.delete()
            out.delete()
            throw e
        }
        return out
    }

    /** Wipes any temporarily decrypted files when the vault locks or app backgrounds. */
    fun clearTempSession() {
        runCatching { tempDir.listFiles()?.forEach { it.delete() } }
    }

    /**
     * Decrypts a vaulted photo purely in RAM into a small 200px thumbnail Bitmap.
     * Never writes anything to public disk cache.
     */
    fun decodeVaultThumbnail(entry: VaultEntry): Bitmap? = runCatching {
        if (entry.category != FileCategory.IMAGE) return null
        val enc = File(vaultDir, "${entry.id}.vlt")
        if (!enc.isFile) return null
        val baos = ByteArrayOutputStream()
        enc.inputStream().use { decryptStream(it, baos) }
        val bytes = baos.toByteArray()
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sample = 1
        val maxDim = maxOf(opts.outWidth, opts.outHeight)
        while (maxDim / sample > 240) sample *= 2
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }.getOrNull()

    /**
     * Exports all vaulted files into a standard AES-256 password-protected .zip archive
     * that can be opened anywhere (7-Zip, WinRAR, PeaZip, or Cabinet itself).
     */
    suspend fun exportBackup(destFile: File, password: String, progress: ProgressListener): Int {
        val entries = listEntries()
        if (entries.isEmpty()) throw IOException("Safe Vault is empty")
        if (password.isBlank()) throw IOException("Password can't be empty")

        val tmpZip = File(destFile.parentFile, ".${destFile.name}.tmp")
        val usedNames = HashSet<String>()
        try {
            ZipFile(tmpZip, password.toCharArray()).use { zip ->
                entries.forEachIndexed { idx, entry ->
                    currentCoroutineContext().ensureActive()
                    progress(entry.name, idx.toFloat() / entries.size)
                    val enc = File(vaultDir, "${entry.id}.vlt")
                    if (!enc.isFile) return@forEachIndexed

                    // Ensure unique filenames inside the zip
                    var zipName = entry.name
                    var n = 1
                    while (!usedNames.add(zipName.lowercase())) {
                        val base = entry.name.substringBeforeLast('.', entry.name)
                        val ext = entry.name.substringAfterLast('.', "").let { if (it.isNotEmpty()) ".$it" else "" }
                        zipName = "$base ($n)$ext"
                        n++
                    }

                    val plainTmp = File(tempDir, "exp_${entry.id}.tmp")
                    try {
                        enc.inputStream().use { input ->
                            plainTmp.outputStream().use { output -> decryptStream(input, output) }
                        }
                        val params = ZipParameters().apply {
                            isEncryptFiles = true
                            encryptionMethod = EncryptionMethod.AES
                            aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                            fileNameInZip = zipName
                        }
                        zip.addFile(plainTmp, params)
                    } finally {
                        plainTmp.delete()
                    }
                }
            }
            if (!tmpZip.renameTo(destFile)) {
                tmpZip.copyTo(destFile, overwrite = true)
                tmpZip.delete()
            }
        } catch (e: Throwable) {
            tmpZip.delete()
            throw e
        }
        progress("", 1f)
        return entries.size
    }

    /** Imports files from an AES-256 .zip backup (or legacy .cbvault) into this device's Safe Vault. */
    suspend fun importBackup(backupFile: File, password: String, progress: ProgressListener): Int {
        if (backupFile.name.endsWith(".zip", ignoreCase = true)) {
            return importZipBackup(backupFile, password, progress)
        }
        return importLegacyCbVault(backupFile, password, progress)
    }

    private suspend fun importZipBackup(backupFile: File, password: String, progress: ProgressListener): Int {
        val existing = listEntries().toMutableList()
        val downloads = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
        var imported = 0
        ZipFile(backupFile, password.toCharArray()).use { zip ->
            if (!zip.isValidZipFile) throw IOException("Not a valid zip backup")
            val headers = zip.fileHeaders.filter { !it.isDirectory }
            headers.forEachIndexed { idx, header ->
                currentCoroutineContext().ensureActive()
                val name = header.fileName.substringAfterLast('/')
                progress(name, idx.toFloat() / headers.size)
                val plainTmp = File(tempDir, "imp_$idx.tmp")
                try {
                    try {
                        zip.getInputStream(header).use { input ->
                            plainTmp.outputStream().use { os -> input.copyTo(os, 128 * 1024) }
                        }
                    } catch (e: ZipException) {
                        if (e.type == ZipException.Type.WRONG_PASSWORD) throw WrongPasswordException()
                        throw e
                    }
                    val id = UUID.randomUUID().toString()
                    val dest = File(vaultDir, "$id.vlt")
                    plainTmp.inputStream().use { input ->
                        dest.outputStream().use { os -> encryptStream(input, os) }
                    }
                    existing += VaultEntry(
                        id = id,
                        name = name,
                        originalPath = File(downloads, name).absolutePath,
                        size = plainTmp.length(),
                        lastModified = header.lastModifiedTimeEpoch.takeIf { it > 0 } ?: System.currentTimeMillis(),
                        category = FileTypes.category(File(name), isDir = false),
                        addedAt = System.currentTimeMillis(),
                    )
                    saveEntries(existing)
                    imported++
                } finally {
                    plainTmp.delete()
                }
            }
        }
        progress("", 1f)
        return imported
    }

    private suspend fun importLegacyCbVault(backupFile: File, password: String, progress: ProgressListener): Int {
        val existing = listEntries().toMutableList()
        var imported = 0
        java.io.DataInputStream(backupFile.inputStream().buffered(128 * 1024)).use { dis ->
            val magic = ByteArray(4)
            dis.readFully(magic)
            if (!magic.contentEquals(BACKUP_MAGIC)) throw IOException("Not a valid Cabinet vault backup")
            val salt = ByteArray(16)
            dis.readFully(salt)
            val key = derivePasswordKey(password, salt)
            val count = dis.readInt()
            if (count <= 0 || count > 50_000) throw IOException("Invalid backup file")

            for (i in 0 until count) {
                currentCoroutineContext().ensureActive()
                val metaBytes = try {
                    readPasswordEncryptedBlock(dis, key)
                } catch (e: Throwable) {
                    throw WrongPasswordException()
                }
                val o = JSONObject(String(metaBytes, Charsets.UTF_8))
                val name = o.optString("name")
                progress(name, i.toFloat() / count)

                val plainOut = ByteArrayOutputStream()
                while (true) {
                    val chunkLen = dis.readInt()
                    if (chunkLen == 0) break
                    val iv = ByteArray(12)
                    dis.readFully(iv)
                    val enc = ByteArray(chunkLen)
                    dis.readFully(enc)
                    val cipher = Cipher.getInstance(TRANSFORMATION)
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                    plainOut.write(cipher.doFinal(enc))
                }

                val id = UUID.randomUUID().toString()
                val dest = File(vaultDir, "$id.vlt")
                dest.outputStream().use { os ->
                    encryptStream(ByteArrayInputStream(plainOut.toByteArray()), os)
                }
                existing += VaultEntry(
                    id = id,
                    name = name,
                    originalPath = o.optString("originalPath"),
                    size = o.optLong("size"),
                    lastModified = o.optLong("lastModified"),
                    category = runCatching { FileCategory.valueOf(o.optString("category")) }
                        .getOrDefault(FileCategory.OTHER),
                    addedAt = System.currentTimeMillis(),
                )
                saveEntries(existing)
                imported++
            }
        }
        progress("", 1f)
        return imported
    }

    private fun derivePasswordKey(password: String, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(password.toCharArray(), salt, 65_536, 256)
        val encoded = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(encoded, "AES")
    }

    private fun writePasswordEncryptedBlock(dos: java.io.DataOutputStream, key: SecretKey, data: ByteArray) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val enc = cipher.doFinal(data)
        dos.writeInt(enc.size)
        dos.write(cipher.iv)
        dos.write(enc)
    }

    private fun readPasswordEncryptedBlock(dis: java.io.DataInputStream, key: SecretKey): ByteArray {
        val len = dis.readInt()
        if (len < 16 || len > CHUNK_SIZE + 1024) throw IOException("Corrupted backup block")
        val iv = ByteArray(12)
        dis.readFully(iv)
        val enc = ByteArray(len)
        dis.readFully(enc)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(enc)
    }

    companion object {
        private const val KEY_ALIAS = "cabinet_vault_master_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val CHUNK_SIZE = 256 * 1024
        private val CHUNK_MAGIC = byteArrayOf('C'.code.toByte(), 'V'.code.toByte(), 'L'.code.toByte(), 'T'.code.toByte())
        private val BACKUP_MAGIC = byteArrayOf('C'.code.toByte(), 'V'.code.toByte(), 'B'.code.toByte(), 'K'.code.toByte())

        fun canUseBiometrics(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bm = context.getSystemService(BiometricManager::class.java)
                bm?.canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK
                ) == BiometricManager.BIOMETRIC_SUCCESS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val bm = context.getSystemService(BiometricManager::class.java)
                @Suppress("DEPRECATION")
                bm?.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
            } else {
                false
            }
        }

        fun promptBiometric(
            context: Context,
            title: String,
            subtitle: String,
            onSuccess: () -> Unit,
            onFallback: () -> Unit,
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                onFallback()
                return
            }
            val builder = BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButton("Use PIN / Pattern", context.mainExecutor) { _, _ -> onFallback() }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK
                )
            }
            builder.build().authenticate(
                CancellationSignal(),
                context.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onSuccess()
                    }
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        onFallback()
                    }
                },
            )
        }
    }
}
