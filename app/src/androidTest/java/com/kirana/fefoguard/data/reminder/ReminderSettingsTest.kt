package com.kirana.fefoguard.data.reminder

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kirana.fefoguard.domain.usecase.NotificationSummary
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderSettingsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val settings = ReminderSettings(context)

    @After fun leaveNothingBehind() {
        settings.update(enabled = false, hour = ReminderConfig.DEFAULT_HOUR)
    }

    @Test fun turningItOnSetsTheAlarmAndTurningItOffRemovesIt() {
        settings.update(enabled = false)
        assertFalse(settings.isScheduled())

        settings.update(enabled = true, hour = 18)
        assertTrue(settings.isScheduled())
        assertEquals(ReminderConfig(enabled = true, hour = 18), settings.config.value)

        settings.update(enabled = false)
        assertFalse(settings.isScheduled())
    }

    @Test fun theChoiceSurvivesAFreshInstanceLikeARestart() {
        settings.update(enabled = true, hour = 7)
        assertEquals(ReminderConfig(enabled = true, hour = 7), ReminderSettings(context).config.value)
    }

    @Test fun rescheduleOnlyActsWhenTheReminderIsOn() {
        settings.update(enabled = false)
        settings.rescheduleIfEnabled()
        assertFalse(settings.isScheduled())

        settings.update(enabled = true)
        settings.cancel()
        assertFalse(settings.isScheduled())
        settings.rescheduleIfEnabled()
        assertTrue(settings.isScheduled())
    }

    @Test fun theNotificationListsOnlyWhatNeedsAttentionWorstFirst() {
        val lines = ReminderNotifier.lines(context, NotificationSummary(expiredCount = 2, criticalCount = 1, lowStockCount = 0))
        assertEquals(listOf("2 batches have expired", "1 batch expires very soon"), lines)
    }

    @Test fun aQuietDayPostsNothing() {
        assertFalse(ReminderNotifier.post(context, NotificationSummary(0, 0, 0)))
    }
}
