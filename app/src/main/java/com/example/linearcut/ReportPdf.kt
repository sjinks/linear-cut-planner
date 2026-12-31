package com.example.linearcut

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream

internal object ReportPdf {
    private const val A4_WIDTH = 595
    private const val A4_HEIGHT = 842
    private const val LETTER_WIDTH = 612
    private const val LETTER_HEIGHT = 792
    private const val FONT_SIZE = 11f
    private const val MARGIN = 40f
    private const val LINE_SPACING = 15
    private const val RESERVED_HEIGHT = 100
    private const val FOOTER_MARGIN = 30f

    private fun paperWidth(letter: Boolean) = if (letter) LETTER_WIDTH else A4_WIDTH
    private fun paperHeight(letter: Boolean) = if (letter) LETTER_HEIGHT else A4_HEIGHT

    private fun reportPaint() = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = FONT_SIZE
        typeface = Typeface.MONOSPACE
    }

    // A logical cut/heading may contain newlines in its user-entered label.
    // Flatten controls inside bar lines, so its reference and cut stay together.
    private fun wrap(line: String, paint: Paint, width: Int): List<String> = buildList {
        var rest = line.map { if (it.isISOControl()) ' ' else it }.joinToString("")
        do {
            val count = paint.breakText(rest, true, width - 2 * MARGIN, null).coerceAtLeast(1)
            val split = if (count < rest.length && count > 1 && Character.isHighSurrogate(rest[count - 1])) {
                count - 1
            } else {
                count
            }
            add(rest.take(split))
            rest = rest.drop(split)
        } while (rest.isNotEmpty())
    }

    fun pages(blocks: List<ReportBlock>, letter: Boolean): List<List<String>> {
        val paint = reportPaint()
        val capacity = (paperHeight(letter) - RESERVED_HEIGHT) / LINE_SPACING
        return paginateReport(blocks, capacity) { line -> wrap(line, paint, paperWidth(letter)) }
    }

    fun write(context: Context, blocks: List<ReportBlock>, out: OutputStream, letter: Boolean) {
        val width = paperWidth(letter)
        val height = paperHeight(letter)
        val paint = reportPaint()
        val pages = pages(blocks, letter)
        val document = PdfDocument()
        try {
            for ((index, content) in pages.withIndex()) {
                val page = document.startPage(PdfDocument.PageInfo.Builder(width, height, index + 1).create())
                content.forEachIndexed { i, text ->
                    page.canvas.drawText(text, MARGIN, MARGIN + i * LINE_SPACING, paint)
                }
                page.canvas.drawText(
                    context.getString(R.string.report_page, index + 1, pages.size),
                    MARGIN,
                    height - FOOTER_MARGIN,
                    paint
                )
                document.finishPage(page)
            }
            document.writeTo(out)
        } finally {
            document.close()
        }
    }
}
