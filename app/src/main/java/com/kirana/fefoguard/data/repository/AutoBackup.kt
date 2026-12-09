package com.kirana.fefoguard.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Saves a backup into a folder the owner picked, once a day when the app is opened.
 * This is not a background schedule: nothing runs while the app is closed.
 */
object AutoBackup {
    private const val PREFS = "kirana_settings"
    private const val FOLDER = "backup_folder"
    private const val LAST_AUTO = "last_auto_backup"
    private const val LAST_MANUAL = "last_backup"
    const val INTERVAL_MILLIS = 24L * 60 * 60 * 1000

    /** Only one backup runs at a time, so a rotation or recreation cannot start a duplicate. */
    private val running = Mutex()

    fun folder(context: Context): Uri? =
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(FOLDER, null)
            ?.let(Uri::parse)

    fun setFolder(
        context: Context,
        tree: Uri?,
    ) {
        folder(context)?.let { old ->
            runCatching { context.contentResolver.releasePersistableUriPermission(old, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        }
        if (tree != null) {
            context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(FOLDER, tree?.toString())
            .commit()
    }

    fun lastAutoBackup(context: Context): Long = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(LAST_AUTO, 0)

    fun isDue(
        context: Context,
        now: Long = System.currentTimeMillis(),
    ): Boolean = folder(context) != null && now - lastAutoBackup(context) > INTERVAL_MILLIS

    /** Returns true when a file was written. A missing or revoked folder is reported as a failure, not ignored. */
    suspend fun runIfDue(
        context: Context,
        backups: BackupRepository,
    ): Result<Boolean> =
        runCatching {
            running.withLock {
                // Checked inside the lock: a second caller waits, then finds the backup already done.
                if (!isDue(context)) return@runCatching false
                write(context, backups)
            }
            true
        }

    private suspend fun write(
        context: Context,
        backups: BackupRepository,
    ) {
        val tree = requireNotNull(folder(context))
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val name = "kirana-backup-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".json"
        val contents = backups.export()
        val file = requireNotNull(DocumentsContract.createDocument(context.contentResolver, parent, "application/json", name)) { "Backup folder is not available" }
        try {
            requireNotNull(context.contentResolver.openOutputStream(file)).bufferedWriter().use { it.write(contents) }
            // Read the file back: only a complete, parseable copy counts as a successful backup.
            val saved = requireNotNull(context.contentResolver.openInputStream(file)).bufferedReader().use { it.readText() }
            check(saved == contents) { "Backup file was not written completely" }
            JSONObject(saved)
        } catch (e: Exception) {
            // Remove only the file created by this run, so a failed attempt never looks like a good backup.
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, file) }
            throw e
        }
        val now = System.currentTimeMillis()
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(LAST_AUTO, now)
            .putLong(LAST_MANUAL, now)
            .commit()
    }
}
