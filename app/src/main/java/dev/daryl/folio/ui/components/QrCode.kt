package dev.daryl.folio.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Pure-Kotlin QR Code renderer (Versions 1..4, ECC Level L, Byte mode — up to 78 bytes,
 * plenty for local Wi-Fi URLs like `http://192.168.1.42:8080`). Zero external dependencies.
 */
@Composable
fun QrCodeView(content: String, size: Dp = 180.dp, modifier: Modifier = Modifier) {
    val matrix = remember(content) { QrEncoder.encode(content) }
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White)
            .padding(12.dp),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val n = matrix.size
            if (n == 0) return@Canvas
            val cell = minOf(this.size.width, this.size.height) / n
            val offsetX = (this.size.width - cell * n) / 2f
            val offsetY = (this.size.height - cell * n) / 2f
            for (y in 0 until n) {
                for (x in 0 until n) {
                    if (matrix[y][x]) {
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(offsetX + x * cell, offsetY + y * cell),
                            size = Size(cell + 0.5f, cell + 0.5f),
                        )
                    }
                }
            }
        }
    }
}

private object QrEncoder {
    // Version 1..4 ECC-L specs: (version, totalCodewords, ecCodewords, alignmentCenter)
    private data class Spec(val version: Int, val totalCw: Int, val ecCw: Int, val align: Int)

    private val specs = listOf(
        Spec(1, 26, 7, 0),    // 19 data bytes (17 payload)
        Spec(2, 44, 10, 18),  // 34 data bytes (32 payload)
        Spec(3, 70, 15, 22),  // 55 data bytes (53 payload)
        Spec(4, 100, 20, 26), // 80 data bytes (78 payload)
    )

    fun encode(text: String): Array<BooleanArray> {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val spec = specs.firstOrNull { bytes.size <= (it.totalCw - it.ecCw) - 2 } ?: specs.last()
        val dataCw = spec.totalCw - spec.ecCw
        val payload = bytes.take(dataCw - 2)

        // 1. Build bit stream: Mode (0100 = Byte), Length (8 bits), Data, Terminator, Padding
        val bits = ArrayList<Boolean>(dataCw * 8)
        fun pushBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits.add(((value ushr i) and 1) != 0)
        }
        pushBits(0b0100, 4)
        pushBits(payload.size, 8)
        for (b in payload) pushBits(b.toInt() and 0xFF, 8)
        val capBits = dataCw * 8
        pushBits(0, minOf(4, capBits - bits.size))
        while (bits.size % 8 != 0) bits.add(false)
        val padBytes = intArrayOf(0xEC, 0x11)
        var padIdx = 0
        while (bits.size < capBits) {
            pushBits(padBytes[padIdx and 1], 8)
            padIdx++
        }

        val data = IntArray(dataCw) { i ->
            var v = 0
            for (b in 0 until 8) if (bits[i * 8 + b]) v = v or (1 shl (7 - b))
            v
        }

        // 2. Reed-Solomon ECC over GF(256) with primitive poly 0x11D
        val ec = reedSolomon(data, spec.ecCw)
        val allCw = IntArray(spec.totalCw) { if (it < dataCw) data[it] else ec[it - dataCw] }

        // 3. Place function patterns
        val n = spec.version * 4 + 17
        val modules = Array(n) { BooleanArray(n) }
        val isFunc = Array(n) { BooleanArray(n) }

        fun setFunc(x: Int, y: Int, dark: Boolean) {
            if (x in 0 until n && y in 0 until n) {
                modules[y][x] = dark
                isFunc[y][x] = true
            }
        }

        fun placeFinder(cx: Int, cy: Int) {
            for (dy in -4..4) {
                for (dx in -4..4) {
                    val x = cx + dx; val y = cy + dy
                    if (x !in 0 until n || y !in 0 until n) continue
                    val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                    setFunc(x, y, dist != 2 && dist != 4)
                }
            }
        }
        placeFinder(3, 3)
        placeFinder(n - 4, 3)
        placeFinder(3, n - 4)

        if (spec.align > 0) {
            val c = spec.align
            for (dy in -2..2) {
                for (dx in -2..2) {
                    val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                    setFunc(c + dx, c + dy, dist != 1)
                }
            }
        }

        for (i in 0 until n) {
            if (!isFunc[6][i]) setFunc(i, 6, i % 2 == 0)
            if (!isFunc[i][6]) setFunc(6, i, i % 2 == 0)
        }

        // Reserve format info areas + dark module
        for (i in 0..8) {
            if (i != 6) {
                isFunc[8][i] = true
                isFunc[i][8] = true
            }
        }
        for (i in 0..7) {
            isFunc[8][n - 1 - i] = true
            isFunc[n - 1 - i][8] = true
        }
        setFunc(8, n - 8, true)

        // 4. Place data + ECC bits in zigzag columns
        var bitIdx = 0
        val totalBits = allCw.size * 8
        var right = n - 1
        while (right >= 1) {
            if (right == 6) right = 5
            val upward = ((n - 1 - right) / 2) % 2 == 0
            for (step in 0 until n) {
                val y = if (upward) n - 1 - step else step
                for (dx in 0..1) {
                    val x = right - dx
                    if (!isFunc[y][x]) {
                        val dark = if (bitIdx < totalBits) {
                            ((allCw[bitIdx ushr 3] ushr (7 - (bitIdx and 7))) and 1) != 0
                        } else false
                        // Apply mask pattern 0: (x + y) % 2 == 0
                        modules[y][x] = if ((x + y) % 2 == 0) !dark else dark
                        bitIdx++
                    }
                }
            }
            right -= 2
        }

        // 5. Write Format Info for ECC-L (01) + Mask 0 (000) -> 15-bit BCH + XOR 0x5412 = 0x77C4
        val fmt = 0x77C4
        for (i in 0..5) modules[8][i] = ((fmt ushr (14 - i)) and 1) != 0
        modules[8][7] = ((fmt ushr 8) and 1) != 0
        modules[8][8] = ((fmt ushr 7) and 1) != 0
        modules[7][8] = ((fmt ushr 6) and 1) != 0
        for (i in 9..14) modules[14 - i][8] = ((fmt ushr (14 - i)) and 1) != 0

        for (i in 0..7) modules[n - 1 - i][8] = ((fmt ushr (14 - i)) and 1) != 0
        for (i in 8..14) modules[8][n - 15 + i] = ((fmt ushr (14 - i)) and 1) != 0

        return modules
    }

    private fun reedSolomon(data: IntArray, ecLen: Int): IntArray {
        val gen = IntArray(ecLen + 1).apply { this[0] = 1 }
        var root = 1
        for (i in 0 until ecLen) {
            for (j in i + 1 downTo 1) {
                gen[j] = gen[j] xor gfMul(gen[j - 1], root)
            }
            root = gfMul(root, 2)
        }
        val rem = IntArray(ecLen)
        for (d in data) {
            val factor = d xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecLen - 1)
            rem[ecLen - 1] = 0
            for (j in 0 until ecLen) {
                rem[j] = rem[j] xor gfMul(gen[j + 1], factor)
            }
        }
        return rem
    }

    private fun gfMul(a: Int, b: Int): Int {
        var x = a; var y = b; var res = 0
        while (y > 0) {
            if ((y and 1) != 0) res = res xor x
            x = x shl 1
            if ((x and 0x100) != 0) x = x xor 0x11D
            y = y ushr 1
        }
        return res
    }
}
