package com.simpleandroid.travellogcompanion.data

/** The program settings (config.json). Same keys as the desktop program, plus the backup settings. */
class SettingsStore(private val files: AppFiles) {
    var values: Map<String, Any?> = emptyMap()
        private set
    var loadWarning: String? = null
        private set

    init {
        val (raw, warning) = loadJson(files.settingsFile, emptyMap<String, Any?>(), files)
        loadWarning = warning
        val data = LinkedHashMap<String, Any?>()
        (raw as? Map<*, *>)?.forEach { (key, value) -> data[key.toString()] = value }
        values = DEFAULTS + data
    }

    fun get(key: String): Any? = if (values.containsKey(key)) values[key] else DEFAULTS[key]

    @Synchronized
    fun set(key: String, value: Any?) {
        values = values + (key to value)
        try {
            saveJson(files.settingsFile, values)
        } catch (error: java.io.IOException) {
            // settings are not worth an error message, like in the desktop program
        }
    }

    fun getString(key: String): String = pyStr(get(key) ?: "")

    fun getBoolean(key: String): Boolean = pyBool(get(key))

    companion object {
        const val SORT_KEY = "sort_key"
        const val SORT_DESCENDING = "sort_descending"
        const val LANGUAGE = "language"           // name of the chosen language, empty = follow the system
        const val WISHLIST_SORT = "wishlist_sort"
        const val OVERVIEW_COLUMNS = "overview_columns"   // cards per row in the overview (1, 2 or 3)

        // Backup of the data into a folder chosen by the user
        const val BACKUP_FOLDER = "backup_folder"          // tree URI of the folder, empty if none
        const val BACKUP_ENABLED = "backup_enabled"
        const val BACKUP_LAST = "backup_last"              // time of the last successful backup
        const val BACKUP_HASH = "backup_last_hash"         // fingerprint of the data in the last backup
        const val BACKUP_ERROR = "backup_error"            // message of the last failed attempt, empty if fine
        const val BACKUP_PROMPT_SHOWN = "backup_prompt_shown"

        val DEFAULTS: Map<String, Any?> = linkedMapOf(
            SORT_KEY to "date_added",
            SORT_DESCENDING to true,
            LANGUAGE to "",
            WISHLIST_SORT to "newest",
            OVERVIEW_COLUMNS to 1,
            BACKUP_FOLDER to "",
            BACKUP_ENABLED to false,
            BACKUP_LAST to "",
            BACKUP_HASH to "",
            BACKUP_ERROR to "",
            BACKUP_PROMPT_SHOWN to false,
        )
    }
}
