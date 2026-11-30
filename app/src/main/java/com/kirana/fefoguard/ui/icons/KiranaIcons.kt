package com.kirana.fefoguard.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Kirana icon family: one 24dp grid, one 1.75 stroke, round caps and joins, drawn for this app.
 * Outline-only so that selection is shown by colour and the glass bead, never by swapping to a
 * heavier filled glyph. Tinting works through Icon(tint = ...) like any ImageVector.
 */
object KiranaIcons {
    private fun icon(
        name: String,
        pathData: String,
    ): ImageVector =
        ImageVector
            .Builder(
                name = name,
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).addPath(
                pathData = addPathNodes(pathData),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ).build()

    /** Home: a kirana shopfront with a scalloped awning (not a generic house). */
    val Shopfront: ImageVector by lazy {
        icon(
            "Shopfront",
            "M3.2 9.6 L4.7 5.1 C4.9 4.5 5.4 4.1 6.0 4.1 H18.0 C18.6 4.1 19.1 4.5 19.3 5.1 L20.8 9.6 M3.2 9.6 A2.2 2.2 0 0 0 7.6 9.6 A2.2 2.2 0 0 0 12.0 9.6 A2.2 2.2 0 0 0 16.4 9.6 A2.2 2.2 0 0 0 20.8 9.6 M4.6 12.4 V18.8 C4.6 19.5 5.1 20 5.8 20 H18.2 C18.9 20 19.4 19.5 19.4 18.8 V12.4 M10 20 V15.6 C10 15.2 10.3 14.9 10.7 14.9 H13.3 C13.7 14.9 14 15.2 14 15.6 V20",
        )
    }

    /** Inventory: stacked stock crates. */
    val Crates: ImageVector by lazy {
        icon(
            "Crates",
            "M5.2 12.6 H10.8 C11.4 12.6 11.8 13 11.8 13.6 V19 C11.8 19.6 11.4 20 10.8 20 H5.2 C4.6 20 4.2 19.6 4.2 19 V13.6 C4.2 13 4.6 12.6 5.2 12.6 Z M13.2 12.6 H18.8 C19.4 12.6 19.8 13 19.8 13.6 V19 C19.8 19.6 19.4 20 18.8 20 H13.2 C12.6 20 12.2 19.6 12.2 19 V13.6 C12.2 13 12.6 12.6 13.2 12.6 Z M9.2 4.6 H14.8 C15.4 4.6 15.8 5 15.8 5.6 V11 C15.8 11.6 15.4 12 14.8 12 H9.2 C8.6 12 8.2 11.6 8.2 11 V5.6 C8.2 5 8.6 4.6 9.2 4.6 Z M10.8 7.2 H13.2 M6.8 15.2 H9.2 M14.8 15.2 H17.2",
        )
    }

    /** Scan: barcode inside a viewfinder. */
    val Scan: ImageVector by lazy {
        icon(
            "Scan",
            "M4 8.2 V6 C4 4.9 4.9 4 6 4 H8.2 M15.8 4 H18 C19.1 4 20 4.9 20 6 V8.2 M20 15.8 V18 C20 19.1 19.1 20 18 20 H15.8 M8.2 20 H6 C4.9 20 4 19.1 4 18 V15.8 M8 8.8 V15.2 M10.6 8.8 V15.2 M13 8.8 V12.6 M15.8 8.8 V15.2 M13 14.8 V15.2",
        )
    }

    /** Analytics. */
    val Chart: ImageVector by lazy {
        icon("Chart", "M4 20 H20 M6.8 16.8 V12.6 M12 16.8 V6.6 M17.2 16.8 V10")
    }

    /** More: the shop's ledger book (tools & records). */
    val Ledger: ImageVector by lazy {
        icon(
            "Ledger",
            "M6.2 4 H17 C18.1 4 19 4.9 19 6 V18 C19 19.1 18.1 20 17 20 H6.2 C5.5 20 5 19.5 5 18.8 V5.2 C5 4.5 5.5 4 6.2 4 Z M8.6 4 V20 M11.6 8.8 H16 M11.6 12.2 H16 M11.6 15.6 H14",
        )
    }

    val Plus: ImageVector by lazy { icon("Plus", "M12 5 V19 M5 12 H19") }

    val Minus: ImageVector by lazy { icon("Minus", "M5.5 12 H18.5") }

    val Close: ImageVector by lazy { icon("Close", "M6.5 6.5 L17.5 17.5 M17.5 6.5 L6.5 17.5") }

    val Check: ImageVector by lazy { icon("Check", "M5 12.6 L9.8 17.2 L19 7.6") }

    val Search: ImageVector by lazy {
        icon(
            "Search",
            "M16.8 10.9 A5.9 5.9 0 1 1 5 10.9 A5.9 5.9 0 1 1 16.8 10.9 Z M15.2 15.2 L20 20",
        )
    }

    val ChevronRight: ImageVector by lazy { icon("ChevronRight", "M9.6 5.8 L15.8 12 L9.6 18.2") }

    val ChevronLeft: ImageVector by lazy { icon("ChevronLeft", "M14.4 5.8 L8.2 12 L14.4 18.2") }

    val ChevronUp: ImageVector by lazy { icon("ChevronUp", "M5.8 14.6 L12 8.4 L18.2 14.6") }

    val Bell: ImageVector by lazy {
        icon(
            "Bell",
            "M6.6 16.4 V11.1 C6.6 8.1 9 5.7 12 5.7 C15 5.7 17.4 8.1 17.4 11.1 V16.4 L18.9 17.9 H5.1 Z M10 20.4 C10.4 21 11.1 21.4 12 21.4 C12.9 21.4 13.6 21 14 20.4 M12 3.4 V5.6",
        )
    }

    /** An open bill / receipt. */
    val Bill: ImageVector by lazy {
        icon(
            "Bill",
            "M6 4 H18 V20 L16 18.7 L14 20 L12 18.7 L10 20 L8 18.7 L6 20 Z M9 8.4 H15 M9 11.8 H15 M9 15.2 H12.4",
        )
    }

    /** Add to cart. */
    val BasketAdd: ImageVector by lazy {
        icon(
            "BasketAdd",
            "M4 8.6 H20 L18.6 17.9 C18.5 18.6 17.9 19.1 17.2 19.1 H6.8 C6.1 19.1 5.5 18.6 5.4 17.9 Z M8.4 8.6 L11 4.4 M15.6 8.6 L13 4.4 M12 11.4 V16.2 M9.6 13.8 H14.4",
        )
    }

    val Share: ImageVector by lazy {
        icon(
            "Share",
            "M12 14.6 V4 M8.2 7.6 L12 3.8 L15.8 7.6 M6.2 11 V18.8 C6.2 19.5 6.7 20 7.4 20 H16.6 C17.3 20 17.8 19.5 17.8 18.8 V11",
        )
    }

    val Trash: ImageVector by lazy {
        icon(
            "Trash",
            "M5 7 H19 M9.6 7 V5.2 C9.6 4.5 10.1 4 10.8 4 H13.2 C13.9 4 14.4 4.5 14.4 5.2 V7 M7 7 L7.8 18.9 C7.85 19.5 8.35 20 8.95 20 H15.05 C15.65 20 16.15 19.5 16.2 18.9 L17 7 M10.2 10.6 V16.4 M13.8 10.6 V16.4",
        )
    }

    /** Receive stock (new lot). */
    val Receive: ImageVector by lazy {
        icon(
            "Receive",
            "M4 8.4 L12 4.4 L20 8.4 V16.8 L12 20.8 L4 16.8 Z M4 8.4 L12 12.4 L20 8.4 M12 12.4 V20.8 M8 6.4 L16 10.4",
        )
    }

    /** Stock adjustment. */
    val Adjust: ImageVector by lazy {
        icon(
            "Adjust",
            "M4 7.4 H12.6 M16.6 7.4 H20 M14.6 5.2 V9.6 M4 16.6 H7.4 M11.4 16.6 H20 M9.4 14.4 V18.8",
        )
    }

    val Download: ImageVector by lazy {
        icon("Download", "M12 4 V14.6 M7.6 10.2 L12 14.6 L16.4 10.2 M5 19.6 H19")
    }

    val Upload: ImageVector by lazy {
        icon("Upload", "M12 15 V4.4 M7.6 8.8 L12 4.4 L16.4 8.8 M5 19.6 H19")
    }

    val History: ImageVector by lazy {
        icon("History", "M4.6 12 A7.4 7.4 0 1 0 6.8 6.8 M4.4 4.6 V8 H7.8 M12 8.2 V12 L14.6 13.8")
    }

    val Store: ImageVector by lazy {
        icon(
            "Store",
            "M5.4 5 H18.6 C19.4 5 20 5.6 20 6.4 V17.6 C20 18.4 19.4 19 18.6 19 H5.4 C4.6 19 4 18.4 4 17.6 V6.4 C4 5.6 4.6 5 5.4 5 Z M7.4 9.6 H12.4 M7.4 13 H10.6 M17.4 11.2 A1.8 1.8 0 1 1 13.8 11.2 A1.8 1.8 0 1 1 17.4 11.2 Z M13 15.4 C13.4 14.6 14.4 14 15.6 14 C16.8 14 17.8 14.6 18.2 15.4",
        )
    }

    val Flask: ImageVector by lazy {
        icon(
            "Flask",
            "M9.4 4 V9.6 L5 17.6 C4.5 18.7 5.2 20 6.4 20 H17.6 C18.8 20 19.5 18.7 19 17.6 L14.6 9.6 V4 M8.2 4 H15.8 M7.2 14.6 H16.8",
        )
    }

    val List: ImageVector by lazy {
        icon("List", "M9.4 7 H19 M9.4 12 H19 M9.4 17 H19 M5 7 H5.01 M5 12 H5.01 M5 17 H5.01")
    }

    val Qr: ImageVector by lazy {
        icon(
            "Qr",
            "M5 4 H9 C9.6 4 10 4.4 10 5 V9 C10 9.6 9.6 10 9 10 H5 C4.4 10 4 9.6 4 9 V5 C4 4.4 4.4 4 5 4 Z M15 4 H19 C19.6 4 20 4.4 20 5 V9 C20 9.6 19.6 10 19 10 H15 C14.4 10 14 9.6 14 9 V5 C14 4.4 14.4 4 15 4 Z M5 14 H9 C9.6 14 10 14.4 10 15 V19 C10 19.6 9.6 20 9 20 H5 C4.4 20 4 19.6 4 19 V15 C4 14.4 4.4 14 5 14 Z M14 14 V16.4 M17.4 14 H20 M14 20 H16.6 M20 17.4 V20 M17.2 17.2 H17.21",
        )
    }

    val Cash: ImageVector by lazy {
        icon(
            "Cash",
            "M4.8 6.8 H19.2 C19.9 6.8 20.4 7.3 20.4 8 V16 C20.4 16.7 19.9 17.2 19.2 17.2 H4.8 C4.1 17.2 3.6 16.7 3.6 16 V8 C3.6 7.3 4.1 6.8 4.8 6.8 Z M14.4 12 A2.4 2.4 0 1 1 9.6 12 A2.4 2.4 0 1 1 14.4 12 Z M6.4 9.8 V14.2 M17.6 9.8 V14.2",
        )
    }

    val Torch: ImageVector by lazy {
        icon("Torch", "M13.2 3.6 L6.4 13.4 H11.6 L10.8 20.4 L17.6 10.6 H12.4 Z")
    }

    val Keyboard: ImageVector by lazy {
        icon(
            "Keyboard",
            "M5 7 H19 C19.6 7 20 7.4 20 8 V16 C20 16.6 19.6 17 19 17 H5 C4.4 17 4 16.6 4 16 V8 C4 7.4 4.4 7 5 7 Z M7.4 10.2 H7.41 M10.4 10.2 H10.41 M13.6 10.2 H13.61 M16.6 10.2 H16.61 M8.4 13.8 H15.6",
        )
    }

    val Tag: ImageVector by lazy {
        icon("Tag", "M4 12.2 V5.4 C4 4.6 4.6 4 5.4 4 H12.2 L20 11.8 L11.8 20 Z M8.4 8.4 H8.41")
    }

    val Alert: ImageVector by lazy {
        icon(
            "Alert",
            "M10.6 5.4 C11.2 4.3 12.8 4.3 13.4 5.4 L20 17.2 C20.6 18.3 19.8 19.6 18.6 19.6 H5.4 C4.2 19.6 3.4 18.3 4 17.2 Z M12 9.8 V13.4 M12 16.4 H12.01",
        )
    }

    val Camera: ImageVector by lazy {
        icon(
            "Camera",
            "M4 8.4 C4 7.6 4.6 7 5.4 7 H8 L9.6 4.8 H14.4 L16 7 H18.6 C19.4 7 20 7.6 20 8.4 V17.6 C20 18.4 19.4 19 18.6 19 H5.4 C4.6 19 4 18.4 4 17.6 Z M15.4 12.8 A3.4 3.4 0 1 1 8.6 12.8 A3.4 3.4 0 1 1 15.4 12.8 Z",
        )
    }

    val Refund: ImageVector by lazy {
        icon(
            "Refund",
            "M9 6.6 L5 10.6 L9 14.6 M5 10.6 H14.6 C17 10.6 19 12.6 19 15 C19 17.4 17 19.4 14.6 19.4 H11",
        )
    }

    val Spark: ImageVector by lazy {
        icon(
            "Spark",
            "M12 3.8 V7.4 M12 16.6 V20.2 M3.8 12 H7.4 M16.6 12 H20.2 M6.2 6.2 L8.6 8.6 M15.4 15.4 L17.8 17.8 M17.8 6.2 L15.4 8.6 M8.6 15.4 L6.2 17.8",
        )
    }

    val Clock: ImageVector by lazy {
        icon(
            "Clock",
            "M19.6 12 A7.6 7.6 0 1 1 4.4 12 A7.6 7.6 0 1 1 19.6 12 Z M12 7.8 V12 L14.8 13.8",
        )
    }
}
