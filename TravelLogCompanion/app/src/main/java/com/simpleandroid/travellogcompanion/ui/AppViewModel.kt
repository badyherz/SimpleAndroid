package com.simpleandroid.travellogcompanion.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.LocaleList
import android.os.Looper
import android.provider.OpenableColumns
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.simpleandroid.travellogcompanion.backup.SafBackupFolder
import com.simpleandroid.travellogcompanion.data.AppFiles
import com.simpleandroid.travellogcompanion.data.ArchiveException
import com.simpleandroid.travellogcompanion.data.BackupManager
import com.simpleandroid.travellogcompanion.data.BackupOutcome
import com.simpleandroid.travellogcompanion.data.BackupResult
import com.simpleandroid.travellogcompanion.data.Countries
import com.simpleandroid.travellogcompanion.data.Entry
import com.simpleandroid.travellogcompanion.data.FlagProblem
import com.simpleandroid.travellogcompanion.data.FlagSource
import com.simpleandroid.travellogcompanion.data.IMAGE_EXTENSIONS
import com.simpleandroid.travellogcompanion.data.LanguageManager
import com.simpleandroid.travellogcompanion.data.MAX_IMAGES
import com.simpleandroid.travellogcompanion.data.MAX_LANGUAGE_ISSUES_SHOWN
import com.simpleandroid.travellogcompanion.data.MAX_RATING
import com.simpleandroid.travellogcompanion.data.OverviewQuery
import com.simpleandroid.travellogcompanion.data.RATING_KEYS
import com.simpleandroid.travellogcompanion.data.SORT_KEYS
import com.simpleandroid.travellogcompanion.data.SettingsStore
import com.simpleandroid.travellogcompanion.data.TravelStore
import com.simpleandroid.travellogcompanion.data.VERDICTS
import com.simpleandroid.travellogcompanion.data.WISHLIST_SORT_KEYS
import com.simpleandroid.travellogcompanion.data.defaultDescending
import com.simpleandroid.travellogcompanion.data.extensionOf
import com.simpleandroid.travellogcompanion.data.formatAverage
import com.simpleandroid.travellogcompanion.data.moveReplacing
import com.simpleandroid.travellogcompanion.data.newId
import com.simpleandroid.travellogcompanion.data.normalizeCountryCode
import com.simpleandroid.travellogcompanion.data.nowIso
import com.simpleandroid.travellogcompanion.data.parsePopulation
import com.simpleandroid.travellogcompanion.data.parseVisitDate
import com.simpleandroid.travellogcompanion.data.removeFile
import com.simpleandroid.travellogcompanion.data.timestamp
import com.simpleandroid.travellogcompanion.data.todayIso
import com.simpleandroid.travellogcompanion.images.AndroidFlagCodec
import com.simpleandroid.travellogcompanion.images.ImageCache
import com.simpleandroid.travellogcompanion.images.ImageTools
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** The three main pages, reachable from the navigation bar. */
enum class TopTab { OVERVIEW, NEW_ENTRY, PROFILE }

/** Pages that open on top of a main page and have a Back button. */
sealed interface SubPage {
    data class Detail(val entryId: String) : SubPage
    data class Edit(val entryId: String) : SubPage
    data object Wishlist : SubPage
    data object Ranking : SubPage
    data object Settings : SubPage
}

/** Dialogs that replace the message boxes of the desktop program. */
sealed interface AppDialog {
    class Info(val title: String, val message: String) : AppDialog
    class Confirm(
        val title: String,
        val message: String,
        val confirmText: String,
        val onCancel: () -> Unit = {},
        val onConfirm: () -> Unit,
    ) : AppDialog
    class AskDate(val title: String, val message: String, val initialIso: String, val onDate: (String) -> Unit) : AppDialog
    class AskNumber(
        val title: String,
        val message: String,
        val initial: Int,
        val min: Int,
        val max: Int,
        val onNumber: (Int) -> Unit,
    ) : AppDialog
    class Choice(
        val title: String,
        val message: String,
        val options: List<String>,
        val defaultIndex: Int,
        val confirmText: String,
        val onCancel: () -> Unit = {},
        val onChoice: (Int) -> Unit,
    ) : AppDialog
}

/** What the activity should open a system file dialog for. The result comes back through the `on...Result` functions. */
sealed interface FileRequest {
    class ExportData(val includeImages: Boolean, val suggestedName: String) : FileRequest
    class ExportImages(val suggestedName: String) : FileRequest
    class SaveImage(val file: File) : FileRequest
    class ExportLanguage(val suggestedName: String) : FileRequest
    data object ImportData : FileRequest
    data object ImportImages : FileRequest
    data object ImportFlags : FileRequest
    data object ImportLanguage : FileRequest
    data object PickFormImages : FileRequest
    data object ChooseBackupFolder : FileRequest
}

/** A short message at the bottom of the screen (the status line of the desktop program). */
class StatusMessage(val text: String, val id: Long)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val backupRunning = AtomicBoolean(false)
    private var statusCounter = 0L
    private var pickCounter = 0
    private val dialogQueue = ArrayDeque<AppDialog>()

    val files = AppFiles(File(application.filesDir, "TravelLogCompanion"))
    val settings = SettingsStore(files)
    val store: TravelStore
    val language: LanguageManager
    val backup: BackupManager

    // --- State read by the screens ---
    var tr by mutableStateOf<Tr>(Tr(LanguageManager("{\"English\":{}}", "{\"English\":{}}"), ""))
        private set
    var revision by mutableIntStateOf(0)
        private set
    var flagRevision by mutableIntStateOf(0)
        private set
    var tab by mutableStateOf(TopTab.OVERVIEW)
        private set
    val stack = mutableStateListOf<SubPage>()
    var dialog by mutableStateOf<AppDialog?>(null)
        private set
    var status by mutableStateOf<StatusMessage?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var fileRequest by mutableStateOf<FileRequest?>(null)
        private set
    private var activeRequest: FileRequest? = null

    var query by mutableStateOf(OverviewQuery())
        private set
    var filtersVisible by mutableStateOf(false)

    /** Cards per row in the overview: 1, 2 or 3. */
    var overviewColumns by mutableIntStateOf(1)
        private set
    val overviewListState = LazyListState()
    val profileScroll = ScrollState(0)

    var newForm by mutableStateOf<FormState?>(null)
        private set
    var editForm by mutableStateOf<FormState?>(null)
        private set

    var wishlistSort by mutableStateOf("newest")
        private set
    var wishlistSelected by mutableStateOf<String?>(null)
    var rankingVerdict by mutableStateOf("Good")
    val rankingSelected = mutableStateMapOf<String, String>()

    init {
        store = TravelStore(files)
        files.clearStaging()
        language = LanguageManager(readAsset("languages.json"), readAsset("languages_android.json"))
        val languageIssues = try {
            language.loadUserFile(if (files.languageFile.exists()) files.languageFile.readText(Charsets.UTF_8) else null)
        } catch (error: IOException) {
            emptyList()
        }
        backup = BackupManager(settings, store)
        applyStoredLanguage()

        val sortKey = settings.getString(SettingsStore.SORT_KEY).let { if (it in SORT_KEYS) it else "date_added" }
        query = OverviewQuery(sortKey = sortKey, descending = settings.getBoolean(SettingsStore.SORT_DESCENDING))
        overviewColumns = (settings.get(SettingsStore.OVERVIEW_COLUMNS) as? Number)?.toInt()?.takeIf { it in COLUMN_CHOICES } ?: 1
        wishlistSort = settings.getString(SettingsStore.WISHLIST_SORT).let { if (it in WISHLIST_SORT_KEYS) it else "newest" }

        store.loadWarning?.let { warning ->
            show(AppDialog.Info(t("app.data_warning_title"), t("app.data_warning_text", "error" to warning.error, "copy" to warning.copyName.ifEmpty { "(copy failed)" })))
        }
        if (languageIssues.isNotEmpty()) show(languageIssuesDialog(languageIssues))
    }

    private fun readAsset(name: String): String =
        getApplication<Application>().assets.open(name).use { String(it.readBytes(), Charsets.UTF_8) }

    // --- Texts ---
    fun t(key: String, vararg values: Pair<String, Any?>): String = tr(key, *values)

    private fun refreshTexts() {
        tr = Tr(language, language.current)
    }

    private fun systemLocales(): List<Locale> {
        val list = LocaleList.getDefault()
        return (0 until list.size()).map { list.get(it) }
    }

    /** The language of the system if the app has it (English otherwise), unless the user chose one. */
    private fun applyStoredLanguage() {
        val chosen = settings.getString(SettingsStore.LANGUAGE)
        val name = if (chosen.isNotEmpty() && chosen in language.names()) chosen
        else language.matchSystem(systemLocales()) ?: "English"
        language.setLanguage(name)
        refreshTexts()
    }

    val followsSystemLanguage: Boolean
        get() = settings.getString(SettingsStore.LANGUAGE).let { it.isEmpty() || it !in language.names() }

    fun chooseLanguage() {
        val names = language.names()
        val systemName = language.matchSystem(systemLocales()) ?: "English"
        val options = listOf(t("app.language_system", "language" to systemName)) + names
        val current = if (followsSystemLanguage) 0 else names.indexOf(language.current) + 1
        dialog = AppDialog.Choice(t("menu.language"), "", options, current, t("app.ok")) { index ->
            settings.set(SettingsStore.LANGUAGE, if (index == 0) "" else names[index - 1])
            applyStoredLanguage()
        }
    }

    /** Asks how many cards the overview shows per row. */
    fun chooseOverviewColumns() {
        val options = COLUMN_CHOICES.map { t("app.columns_$it") }
        dialog = AppDialog.Choice(t("app.overview_columns"), t("app.overview_columns_note"), options, COLUMN_CHOICES.indexOf(overviewColumns), t("app.ok")) { index ->
            overviewColumns = COLUMN_CHOICES[index]
            settings.set(SettingsStore.OVERVIEW_COLUMNS, overviewColumns)
        }
    }

    private fun languageIssuesDialog(issues: List<String>): AppDialog.Info {
        val shown = issues.take(MAX_LANGUAGE_ISSUES_SHOWN).joinToString("\n") { "\u2022 $it" }
        val more = if (issues.size > MAX_LANGUAGE_ISSUES_SHOWN) {
            "\n" + t("app.more_problems", "count" to issues.size - MAX_LANGUAGE_ISSUES_SHOWN)
        } else ""
        return AppDialog.Info(t("app.lang_problem_title"), t("app.lang_problem_text", "problems" to shown + more))
    }

    // --- Dialogs and messages ---
    /** Shows a dialog now, or after the current one if there is one. */
    private fun show(next: AppDialog) {
        if (dialog == null) dialog = next else dialogQueue.addLast(next)
    }

    fun dismissDialog() {
        dialog = dialogQueue.removeFirstOrNull()
    }

    fun info(title: String, message: String) = show(AppDialog.Info(title, message))

    private fun showStatus(text: String) {
        status = StatusMessage(text, ++statusCounter)
    }

    private fun changed() {
        revision++
    }

    /** Saves the data file; a problem is shown like the desktop program does. Returns true if it worked. */
    private fun persist(): Boolean = try {
        store.save()
        true
    } catch (error: IOException) {
        info(t("app.save_error_title"), t("app.save_error_msg", "error" to errorText(error)))
        false
    }

    private fun errorText(error: Throwable): String = when (error) {
        is ArchiveException -> t("app.err_" + error.problem.name.lowercase())
        else -> error.message ?: error.javaClass.simpleName
    }

    /** Runs [work] on a background thread and gives the result to [done] on the main thread. */
    private fun <T> background(work: () -> T, done: (Result<T>) -> Unit) {
        busy = true
        thread(name = "travellog-work") {
            val result = runCatching(work)
            mainHandler.post {
                busy = false
                done(result)
            }
        }
    }

    // --- Navigation ---
    /** The form that is open on the screen right now, if any. */
    private fun activeForm(): FormState? = when (stack.lastOrNull()) {
        is SubPage.Edit -> editForm
        null -> if (tab == TopTab.NEW_ENTRY) newForm else null
        else -> null
    }

    /** Runs [action], after asking if an open form has changes that would be lost. */
    private fun guarded(action: () -> Unit) {
        val form = activeForm()
        if (form != null && form.isDirty()) {
            dialog = AppDialog.Confirm(t("msg.unsaved_title"), t("msg.unsaved_message"), t("app.leave")) { action() }
        } else {
            action()
        }
    }

    /** Like [guarded], for actions that replace everything (an import): any open form counts. */
    private fun guardedAnyForm(action: () -> Unit) {
        val dirty = (newForm?.isDirty() == true && tab == TopTab.NEW_ENTRY) || (editForm?.isDirty() == true && stack.any { it is SubPage.Edit })
        if (dirty) {
            dialog = AppDialog.Confirm(t("msg.unsaved_title"), t("msg.unsaved_message"), t("app.leave")) { action() }
        } else {
            action()
        }
    }

    private fun resetNavigation() {
        stack.clear()
        tab = TopTab.OVERVIEW
        newForm = null
        editForm = null
        clearPicks()
    }

    fun selectTab(target: TopTab) {
        guarded {
            clearPicks()
            stack.clear()
            editForm = null
            tab = target
            newForm = if (target == TopTab.NEW_ENTRY) FormState(null, null, "", emptyList()) else null
        }
    }

    /** What the Back button or gesture does. Returns false if the app should close. */
    fun goBack(): Boolean {
        if (stack.isNotEmpty()) {
            guarded { popPage() }
            return true
        }
        if (tab != TopTab.OVERVIEW) {
            selectTab(TopTab.OVERVIEW)
            return true
        }
        return false
    }

    private fun popPage() {
        if (stack.lastOrNull() is SubPage.Edit) {
            editForm = null
            clearPicks()
        }
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
    }

    fun openDetail(id: String) {
        stack.add(SubPage.Detail(id))
    }

    fun openWishlist() { stack.add(SubPage.Wishlist) }

    fun openRanking() { stack.add(SubPage.Ranking) }

    fun openSettings() {
        if (stack.lastOrNull() != SubPage.Settings) stack.add(SubPage.Settings)
    }

    // --- Overview ---
    fun updateQuery(change: (OverviewQuery) -> OverviewQuery) {
        query = change(query)
    }

    fun setSort(key: String) {
        query = query.copy(sortKey = key, descending = defaultDescending(key))
        saveSort()
    }

    fun toggleDirection() {
        query = query.copy(descending = !query.descending)
        saveSort()
    }

    private fun saveSort() {
        settings.set(SettingsStore.SORT_KEY, query.sortKey)
        settings.set(SettingsStore.SORT_DESCENDING, query.descending)
    }

    fun resetFilters() {
        query = query.withoutFilters()
    }

    // --- Entry detail ---
    fun deleteEntry(id: String) {
        val entry = store.getEntry(id) ?: return
        dialog = AppDialog.Confirm(
            t("detail.delete"), t("detail.delete_confirm", "city" to entry.city), t("detail.delete"),
        ) {
            store.removeEntry(id)
            persist()
            ImageCache.clear()
            changed()
            showStatus(t("detail.deleted", "city" to entry.city))
            if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
        }
    }

    fun saveGalleryImage(file: File) {
        fileRequest = FileRequest.SaveImage(file)
    }

    // --- New entry / edit ---
    /** Opens the form for a new entry; [prefillCity] fills the city field (from the wishlist). */
    fun startNewEntry(prefillCity: String = "") {
        stack.clear()
        editForm = null
        clearPicks()
        tab = TopTab.NEW_ENTRY
        newForm = FormState(null, null, prefillCity, emptyList())
    }

    fun openEdit(id: String) {
        val entry = store.getEntry(id) ?: return
        clearPicks()
        editForm = FormState(entry.id, entry, "", entry.images.map { store.imageFile(it) }.filter { it.isFile })
        stack.add(SubPage.Edit(id))
    }

    /** "Clear" of the new-entry form. */
    fun clearNewForm() {
        val form = newForm ?: return
        val reset = { clearPicks(); newForm = FormState(null, null, "", emptyList()) }
        if (form.isDirty()) {
            dialog = AppDialog.Confirm(t("form.clear"), t("msg.clear_message"), t("form.clear")) { reset() }
        } else {
            reset()
        }
    }

    /** "Cancel" of the edit form. */
    fun cancelEdit() {
        guarded { popPage() }
    }

    private fun clearPicks() {
        files.stagingDir.listFiles()?.forEach { if (it.name.startsWith("pick_")) removeFile(it) }
    }

    fun askVisitDate(form: FormState) {
        val initial = parseVisitDate(form.lastVisited)?.let { if (it.length == 10) it else "" }.orEmpty()
        dialog = AppDialog.AskDate(t("form.last_visited"), "", initial.ifEmpty { todayIso() }) { iso -> form.lastVisited = iso }
    }

    fun setVisitToday(form: FormState) {
        form.lastVisited = todayIso()
    }

    fun requestFormImages(form: FormState) {
        if (form.images.size >= MAX_IMAGES) {
            info(t("form.limit_title"), t("form.limit_message", "max" to MAX_IMAGES))
            return
        }
        fileRequest = FileRequest.PickFormImages
    }

    private fun mimeExtension(mime: String?): String = when (mime) {
        "image/jpeg", "image/jpg" -> ".jpg"
        "image/png" -> ".png"
        "image/gif" -> ".gif"
        "image/webp" -> ".webp"
        "image/bmp", "image/x-ms-bmp" -> ".bmp"
        else -> ""
    }

    private fun onFormImagesPicked(uris: List<Uri>) {
        val form = activeForm() ?: return
        if (uris.isEmpty()) return
        val resolver = getApplication<Application>().contentResolver
        val knownKeys = form.images.map { it.key }.toSet()
        val startCount = form.images.size
        background(
            work = {
                val added = ArrayList<FormImage>()
                val unreadable = ArrayList<String>()
                var tooMany = false
                for (uri in uris) {
                    val key = uri.toString()
                    if (key in knownKeys || added.any { it.key == key }) continue
                    if (startCount + added.size >= MAX_IMAGES) {
                        tooMany = true
                        break
                    }
                    val name = displayName(uri)
                    var extension = extensionOf(name)
                    if (extension !in IMAGE_EXTENSIONS) extension = mimeExtension(resolver.getType(uri))
                    // A format the desktop program cannot read (HEIC from a camera, AVIF, ...) is saved as JPEG
                    val convert = extension !in IMAGE_EXTENSIONS
                    val id = "${++pickCounter}_${System.nanoTime()}"
                    val target = File(files.stagingDir, "pick_$id${if (convert) ".src" else extension}")
                    try {
                        resolver.openInputStream(uri)?.use { input -> target.outputStream().use { input.copyTo(it) } }
                            ?: throw IOException("cannot open")
                    } catch (error: IOException) {
                        removeFile(target)
                        unreadable.add(name)
                        continue
                    }
                    if (convert) {
                        val converted = File(files.stagingDir, "pick_$id.jpg")
                        val ok = ImageTools.convertToJpeg(target, converted)
                        removeFile(target)
                        if (ok) {
                            added.add(FormImage(converted, key))
                        } else {
                            removeFile(converted)
                            unreadable.add(name)
                        }
                    } else if (ImageTools.isValidImage(target)) {
                        added.add(FormImage(target, key))
                    } else {
                        removeFile(target)
                        unreadable.add(name)
                    }
                }
                Triple(added, unreadable, tooMany)
            },
            done = { result ->
                val (added, unreadable, tooMany) = result.getOrNull() ?: return@background
                if (form === activeForm()) form.images.addAll(added)
                val notes = ArrayList<String>()
                if (tooMany) notes.add(t("form.too_many", "max" to MAX_IMAGES))
                if (unreadable.isNotEmpty()) notes.add(t("form.invalid_images") + "\n- " + unreadable.joinToString("\n- "))
                if (notes.isNotEmpty()) info(t("form.images"), notes.joinToString("\n\n"))
            },
        )
    }

    fun saveForm(form: FormState) {
        if (busy) return
        val city = form.city.trim()
        val country = normalizeCountryCode(form.countryCode)
        val population = parsePopulation(form.population)
        val category = form.category
        val lastVisited = parseVisitDate(form.lastVisited)

        val errors = ArrayList<String>()
        if (city.isEmpty()) errors.add(t("error.city"))
        if (!Countries.isValid(country)) errors.add(t("error.country"))
        if (population == null) errors.add(t("error.population"))
        if (category !in VERDICTS) errors.add(t("error.verdict"))
        if (lastVisited == null) errors.add(t("error.last_visited"))
        if (errors.isNotEmpty()) {
            dialog = AppDialog.Info(t("error.input_title"), errors.joinToString("\n") { "\u2022 $it" })
            return
        }

        val duplicate = store.entries.any {
            it.id != form.entryId && it.city.trim().lowercase() == city.lowercase() && it.country == country
        }
        if (duplicate) {
            dialog = AppDialog.Confirm(
                t("msg.duplicate_title"), t("msg.duplicate_message", "city" to city, "country" to country), t("app.ok"),
            ) { storeForm(form, city, country, population!!, category, lastVisited!!) }
        } else {
            storeForm(form, city, country, population!!, category, lastVisited!!)
        }
    }

    private fun storeForm(form: FormState, city: String, country: String, population: Long, category: String, lastVisited: String) {
        val existing = store.getEntry(form.entryId)
        val entryId = form.entryId ?: newId()
        val sources = form.images.map { it.file }
        val ratings = RATING_KEYS.associateWith { form.ratings[it] ?: 0 }
        val review = form.review.trim()
        val shortReview = form.shortReview.trim()
        val quote = form.quote.trim()
        background(
            work = { store.finalizeImages(entryId, city, country, sources, form.oldImages) },
            done = { result ->
                val names = result.getOrNull()
                if (names == null) {
                    info(t("app.image_error_title"), t("app.image_error_msg", "error" to errorText(result.exceptionOrNull()!!)))
                    return@background
                }
                val stamp = nowIso()
                val entry = Entry(
                    id = entryId, city = city, country = country, ratings = ratings, population = population,
                    review = review, images = names, category = category, lastVisited = lastVisited,
                    shortReview = shortReview, quote = quote, created = existing?.created ?: stamp, modified = stamp,
                )
                val removedFromWishlist = store.putEntry(entry)
                persist()
                clearPicks()
                ImageCache.clear()
                changed()

                var message = t("status.saved", "city" to city)
                if (removedFromWishlist.isNotEmpty()) {
                    message += " " + t("status.wishlist_removed", "names" to removedFromWishlist.joinToString(", "))
                }
                if (form.entryId != null) {
                    editForm = null
                    if (stack.lastOrNull() is SubPage.Edit) stack.removeAt(stack.lastIndex)
                } else {
                    newForm = null
                    stack.clear()
                    tab = TopTab.OVERVIEW
                    stack.add(SubPage.Detail(entryId))
                }
                showStatus(message)
                suggestBackupOnce()
            },
        )
    }

    // --- Wishlist ---
    fun changeWishlistSort(mode: String) {
        wishlistSort = mode
        settings.set(SettingsStore.WISHLIST_SORT, mode)
    }

    /** Returns true if the name was added (the field can be cleared then). */
    fun addWishlistItem(raw: String): Boolean {
        val name = raw.trim()
        if (name.isEmpty()) return false
        val key = name.lowercase()
        if (store.entries.any { it.city.trim().lowercase() == key }) {
            info(t("wishlist.already_rated_title"), t("wishlist.already_rated_message", "name" to name))
            return false
        }
        if (store.wishlist.any { it.lowercase() == key }) {
            info(t("wishlist.already_listed_title"), t("wishlist.already_listed_message", "name" to name))
            return false
        }
        store.wishlist.add(name)
        persist()
        changed()
        return true
    }

    fun removeWishlistItem() {
        val name = wishlistSelected ?: return
        store.wishlist.remove(name)
        wishlistSelected = null
        persist()
        changed()
    }

    fun createEntryFromWishlist() {
        val name = wishlistSelected ?: return
        startNewEntry(name)
    }

    // --- Ranking ---
    fun moveRank(verdict: String, delta: Int) {
        val selected = rankingSelected[verdict] ?: return
        val ids = store.rankings.getValue(verdict)
        val index = ids.indexOf(selected)
        val target = index + delta
        if (index < 0 || target !in ids.indices) return
        val moved = ids[index]
        ids[index] = ids[target]
        ids[target] = moved
        persist()
        changed()
    }

    /** Moves a place while it is dragged. The order is saved when the drag ends ([finishRankDrag]). */
    fun reorderRank(verdict: String, from: Int, to: Int) {
        val ids = store.rankings.getValue(verdict)
        if (from !in ids.indices || to !in ids.indices || from == to) return
        ids.add(to, ids.removeAt(from))
        changed()
    }

    fun selectRank(verdict: String, id: String?) {
        if (id == null) rankingSelected.remove(verdict) else rankingSelected[verdict] = id
    }

    fun finishRankDrag() {
        persist()
        changed()
    }

    fun askRankPosition(verdict: String) {
        val selected = rankingSelected[verdict] ?: return
        val ids = store.rankings.getValue(verdict)
        val index = ids.indexOf(selected)
        val entry = store.getEntry(selected)
        if (index < 0 || ids.size < 2 || entry == null) return
        dialog = AppDialog.AskNumber(
            t("ranking.set_position_title"),
            t("ranking.set_position_prompt", "city" to entry.city, "count" to ids.size),
            index + 1, 1, ids.size,
        ) { position ->
            val list = store.rankings.getValue(verdict)
            val from = list.indexOf(selected)
            if (from >= 0) {
                list.add(position - 1, list.removeAt(from))
                persist()
                changed()
            }
        }
    }

    // --- Export & import of data ---
    fun startExportData(includeImages: Boolean) {
        val suffix = if (includeImages) "" else "_NoImages"
        fileRequest = FileRequest.ExportData(includeImages, "TravelLog_Export${suffix}_${todayIso()}.zip")
    }

    fun startExportImages() {
        if (store.imageCount() == 0) {
            info(t("export.images_title"), t("export.no_images"))
            return
        }
        fileRequest = FileRequest.ExportImages("TravelLog_Images_${todayIso()}.zip")
    }

    fun startImportData() { fileRequest = FileRequest.ImportData }

    fun startImportImages() { fileRequest = FileRequest.ImportImages }

    fun startImportFlags() { fileRequest = FileRequest.ImportFlags }

    fun startImportLanguage() { fileRequest = FileRequest.ImportLanguage }

    fun startExportLanguage() { fileRequest = FileRequest.ExportLanguage("languages.json") }

    fun chooseBackupFolder() { fileRequest = FileRequest.ChooseBackupFolder }

    /** The activity takes the request to open the right file dialog. */
    fun takeFileRequest(): FileRequest? {
        val request = fileRequest ?: return null
        fileRequest = null
        activeRequest = request
        return request
    }

    private fun displayName(uri: Uri): String {
        val resolver = getApplication<Application>().contentResolver
        try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0)
                    if (!name.isNullOrEmpty()) return name
                }
            }
        } catch (error: Exception) {
            // fall back to the last part of the address
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "file"
    }

    /** Result of a "create file" dialog (export, save image, language file). */
    fun onCreateResult(uri: Uri?) {
        val request = activeRequest
        activeRequest = null
        if (uri == null || request == null) return
        val resolver = getApplication<Application>().contentResolver
        when (request) {
            is FileRequest.ExportData -> background(
                work = { resolver.openOutputStream(uri, "wt")!!.use { store.exportArchive(it, request.includeImages) } },
                done = { result ->
                    result.exceptionOrNull()?.let {
                        info(t("app.export_failed_title"), t("app.export_failed_msg", "error" to errorText(it)))
                        return@background
                    }
                    val key = if (request.includeImages) "export.done_with_images" else "export.done_without_images"
                    info(t("export.done_title"), t(key, "count" to store.entries.size, "path" to displayName(uri)))
                },
            )
            is FileRequest.ExportImages -> background(
                work = { resolver.openOutputStream(uri, "wt")!!.use { store.exportImagesArchive(it) } },
                done = { result ->
                    val count = result.getOrNull()
                    if (count == null) {
                        info(t("app.export_failed_title"), t("app.export_failed_msg", "error" to errorText(result.exceptionOrNull()!!)))
                    } else {
                        info(t("export.done_title"), t("export.images_done", "count" to count, "path" to displayName(uri)))
                    }
                },
            )
            is FileRequest.SaveImage -> background(
                work = { resolver.openOutputStream(uri, "wt")!!.use { out -> request.file.inputStream().use { it.copyTo(out) } } },
                done = { result ->
                    val error = result.exceptionOrNull()
                    if (error != null) info(t("app.save_image_failed_title"), t("app.save_image_failed_msg", "error" to errorText(error)))
                    else info(t("gallery.saved_title"), t("gallery.saved_message", "path" to displayName(uri)))
                },
            )
            is FileRequest.ExportLanguage -> background(
                work = { resolver.openOutputStream(uri, "wt")!!.use { it.write(language.exportText().toByteArray(Charsets.UTF_8)) } },
                done = { result ->
                    val error = result.exceptionOrNull()
                    if (error != null) info(t("app.export_failed_title"), t("app.export_failed_msg", "error" to errorText(error)))
                    else info(t("menu.language"), t("app.language_export_done", "path" to displayName(uri)))
                },
            )
            else -> Unit
        }
    }

    /** Result of an "open file" dialog (import data, images, language file). */
    fun onOpenResult(uri: Uri?) {
        val request = activeRequest
        activeRequest = null
        if (uri == null || request == null) return
        when (request) {
            FileRequest.ImportData -> prepareDataImport(uri)
            FileRequest.ImportImages -> importImages(uri)
            FileRequest.ImportLanguage -> importLanguage(uri)
            else -> Unit
        }
    }

    /** Result of an "open several files" dialog (form pictures, flag icons). */
    fun onOpenManyResult(uris: List<Uri>) {
        val request = activeRequest
        activeRequest = null
        if (uris.isEmpty() || request == null) return
        when (request) {
            FileRequest.PickFormImages -> onFormImagesPicked(uris)
            FileRequest.ImportFlags -> importFlags(uris)
            else -> Unit
        }
    }

    private fun copyPickedToTemp(uri: Uri): File {
        val resolver = getApplication<Application>().contentResolver
        val input = resolver.openInputStream(uri) ?: throw IOException("The file could not be opened.")
        return input.use { store.copyToTemp(it, "import_") }
    }

    private fun prepareDataImport(uri: Uri) {
        background(
            work = {
                val temp = copyPickedToTemp(uri)
                try {
                    store.readArchiveEntries(temp)
                    temp
                } catch (error: Throwable) {
                    removeFile(temp)
                    throw error
                }
            },
            done = { result ->
                val temp = result.getOrNull()
                if (temp == null) {
                    info(t("app.import_failed_title"), t("app.import_failed_msg", "error" to errorText(result.exceptionOrNull()!!)))
                    return@background
                }
                dialog = AppDialog.Choice(
                    t("import.data_title"), t("import.mode_text"), listOf(t("import.merge"), t("import.replace")), 0, t("app.ok"),
                    onCancel = { removeFile(temp) },
                ) { index -> guardedAnyForm { runDataImport(temp, replace = index == 1) } }
            },
        )
    }

    private fun runDataImport(temp: File, replace: Boolean) {
        val hadEntries = store.entries.isNotEmpty()
        background(
            work = {
                if (replace && hadEntries) {
                    val safety = File(files.backupDir, "backup_before_import_${timestamp()}.zip")
                    try {
                        safety.outputStream().use { store.exportArchive(it) }
                    } catch (error: IOException) {
                        throw SafetyBackupException(error)
                    }
                    pruneSafetyBackups()
                }
                try {
                    store.importArchive(temp, replace)
                } finally {
                    removeFile(temp)
                }
            },
            done = { result ->
                val counts = result.getOrNull()
                if (counts == null) {
                    val error = result.exceptionOrNull()!!
                    if (error is SafetyBackupException) {
                        info(t("app.backup_failed_title"), t("app.safety_backup_failed_msg", "error" to errorText(error.cause ?: error)))
                    } else {
                        info(t("app.import_failed_title"), t("app.import_failed_msg", "error" to errorText(error)))
                    }
                    // the data may have been changed before the problem: show what is stored now
                    changed()
                    return@background
                }
                ImageCache.clear()
                store.refreshFlagIndex()
                flagRevision++
                resetNavigation()
                changed()
                val parts = ArrayList<String>()
                parts.add(t("import.entries_done", "count" to counts.added))
                if (counts.skipped > 0) parts.add(t("import.entries_skipped", "count" to counts.skipped))
                if (replace) parts.add(t("import.backup_note"))
                val message = parts.joinToString(" ")
                info(t("import.done_title"), message)
                showStatus(message)
            },
        )
    }

    private class SafetyBackupException(cause: Throwable) : Exception(cause)

    /** Keeps the newest few safety copies made before a "Replace" import. */
    private fun pruneSafetyBackups() {
        val copies = files.backupDir.listFiles { file -> file.name.startsWith("backup_before_import_") }
            ?.sortedByDescending { it.name } ?: return
        copies.drop(3).forEach { removeFile(it) }
    }

    private fun importImages(uri: Uri) {
        background(
            work = {
                val temp = copyPickedToTemp(uri)
                try {
                    store.importImagesArchive(temp)
                } finally {
                    removeFile(temp)
                }
            },
            done = { result ->
                val counts = result.getOrNull()
                if (counts == null) {
                    info(t("app.import_failed_title"), t("app.import_failed_msg", "error" to errorText(result.exceptionOrNull()!!)))
                    return@background
                }
                ImageCache.clear()
                changed()
                val parts = ArrayList<String>()
                parts.add(t("import.images_done", "count" to counts.imported))
                if (counts.unmatched > 0) parts.add(t("import.images_unmatched", "count" to counts.unmatched))
                if (counts.alreadyPresent > 0) parts.add(t("import.images_present", "count" to counts.alreadyPresent))
                val message = parts.joinToString(" ")
                info(t("import.done_title"), message)
                showStatus(message)
            },
        )
    }

    // --- Flag icons ---
    fun showIconRequirements() {
        info(
            t("icons.requirements_title"),
            t("app.icons_requirements_text", "width" to com.simpleandroid.travellogcompanion.data.FLAG_STORE_WIDTH, "height" to com.simpleandroid.travellogcompanion.data.FLAG_STORE_HEIGHT),
        )
    }

    private fun importFlags(uris: List<Uri>) {
        val resolver = getApplication<Application>().contentResolver
        background(
            work = {
                val sources = ArrayList<FlagSource>()
                val unreadable = ArrayList<String>()
                for (uri in uris) {
                    val name = displayName(uri)
                    val temp = File(files.stagingDir, "flag_${++pickCounter}_${System.nanoTime()}${extensionOf(name)}")
                    try {
                        resolver.openInputStream(uri)?.use { input -> temp.outputStream().use { input.copyTo(it) } }
                            ?: throw IOException("cannot open")
                        sources.add(FlagSource(name, temp))
                    } catch (error: IOException) {
                        removeFile(temp)
                        unreadable.add(name)
                    }
                }
                try {
                    store.importFlagIcons(sources, AndroidFlagCodec()) to unreadable
                } finally {
                    sources.forEach { removeFile(it.file) }
                }
            },
            done = { result ->
                val pair = result.getOrNull()
                if (pair == null) {
                    info(t("icons.title"), errorText(result.exceptionOrNull()!!))
                    return@background
                }
                val (outcome, unreadable) = pair
                ImageCache.clear()
                flagRevision++
                changed()
                val lines = ArrayList<String>()
                if (outcome.imported.isNotEmpty()) {
                    lines.add(t("icons.imported", "count" to outcome.imported.size, "codes" to outcome.imported.joinToString(", ")))
                }
                val rejected = outcome.rejected.map { rejection ->
                    when (rejection.problem) {
                        FlagProblem.NAME -> t("app.flag_err_name", "name" to rejection.name)
                        FlagProblem.FORMAT -> t("app.flag_err_format", "name" to rejection.name)
                        FlagProblem.RATIO -> t("app.flag_err_ratio", "name" to rejection.name, "width" to rejection.width, "height" to rejection.height)
                        FlagProblem.READ -> t("app.flag_err_read", "name" to rejection.name, "error" to if (rejection.detail.isEmpty()) "" else " (${rejection.detail})")
                    }
                } + unreadable.map { t("app.flag_err_read", "name" to it, "error" to "") }
                if (rejected.isNotEmpty()) lines.add(t("icons.rejected") + "\n- " + rejected.joinToString("\n- "))
                info(t("icons.title"), lines.joinToString("\n\n"))
            },
        )
    }

    // --- Language files ---
    private fun importLanguage(uri: Uri) {
        val resolver = getApplication<Application>().contentResolver
        background(
            work = {
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException("The file could not be opened.")
                if (bytes.size > MAX_LANGUAGE_FILE_BYTES) throw IOException("The file is too large for a language file.")
                String(bytes, Charsets.UTF_8)
            },
            done = { result ->
                val text = result.getOrNull()
                if (text == null) {
                    info(t("app.import_failed_title"), t("app.import_failed_msg", "error" to errorText(result.exceptionOrNull()!!)))
                    return@background
                }
                val check = language.check(text)
                val changedNames = language.addLanguages(check)
                try {
                    val content = language.userFileText()
                    if (content == null) files.languageFile.delete() else {
                        val temp = File(files.languageFile.path + ".tmp")
                        temp.writeText(content, Charsets.UTF_8)
                        moveReplacing(temp, files.languageFile)
                    }
                } catch (error: IOException) {
                    info(t("app.save_error_title"), t("app.save_error_msg", "error" to errorText(error)))
                }
                applyStoredLanguage()
                if (check.issues.isNotEmpty()) show(languageIssuesDialog(check.issues))
                if (changedNames.isNotEmpty()) {
                    info(t("menu.language"), t("app.language_import_done", "names" to changedNames.joinToString(", ")))
                } else if (check.issues.isEmpty()) {
                    info(t("menu.language"), t("app.language_import_none"))
                }
            },
        )
    }

    // --- Backup of the data ---
    /** Said once, after the first saved entry: the data lives only on this phone. */
    private fun suggestBackupOnce() {
        if (dialog != null || backup.enabled || settings.getBoolean(SettingsStore.BACKUP_PROMPT_SHOWN)) return
        settings.set(SettingsStore.BACKUP_PROMPT_SHOWN, true)
        dialog = AppDialog.Confirm(t("app.protect_title"), t("app.protect_text"), t("app.protect_choose")) {
            fileRequest = FileRequest.ChooseBackupFolder
        }
    }

    /** Called when the app is left: saves a backup copy if a folder is set up and the data changed. */
    fun backupIfNeeded() {
        if (backup.enabled) runBackup(force = false, showResult = false)
    }

    fun onBackupFolder(uri: Uri?) {
        activeRequest = null
        if (uri == null) return
        val resolver = getApplication<Application>().contentResolver
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            resolver.takePersistableUriPermission(uri, flags)
        } catch (error: SecurityException) {
            info(t("app.backup_folder_title"), t("app.backup_folder_denied"))
            return
        }
        val previous = backup.folder
        if (previous.isNotEmpty() && previous != uri.toString()) {
            try {
                resolver.releasePersistableUriPermission(Uri.parse(previous), flags)
            } catch (error: Exception) {
                // the old folder is not used any more anyway
            }
        }
        settings.set(SettingsStore.BACKUP_FOLDER, uri.toString())
        settings.set(SettingsStore.BACKUP_ENABLED, true)
        changed()
        runBackup(force = true, showResult = true, justSetUp = true)
    }

    fun setBackupEnabled(value: Boolean) {
        settings.set(SettingsStore.BACKUP_ENABLED, value)
        changed()
        if (value) runBackup(force = false, showResult = false)
    }

    fun backupNow() {
        if (!backup.hasFolder) fileRequest = FileRequest.ChooseBackupFolder else runBackup(force = true, showResult = true)
    }

    /** One line for the settings page. */
    fun backupStatusText(): String = when {
        backup.lastError.isNotEmpty() -> t("app.backup_status_failed", "error" to backup.lastError)
        backup.lastBackup.isNotEmpty() -> t("app.backup_status_last", "time" to backup.lastBackup)
        backup.hasFolder -> t("app.backup_status_none")
        else -> t("app.backup_status_nofolder")
    }

    private fun runBackup(force: Boolean, showResult: Boolean, justSetUp: Boolean = false) {
        val folderUri = backup.folder
        if (folderUri.isEmpty() || !backupRunning.compareAndSet(false, true)) return
        val resolver = getApplication<Application>().contentResolver
        thread(name = "travellog-backup") {
            val outcome = try {
                backup.run(SafBackupFolder(resolver, Uri.parse(folderUri)), force)
            } catch (error: Exception) {
                val message = error.message ?: error.javaClass.simpleName
                settings.set(SettingsStore.BACKUP_ERROR, message)
                BackupOutcome(BackupResult.FAILED, message)
            }
            backupRunning.set(false)
            mainHandler.post {
                changed()
                if (showResult) show(backupResultDialog(outcome, justSetUp))
            }
        }
    }

    private fun backupResultDialog(outcome: BackupOutcome, justSetUp: Boolean): AppDialog {
        val folder = SafBackupFolder.describe(backup.folder)
        return when (outcome.result) {
            BackupResult.BACKED_UP -> AppDialog.Info(
                t(if (justSetUp) "app.backup_folder_set_title" else "app.backup_saved_title"),
                t("app.backup_saved_text", "file" to (outcome.fileName ?: ""), "folder" to folder) +
                    if (justSetUp) "\n\n" + t("app.backup_auto_note") else "",
            )
            BackupResult.NOTHING_TO_BACK_UP -> AppDialog.Info(
                t(if (justSetUp) "app.backup_folder_set_title" else "app.backup_nothing_title"),
                if (justSetUp) t("app.backup_nothing_set_text", "folder" to folder) else t("app.backup_nothing_text"),
            )
            BackupResult.UNCHANGED -> AppDialog.Info(t("app.backup_title"), t("app.backup_unchanged"))
            BackupResult.FAILED -> AppDialog.Info(t("app.backup_failed_title"), t("app.backup_failed_text", "error" to outcome.message))
        }
    }

    companion object {
        val COLUMN_CHOICES = listOf(1, 2, 3)
        private const val MAX_LANGUAGE_FILE_BYTES = 2 * 1024 * 1024
    }
}
