package com.kirana.fefoguard.ui.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kirana.fefoguard.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalizedMessageTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun messagesThatUsedToReachTheScreenInEnglishAreMapped() {
        val expected =
            mapOf(
                "None of those items are in stock" to R.string.msg_repeat_none,
                "Please scan or enter a valid product barcode first." to R.string.msg_adjust_scan_first,
                "Please select a batch." to R.string.msg_adjust_pick_batch,
                "Product not found" to R.string.validation_0,
                "Quantity must be a positive integer." to R.string.msg_adjust_qty,
                "Failed to record adjustment." to R.string.msg_adjust_failed,
                "Unfinished bill could not be recovered" to R.string.msg_draft_unrecoverable,
                "Bill discount cannot exceed the bill" to R.string.msg_discount_too_big,
                "Backup file was not written completely" to R.string.msg_backup_incomplete,
            )
        expected.forEach { (english, resource) -> assertEquals(context.getString(resource), localizedMessage(context, english)) }
    }

    @Test fun unknownTextPassesThroughUnchanged() {
        assertEquals("Something new", localizedMessage(context, "Something new"))
    }
}
