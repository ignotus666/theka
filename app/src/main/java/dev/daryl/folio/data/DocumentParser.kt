package dev.daryl.folio.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class DocBlock(
    val text: String,
    val isHeading: Boolean = false,
    val isSubheading: Boolean = false,
    val isBullet: Boolean = false,
)

data class SheetData(
    val name: String,
    val rows: List<List<String>>,
    val maxCols: Int,
)

sealed interface ParsedDocument {
    data class RichText(val blocks: List<DocBlock>) : ParsedDocument
    data class Spreadsheet(val sheets: List<SheetData>) : ParsedDocument
}

data class WordStats(val words: Int, val characters: Int, val paragraphs: Int)

/**
 * Lightweight, zero-dependency parser & writer for modern XML-based office documents
 * (.docx, .odt, .pptx, .odp, .xlsx, .ods) and .rtf.
 */
object DocumentParser {

    val supportedExtensions = setOf("docx", "odt", "pptx", "odp", "xlsx", "ods", "rtf")
    val editableExtensions = setOf("docx", "odt")

    fun isSupported(file: File): Boolean =
        file.isFile && FileTypes.extension(file.name) in supportedExtensions

    fun isEditable(file: File): Boolean =
        file.isFile && FileTypes.extension(file.name) in editableExtensions

    fun wordStats(text: String): WordStats {
        var words = 0
        var paragraphs = 0
        var inWord = false
        var paraHasNonWs = false
        for (i in 0 until text.length) {
            val c = text[i]
            if (c == '\n') {
                inWord = false
                if (paraHasNonWs) {
                    paragraphs++
                    paraHasNonWs = false
                }
            } else if (c.isWhitespace()) {
                inWord = false
            } else {
                if (!inWord) {
                    words++
                    inWord = true
                }
                paraHasNonWs = true
            }
        }
        if (paraHasNonWs) paragraphs++
        if (words == 0) return WordStats(0, 0, 0)
        return WordStats(words, text.length, paragraphs)
    }

    fun parse(file: File): ParsedDocument = when (FileTypes.extension(file.name)) {
        "docx" -> ParsedDocument.RichText(parseDocx(file))
        "odt", "odp" -> ParsedDocument.RichText(parseOdfText(file))
        "pptx" -> ParsedDocument.RichText(parsePptx(file))
        "xlsx" -> ParsedDocument.Spreadsheet(parseXlsx(file))
        "ods" -> ParsedDocument.Spreadsheet(parseOds(file))
        "rtf" -> ParsedDocument.RichText(parseRtf(file))
        else -> ParsedDocument.RichText(emptyList())
    }

    // ---- Create new document (.txt / .md / .docx / .odt) -----------------------------------

    fun createDocument(dir: File, rawName: String, ext: String): File {
        if (!dir.exists()) dir.mkdirs()
        val cleanExt = ext.lowercase().removePrefix(".")
        val trimmed = rawName.trim().ifEmpty { "Untitled" }
        val base = if (trimmed.endsWith(".$cleanExt", ignoreCase = true)) {
            trimmed.dropLast(cleanExt.length + 1).ifEmpty { "Untitled" }
        } else {
            trimmed
        }
        val target = FileOperations.uniqueTarget(dir, "$base.$cleanExt")
        when (cleanExt) {
            "docx" -> writeDocx(target, "")
            "odt" -> writeOdt(target, "")
            else -> target.writeText("", Charsets.UTF_8)
        }
        return target
    }

    // ---- Save edited .docx / .odt ----------------------------------------------------------

    fun saveEdited(sourceFile: File, plainText: String, overwrite: Boolean): File {
        val ext = FileTypes.extension(sourceFile.name)
        val target = if (overwrite) {
            sourceFile
        } else {
            val parent = sourceFile.parentFile ?: throw IOException("No parent directory")
            val base = sourceFile.nameWithoutExtension.ifEmpty { "document" }
            FileOperations.uniqueTarget(parent, "${base}_edited.$ext")
        }
        val tmp = File(target.parentFile, ".${target.name}.tmp")
        try {
            when (ext) {
                "docx" -> writeDocx(tmp, plainText)
                "odt" -> writeOdt(tmp, plainText)
                else -> throw IOException("Editing .$ext isn't supported")
            }
            if (overwrite && target.exists() && !target.delete()) {
                tmp.inputStream().use { input -> target.outputStream().use { input.copyTo(it) } }
                tmp.delete()
            } else if (!tmp.renameTo(target)) {
                tmp.inputStream().use { input -> target.outputStream().use { input.copyTo(it) } }
                tmp.delete()
            }
            return target
        } catch (e: Throwable) {
            tmp.delete()
            throw e
        }
    }

    private fun writeDocx(file: File, plainText: String) {
        val paragraphs = plainText.split("\n").joinToString("") { line ->
            "<w:p><w:r><w:t xml:space=\"preserve\">${escapeXml(line)}</w:t></w:r></w:p>"
        }
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""
        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""
        val docXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>$paragraphs</w:body>
</w:document>"""

        ZipOutputStream(file.outputStream().buffered()).use { zos ->
            zos.putNextEntry(ZipEntry("[Content_Types].xml"))
            zos.write(contentTypes.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("_rels/.rels"))
            zos.write(rels.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(docXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
    }

    private fun writeOdt(file: File, plainText: String) {
        val paragraphs = plainText.split("\n").joinToString("") { line ->
            "<text:p>${escapeXml(line)}</text:p>"
        }
        val manifest = """<?xml version="1.0" encoding="UTF-8"?>
<manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.2">
  <manifest:file-entry manifest:full-path="/" manifest:media-type="application/vnd.oasis.opendocument.text"/>
  <manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/>
</manifest:manifest>"""
        val contentXml = """<?xml version="1.0" encoding="UTF-8"?>
<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0" office:version="1.2">
  <office:body><office:text>$paragraphs</office:text></office:body>
</office:document-content>"""

        ZipOutputStream(file.outputStream().buffered()).use { zos ->
            val mimeBytes = "application/vnd.oasis.opendocument.text".toByteArray(Charsets.US_ASCII)
            zos.putNextEntry(ZipEntry("mimetype"))
            zos.write(mimeBytes)
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("META-INF/manifest.xml"))
            zos.write(manifest.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("content.xml"))
            zos.write(contentXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
    }

    private fun escapeXml(s: String): String = buildString(s.length) {
        for (c in s) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(c)
            }
        }
    }

    // ---- DOCX / ODT / PPTX / RTF parsers ---------------------------------------------------

    private fun parseDocx(file: File): List<DocBlock> {
        val blocks = mutableListOf<DocBlock>()
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("word/document.xml") ?: return emptyList()
            zip.getInputStream(entry).use { input ->
                val parser = newParser(input)
                var inParagraph = false
                var isHeading = false
                var isSub = false
                var isBullet = false
                val sb = StringBuilder()

                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            when (localName(parser.name)) {
                                "p" -> {
                                    inParagraph = true; isHeading = false; isSub = false; isBullet = false
                                    sb.setLength(0)
                                }
                                "pStyle" -> if (inParagraph) {
                                    val style = attrValue(parser, "val") ?: ""
                                    if (style.startsWith("Heading1", true) || style.equals("Title", true)) isHeading = true
                                    else if (style.startsWith("Heading", true) || style.equals("Subtitle", true)) isSub = true
                                }
                                "numPr" -> if (inParagraph) isBullet = true
                                "t" -> if (inParagraph) sb.append(parser.nextText())
                                "tab" -> if (inParagraph) sb.append("    ")
                                "br" -> if (inParagraph) sb.append("\n")
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            if (localName(parser.name) == "p" && inParagraph) {
                                val text = sb.toString().trim()
                                if (text.isNotEmpty()) {
                                    blocks += DocBlock(text, isHeading = isHeading, isSubheading = isSub, isBullet = isBullet)
                                }
                                inParagraph = false
                            }
                        }
                    }
                    event = parser.next()
                }
            }
        }
        return blocks
    }

    private fun parseOdfText(file: File): List<DocBlock> {
        val blocks = mutableListOf<DocBlock>()
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("content.xml") ?: return emptyList()
            zip.getInputStream(entry).use { input ->
                val parser = newParser(input)
                var inBlock = false
                var isHeading = false
                var isSub = false
                var listDepth = 0
                val sb = StringBuilder()

                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> when (localName(parser.name)) {
                            "list" -> listDepth++
                            "h" -> {
                                inBlock = true
                                val level = attrValue(parser, "outline-level")?.toIntOrNull() ?: 1
                                isHeading = level <= 1; isSub = level >= 2
                                sb.setLength(0)
                            }
                            "p" -> {
                                inBlock = true; isHeading = false; isSub = false
                                sb.setLength(0)
                            }
                            "s" -> if (inBlock) {
                                val c = attrValue(parser, "c")?.toIntOrNull() ?: 1
                                repeat(c.coerceAtMost(8)) { sb.append(' ') }
                            }
                            "tab" -> if (inBlock) sb.append("    ")
                            "line-break" -> if (inBlock) sb.append("\n")
                        }
                        XmlPullParser.TEXT -> if (inBlock) sb.append(parser.text)
                        XmlPullParser.END_TAG -> when (localName(parser.name)) {
                            "list" -> listDepth = (listDepth - 1).coerceAtLeast(0)
                            "h", "p" -> if (inBlock) {
                                val text = sb.toString().trim()
                                if (text.isNotEmpty()) {
                                    blocks += DocBlock(text, isHeading, isSub, listDepth > 0 && !isHeading && !isSub)
                                }
                                inBlock = false
                            }
                        }
                    }
                    event = parser.next()
                }
            }
        }
        return blocks
    }

    private fun parsePptx(file: File): List<DocBlock> {
        val blocks = mutableListOf<DocBlock>()
        ZipFile(file).use { zip ->
            val slides = zip.entries().toList()
                .filter { it.name.startsWith("ppt/slides/slide") && it.name.endsWith(".xml") }
                .sortedBy { it.name.substringAfter("slide").substringBefore(".xml").toIntOrNull() ?: Int.MAX_VALUE }
            slides.forEachIndexed { idx, entry ->
                blocks += DocBlock("Slide ${idx + 1}", isHeading = true)
                zip.getInputStream(entry).use { input ->
                    val parser = newParser(input)
                    val sb = StringBuilder()
                    var inP = false
                    var event = parser.eventType
                    while (event != XmlPullParser.END_DOCUMENT) {
                        when (event) {
                            XmlPullParser.START_TAG -> when (localName(parser.name)) {
                                "p" -> { inP = true; sb.setLength(0) }
                                "t" -> if (inP) sb.append(parser.nextText())
                            }
                            XmlPullParser.END_TAG -> if (localName(parser.name) == "p" && inP) {
                                val text = sb.toString().trim()
                                if (text.isNotEmpty()) blocks += DocBlock(text)
                                inP = false
                            }
                        }
                        event = parser.next()
                    }
                }
            }
        }
        return blocks
    }

    // ---- XLSX & ODS structured Spreadsheet parsers -----------------------------------------

    private fun parseXlsx(file: File): List<SheetData> {
        val result = mutableListOf<SheetData>()
        ZipFile(file).use { zip ->
            // 1. Read sheet names from workbook.xml
            val sheetNames = mutableListOf<String>()
            zip.getEntry("xl/workbook.xml")?.let { wb ->
                zip.getInputStream(wb).use { input ->
                    val parser = newParser(input)
                    var event = parser.eventType
                    while (event != XmlPullParser.END_DOCUMENT) {
                        if (event == XmlPullParser.START_TAG && localName(parser.name) == "sheet") {
                            attrValue(parser, "name")?.let { sheetNames += it }
                        }
                        event = parser.next()
                    }
                }
            }

            // 2. Read shared strings table
            val sharedStrings = mutableListOf<String>()
            zip.getEntry("xl/sharedStrings.xml")?.let { ss ->
                zip.getInputStream(ss).use { input ->
                    val parser = newParser(input)
                    var inSi = false
                    val sb = StringBuilder()
                    var event = parser.eventType
                    while (event != XmlPullParser.END_DOCUMENT) {
                        when (event) {
                            XmlPullParser.START_TAG -> when (localName(parser.name)) {
                                "si" -> { inSi = true; sb.setLength(0) }
                                "t" -> if (inSi) sb.append(parser.nextText())
                            }
                            XmlPullParser.END_TAG -> if (localName(parser.name) == "si" && inSi) {
                                sharedStrings += sb.toString()
                                inSi = false
                            }
                        }
                        event = parser.next()
                    }
                }
            }

            // 3. Parse each worksheet preserving column indices (A=0, B=1, ...)
            val sheets = zip.entries().toList()
                .filter { it.name.startsWith("xl/worksheets/sheet") && it.name.endsWith(".xml") }
                .sortedBy { it.name.substringAfter("sheet").substringBefore(".xml").toIntOrNull() ?: Int.MAX_VALUE }

            sheets.forEachIndexed { idx, entry ->
                val rows = mutableListOf<List<String>>()
                var maxCols = 0
                zip.getInputStream(entry).use { input ->
                    val parser = newParser(input)
                    val rowMap = sortedMapOf<Int, String>()
                    var colIdx = 0
                    var cellType: String? = null
                    var event = parser.eventType
                    while (event != XmlPullParser.END_DOCUMENT) {
                        when (event) {
                            XmlPullParser.START_TAG -> when (localName(parser.name)) {
                                "row" -> { rowMap.clear(); colIdx = 0 }
                                "c" -> {
                                    cellType = attrValue(parser, "t")
                                    val ref = attrValue(parser, "r")
                                    colIdx = if (ref != null) colRefToIndex(ref) else colIdx
                                }
                                "v" -> {
                                    val raw = parser.nextText()
                                    val value = if (cellType == "s") {
                                        raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                                    } else raw
                                    rowMap[colIdx] = value
                                    colIdx++
                                }
                                "t" -> {
                                    rowMap[colIdx] = parser.nextText()
                                    colIdx++
                                }
                            }
                            XmlPullParser.END_TAG -> if (localName(parser.name) == "row" && rowMap.isNotEmpty()) {
                                val lastCol = (rowMap.lastKey() + 1).coerceAtMost(40)
                                if (lastCol > maxCols) maxCols = lastCol
                                rows += List(lastCol) { c -> rowMap[c] ?: "" }
                                if (rows.size >= 500) break
                            }
                        }
                        event = parser.next()
                    }
                }
                val padded = rows.map { r -> if (r.size < maxCols) r + List(maxCols - r.size) { "" } else r }
                result += SheetData(
                    name = sheetNames.getOrNull(idx) ?: "Sheet ${idx + 1}",
                    rows = padded,
                    maxCols = maxCols,
                )
            }
        }
        return result
    }

    private fun parseOds(file: File): List<SheetData> {
        val result = mutableListOf<SheetData>()
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("content.xml") ?: return emptyList()
            zip.getInputStream(entry).use { input ->
                val parser = newParser(input)
                var sheetName = "Sheet 1"
                val rows = mutableListOf<List<String>>()
                val curRow = mutableListOf<String>()
                var cellRepeat = 1
                var inCell = false
                val cellText = StringBuilder()
                var maxCols = 0

                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> when (localName(parser.name)) {
                            "table" -> {
                                sheetName = attrValue(parser, "name") ?: "Sheet ${result.size + 1}"
                                rows.clear(); maxCols = 0
                            }
                            "table-row" -> curRow.clear()
                            "table-cell" -> {
                                inCell = true
                                cellText.setLength(0)
                                cellRepeat = (attrValue(parser, "number-columns-repeated")?.toIntOrNull() ?: 1).coerceAtMost(20)
                            }
                        }
                        XmlPullParser.TEXT -> if (inCell) cellText.append(parser.text)
                        XmlPullParser.END_TAG -> when (localName(parser.name)) {
                            "table-cell" -> if (inCell) {
                                val v = cellText.toString().trim()
                                // Ignore trailing empty repeated cells
                                if (v.isNotEmpty() || curRow.size < 25) {
                                    repeat(cellRepeat) { if (curRow.size < 40) curRow += v }
                                }
                                inCell = false
                            }
                            "table-row" -> {
                                val trimmed = curRow.dropLastWhile { it.isEmpty() }
                                if (trimmed.isNotEmpty() && rows.size < 500) {
                                    if (trimmed.size > maxCols) maxCols = trimmed.size
                                    rows += trimmed
                                }
                            }
                            "table" -> {
                                val padded = rows.map { r -> if (r.size < maxCols) r + List(maxCols - r.size) { "" } else r }
                                if (padded.isNotEmpty()) result += SheetData(sheetName, padded, maxCols)
                            }
                        }
                    }
                    event = parser.next()
                }
            }
        }
        return result
    }

    private fun colRefToIndex(ref: String): Int {
        var idx = 0
        for (c in ref) {
            if (c in 'A'..'Z') idx = idx * 26 + (c - 'A' + 1)
            else if (c in 'a'..'z') idx = idx * 26 + (c - 'a' + 1)
            else break
        }
        return (idx - 1).coerceAtLeast(0)
    }

    private val RTF_PAR = Regex("\\\\par\\b")
    private val RTF_LINE = Regex("\\\\line\\b")
    private val RTF_TAB = Regex("\\\\tab\\b")
    private val RTF_HEX = Regex("\\\\'[0-9a-fA-F]{2}")
    private val RTF_CTRL = Regex("\\\\[a-zA-Z]+-?\\d* ?")

    private fun parseRtf(file: File): List<DocBlock> {
        val raw = file.readText(Charsets.ISO_8859_1)
        val cleaned = raw
            .replace(RTF_PAR, "\n")
            .replace(RTF_LINE, "\n")
            .replace(RTF_TAB, "    ")
            .replace(RTF_HEX) { m ->
                (m.value.substring(2).toIntOrNull(16) ?: 32).toChar().toString()
            }
            .replace(RTF_CTRL, "")
            .replace("{", "")
            .replace("}", "")
        return cleaned.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { DocBlock(it) }
    }

    private fun newParser(input: InputStream): XmlPullParser =
        Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(input, "UTF-8")
        }

    private fun localName(name: String?): String = name?.substringAfter(':') ?: ""

    private fun attrValue(parser: XmlPullParser, targetLocal: String): String? {
        for (i in 0 until parser.attributeCount) {
            if (localName(parser.getAttributeName(i)) == targetLocal) return parser.getAttributeValue(i)
        }
        return null
    }
}
