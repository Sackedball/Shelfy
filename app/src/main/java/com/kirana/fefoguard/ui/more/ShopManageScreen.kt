package com.kirana.fefoguard.ui.more

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kirana.fefoguard.R
import com.kirana.fefoguard.data.local.entity.PriceChangeEntity
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.data.repository.AutoBackup
import com.kirana.fefoguard.data.repository.BackupRepository
import com.kirana.fefoguard.data.repository.DiscountTier
import com.kirana.fefoguard.data.repository.ReportsRepository
import com.kirana.fefoguard.data.repository.SettingsRepository
import com.kirana.fefoguard.domain.engine.Money
import com.kirana.fefoguard.domain.engine.ProductEarning
import com.kirana.fefoguard.domain.engine.RoundOffMode
import com.kirana.fefoguard.domain.engine.SlowStock
import com.kirana.fefoguard.domain.engine.TodaySummary
import com.kirana.fefoguard.domain.repository.ProductRepository
import com.kirana.fefoguard.ui.component.ConvxButton
import com.kirana.fefoguard.ui.component.ConvxButtonStyle
import com.kirana.fefoguard.ui.component.KiranaSegmented
import com.kirana.fefoguard.ui.component.KiranaTextField
import com.kirana.fefoguard.ui.component.LedgerDivider
import com.kirana.fefoguard.ui.component.LocalChromeInsets
import com.kirana.fefoguard.ui.component.ScreenTitle
import com.kirana.fefoguard.ui.navigation.LocalCurrency
import com.kirana.fefoguard.ui.theme.Space
import com.kirana.fefoguard.ui.util.LabelPrinter
import com.kirana.fefoguard.ui.util.Rupees
import com.kirana.fefoguard.ui.util.ShopDates
import com.kirana.fefoguard.ui.util.localizedMessage
import com.kirana.fefoguard.ui.util.unitLabel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** The screens behind More that an owner uses to run the shop. [mode] picks which one. */
val ShopManageModes = setOf("settings", "prices", "today", "reports", "labels", "newphone")

@HiltViewModel
class ShopManageViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val reports: ReportsRepository,
        private val products: ProductRepository,
        private val backups: BackupRepository,
        @param:ApplicationContext private val appContext: Context,
    ) : ViewModel() {
        val roundOff: StateFlow<RoundOffMode> = settings.roundOffMode().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RoundOffMode.OFF)
        val tiers: StateFlow<List<DiscountTier>> = settings.discountTiers().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
        val voidWindow = MutableStateFlow(SettingsRepository.DEFAULT_VOID_MINUTES)
        val today = MutableStateFlow<TodaySummary?>(null)
        val earners = MutableStateFlow<List<ProductEarning>>(emptyList())
        val slow = MutableStateFlow<List<SlowStock>>(emptyList())
        val priceChanges = MutableStateFlow<List<Pair<PriceChangeEntity, String>>>(emptyList())
        val categories: StateFlow<List<String>> = products.getDistinctCategories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
        val labelProducts = MutableStateFlow<List<ProductEntity>>(emptyList())
        val message = MutableStateFlow<String?>(null)
        val backupFolder = MutableStateFlow(AutoBackup.folder(appContext))
        val lastAutoBackup = MutableStateFlow(AutoBackup.lastAutoBackup(appContext))

        private fun text(
            id: Int,
            vararg args: Any,
        ) = com.kirana.fefoguard.ui.util.AppLanguage
            .wrap(appContext)
            .getString(id, *args)

        private fun run(block: suspend () -> Unit) {
            viewModelScope.launch {
                runCatching { block() }.onFailure { message.value = it.message ?: text(R.string.manage_failed) }
            }
        }

        fun load() =
            run {
                voidWindow.value = settings.voidWindowMinutes()
                today.value = reports.today()
                earners.value = reports.topEarners()
                slow.value = reports.slowStock().take(REPORT_ROWS)
                val all = products.searchProducts("").first()
                val names = all.associate { it.id to it.name }
                priceChanges.value = reports.priceChanges().take(30).map { it to (names[it.productId] ?: "") }
                labelProducts.value = all.filter { it.barcode.startsWith("LOCAL-") }
            }

        fun setRoundOff(mode: RoundOffMode) = run { settings.setRoundOff(mode) }

        fun saveTiers(
            days1: String,
            percent1: String,
            days2: String,
            percent2: String,
        ) = run {
            val list =
                listOf(days1 to percent1, days2 to percent2).filter { it.first.isNotBlank() || it.second.isNotBlank() }.map {
                    DiscountTier(requireNotNull(it.first.trim().toIntOrNull()) { text(R.string.manage_tier_invalid) }, requireNotNull(it.second.trim().toIntOrNull()) { text(R.string.manage_tier_invalid) })
                }
            settings.setTiers(list)
            message.value = text(R.string.manage_saved)
        }

        fun setVoidWindow(minutes: Int) =
            run {
                settings.setVoidWindowMinutes(minutes)
                voidWindow.value = minutes
            }

        private var pricingInProgress = false

        fun bulkPrice(
            category: String?,
            percentText: String,
        ) {
            // Each tap starts its own coroutine, so a double tap would compound the percent. Ignore taps while one runs.
            if (pricingInProgress) return
            pricingInProgress = true
            run {
                try {
                    val percent = requireNotNull(percentText.trim().toDoubleOrNull()) { text(R.string.manage_percent_invalid) }
                    val changed = products.bulkChangePrices(category, percent, if (category == null) "Bulk change" else "Bulk change: $category")
                    message.value = text(R.string.manage_prices_changed, changed)
                    load()
                } finally {
                    pricingInProgress = false
                }
            }
        }

        fun exportSales(
            uri: Uri,
            days: Int,
        ) = run {
            val csv = reports.salesCsv(days)
            withContext(Dispatchers.IO) { requireNotNull(appContext.contentResolver.openOutputStream(uri)).bufferedWriter().use { it.write(csv) } }
            message.value = text(R.string.operation_done)
        }

        fun chooseBackupFolder(tree: Uri?) =
            run {
                AutoBackup.setFolder(appContext, tree)
                backupFolder.value = tree
                if (tree != null) backupNow()
            }

        fun backupNow() =
            run {
                val result = withContext(Dispatchers.IO) { AutoBackup.runIfDue(appContext, backups) }
                val wrote = result.getOrThrow()
                lastAutoBackup.value = AutoBackup.lastAutoBackup(appContext)
                message.value = if (wrote) text(R.string.backup_saved_copy) else text(R.string.manage_backup_not_due)
            }

        fun clearMessage() {
            message.value = null
        }
    }

@Composable
fun ShopManageScreen(
    mode: String,
    viewModel: ShopManageViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val currency = LocalCurrency.current
    LaunchedEffect(mode) { viewModel.load() }
    val message by viewModel.message.collectAsStateWithLifecycle()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(LocalChromeInsets.current),
        verticalArrangement = Arrangement.spacedBy(Space.S3),
    ) {
        ScreenTitle(
            stringResource(
                when (mode) {
                    "settings" -> R.string.manage_settings_title
                    "prices" -> R.string.manage_prices_title
                    "today" -> R.string.manage_today_title
                    "reports" -> R.string.manage_reports_title
                    "labels" -> R.string.manage_labels_title
                    else -> R.string.manage_newphone_title
                },
            ),
        )
        Column(Modifier.padding(horizontal = Space.Gutter), verticalArrangement = Arrangement.spacedBy(Space.S3)) {
            message?.let {
                Text(localizedMessage(it), color = MaterialTheme.colorScheme.primary)
            }
            when (mode) {
                "settings" -> SettingsSection(viewModel, context)
                "prices" -> PricesSection(viewModel, currency)
                "today" -> TodaySection(viewModel, currency, context)
                "reports" -> ReportsSection(viewModel, currency)
                "labels" -> LabelsSection(viewModel, currency, context)
                else -> NewPhoneSection()
            }
        }
    }
}

@Composable
private fun SettingsSection(
    viewModel: ShopManageViewModel,
    context: Context,
) {
    val roundOff by viewModel.roundOff.collectAsStateWithLifecycle()
    val tiers by viewModel.tiers.collectAsStateWithLifecycle()
    val voidWindow by viewModel.voidWindow.collectAsStateWithLifecycle()
    val folder by viewModel.backupFolder.collectAsStateWithLifecycle()
    val lastAuto by viewModel.lastAutoBackup.collectAsStateWithLifecycle()
    val folderLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let { viewModel.chooseBackupFolder(it) } }

    Text(stringResource(R.string.manage_round_off), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.manage_round_off_help), style = MaterialTheme.typography.bodySmall)
    val modes = listOf(RoundOffMode.OFF, RoundOffMode.NEAREST, RoundOffMode.DOWN)
    KiranaSegmented(
        options = listOf(stringResource(R.string.round_off_off), stringResource(R.string.round_off_nearest), stringResource(R.string.round_off_down)),
        selectedIndex = modes.indexOf(roundOff),
        onSelect = { viewModel.setRoundOff(modes[it]) },
    )
    LedgerDivider()

    Text(stringResource(R.string.manage_tiers), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.manage_tiers_help), style = MaterialTheme.typography.bodySmall)
    val sorted = tiers.sortedBy { it.days }
    var days1 by remember(tiers) {
        mutableStateOf(
            sorted
                .getOrNull(0)
                ?.days
                ?.toString()
                .orEmpty(),
        )
    }
    var percent1 by remember(tiers) {
        mutableStateOf(
            sorted
                .getOrNull(0)
                ?.percent
                ?.toString()
                .orEmpty(),
        )
    }
    var days2 by remember(tiers) {
        mutableStateOf(
            sorted
                .getOrNull(1)
                ?.days
                ?.toString()
                .orEmpty(),
        )
    }
    var percent2 by remember(tiers) {
        mutableStateOf(
            sorted
                .getOrNull(1)
                ?.percent
                ?.toString()
                .orEmpty(),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KiranaTextField(days1, { days1 = it }, stringResource(R.string.manage_tier_days), keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
        KiranaTextField(percent1, { percent1 = it }, stringResource(R.string.manage_tier_percent), keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KiranaTextField(days2, { days2 = it }, stringResource(R.string.manage_tier_days), keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
        KiranaTextField(percent2, { percent2 = it }, stringResource(R.string.manage_tier_percent), keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
    }
    ConvxButton(stringResource(R.string.manage_save), { viewModel.saveTiers(days1, percent1, days2, percent2) })
    LedgerDivider()

    Text(stringResource(R.string.manage_void_window), style = MaterialTheme.typography.titleMedium)
    val windows = listOf(30, 120, 1440)
    KiranaSegmented(
        options = listOf(stringResource(R.string.void_30m), stringResource(R.string.void_2h), stringResource(R.string.void_24h)),
        selectedIndex = windows.indexOf(voidWindow).coerceAtLeast(1),
        onSelect = { viewModel.setVoidWindow(windows[it]) },
    )
    LedgerDivider()

    Text(stringResource(R.string.manage_auto_backup), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.manage_auto_backup_help), style = MaterialTheme.typography.bodySmall)
    Text(
        folder?.let { stringResource(R.string.manage_backup_folder, Uri.decode(it.lastPathSegment.orEmpty())) } ?: stringResource(R.string.manage_backup_no_folder),
    )
    if (folder != null && lastAuto > 0) Text(stringResource(R.string.backup_last, ShopDates.stamp(lastAuto)))
    ConvxButton(stringResource(R.string.manage_choose_folder), { folderLauncher.launch(null) }, style = ConvxButtonStyle.Secondary)
    if (folder != null) {
        ConvxButton(stringResource(R.string.manage_stop_auto_backup), { viewModel.chooseBackupFolder(null) }, style = ConvxButtonStyle.Quiet)
    }
}

@Composable
private fun PricesSection(
    viewModel: ShopManageViewModel,
    currency: String,
) {
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val changes by viewModel.priceChanges.collectAsStateWithLifecycle()
    var category by remember { mutableStateOf<String?>(null) }
    var percent by remember { mutableStateOf("") }
    Text(stringResource(R.string.manage_prices_help), style = MaterialTheme.typography.bodySmall)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { FilterChip(selected = category == null, onClick = { category = null }, label = { Text(stringResource(R.string.all_categories)) }) }
        items(categories) { name -> FilterChip(selected = category == name, onClick = { category = name }, label = { Text(name) }) }
    }
    KiranaTextField(percent, { percent = it }, stringResource(R.string.manage_percent), keyboardType = KeyboardType.Decimal, supporting = stringResource(R.string.manage_percent_help))
    ConvxButton(stringResource(R.string.manage_apply_prices), { viewModel.bulkPrice(category, percent) }, enabled = percent.isNotBlank())
    LedgerDivider()
    Text(stringResource(R.string.manage_price_history), style = MaterialTheme.typography.titleMedium)
    if (changes.isEmpty()) Text(stringResource(R.string.research_nothing))
    changes.forEach { (change, name) ->
        Text(name, style = MaterialTheme.typography.bodyLarge)
        Text(
            Rupees.format(change.oldPrice, currency) + " → " + Rupees.format(change.newPrice, currency) + " · " + change.reason + " · " + ShopDates.stamp(change.changedAt),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun TodaySection(
    viewModel: ShopManageViewModel,
    currency: String,
    context: Context,
) {
    val today by viewModel.today.collectAsStateWithLifecycle()
    val summary = today ?: return

    fun money(paise: Long) = Rupees.format(Money.rupees(paise), currency)
    val lines =
        buildList {
            add(stringResource(R.string.today_bills, summary.billCount))
            add(stringResource(R.string.today_sales, money(summary.totalPaise)))
            add(stringResource(R.string.today_cash_upi, money(summary.cashPaise), money(summary.upiPaise)))
            if (summary.refundsPaise > 0) add(stringResource(R.string.today_refunds, money(summary.refundsPaise)))
            add(stringResource(R.string.today_profit, money(summary.profitPaise)))
            add(stringResource(R.string.today_loss, money(summary.lossPaise)))
            add(stringResource(R.string.today_discounts, money(summary.discountPaise)))
        }
    lines.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
    val shareTitle = stringResource(R.string.manage_today_title)
    ConvxButton(stringResource(R.string.manage_share_today), {
        val body = shareTitle + " " + ShopDates.todayShort() + "\n" + lines.joinToString("\n")
        context.startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, body)
                },
                null,
            ),
        )
    })
    LedgerDivider()
    Text(stringResource(R.string.manage_sales_csv), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.manage_sales_csv_help), style = MaterialTheme.typography.bodySmall)
    var daysIndex by remember { mutableStateOf(1) }
    val ranges = listOf(7, 30, 365)
    KiranaSegmented(
        options = listOf(stringResource(R.string.range_7), stringResource(R.string.range_30), stringResource(R.string.range_year)),
        selectedIndex = daysIndex,
        onSelect = { daysIndex = it },
    )
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> uri?.let { viewModel.exportSales(it, ranges[daysIndex]) } }
    ConvxButton(stringResource(R.string.manage_export_sales), { launcher.launch("sales.csv") }, style = ConvxButtonStyle.Secondary)
}

@Composable
private fun ReportsSection(
    viewModel: ShopManageViewModel,
    currency: String,
) {
    val earners by viewModel.earners.collectAsStateWithLifecycle()
    val slow by viewModel.slow.collectAsStateWithLifecycle()
    Text(stringResource(R.string.manage_top_earners), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.manage_top_earners_help), style = MaterialTheme.typography.bodySmall)
    if (earners.isEmpty()) Text(stringResource(R.string.research_nothing))
    earners.forEach {
        Text(it.product.name, style = MaterialTheme.typography.bodyLarge)
        Text(
            stringResource(R.string.manage_earner_line, Rupees.format(Money.rupees(it.profitPaise), currency), "%.1f".format(it.marginTenthsPercent / 10.0), Rupees.format(Money.rupees(it.revenuePaise), currency)),
            style = MaterialTheme.typography.bodySmall,
        )
    }
    LedgerDivider()
    Text(stringResource(R.string.manage_slow_stock), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.manage_slow_stock_help), style = MaterialTheme.typography.bodySmall)
    if (slow.isEmpty()) Text(stringResource(R.string.research_nothing))
    slow.forEach {
        Text(it.product.name, style = MaterialTheme.typography.bodyLarge)
        Text(
            stringResource(
                R.string.manage_slow_line,
                com.kirana.fefoguard.domain.engine.Quantities
                    .format(it.onHand, it.product.unitScale) + " " + unitLabel(it.product.unit),
                if (it.neverSold) {
                    stringResource(R.string.manage_never_sold)
                } else {
                    com.kirana.fefoguard.domain.engine.Quantities
                        .format(it.soldInPeriod, it.product.unitScale)
                },
                Rupees.format(Money.rupees(it.valueTiedUpPaise), currency),
            ),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun LabelsSection(
    viewModel: ShopManageViewModel,
    currency: String,
    context: Context,
) {
    val items by viewModel.labelProducts.collectAsStateWithLifecycle()
    Text(stringResource(R.string.manage_labels_help), style = MaterialTheme.typography.bodySmall)
    if (items.isEmpty()) Text(stringResource(R.string.manage_labels_none))
    if (items.isNotEmpty()) {
        ConvxButton(stringResource(R.string.manage_print_all_labels), { LabelPrinter.print(context, items, currency) })
    }
    items.take(REPORT_ROWS).forEach { product ->
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(product.name, modifier = Modifier.weight(1f))
            ConvxButton(stringResource(R.string.manage_print_label), { LabelPrinter.print(context, listOf(product), currency) }, style = ConvxButtonStyle.Quiet)
        }
    }
}

@Composable
private fun NewPhoneSection() {
    Text(stringResource(R.string.manage_newphone_intro))
    listOf(R.string.newphone_step1, R.string.newphone_step2, R.string.newphone_step3, R.string.newphone_step4, R.string.newphone_step5).forEach {
        Text(stringResource(it), style = MaterialTheme.typography.bodyLarge)
    }
    Text(stringResource(R.string.newphone_warning), color = MaterialTheme.colorScheme.error)
}

/** These sections sit inside a scrolling column, so they show the first rows only; "print all" still prints every label. */
private const val REPORT_ROWS = 30
