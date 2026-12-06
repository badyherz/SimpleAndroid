package com.simpleandroid.travellogcompanion.data

import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** A place where backup files are stored. On Android this is a folder the user picked. */
interface BackupFolder {
    fun listNames(): List<String>
    fun write(name: String, content: ByteArray)
    fun delete(name: String)
}

enum class BackupResult { BACKED_UP, UNCHANGED, NOTHING_TO_BACK_UP, FAILED }

/** [message] is only set for a failure (the error text); the other results are explained by the screen. */
class BackupOutcome(val result: BackupResult, val message: String = "", val fileName: String? = null)

/**
 * Keeps a copy of the data (entries, wishlist, rankings) outside the app, so that uninstalling the app
 * does not lose it. Pictures and flag icons are NOT part of it; "Export Data" covers those.
 * The copies are ZIP files with the data file inside, so "Import Data" can read them (also in the desktop program).
 */
class BackupManager(private val settings: SettingsStore, private val store: TravelStore) {
    val folder: String get() = settings.getString(SettingsStore.BACKUP_FOLDER)
    val hasFolder: Boolean get() = folder.isNotEmpty()
    val enabled: Boolean get() = hasFolder && settings.getBoolean(SettingsStore.BACKUP_ENABLED)
    val lastBackup: String get() = settings.getString(SettingsStore.BACKUP_LAST)
    val lastError: String get() = settings.getString(SettingsStore.BACKUP_ERROR)

    /** True as soon as there is something worth protecting. */
    val hasData: Boolean get() = store.entries.isNotEmpty() || store.wishlist.isNotEmpty()

    /**
     * Writes a backup if the data changed since the last one ([force] writes it anyway).
     * Empty data is never written, so a good backup is not replaced by nothing.
     * Never throws: a problem is returned and remembered for the settings page.
     */
    fun run(target: BackupFolder, force: Boolean = false, now: LocalDateTime = LocalDateTime.now()): BackupOutcome {
        if (!hasData) return BackupOutcome(BackupResult.NOTHING_TO_BACK_UP)
        val fingerprint = fingerprint(store.toPayload())
        if (!force && fingerprint == settings.getString(SettingsStore.BACKUP_HASH) && lastError.isEmpty()) {
            return BackupOutcome(BackupResult.UNCHANGED)
        }

        val name = FILE_PREFIX + now.format(DateTimeFormatter.BASIC_ISO_DATE) + FILE_SUFFIX
        try {
            target.write(name, store.dataOnlyArchive())
        } catch (error: Exception) {
            val message = error.message ?: error.javaClass.simpleName
            settings.set(SettingsStore.BACKUP_ERROR, message)
            return BackupOutcome(BackupResult.FAILED, message)
        }
        settings.set(SettingsStore.BACKUP_HASH, fingerprint)
        settings.set(SettingsStore.BACKUP_ERROR, "")
        settings.set(SettingsStore.BACKUP_LAST, now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
        prune(target)
        return BackupOutcome(BackupResult.BACKED_UP, fileName = name)
    }

    /** Keeps the newest [KEEP] backups. Other files in the folder are never touched. */
    private fun prune(target: BackupFolder) {
        try {
            val backups = target.listNames().filter { NAME_PATTERN.matches(it) }.sortedDescending()
            for (old in backups.drop(KEEP)) target.delete(old)
        } catch (error: Exception) {
            // Not being able to tidy up is no reason to report a failed backup
        }
    }

    companion object {
        const val FILE_PREFIX = "travellog_data_backup_"
        const val FILE_SUFFIX = ".zip"
        const val KEEP = 14
        private val NAME_PATTERN = Regex("^travellog_data_backup_\\d{8}\\.zip$")

        private fun fingerprint(data: Map<String, Any?>): String {
            val content = Json.stringify(data, 0)
            return MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        }
    }
}
