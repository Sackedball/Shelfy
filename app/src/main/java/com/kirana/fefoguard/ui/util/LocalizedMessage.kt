package com.kirana.fefoguard.ui.util

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.kirana.fefoguard.R

private val validationResources =
    mapOf(
        "Product not found." to R.string.validation_0,
        "Enter a product name" to R.string.validation_1,
        "Quantity must be positive" to R.string.validation_2,
        "No unexpired stock available" to R.string.validation_3,
        "Not enough unexpired stock; review the cart" to R.string.validation_4,
        "Cart is empty" to R.string.validation_5,
        "Checkout is in progress" to R.string.validation_6,
        "Choose an expiry date after today" to R.string.validation_7,
        "Barcode already exists" to R.string.validation_8,
        "Barcode already exists; use restock" to R.string.validation_9,
        "Name and barcode are required" to R.string.validation_10,
        "Minimum stock cannot be negative" to R.string.validation_11,
        "Product no longer exists" to R.string.validation_12,
        "Product price changed; remove and add the product again to review its new price" to R.string.validation_13,
        "Bill total changed; review the cart" to R.string.validation_14,
        "Cash portion must be between zero and the bill total" to R.string.validation_15,
        "Cash received is less than the cash portion" to R.string.validation_16,
        "Payments must equal the bill total" to R.string.validation_17,
        "Confirm the below-cost clearance before payment" to R.string.validation_18,
        "Expired stock cannot be sold" to R.string.validation_19,
        "Stock changed; retry checkout" to R.string.validation_20,
        "Return exceeds unrefunded quantity" to R.string.validation_21,
        "Expired returns must be discarded" to R.string.validation_22,
        "Original lot is unavailable" to R.string.validation_23,
        "A cash session is already open" to R.string.validation_24,
        "Enter amount and reason" to R.string.validation_25,
        "Open a cash session first" to R.string.validation_26,
        "Amount must be finite and non-negative" to R.string.validation_27,
        "Discount must be between 0 and 100" to R.string.validation_28,
        "Existing stock units and expiry mode cannot change" to R.string.validation_29,
        "Restore requires an empty installation. Existing store data will not be overwritten." to R.string.validation_30,
        "Unsupported backup format" to R.string.validation_31,
        "Backup exceeds 20 MB" to R.string.validation_32,
        "Backup is too large to restore" to R.string.validation_46,
        "Check the entered values" to R.string.validation_33,
        "Failed to checkout" to R.string.validation_34,
        "Batch ID required for negative adjustments" to R.string.validation_35,
        "Batch does not belong to product" to R.string.validation_36,
        "Checkout identifier belongs to a different bill" to R.string.validation_37,
        "Duplicate record in backup" to R.string.validation_38,
        "Enter a valid UPI address" to R.string.validation_39,
        "Not enough stock in batch to adjust" to R.string.validation_40,
        "Operation identifier already used" to R.string.validation_41,
        "Product editing is unavailable" to R.string.validation_42,
        "Receiving identifier already used" to R.string.validation_43,
        "Sample data is only available in an empty demo store" to R.string.validation_44,
        "Use Sales History to refund the original sale and restore its lot" to R.string.validation_45,
        "Enter a reason for cancelling the bill" to R.string.msg_void_reason,
        "This bill already has refunds; use Refund" to R.string.msg_void_has_refunds,
        "This bill is already cancelled" to R.string.msg_void_done,
        "This bill is too old to cancel; use Refund" to R.string.msg_void_old,
        "Bill not found" to R.string.msg_bill_missing,
        "Discount cannot be negative" to R.string.msg_discount_negative,
        "Discount cannot exceed the bill" to R.string.msg_discount_too_big,
        "Enter a percent that is not zero" to R.string.msg_percent_zero,
        "Enter a reason for the new price" to R.string.msg_price_reason,
        "MRP must be above zero" to R.string.msg_mrp_zero,
        "Enter a valid MRP or leave it empty" to R.string.msg_mrp_invalid,
        "Backup folder is not available" to R.string.msg_backup_folder,
        "Amounts cannot be negative" to R.string.msg_amount_negative,
        "Enter days and a percent between 1 and 90" to R.string.msg_tier_range,
        "None of those items are in stock" to R.string.msg_repeat_none,
        "Please scan or enter a valid product barcode first." to R.string.msg_adjust_scan_first,
        "Please select a batch." to R.string.msg_adjust_pick_batch,
        "Product not found" to R.string.validation_0,
        "Quantity must be a positive integer." to R.string.msg_adjust_qty,
        "Failed to record adjustment." to R.string.msg_adjust_failed,
        "Unfinished bill could not be recovered" to R.string.msg_draft_unrecoverable,
        "Bill discount cannot exceed the bill" to R.string.msg_discount_too_big,
        "Backup file was not written completely" to R.string.msg_backup_incomplete,
        "Passphrase must be at least 8 characters" to R.string.msg_backup_pass_short,
        "Wrong passphrase, or the backup file was changed" to R.string.msg_backup_wrong_pass,
        "This is not an encrypted Kirana backup" to R.string.msg_backup_not_encrypted,
        "Enter the backup passphrase" to R.string.msg_backup_need_pass,
    )

fun localizedMessage(
    context: Context,
    message: String,
): String {
    validationResources[message]?.let { return context.getString(it) }
    if (message.startsWith("Added ") && message.endsWith(" to Cart")) return context.getString(R.string.scan_added_detail, message.removePrefix("Added ").removeSuffix(" to Cart"))
    if (message.startsWith("Not enough stock for ")) return context.getString(R.string.scan_stock_short, message.removePrefix("Not enough stock for "))
    if (message.startsWith("For input string:") || message.contains("cannot be parsed") || message == "Failed requirement." || message.contains("Character") || message.contains("Rounding necessary")) return context.getString(R.string.validation_33)
    return message
}

@Composable
fun localizedMessage(message: String): String = localizedMessage(LocalContext.current, message)
