package com.kirana.fefoguard.ui.more

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kirana.fefoguard.R
import com.kirana.fefoguard.data.reminder.ReminderConfig
import com.kirana.fefoguard.data.reminder.ReminderSettings
import com.kirana.fefoguard.domain.engine.BatchStatusTier
import com.kirana.fefoguard.domain.usecase.GetNotificationsUseCase
import com.kirana.fefoguard.domain.usecase.NotificationSummary
import com.kirana.fefoguard.ui.component.LedgerDivider
import com.kirana.fefoguard.ui.component.LocalChromeInsets
import com.kirana.fefoguard.ui.component.ScreenTitle
import com.kirana.fefoguard.ui.component.SkeletonLedger
import com.kirana.fefoguard.ui.glass.iosRowPress
import com.kirana.fefoguard.ui.icons.KiranaIcons
import com.kirana.fefoguard.ui.motion.DrawnCheckmark
import com.kirana.fefoguard.ui.motion.RollingNumber
import com.kirana.fefoguard.ui.motion.rememberRevealState
import com.kirana.fefoguard.ui.motion.staggeredReveal
import com.kirana.fefoguard.ui.navigation.Destinations
import com.kirana.fefoguard.ui.navigation.sharedBoundsKey
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.Space
import com.kirana.fefoguard.ui.theme.TierColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class NotificationsViewModel
    @Inject
    constructor(
        getNotificationsUseCase: GetNotificationsUseCase,
        private val reminderSettings: ReminderSettings,
    ) : ViewModel() {
        val reminder: StateFlow<ReminderConfig> = reminderSettings.config

        fun setReminder(
            enabled: Boolean,
            hour: Int = reminder.value.hour,
        ) = reminderSettings.update(enabled, hour)

        val notifications: StateFlow<NotificationSummary?> =
            getNotificationsUseCase()
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5000),
                    initialValue = null,
                )
    }

/**
 * What needs the owner today, worst first. Each alert is a count you can act on: tapping opens
 * Inventory filtered to exactly those lots. When nothing needs attention, a check draws itself.
 *
 * [onOpenInventory] receives a tier name filter, or null for the unfiltered list.
 */
@Composable
fun NotificationsScreen(
    viewModel: NotificationsViewModel = hiltViewModel(),
    onOpenInventory: (String?) -> Unit = {},
) {
    val summary by viewModel.notifications.collectAsStateWithLifecycle()
    val colors = Kirana.colors
    val insets = LocalChromeInsets.current
    val reveal = rememberRevealState()

    Column(
        Modifier
            .fillMaxSize()
            .sharedBoundsKey(screenKey(Destinations.Notifications.route))
            .background(colors.canvas)
            .verticalScroll(rememberScrollState())
            .padding(top = insets.calculateTopPadding(), bottom = insets.calculateBottomPadding()),
    ) {
        ScreenTitle(
            stringResource(R.string.notifications_title),
            eyebrow = stringResource(R.string.notifications_eyebrow).uppercase(),
        )
        val reminder by viewModel.reminder.collectAsStateWithLifecycle()
        ReminderCard(config = reminder, onChange = viewModel::setReminder)
        val data = summary
        when {
            data == null -> SkeletonLedger(rows = 3)
            !data.hasAlerts -> AllClear()
            else -> {
                var i = 0
                if (data.expiredCount > 0) {
                    AlertRow(
                        count = data.expiredCount,
                        text = pluralStringResource(R.plurals.alert_expired, data.expiredCount),
                        hint = stringResource(R.string.alert_expired_hint),
                        tier = colors.expired,
                        modifier = Modifier.staggeredReveal(reveal, "expired", i++),
                    ) { onOpenInventory(BatchStatusTier.EXPIRED.name) }
                }
                if (data.criticalCount > 0) {
                    AlertRow(
                        count = data.criticalCount,
                        text = pluralStringResource(R.plurals.alert_urgent, data.criticalCount),
                        hint = stringResource(R.string.alert_urgent_hint),
                        tier = colors.urgent,
                        modifier = Modifier.staggeredReveal(reveal, "urgent", i++),
                    ) { onOpenInventory(BatchStatusTier.CRITICAL.name) }
                }
                if (data.lowStockCount > 0) {
                    AlertRow(
                        count = data.lowStockCount,
                        text = pluralStringResource(R.plurals.alert_low_stock, data.lowStockCount),
                        hint = stringResource(R.string.alert_low_stock_hint),
                        tier = colors.soon,
                        modifier = Modifier.staggeredReveal(reveal, "low", i),
                    ) { onOpenInventory("LOW_STOCK") }
                }
            }
        }
    }
}

@Composable
private fun AlertRow(
    count: Int,
    text: String,
    hint: String,
    tier: TierColors,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = Kirana.colors
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .iosRowPress(onClick = onClick)
                .padding(horizontal = Space.Gutter, vertical = Space.S5),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RollingNumber(
                text = count.toString(),
                style = Kirana.type.amountLarge,
                color = tier.ink,
                modifier = Modifier.width(72.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = colors.inkSecondary)
            }
            Icon(
                KiranaIcons.ChevronRight,
                contentDescription = null,
                tint = colors.inkTertiary,
                modifier = Modifier.size(18.dp),
            )
        }
        LedgerDivider(start = Space.Gutter + 72.dp)
    }
}

@Composable
private fun AllClear() {
    val colors = Kirana.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.Gutter, vertical = Space.S8)) {
        DrawnCheckmark(color = colors.fresh.fill, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(Space.S4))
        Text(
            stringResource(R.string.notifications_clear_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.ink,
        )
        Text(
            stringResource(R.string.notifications_clear_body),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary,
        )
    }
}

private val ReminderHours = listOf(7, 8, 9, 12, 18, 20)

/**
 * The daily reminder: a switch and an hour. Turning it on asks for the notification permission first on
 * Android 13 and later; if that is refused the switch stays off and says why.
 */
@Composable
private fun ReminderCard(
    config: ReminderConfig,
    onChange: (enabled: Boolean, hour: Int) -> Unit,
) {
    var blocked by remember { mutableStateOf(false) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            blocked = !granted
            if (granted) onChange(true, config.hour)
        }
    val context = LocalContext.current
    val switchLabel = stringResource(R.string.reminder_card_title)

    fun turnOn() {
        val needsPermission =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) else onChange(true, config.hour)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.Gutter, vertical = Space.S2)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.reminder_card_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.reminder_card_help), style = MaterialTheme.typography.bodySmall)
            }
            Switch(
                checked = config.enabled,
                onCheckedChange = { if (it) turnOn() else onChange(false, config.hour) },
                modifier = Modifier.semantics { contentDescription = switchLabel },
            )
        }
        if (blocked) {
            Text(stringResource(R.string.reminder_blocked), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        if (config.enabled) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ReminderHours) { hour ->
                    FilterChip(
                        selected = config.hour == hour,
                        onClick = { onChange(true, hour) },
                        label = { Text("%02d:00".format(hour)) },
                    )
                }
            }
        }
    }
}
