package com.kirana.fefoguard.data.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.kirana.fefoguard.domain.usecase.GetNotificationsUseCase
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/** Fires at the chosen hour: sets tomorrow's alarm first (so one failure cannot end the reminders), then notifies. */
@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var settings: ReminderSettings

    @Inject lateinit var notifications: GetNotificationsUseCase

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                if (!settings.config.value.enabled) return@launch
                settings.schedule()
                // A receiver gets about ten seconds; give up on the lookup well before that.
                val summary = withTimeoutOrNull(WAIT_MILLIS) { notifications().first() }
                if (summary != null) ReminderNotifier.post(context, summary)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val WAIT_MILLIS = 7_000L
    }
}
