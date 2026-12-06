package com.simpleandroid.travellogcompanion.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

enum class ArchiveProblem { NO_DATA_FILE, BAD_STRUCTURE, NO_IMAGES }

/** A problem with the content of an archive (a damaged ZIP file throws the ZIP library's own exception). */
class ArchiveException(val problem: ArchiveProblem) : Exception(problem.name)

/** Why a data file could not be read: [error] is the reason, [copyName] the name of the kept copy ("" if none). */
class LoadWarning(val error: String, val copyName: String)

enum class FlagProblem { NAME, FORMAT, RATIO, READ }

class FlagRejection(val name: String, val problem: FlagProblem, val width: Int = 0, val height: Int = 0, val detail: String = "")

class FlagImportResult(val imported: List<String>, val rejected: List<FlagRejection>)

/** A picked flag file: its original [name] (which decides the country code) and a readable copy. */
class FlagSource(val name: String, val file: File)

/** Image work that needs Android; the data layer only describes what it needs. */
interface FlagCodec {
    /** Width and height of the image, or null if it cannot be read. */
    fun size(file: File): Pair<Int, Int>?

    /** Writes [source] scaled to the given size as a PNG file. */
    fun writeScaledPng(source: File, target: File, width: Int, height: Int)
}

class ImportCounts(val added: Int, val skipped: Int)

class ImageImportCounts(val imported: Int, val unmatched: Int, val alreadyPresent: Int)

/** Everything the program stores: entries, wishlist and rankings, plus the picture and flag files. */
class TravelStore(val files: AppFiles) {
    val entries = ArrayList<Entry>()
    val wishlist = ArrayList<String>()
    val rankings: MutableMap<String, MutableList<String>> =
        LinkedHashMap<String, MutableList<String>>().also { map -> VERDICTS.forEach { map[it] = ArrayList() } }
    var loadWarning: LoadWarning? = null
        private set

    private var flagIndex: Map<String, File> = emptyMap()

    init {
        loadData()
        refreshFlagIndex()
    }

    // --- Loading ---
    private fun loadData() {
        if (!files.dataFile.exists()) return
        val (payload, warning) = loadJson(files.dataFile, null, files)
        if (warning != null) {
            val lines = warning.lines()
            loadWarning = LoadWarning(lines.getOrElse(1) { "" }, lines.getOrElse(2) { "" })
            return
        }
        if (payload !is Map<*, *>) {
            val copyName = "${files.dataFile.name}.corrupt-${timestamp()}"
            val kept = try {
                files.dataFile.copyTo(File(files.backupDir, copyName), overwrite = true)
                copyName
            } catch (error: IOException) {
                ""
            }
            loadWarning = LoadWarning("unexpected file structure", kept)
            return
        }
        applyPayload(payload)
    }

    @Synchronized
    fun applyPayload(payload: Map<*, *>) {
        val loaded = ArrayList<Entry>()
        val seen = HashSet<String>()
        for (raw in payload["entries"] as? List<*> ?: emptyList<Any?>()) {
            val entry = normalizeEntry(raw)
            if (entry != null && seen.add(entry.id)) loaded.add(entry)
        }
        entries.clear()
        entries.addAll(loaded)
        wishlist.clear()
        wishlist.addAll(cleanWishlist(payload["wishlist"]))
        replaceRankings(readRankings(payload["rankings"]))
        syncRankings()
        purgeWishlist()
    }

    private fun replaceRankings(source: Map<String, List<String>>) {
        for (verdict in VERDICTS) {
            rankings.getValue(verdict).apply {
                clear()
                addAll(source[verdict] ?: emptyList())
            }
        }
    }

    private fun readRankings(raw: Any?): Map<String, List<String>> {
        val result = LinkedHashMap<String, List<String>>()
        for (verdict in VERDICTS) result[verdict] = emptyList()
        if (raw is Map<*, *>) {
            for (verdict in VERDICTS) {
                val list = raw[verdict]
                if (list is List<*>) result[verdict] = list.map { pyStr(it) }
            }
        }
        return result
    }

    // --- Saving ---
    fun toPayload(): Map<String, Any?> = linkedMapOf(
        "version" to DATA_VERSION,
        "entries" to entries.map { it.toJson() },
        "wishlist" to wishlist.toList(),
        "rankings" to VERDICTS.associateWith { rankings.getValue(it).toList() },
    )

    /** Throws an IOException if the file cannot be written. */
    @Synchronized
    fun save() {
        saveJson(files.dataFile, toPayload())
    }

    // --- Entries ---
    fun getEntry(id: String?): Entry? = if (id == null) null else entries.firstOrNull { it.id == id }

    /**
     * Adds or replaces an entry in memory. Returns the wishlist names that were removed because the place
     * is rated now. The caller saves with [save].
     */
    @Synchronized
    fun putEntry(entry: Entry): List<String> {
        val index = entries.indexOfFirst { it.id == entry.id }
        if (index >= 0) entries[index] = entry else entries.add(entry)
        syncRankings()
        return purgeWishlist()
    }

    /** Removes an entry and its pictures from memory and disk. The caller saves with [save]. */
    @Synchronized
    fun removeEntry(id: String) {
        val entry = getEntry(id) ?: return
        for (name in entry.images) removeFile(File(files.imagesDir, name))
        entries.removeAll { it.id == id }
        syncRankings()
    }

    @Synchronized
    fun syncRankings() {
        val categoryById = entries.associate { it.id to it.category }
        for (verdict in VERDICTS) {
            val kept = ArrayList<String>()
            for (id in rankings.getValue(verdict)) {
                if (categoryById[id] == verdict && id !in kept) kept.add(id)
            }
            val missing = entries.sortedBy { it.created }
                .filter { it.category == verdict && it.id !in kept }
                .map { it.id }
            rankings[verdict] = ArrayList(kept + missing)
        }
    }

    /** Removes wishlist places that are rated now. Returns the removed names. */
    @Synchronized
    fun purgeWishlist(): List<String> {
        val rated = entries.map { it.city.trim().lowercase() }.toSet()
        val removed = wishlist.filter { it.trim().lowercase() in rated }
        wishlist.removeAll { it.trim().lowercase() in rated }
        return removed
    }

    // --- Image files ---
    fun imageFile(name: String) = File(files.imagesDir, name)

    /**
     * Stores the pictures of an entry. Naming scheme: `<city-slug>_<country>_<entry-id>_<n><ext>`,
     * for example `kyoto_JP_3fa91c2b_1.jpg`. Returns the new file names.
     */
    @Synchronized
    fun finalizeImages(entryId: String, city: String, country: String, sources: List<File>, oldNames: List<String>): List<String> {
        val prefix = "${slugify(city)}_${country}_$entryId"
        val temps = ArrayList<File>()
        try {
            sources.forEachIndexed { position, source ->
                var extension = extensionOf(source.name).ifEmpty { ".jpg" }
                if (extension == ".jpeg") extension = ".jpg"
                val temp = File(files.imagesDir, "__tmp_${entryId}_${position + 1}$extension")
                source.copyTo(temp, overwrite = true)
                temps.add(temp)
            }
        } catch (error: IOException) {
            temps.forEach { removeFile(it) }
            throw error
        }

        for (name in oldNames) removeFile(File(files.imagesDir, name))

        val finalNames = ArrayList<String>()
        temps.forEachIndexed { position, temp ->
            val name = "${prefix}_${position + 1}${extensionOf(temp.name)}"
            moveReplacing(temp, File(files.imagesDir, name))
            finalNames.add(name)
        }
        return finalNames
    }

    fun imageCount(): Int = entries.sumOf { existingImageFiles(it, files.imagesDir).size }

    private fun removeUnreferencedImages() {
        val referenced = entries.flatMap { it.images }.toSet()
        files.imagesDir.listFiles()?.forEach { if (it.name !in referenced) removeFile(it) }
    }

    // --- Flag icons ---
    fun refreshFlagIndex() {
        val index = HashMap<String, File>()
        files.flagsDir.listFiles()?.sortedBy { it.name }?.forEach { file ->
            if (file.isFile && extensionOf(file.name) in FLAG_EXTENSIONS) index[stemOf(file.name).uppercase()] = file
        }
        flagIndex = index
    }

    fun flagFile(code: String): File? = flagIndex[code.uppercase()]

    /** Checks and stores picked flag icons as 3:2 PNG files named after the country code. */
    @Synchronized
    fun importFlagIcons(sources: List<FlagSource>, codec: FlagCodec): FlagImportResult {
        val imported = ArrayList<String>()
        val rejected = ArrayList<FlagRejection>()
        for (source in sources) {
            val name = source.name
            val stem = stemOf(name)
            val extension = extensionOf(name)
            if (!(stem.isNotEmpty() && stem.all { it.isLetter() } && Countries.isValid(stem.uppercase()))) {
                rejected.add(FlagRejection(name, FlagProblem.NAME))
                continue
            }
            if (extension !in FLAG_EXTENSIONS) {
                rejected.add(FlagRejection(name, FlagProblem.FORMAT))
                continue
            }
            try {
                val (width, height) = codec.size(source.file)
                    ?: throw IOException("not a readable image")
                val ratio = if (height != 0) width.toDouble() / height else 0.0
                if (Math.abs(ratio - FLAG_RATIO) / FLAG_RATIO > FLAG_RATIO_TOLERANCE) {
                    rejected.add(FlagRejection(name, FlagProblem.RATIO, width, height))
                    continue
                }
                val code = stem.uppercase()
                val target = File(files.flagsDir, "$code.png")
                val temp = File(files.flagsDir, "__tmp_$code.png")
                codec.writeScaledPng(source.file, temp, FLAG_STORE_WIDTH, FLAG_STORE_HEIGHT)
                files.flagsDir.listFiles()?.forEach {
                    if (stemOf(it.name).uppercase() == code && it != temp) removeFile(it)
                }
                moveReplacing(temp, target)
                imported.add(code)
            } catch (error: Exception) {
                if (error !is IOException && error !is IllegalArgumentException && error !is IllegalStateException) throw error
                rejected.add(FlagRejection(name, FlagProblem.READ, detail = error.message ?: error.javaClass.simpleName))
            }
        }
        refreshFlagIndex()
        return FlagImportResult(imported, rejected)
    }

    // --- Export ---
    private fun writeImagesToArchive(archive: ZipOutputStream): Int {
        var count = 0
        val written = HashSet<String>() // a ZIP archive cannot hold the same name twice
        for (entry in entries) {
            for (name in entry.images) {
                val file = File(files.imagesDir, name)
                if (file.isFile && written.add(name)) {
                    addFile(archive, "images/$name", file)
                    count++
                }
            }
        }
        return count
    }

    private fun addFile(archive: ZipOutputStream, name: String, file: File) {
        archive.putNextEntry(ZipEntry(name))
        file.inputStream().use { it.copyTo(archive) }
        archive.closeEntry()
    }

    private fun writeData(archive: ZipOutputStream) {
        archive.putNextEntry(ZipEntry(ARCHIVE_DATA_NAME))
        archive.write(Json.stringify(toPayload(), 2).toByteArray(Charsets.UTF_8))
        archive.closeEntry()
    }

    /** Data file, the pictures (optional) and all flag icons in one ZIP archive. */
    @Synchronized
    fun exportArchive(target: OutputStream, includeImages: Boolean = true) {
        val archive = ZipOutputStream(target)
        archive.setLevel(Deflater.DEFAULT_COMPRESSION)
        writeData(archive)
        if (includeImages) writeImagesToArchive(archive)
        files.flagsDir.listFiles()?.sortedBy { it.name }?.forEach { file ->
            if (file.isFile && extensionOf(file.name) in FLAG_EXTENSIONS) addFile(archive, "flags/${file.name}", file)
        }
        archive.finish()
        archive.flush()
    }

    /** Returns the number of pictures written. */
    @Synchronized
    fun exportImagesArchive(target: OutputStream): Int {
        val archive = ZipOutputStream(target)
        archive.setLevel(9)
        val count = writeImagesToArchive(archive)
        archive.finish()
        archive.flush()
        return count
    }

    /** The backup file: only the data (entries, wishlist, rankings), no pictures and no flag icons. */
    @Synchronized
    fun dataOnlyArchive(): ByteArray {
        val bytes = ByteArrayOutputStream()
        val archive = ZipOutputStream(bytes)
        writeData(archive)
        archive.finish()
        archive.flush()
        return bytes.toByteArray()
    }

    // --- Import ---
    private fun extractMember(archive: ZipFile, member: String, folder: File, overwrite: Boolean): Boolean {
        val base = baseName(member)
        if (base.isEmpty() || extensionOf(base) !in IMAGE_EXTENSIONS) return false
        val target = File(folder, base)
        if (target.exists() && !overwrite) return true
        return try {
            val entry = archive.getEntry(member) ?: return false
            archive.getInputStream(entry).use { input -> target.outputStream().use { input.copyTo(it) } }
            true
        } catch (error: IOException) {
            false
        }
    }

    /** What a data archive would add, without changing anything (used to check the file before importing). */
    fun readArchiveEntries(source: File): List<Entry> {
        ZipFile(source).use { archive ->
            val payload = readPayload(archive)
            val imported = ArrayList<Entry>()
            val seen = HashSet<String>()
            for (raw in payload["entries"] as? List<*> ?: emptyList<Any?>()) {
                val entry = normalizeEntry(raw)
                if (entry != null && seen.add(entry.id)) imported.add(entry)
            }
            return imported
        }
    }

    private fun readPayload(archive: ZipFile): Map<*, *> {
        val member = archive.getEntry(ARCHIVE_DATA_NAME) ?: throw ArchiveException(ArchiveProblem.NO_DATA_FILE)
        val text = archive.getInputStream(member).use { String(it.readBytes(), Charsets.UTF_8) }
        val payload = Json.parse(text)
        if (payload !is Map<*, *>) throw ArchiveException(ArchiveProblem.BAD_STRUCTURE)
        return payload
    }

    @Synchronized
    fun importArchive(source: File, replace: Boolean): ImportCounts {
        var added = 0
        var skipped = 0
        ZipFile(source).use { archive ->
            val names = archive.entries().asSequence().map { it.name }.toSet()
            val payload = readPayload(archive)

            val imported = ArrayList<Entry>()
            val seen = HashSet<String>()
            for (raw in payload["entries"] as? List<*> ?: emptyList<Any?>()) {
                val entry = normalizeEntry(raw)
                if (entry != null && seen.add(entry.id)) imported.add(entry)
            }

            if (replace) {
                entries.clear()
                wishlist.clear()
                replaceRankings(readRankings(payload["rankings"]))
            }

            val existingIds = entries.map { it.id }.toMutableSet()
            for (entry in imported) {
                if (entry.id in existingIds) {
                    skipped++
                    continue
                }
                // Image names stay on the entry even if the archive has no images; they can be added later
                for (name in entry.images) {
                    val member = "images/$name"
                    if (member in names) extractMember(archive, member, files.imagesDir, overwrite = replace)
                }
                entries.add(entry)
                added++
            }

            for (member in names) {
                if (member.startsWith("flags/") && !member.endsWith("/") && extensionOf(member) in FLAG_EXTENSIONS) {
                    extractMember(archive, member, files.flagsDir, overwrite = replace)
                }
            }
            if (replace) removeUnreferencedImages()
            val merged = cleanWishlist(wishlist + cleanWishlist(payload["wishlist"]))
            wishlist.clear()
            wishlist.addAll(merged)
        }
        syncRankings()
        purgeWishlist()
        save()
        refreshFlagIndex()
        return ImportCounts(added, skipped)
    }

    /** Imports pictures from an images archive, but only those that belong to an existing entry. */
    @Synchronized
    fun importImagesArchive(source: File): ImageImportCounts {
        val referenced = entries.flatMap { it.images }.toSet()
        var imported = 0
        var unmatched = 0
        var alreadyPresent = 0
        ZipFile(source).use { archive ->
            val members = archive.entries().asSequence().map { it.name }
                .filter { it.startsWith("images/") && !it.endsWith("/") }.toList()
            if (members.isEmpty()) throw ArchiveException(ArchiveProblem.NO_IMAGES)
            for (member in members) {
                val name = baseName(member)
                if (name !in referenced) {
                    unmatched++
                } else if (File(files.imagesDir, name).exists()) {
                    alreadyPresent++
                } else if (extractMember(archive, member, files.imagesDir, overwrite = false)) {
                    imported++
                } else {
                    unmatched++
                }
            }
        }
        return ImageImportCounts(imported, unmatched, alreadyPresent)
    }

    /** Copies a stream to a temporary file so a ZIP archive can be opened from a content URI. */
    fun copyToTemp(input: InputStream, prefix: String): File {
        val temp = File.createTempFile(prefix, ".tmp", files.stagingDir)
        try {
            temp.outputStream().use { input.copyTo(it) }
        } catch (error: IOException) {
            removeFile(temp)
            throw error
        }
        return temp
    }
}
