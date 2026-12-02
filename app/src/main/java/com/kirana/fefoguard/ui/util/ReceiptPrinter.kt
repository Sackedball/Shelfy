package com.kirana.fefoguard.ui.util

import android.content.Context
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.FileOutputStream

object ReceiptPrinter {
    fun print(
        context: Context,
        name: String,
        text: String,
    ) {
        val paint =
            TextPaint().apply {
                textSize = 12f
                color = android.graphics.Color.BLACK
                isAntiAlias =
                    true
            }
        val layout =
            StaticLayout.Builder
                .obtain(
                    text,
                    0,
                    text.length,
                    paint,
                    515,
                ).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(false)
                .build()
        val pageHeight = 740
        val slices = mutableListOf<Pair<Int, Int>>()
        var startLine = 0
        while (startLine < layout.lineCount) {
            val top = layout.getLineTop(startLine)
            var endLine = startLine + 1
            while (endLine < layout.lineCount &&
                layout.getLineBottom(endLine) - top <= pageHeight
            ) {
                endLine++
            }
            slices += top to layout.getLineBottom(endLine - 1)
            startLine = endLine
        }
        val count = slices.size
        val adapter =
            object : PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes?,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback,
                    extras: Bundle?,
                ) {
                    if (cancellationSignal?.isCanceled ==
                        true
                    ) {
                        callback.onLayoutCancelled()
                    } else {
                        callback.onLayoutFinished(
                            PrintDocumentInfo
                                .Builder(
                                    "Kirana-$name.pdf",
                                ).setContentType(
                                    PrintDocumentInfo.CONTENT_TYPE_DOCUMENT,
                                ).setPageCount(count)
                                .build(),
                            true,
                        )
                    }
                }

                override fun onWrite(
                    pages: Array<out PageRange>,
                    destination: ParcelFileDescriptor,
                    cancellationSignal: CancellationSignal,
                    callback: WriteResultCallback,
                ) {
                    try {
                        val pdf = PdfDocument()
                        try {
                            for (index in 0 until count) {
                                if (cancellationSignal.isCanceled) {
                                    callback.onWriteCancelled()
                                    return
                                }
                                if (pages.none { index in it.start..it.end }) continue
                                val page =
                                    pdf.startPage(
                                        PdfDocument.PageInfo
                                            .Builder(
                                                595,
                                                842,
                                                index + 1,
                                            ).create(),
                                    )
                                page.canvas.save()
                                page.canvas.translate(40f, 40f)
                                page.canvas.clipRect(
                                    0,
                                    0,
                                    515,
                                    slices[index].second - slices[index].first,
                                )
                                page.canvas.translate(0f, -slices[index].first.toFloat())
                                layout.draw(page.canvas)
                                page.canvas.restore()
                                pdf.finishPage(page)
                            }
                            FileOutputStream(destination.fileDescriptor).use { pdf.writeTo(it) }
                        } finally {
                            pdf.close()
                        }
                        callback.onWriteFinished(pages)
                    } catch (e: Exception) {
                        callback.onWriteFailed(e.message)
                    }
                }
            }
        (context.getSystemService(Context.PRINT_SERVICE) as PrintManager).print(
            "Kirana $name",
            adapter,
            PrintAttributes
                .Builder()
                .setMediaSize(
                    PrintAttributes.MediaSize.ISO_A4,
                ).setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
                .build(),
        )
    }
}
