package com.kirana.fefoguard.ui.more

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.kirana.fefoguard.R
import com.kirana.fefoguard.data.local.FefoGuardDatabase
import com.kirana.fefoguard.domain.engine.BackupCipher
import com.kirana.fefoguard.ui.component.Eyebrow
import com.kirana.fefoguard.ui.component.KiranaTextField
import com.kirana.fefoguard.ui.component.LedgerDivider
import com.kirana.fefoguard.ui.component.LocalChromeInsets
import com.kirana.fefoguard.ui.component.ScreenTitle
import com.kirana.fefoguard.ui.component.SectionHeader
import com.kirana.fefoguard.ui.glass.iosRowPress
import com.kirana.fefoguard.ui.icons.KiranaIcons
import com.kirana.fefoguard.ui.motion.rememberRevealState
import com.kirana.fefoguard.ui.motion.staggeredReveal
import com.kirana.fefoguard.ui.navigation.Destinations
import com.kirana.fefoguard.ui.navigation.SharedKeys
import com.kirana.fefoguard.ui.navigation.sharedBoundsKey
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.Space
import com.kirana.fefoguard.ui.util.localizedMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.toLocalDateTime
import javax.inject.Inject

/** Shared-bounds key for a pushed screen's container (a More row expands into it). */
internal fun screenKey(route: String) = "screen:$route"

/**
 * Tools & records. Not a settings grid: an indexed ledger of the shop's tools, grouped by what
 * the owner is doing (stock, money, store, data). Each row expands into the screen it opens.
 * The footer states plainly that everything stays on this phone.
 */
@Composable
fun MoreScreen(
    onNavigateToAddProduct: () -> Unit,
    onNavigateToSalesHistory: () -> Unit,
    onNavigateToStockAdjustments: () -> Unit,
    onNavigateToAdjustmentLog: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onNavigateToStoreProfile: () -> Unit,
    onNavigateToResearchMetrics: () -> Unit,
    onTools: (String) -> Unit = {},
    onOpenBills: () -> Unit = {},
    viewModel: ExportViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val lastBackup by viewModel.lastBackup.collectAsStateWithLifecycle()
    val insets = LocalChromeInsets.current
    val reveal = rememberRevealState()
    val backupLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            uri?.let { viewModel.backup(context, it) }
        }
    var backupDialog by remember { mutableStateOf(false) }
    var chosenPassphrase by remember { mutableStateOf<String?>(null) }
    val encryptedBackupLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/octet-stream"),
        ) { uri ->
            uri?.let { viewModel.backup(context, it, chosenPassphrase) }
            chosenPassphrase = null
        }
    val pendingEncrypted by viewModel.pendingEncrypted.collectAsStateWithLifecycle()
    val restoreLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { viewModel.restore(context, it) }
        }
    val exportLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("text/csv"),
        ) { uri: Uri? ->
            uri?.let { viewModel.exportDataToCsv(context, it) }
        }

    if (backupDialog) {
        BackupPassphraseDialog(
            onEncrypted = { passphrase ->
                backupDialog = false
                chosenPassphrase = passphrase
                encryptedBackupLauncher.launch("kirana-backup.kbk")
            },
            onPlain = {
                backupDialog = false
                backupLauncher.launch("kirana-backup.json")
            },
            onDismiss = { backupDialog = false },
        )
    }
    if (pendingEncrypted != null) {
        RestorePassphraseDialog(
            onRestore = { viewModel.restoreEncrypted(context, it) },
            onCancel = viewModel::cancelRestore,
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = insets.calculateTopPadding(), bottom = insets.calculateBottomPadding()),
    ) {
        ScreenTitle(
            text = stringResource(R.string.more_title),
            eyebrow = stringResource(R.string.more_eyebrow).uppercase(),
            modifier = Modifier.staggeredReveal(reveal, "title", 0),
        )

        Text(
            stringResource(
                R.string.backup_last,
                if (lastBackup == 0L) {
                    stringResource(R.string.backup_never)
                } else {
                    com.kirana.fefoguard.ui.util.ShopDates
                        .stamp(lastBackup)
                },
            ),
            modifier = Modifier.padding(horizontal = Space.Gutter),
        )
        if (System.currentTimeMillis() - lastBackup > 7L * 24 * 60 * 60 * 1000) {
            Text(stringResource(R.string.backup_due), modifier = Modifier.padding(horizontal = Space.Gutter))
        }
        ToolRow(KiranaIcons.List, stringResource(R.string.held_bills), "", Modifier, onOpenBills)
        ToolRow(KiranaIcons.Cash, stringResource(R.string.cash_close), "", Modifier) {
            onTools("closing")
        }
        ToolRow(KiranaIcons.Receive, stringResource(R.string.restock_title), "", Modifier) {
            onTools("restock")
        }
        ToolRow(
            KiranaIcons.Store,
            stringResource(R.string.language),
            "हिन्दी · मराठी · English",
            Modifier,
        ) {
            onTools("language")
        }
        Group(
            "01",
            stringResource(R.string.more_section_stock),
            Modifier.staggeredReveal(reveal, "stock", 1),
        ) {
            ToolRow(
                KiranaIcons.Receive,
                stringResource(R.string.add_product_manually),
                stringResource(R.string.more_add_product_sub),
                Modifier.sharedBoundsKey(SharedKeys.productForm(null)),
                onNavigateToAddProduct,
            )
            LedgerDivider(start = Space.Gutter + 56.dp)
            ToolRow(
                KiranaIcons.Adjust,
                stringResource(R.string.more_adjust_title),
                stringResource(R.string.more_adjust_sub),
                Modifier.sharedBoundsKey(SharedKeys.AdjustmentForm),
                onNavigateToStockAdjustments,
            )
            LedgerDivider(start = Space.Gutter + 56.dp)
            ToolRow(
                KiranaIcons.List,
                stringResource(R.string.more_adjust_log_title),
                stringResource(R.string.more_adjust_log_sub),
                Modifier.sharedBoundsKey(screenKey(Destinations.AdjustmentLog.route)),
                onNavigateToAdjustmentLog,
            )
        }
        Group(
            "02",
            stringResource(R.string.more_section_money),
            Modifier.staggeredReveal(reveal, "money", 2),
        ) {
            ToolRow(
                KiranaIcons.Bill,
                stringResource(R.string.more_sales_title),
                stringResource(R.string.more_sales_sub),
                Modifier.sharedBoundsKey(screenKey(Destinations.SalesHistory.route)),
                onNavigateToSalesHistory,
            )
        }
        Group(
            "03",
            stringResource(R.string.more_section_run),
            Modifier.staggeredReveal(reveal, "run", 2),
        ) {
            val rows =
                listOf(
                    Triple("today", R.string.manage_today_title, R.string.manage_today_sub),
                    Triple("reports", R.string.manage_reports_title, R.string.manage_reports_sub),
                    Triple("prices", R.string.manage_prices_title, R.string.manage_prices_sub),
                    Triple("labels", R.string.manage_labels_title, R.string.manage_labels_sub),
                    Triple("settings", R.string.manage_settings_title, R.string.manage_settings_sub),
                    Triple("newphone", R.string.manage_newphone_title, R.string.manage_newphone_sub),
                )
            rows.forEachIndexed { index, (mode, title, sub) ->
                if (index > 0) LedgerDivider(start = Space.Gutter + 56.dp)
                ToolRow(KiranaIcons.List, stringResource(title), stringResource(sub), Modifier) { onTools(mode) }
            }
        }
        Group(
            "04",
            stringResource(R.string.more_section_store),
            Modifier.staggeredReveal(reveal, "store", 3),
        ) {
            ToolRow(
                KiranaIcons.Bell,
                stringResource(R.string.notifications_title),
                stringResource(R.string.more_notifications_sub),
                Modifier.sharedBoundsKey(screenKey(Destinations.Notifications.route)),
                onNavigateToNotifications,
            )
            LedgerDivider(start = Space.Gutter + 56.dp)
            ToolRow(
                KiranaIcons.Store,
                stringResource(R.string.more_profile_title),
                stringResource(R.string.more_profile_sub),
                Modifier.sharedBoundsKey(screenKey(Destinations.StoreProfile.route)),
                onNavigateToStoreProfile,
            )
        }
        Group(
            "05",
            stringResource(R.string.more_section_data),
            Modifier.staggeredReveal(reveal, "data", 4),
        ) {
            ToolRow(
                KiranaIcons.Download,
                stringResource(R.string.more_export_title),
                stringResource(R.string.more_export_sub),
                Modifier,
            ) {
                exportLauncher.launch("inventory_export.csv")
            }
            LedgerDivider(start = Space.Gutter + 56.dp)
            ToolRow(
                KiranaIcons.Download,
                stringResource(R.string.backup_store),
                stringResource(R.string.backup_description),
                Modifier,
            ) {
                backupDialog = true
            }
            LedgerDivider(start = Space.Gutter + 56.dp)
            ToolRow(
                KiranaIcons.Upload,
                stringResource(R.string.restore_store),
                stringResource(R.string.restore_description),
                Modifier,
            ) {
                restoreLauncher.launch(arrayOf("*/*"))
            }
            LedgerDivider(start = Space.Gutter + 56.dp)
            ToolRow(
                KiranaIcons.Flask,
                stringResource(R.string.more_research_title),
                stringResource(R.string.more_research_sub),
                Modifier.sharedBoundsKey(screenKey(Destinations.ResearchMetrics.route)),
                onNavigateToResearchMetrics,
            )
        }

        Spacer(Modifier.height(Space.S10))
        Column(Modifier.padding(horizontal = Space.Gutter)) {
            Eyebrow(stringResource(R.string.more_footer_kicker).uppercase())
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.more_footer_body),
                style = MaterialTheme.typography.bodySmall,
                color = Kirana.colors.inkSecondary,
            )
        }
    }
}

@Composable
private fun Group(
    index: String,
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier) {
        SectionHeader(title = title, index = index)
        content()
    }
}

/** A tool: outlined icon in a hairline ring, title, one line of what it does, chevron. */
@Composable
private fun ToolRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = Kirana.colors
    Row(
        modifier
            .fillMaxWidth()
            .iosRowPress(onClick = onClick)
            .padding(horizontal = Space.Gutter, vertical = Space.S3 + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).border(1.dp, colors.hairlineStrong, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = colors.ink,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(Space.S4))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.ink)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.inkSecondary)
        }
        Icon(
            KiranaIcons.ChevronRight,
            contentDescription = null,
            tint = colors.inkTertiary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * Asks whether to lock the backup. A passphrase is asked for twice and must be at least eight characters; leaving
 * it unlocked is a clear second choice, not the default. There is no recovery from a forgotten passphrase.
 */
@Composable
private fun BackupPassphraseDialog(
    onEncrypted: (String) -> Unit,
    onPlain: () -> Unit,
    onDismiss: () -> Unit,
) {
    var passphrase by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val tooShort = passphrase.isNotEmpty() && passphrase.length < BackupCipher.MIN_PASSPHRASE_LENGTH
    val mismatch = again.isNotEmpty() && again != passphrase
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_pass_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.S2)) {
                Text(stringResource(R.string.backup_pass_help), style = MaterialTheme.typography.bodyMedium)
                KiranaTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = stringResource(R.string.backup_pass_label),
                    isError = tooShort,
                    supporting = if (tooShort) stringResource(R.string.backup_pass_short) else null,
                    visualTransformation = PasswordVisualTransformation(),
                )
                KiranaTextField(
                    value = again,
                    onValueChange = { again = it },
                    label = stringResource(R.string.backup_pass_confirm),
                    isError = mismatch,
                    supporting = if (mismatch) stringResource(R.string.backup_pass_mismatch) else null,
                    visualTransformation = PasswordVisualTransformation(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onEncrypted(passphrase) },
                enabled = passphrase.length >= BackupCipher.MIN_PASSPHRASE_LENGTH && passphrase == again,
            ) { Text(stringResource(R.string.backup_save_encrypted)) }
        },
        dismissButton = { TextButton(onClick = onPlain) { Text(stringResource(R.string.backup_save_plain)) } },
    )
}

/** Asks for the passphrase of an encrypted backup. Stays open after a wrong one so it can be retyped. */
@Composable
private fun RestorePassphraseDialog(
    onRestore: (String) -> Unit,
    onCancel: () -> Unit,
) {
    var passphrase by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.restore_pass_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.S2)) {
                Text(stringResource(R.string.restore_pass_help), style = MaterialTheme.typography.bodyMedium)
                KiranaTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = stringResource(R.string.backup_pass_label),
                    visualTransformation = PasswordVisualTransformation(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onRestore(passphrase) }, enabled = passphrase.isNotEmpty()) { Text(stringResource(R.string.restore_pass_restore)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel_action)) } },
    )
}

@HiltViewModel
class ExportViewModel
    @Inject
    constructor(
        private val inventoryExporter: com.kirana.fefoguard.data.repository.InventoryCsvExporter,
        private val backupRepository: com.kirana.fefoguard.data.repository.BackupRepository,
        @param:dagger.hilt.android.qualifiers.ApplicationContext private val appContext: Context,
    ) : ViewModel() {
        val lastBackup = kotlinx.coroutines.flow.MutableStateFlow(appContext.getSharedPreferences("kirana_settings", Context.MODE_PRIVATE).getLong("last_backup", 0))
        private val working =
            java.util.concurrent.atomic
                .AtomicBoolean(false)

        fun exportDataToCsv(
            context: Context,
            uri: Uri,
        ) = transfer(context) {
            requireNotNull(
                context.contentResolver.openOutputStream(uri),
            ).bufferedWriter().use { writer -> inventoryExporter.write(writer) }
        }

        fun backup(
            context: Context,
            uri: Uri,
            passphrase: String? = null,
        ) = transfer(context, R.string.backup_saved_copy) {
            val contents = if (passphrase == null) backupRepository.export() else backupRepository.exportEncrypted(passphrase)
            requireNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter().use {
                it.write(contents)
            }
            val savedAt = System.currentTimeMillis()
            appContext
                .getSharedPreferences("kirana_settings", Context.MODE_PRIVATE)
                .edit()
                .putLong("last_backup", savedAt)
                .commit()
            lastBackup.value = savedAt
        }

        /** An encrypted file waiting for its passphrase; the screen shows the passphrase dialog while this is set. */
        val pendingEncrypted = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

        fun restore(
            context: Context,
            uri: Uri,
        ) {
            if (!working.compareAndSet(false, true)) return
            viewModelScope.launch {
                val read = runCatching { withContext(Dispatchers.IO) { readBackupFile(context, uri) } }
                working.set(false)
                val contents = read.getOrNull()
                when {
                    contents == null -> toast(context, read.exceptionOrNull()?.message)
                    BackupCipher.isEncrypted(contents) -> pendingEncrypted.value = contents
                    else -> transfer(context) { backupRepository.restore(contents) }
                }
            }
        }

        /** A wrong passphrase leaves the dialog open so it can be tried again. */
        fun restoreEncrypted(
            context: Context,
            passphrase: String,
        ) {
            val contents = pendingEncrypted.value ?: return
            transfer(context) {
                backupRepository.restoreFrom(contents, passphrase)
                pendingEncrypted.value = null
            }
        }

        fun cancelRestore() {
            pendingEncrypted.value = null
        }

        // Up to 20M characters of backup, which is about 27M once it is encrypted and Base64-encoded.
        private fun readBackupFile(
            context: Context,
            uri: Uri,
        ): String =
            requireNotNull(context.contentResolver.openInputStream(uri)).bufferedReader().use { reader ->
                val buffer = CharArray(8192)
                val result = StringBuilder()
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    require(result.length + count <= 27_000_000) { "Backup exceeds 20 MB" }
                    result.append(buffer, 0, count)
                }
                result.toString()
            }

        private fun toast(
            context: Context,
            message: String?,
        ) {
            android.widget.Toast
                .makeText(context, message?.let { localizedMessage(context, it) } ?: context.getString(R.string.operation_done), android.widget.Toast.LENGTH_LONG)
                .show()
        }

        private fun transfer(
            context: Context,
            successMessage: Int = R.string.operation_done,
            operation: suspend () -> Unit,
        ) {
            if (!working.compareAndSet(false, true)) return
            viewModelScope.launch {
                val result = runCatching { withContext(Dispatchers.IO) { operation() } }
                working.set(false)
                android.widget.Toast
                    .makeText(
                        context,
                        result.exceptionOrNull()?.message?.let { localizedMessage(context, it) } ?: context.getString(successMessage),
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
            }
        }
    }
