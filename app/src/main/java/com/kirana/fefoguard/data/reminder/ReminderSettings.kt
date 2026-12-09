package com.kirana.fefoguard.data.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import com.kirana.fefoguard.domain.engine.ReminderTime
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

data class ReminderConfig(
    val enabled: Boolean = false,
    val hour: Int = DEFAULT_HOUR,
) {
    companion object {
        const val DEFAULT_HOUR = 8
    }
}

/**
 * The daily "what needs attention" reminder: whether it is on, at what hour, and the alarm that drives it.
 *
 * This is a per-phone preference (the alarm lives on this phone), so it is kept in SharedPreferences and not in
 * the database or the backup. The alarm is inexact on purpose: it needs no special permission, and a reminder a
 * few minutes late is fine.
 */
@Singleton
class ReminderSettings
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        private val _config = MutableStateFlow(read())
        val config: StateFlow<ReminderConfig> = _config.asStateFlow()

        private fun read() =
            ReminderConfig(
                enabled = prefs.getBoolean(KEY_ENABLED, false),
                hour = prefs.getInt(KEY_HOUR, ReminderConfig.DEFAULT_HOUR).coerceIn(0, 23),
            )

        fun update(
            enabled: Boolean,
            hour: Int = _config.value.hour,
        ) {
            prefs.edit {
                putBoolean(KEY_ENABLED, enabled)
                putInt(KEY_HOUR, hour)
            }
            _config.value = ReminderConfig(enabled, hour)
            if (enabled) schedule() else cancel()
        }

        /** Sets the alarm for the next occurrence of the chosen hour, replacing any earlier one. */
        fun schedule() {
            val hour = _config.value.hour
            val at = ReminderTime.nextTrigger(Clock.System.now(), hour, TimeZone.currentSystemDefault())
            val pending = pendingIntent(PendingIntent.FLAG_UPDATE_CURRENT) ?: return
            context
                .getSystemService(AlarmManager::class.java)
                .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilliseconds(), pending)
        }

        fun cancel() {
            pendingIntent(PendingIntent.FLAG_NO_CREATE)?.let {
                context.getSystemService(AlarmManager::class.java).cancel(it)
                it.cancel()
            }
        }

        /** True while an alarm is set on this phone. */
        fun isScheduled(): Boolean = pendingIntent(PendingIntent.FLAG_NO_CREATE) != null

        /** Used on app start and after a reboot, when the alarm may have been lost. */
        fun rescheduleIfEnabled() {
            if (_config.value.enabled) schedule()
        }

        private fun pendingIntent(flag: Int): PendingIntent? =
            PendingIntent.getBroadcast(
                context,
                REQUEST_CODE,
                Intent(context, ReminderReceiver::class.java).setAction(ACTION),
                flag or PendingIntent.FLAG_IMMUTABLE,
            )

        private companion object {
            const val PREFS = "reminder_preferences"
            const val KEY_ENABLED = "enabled"
            const val KEY_HOUR = "hour"
            const val REQUEST_CODE = 4101
            const val ACTION = "com.kirana.fefoguard.action.DAILY_REMINDER"
        }
    }
