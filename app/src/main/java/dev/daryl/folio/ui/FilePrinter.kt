package dev.daryl.folio.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import dev.daryl.folio.data.DocumentParser
import dev.daryl.folio.data.FileCategory
import dev.daryl.folio.data.FileTypes
import dev.daryl.folio.data.ParsedDocument
import dev.daryl.folio.data.PhotoEditorEngine
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

/**
 * Prints PDFs, images, text/code files, and Office/OpenDocument files using Android's
 * built-in PrintManager (works automatically with Wi-Fi HP LaserJet / Mopria / Default Print Service,
 * with no extra permissions required).
 */
object FilePrinter {

    fun isPrintable(file: File): Boolean {
        if (!file.isFile) return false
        val cat = FileTypes.category(file, isDir = false)
        return cat == FileCategory.PDF ||
            cat == FileCategory.IMAGE ||
            cat == FileCategory.TEXT ||
            cat == FileCategory.CODE ||
            DocumentParser.isSupported(file)
    }

    fun print(context: Context, file: File) {
        val pm = context.getSystemService(PrintManager::class.java)
        if (pm == null) {
            Toast.makeText(context, "Printing isn't available on this device", Toast.LENGTH_SHORT).show()
            return
        }
        val cat = FileTypes.category(file, isDir = false)
        val adapter: PrintDocumentAdapter = when {
            cat == FileCategory.PDF -> PdfFilePrintAdapter(file)
            cat == FileCategory.IMAGE -> ImagePrintAdapter(context, file)
            cat == FileCategory.TEXT || cat == FileCategory.CODE || DocumentParser.isSupported(file) ->
                TextDocPrintAdapter(context, file)
            else -> {
                Toast.makeText(context, "Can't print this file type directly", Toast.LENGTH_SHORT).show()
                return
            }
        }
        pm.print(file.name, adapter, PrintAttributes.Builder().build())
    }

    /** Streams a PDF file directly to the Android Print Spooler without re-rasterizing. */
    private class PdfFilePrintAdapter(private val file: File) : PrintDocumentAdapter() {
        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?,
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            val info = PrintDocumentInfo.Builder(file.name)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                .build()
            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback,
        ) {
            try {
                file.inputStream().use { input ->
                    FileOutputStream(destination.fileDescriptor).use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            if (cancellationSignal?.isCanceled == true) {
                                callback.onWriteCancelled()
                                return
                            }
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                        }
                    }
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Throwable) {
                callback.onWriteFailed(e.message ?: "Print failed")
            }
        }
    }

    /** Fits a photo cleanly onto a single printed page respecting margins & orientation. */
    private class ImagePrintAdapter(
        private val context: Context,
        private val file: File,
    ) : PrintDocumentAdapter() {
        private var attrs: PrintAttributes? = null

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?,
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            attrs = newAttributes
            val info = PrintDocumentInfo.Builder(file.name)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_PHOTO)
                .setPageCount(1)
                .build()
            callback.onLayoutFinished(info, newAttributes != oldAttributes)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback,
        ) {
            val printAttrs = attrs ?: PrintAttributes.Builder().build()
            val pdf = PrintedPdfDocument(context, printAttrs)
            try {
                val bmp = PhotoEditorEngine.decodeBitmap(file, maxDim = 2400)
                try {
                    val page = pdf.startPage(0)
                    val contentRect = page.info.contentRect
                    val margin = 18f
                    val availW = (contentRect.width() - margin * 2).coerceAtLeast(1f)
                    val availH = (contentRect.height() - margin * 2).coerceAtLeast(1f)
                    val scale = min(availW / bmp.width, availH / bmp.height)
                    val drawW = bmp.width * scale
                    val drawH = bmp.height * scale
                    val left = contentRect.left + (contentRect.width() - drawW) / 2f
                    val top = contentRect.top + (contentRect.height() - drawH) / 2f
                    page.canvas.drawBitmap(
                        bmp,
                        null,
                        RectF(left, top, left + drawW, top + drawH),
                        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
                    )
                    pdf.finishPage(page)
                } finally {
                    bmp.recycle()
                }
                FileOutputStream(destination.fileDescriptor).use { pdf.writeTo(it) }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Throwable) {
                callback.onWriteFailed(e.message ?: "Print failed")
            } finally {
                pdf.close()
            }
        }
    }

    /** Paginates plain text, code, and Office/OpenDocument files onto clean PDF pages for printing. */
    private class TextDocPrintAdapter(
        private val context: Context,
        private val file: File,
    ) : PrintDocumentAdapter() {
        private var attrs: PrintAttributes? = null
        private var paginatedLines: List<List<String>> = emptyList()

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?,
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            attrs = newAttributes
            try {
                val fullText = extractPrintableText(file)
                val printAttrs = newAttributes ?: PrintAttributes.Builder().build()
                val media = printAttrs.mediaSize ?: PrintAttributes.MediaSize.ISO_A4
                // MediaSize is in mils (1/1000 inch); PDF points are 1/72 inch
                val pageW = (media.widthMils * 72f / 1000f).toInt().coerceAtLeast(300)
                val pageH = (media.heightMils * 72f / 1000f).toInt().coerceAtLeast(400)
                val margin = 42
                val textW = (pageW - margin * 2).coerceAtLeast(100)
                val textH = (pageH - margin * 2).coerceAtLeast(100)

                val paint = createTextPaint(file)
                val layout = StaticLayout.Builder.obtain(fullText, 0, fullText.length, paint, textW)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(2f, 1.15f)
                    .build()

                val pages = mutableListOf<List<String>>()
                var current = mutableListOf<String>()
                var curHeight = 0
                for (i in 0 until layout.lineCount) {
                    val lineH = layout.getLineBottom(i) - layout.getLineTop(i)
                    if (curHeight + lineH > textH && current.isNotEmpty()) {
                        pages += current
                        current = mutableListOf()
                        curHeight = 0
                    }
                    val start = layout.getLineStart(i)
                    val end = layout.getLineEnd(i)
                    current += fullText.substring(start, end).trimEnd('\n', '\r')
                    curHeight += lineH
                }
                if (current.isNotEmpty() || pages.isEmpty()) pages += current
                paginatedLines = pages

                val info = PrintDocumentInfo.Builder(file.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(paginatedLines.size)
                    .build()
                callback.onLayoutFinished(info, true)
            } catch (e: Throwable) {
                callback.onLayoutFailed(e.message ?: "Couldn't prepare document for printing")
            }
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback,
        ) {
            val printAttrs = attrs ?: PrintAttributes.Builder().build()
            val pdf = PrintedPdfDocument(context, printAttrs)
            try {
                val paint = createTextPaint(file)
                val fm = paint.fontMetrics
                val lineStep = (fm.descent - fm.ascent) * 1.15f + 2f
                val margin = 42f

                paginatedLines.forEachIndexed { pageIndex, lines ->
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onWriteCancelled()
                        return
                    }
                    val page = pdf.startPage(pageIndex)
                    var y = margin - fm.ascent
                    for (line in lines) {
                        page.canvas.drawText(line, margin, y, paint)
                        y += lineStep
                    }
                    pdf.finishPage(page)
                }
                FileOutputStream(destination.fileDescriptor).use { pdf.writeTo(it) }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Throwable) {
                callback.onWriteFailed(e.message ?: "Print failed")
            } finally {
                pdf.close()
            }
        }

        private fun createTextPaint(file: File): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 10.5f
            typeface = if (FileTypes.category(file, false) == FileCategory.CODE) {
                Typeface.MONOSPACE
            } else {
                Typeface.SANS_SERIF
            }
        }

        private fun extractPrintableText(file: File): String {
            if (!DocumentParser.isSupported(file)) {
                return file.readText(Charsets.UTF_8).take(200_000)
            }
            return when (val parsed = DocumentParser.parse(file)) {
                is ParsedDocument.RichText -> parsed.blocks.joinToString("\n\n") { b ->
                    if (b.isBullet) "• ${b.text}" else b.text
                }
                is ParsedDocument.Spreadsheet -> parsed.sheets.joinToString("\n\n") { s ->
                    "=== ${s.name} ===\n" + s.rows.joinToString("\n") { it.joinToString("  |  ") }
                }
            }
        }
    }
}
