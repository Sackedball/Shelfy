package com.kirana.fefoguard.ui.util

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.kirana.fefoguard.data.local.entity.ProductEntity
import java.io.FileOutputStream

/**
 * Prints shelf labels for products that have no manufacturer barcode: a QR code holding the product's
 * barcode text, the name and the price. The Scan screen reads QR codes like any other code.
 * Not verified on a physical label printer or sticker sheet; it prints to A4 through the system print dialog.
 */
object LabelPrinter {
    private const val COLUMNS = 3
    private const val ROWS = 8
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 28f

    fun print(
        context: Context,
        products: List<ProductEntity>,
        currency: String,
    ) {
        if (products.isEmpty()) return
        val perPage = COLUMNS * ROWS
        val pageCount = (products.size + perPage - 1) / perPage
        val adapter =
            object : PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes?,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback,
                    extras: Bundle?,
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onLayoutCancelled()
                    } else {
                        callback.onLayoutFinished(
                            PrintDocumentInfo
                                .Builder("Kirana-labels.pdf")
                                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                                .setPageCount(pageCount)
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
                            for (index in 0 until pageCount) {
                                if (cancellationSignal.isCanceled) {
                                    callback.onWriteCancelled()
                                    return
                                }
                                if (pages.none { index in it.start..it.end }) continue
                                val page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, index + 1).create())
                                drawPage(page.canvas, products.drop(index * perPage).take(perPage), currency)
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
            "Kirana labels",
            adapter,
            PrintAttributes
                .Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
                .build(),
        )
    }

    private fun drawPage(
        canvas: android.graphics.Canvas,
        products: List<ProductEntity>,
        currency: String,
    ) {
        val cellWidth = (PAGE_WIDTH - 2 * MARGIN) / COLUMNS
        val cellHeight = (PAGE_HEIGHT - 2 * MARGIN) / ROWS
        val ink = Paint().apply { color = android.graphics.Color.BLACK }
        val text =
            Paint().apply {
                color = android.graphics.Color.BLACK
                textSize = 9f
                isAntiAlias = true
            }
        val frame =
            Paint().apply {
                color = android.graphics.Color.LTGRAY
                style = Paint.Style.STROKE
                strokeWidth = 0.5f
            }
        products.forEachIndexed { index, product ->
            val left = MARGIN + (index % COLUMNS) * cellWidth
            val top = MARGIN + (index / COLUMNS) * cellHeight
            canvas.drawRect(left, top, left + cellWidth, top + cellHeight, frame)
            val side = cellHeight - 14f
            val matrix = QRCodeWriter().encode(product.barcode, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))
            val module = side / maxOf(matrix.width, matrix.height)
            for (y in 0 until matrix.height) {
                for (x in 0 until matrix.width) {
                    if (matrix.get(x, y)) {
                        canvas.drawRect(left + 6f + x * module, top + 7f + y * module, left + 6f + (x + 1) * module, top + 7f + (y + 1) * module, ink)
                    }
                }
            }
            val textLeft = left + side + 12f
            val room = cellWidth - side - 16f
            val name =
                android.text.TextUtils
                    .ellipsize(product.name, android.text.TextPaint(text), room, android.text.TextUtils.TruncateAt.END)
                    .toString()
            canvas.drawText(name, textLeft, top + 22f, text)
            text.isFakeBoldText = true
            canvas.drawText(currency + String.format(java.util.Locale.US, "%.2f", product.sellingPrice), textLeft, top + 38f, text)
            text.isFakeBoldText = false
        }
    }
}
