package com.simpleandroid.travellogcompanion.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.time.LocalDateTime
import java.util.Locale
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests of the data layer. They run on the JVM with `./gradlew test` (the working directory is the `app` folder).
 * The logic was also compared with the desktop program SP_TravelLog_Companion.py on a large set of inputs.
 */
class DataLayerTest {
    private fun asset(name: String): String {
        val candidates = listOf("src/main/assets/$name", "app/src/main/assets/$name")
        val file = candidates.map { File(it) }.first { it.exists() }
        return file.readText(Charsets.UTF_8)
    }

    private fun languages() = LanguageManager(asset("languages.json"), asset("languages_android.json"))

    private fun newStore(): TravelStore = TravelStore(AppFiles(Files.createTempDirectory("travellog").toFile()))

    private fun entry(id: String, city: String, country: String = "DE", category: String = "Good", created: String = "2025-01-01T10:00:00", population: Long = 0, lastVisited: String = "", fun_: Int = 5) =
        Entry(
            id, city, country, RATING_KEYS.associateWith { if (it == "fun_factor") fun_ else 5 }, population, "", emptyList(),
            category, lastVisited, "", "", created, created,
        )

    // --- Reading loosely typed data ---
    @Test
    fun entriesAreNormalisedLikeTheDesktopProgram() {
        val raw = mapOf(
            "id" to "a1", "city" to "  Kyoto ", "country" to "jp", "population" to "1_000", "category" to "good",
            "ratings" to mapOf("fun_factor" to 99, "hospitality" to -4, "city_climate" to "7", "art_culture" to "x"),
            "images" to listOf("a/b/c.jpg", "", 5, "d.png"), "last_visited" to "2024-5-7", "quote" to "q".repeat(300),
        )
        val e = normalizeEntry(raw)!!
        assertEquals("Kyoto", e.city)
        assertEquals("JP", e.country)
        assertEquals(1000L, e.population)
        assertEquals("OK", e.category) // not one of Good/OK/Bad
        assertEquals(10, e.ratings["fun_factor"])
        assertEquals(0, e.ratings["hospitality"])
        assertEquals(7, e.ratings["city_climate"])
        assertEquals(0, e.ratings["art_culture"])
        assertEquals(listOf("c.jpg", "d.png"), e.images)
        assertEquals("2024-05-07", e.lastVisited)
        assertEquals(QUOTE_MAX_LENGTH, e.quote.length)
        assertNull(normalizeEntry(mapOf("city" to "  ")))
        assertNull(normalizeEntry("text"))
        assertEquals("None", normalizeEntry(mapOf("city" to null, "review" to null))?.city ?: "None")
    }

    @Test
    fun datesAndPopulations() {
        assertEquals("2024-05-07", parseVisitDate("2024-5-7"))
        assertEquals("2024-05", parseVisitDate(" 2024-05 "))
        assertEquals("2024", parseVisitDate("2024"))
        assertEquals("", parseVisitDate("  "))
        assertNull(parseVisitDate("2024-02-30"))
        assertNull(parseVisitDate("2024/03/01"))
        assertEquals(1460000L, parsePopulation("1.460.000"))
        assertEquals(1460000L, parsePopulation("1 460 000"))
        assertNull(parsePopulation("0"))
        assertNull(parsePopulation("12a"))
        assertEquals("1,460,000", formatPopulation(1460000, "unknown"))
        assertEquals("unknown", formatPopulation(0, "unknown"))
        assertEquals("kyoto", slugify("Kyoto"))
        assertEquals("sao-paulo", slugify("S\u00e3o Paulo"))
        assertEquals("place", slugify("!!!"))
    }

    @Test
    fun countries() {
        assertEquals("Germany", Countries.nameOf("DE"))
        assertEquals("DE", Countries.resolveName("germany"))
        assertEquals("US", Countries.resolveName("USA"))
        assertEquals("DE", Countries.search("ger").first().first)
        assertTrue(Countries.isValid("JP"))
        assertFalse(Countries.isValid("ZZ"))
    }

    // --- Languages ---
    @Test
    fun systemLanguageAndFallback() {
        val manager = languages()
        assertEquals("Deutsch", manager.matchSystem(listOf(Locale.GERMANY)))
        assertEquals("English", manager.matchSystem(listOf(Locale.FRANCE, Locale.US)))
        assertNull(manager.matchSystem(listOf(Locale.FRANCE)))
        manager.setLanguage("Deutsch")
        assertTrue(manager.translate("nav.overview") != "nav.overview")
        assertEquals("OK", manager.translate("app.ok"))
        manager.setLanguage("Klingon") // unknown: English
        assertEquals("English", manager.current)
    }

    @Test
    fun languageFilesAreChecked() {
        val manager = languages()
        val check = manager.check("""{"Fran\u00e7ais": {"nav.overview": "Aper\u00e7u", "overview.showing": "{shown} sur {total}", "nav.profile": "Profil {x}", "nope": "x", "app.ok": 5}}""")
        assertEquals(1, check.languages.size)
        assertEquals(setOf("nav.overview", "overview.showing"), check.languages.getValue("Fran\u00e7ais").keys)
        assertEquals(3, check.issues.size) // placeholder, unknown key, not text
        val broken = manager.check("{\n \"A\": {\n \"nav.overview\": \"x\",\n }\n}")
        assertTrue(broken.issues.single().startsWith("Line 4"))

        val changed = manager.addLanguages(check)
        assertEquals(listOf("Fran\u00e7ais"), changed)
        assertEquals(listOf("English", "Deutsch", "Fran\u00e7ais"), manager.names())
        manager.setLanguage("Fran\u00e7ais")
        assertEquals("Aper\u00e7u", manager.translate("nav.overview"))
        assertEquals("1 sur 5", manager.translate("overview.showing", mapOf("shown" to 1, "total" to 5)))
        assertEquals(manager.defaults["nav.profile"], manager.translate("nav.profile")) // missing: English
        // the stored file reloads to the same state
        val reloaded = languages()
        assertTrue(reloaded.loadUserFile(manager.userFileText()).isEmpty())
        assertEquals(listOf("English", "Deutsch", "Fran\u00e7ais"), reloaded.names())
        // the export holds every key of every language
        val export = Json.parse(manager.exportText()) as Map<*, *>
        assertEquals(manager.defaults.size, (export["Deutsch"] as Map<*, *>).size)
    }

    // --- Saving and the archive ---
    @Test
    fun dataFileRoundTripKeepsTheDesktopFormat() {
        val store = newStore()
        store.putEntry(entry("a1", "K\u00f6ln", "DE", "Good", population = 1000000, lastVisited = "2024-05"))
        store.wishlist.add("Rome")
        store.save()
        val text = store.files.dataFile.readText(Charsets.UTF_8)
        assertTrue(text.contains("\"city\": \"K\u00f6ln\"")) // no \\u escapes
        assertTrue(text.startsWith("{\n  \"version\": 1,\n  \"entries\": ["))
        val again = TravelStore(store.files)
        assertEquals(listOf("a1"), again.entries.map { it.id })
        assertEquals(listOf("Rome"), again.wishlist)
        assertEquals(listOf("a1"), again.rankings["Good"])
    }

    @Test
    fun damagedDataFileIsKeptAndReported() {
        val files = AppFiles(Files.createTempDirectory("travellog").toFile())
        files.dataFile.writeText("{ nope")
        val store = TravelStore(files)
        assertNotNull(store.loadWarning)
        assertTrue(files.backupDir.listFiles()!!.any { it.name.contains(".corrupt-") })
        assertTrue(store.entries.isEmpty())
    }

    @Test
    fun picturesGetStableNamesAndOldOnesDisappear() {
        val store = newStore()
        val source = File(store.files.stagingDir, "pick_1.jpeg").also { it.writeText("x") }
        val old = File(store.files.imagesDir, "old.jpg").also { it.writeText("old") }
        val names = store.finalizeImages("id1", "Z\u00fcrich", "CH", listOf(source), listOf("old.jpg"))
        assertEquals(listOf("zurich_CH_id1_1.jpg"), names)
        assertTrue(File(store.files.imagesDir, names[0]).isFile)
        assertFalse(old.exists())
    }

    @Test
    fun archiveRoundTripAndDataOnlyBackup() {
        val store = newStore()
        val pic = File(store.files.imagesDir, "a.jpg").also { it.writeText("x") }
        store.putEntry(entry("a1", "A").copy(images = listOf("a.jpg")))
        store.putEntry(entry("a2", "B", category = "Bad"))
        store.wishlist.add("Rome")
        File(store.files.flagsDir, "DE.png").writeText("flag")
        store.refreshFlagIndex()

        val bytes = ByteArrayOutputStream().also { store.exportArchive(it, true) }.toByteArray()
        val zip = File(store.files.stagingDir, "all.zip").also { it.writeBytes(bytes) }
        ZipFile(zip).use { assertEquals(setOf("travel_log_data.json", "images/a.jpg", "flags/DE.png"), it.entries().toList().map { e -> e.name }.toSet()) }

        val noImages = ByteArrayOutputStream().also { store.exportArchive(it, false) }.toByteArray()
        File(store.files.stagingDir, "n.zip").writeBytes(noImages)
        ZipFile(File(store.files.stagingDir, "n.zip")).use { assertEquals(setOf("travel_log_data.json", "flags/DE.png"), it.entries().toList().map { e -> e.name }.toSet()) }

        File(store.files.stagingDir, "d.zip").writeBytes(store.dataOnlyArchive())
        ZipFile(File(store.files.stagingDir, "d.zip")).use { assertEquals(listOf("travel_log_data.json"), it.entries().toList().map { e -> e.name }) }

        val other = newStore()
        val counts = other.importArchive(zip, replace = true)
        assertEquals(2, counts.added)
        assertEquals(0, counts.skipped)
        assertEquals(listOf("Rome"), other.wishlist)
        assertNotNull(other.flagFile("de"))
        assertTrue(File(other.files.imagesDir, "a.jpg").isFile)
        val merged = other.importArchive(zip, replace = false)
        assertEquals(0, merged.added)
        assertEquals(2, merged.skipped)

        // a data-only backup restores the entries; pictures stay missing but the names are kept
        val third = newStore()
        assertEquals(2, third.importArchive(File(store.files.stagingDir, "d.zip"), replace = true).added)
        assertEquals(listOf("a.jpg"), third.getEntry("a1")!!.images)
        assertEquals(0, existingImageFiles(third.getEntry("a1")!!, third.files.imagesDir).size)
    }

    @Test
    fun imagesArchiveOnlyFillsKnownPictures() {
        val store = newStore()
        store.putEntry(entry("a1", "A").copy(images = listOf("a.jpg")))
        val zip = File(store.files.stagingDir, "i.zip")
        java.util.zip.ZipOutputStream(zip.outputStream()).use {
            it.putNextEntry(java.util.zip.ZipEntry("images/a.jpg")); it.write(1); it.closeEntry()
            it.putNextEntry(java.util.zip.ZipEntry("images/other.jpg")); it.write(1); it.closeEntry()
        }
        val counts = store.importImagesArchive(zip)
        assertEquals(1, counts.imported)
        assertEquals(1, counts.unmatched)
        assertEquals(1, store.importImagesArchive(zip).alreadyPresent)
    }

    @Test
    fun flagIconsAreCheckedAndStored() {
        val store = newStore()
        val codec = object : FlagCodec {
            override fun size(file: File): Pair<Int, Int>? = file.readText().split(",").takeIf { it.size == 2 }?.let { it[0].toInt() to it[1].toInt() }
            override fun writeScaledPng(source: File, target: File, width: Int, height: Int) { target.writeText("png$width") }
        }
        fun source(name: String, size: String) = FlagSource(name, File(store.files.stagingDir, "s_$name").also { it.writeText(size) })
        val result = store.importFlagIcons(
            listOf(source("de.png", "300,200"), source("xx.png", "300,200"), source("fr.png", "300,300"), source("it.gif", "300,200"), source("jp.jpg", "303,200")),
            codec,
        )
        assertEquals(listOf("DE", "JP"), result.imported)
        assertEquals(listOf(FlagProblem.NAME, FlagProblem.RATIO, FlagProblem.FORMAT), result.rejected.map { it.problem })
        assertEquals("png$FLAG_STORE_WIDTH", store.flagFile("DE")!!.readText())
    }

    // --- Search, filter, sort, statistics ---
    @Test
    fun filterAndSort() {
        val entries = listOf(
            entry("1", "Berlin", "DE", "Good", "2025-01-01T10:00:00", 3600000, "2024-05-01", 9),
            entry("2", "Bonn", "DE", "OK", "2025-02-01T10:00:00", 0, "", 4),
            entry("3", "Oslo", "NO", "Bad", "2025-03-01T10:00:00", 700000, "2023", 2),
        )
        val dir = Files.createTempDirectory("img").toFile()
        fun ids(query: OverviewQuery) = filterEntries(entries, query, dir, "unknown").map { it.id }
        assertEquals(listOf("3", "2", "1"), ids(OverviewQuery())) // newest first
        assertEquals(listOf("1", "2", "3"), ids(OverviewQuery(sortKey = "city_name", descending = false)))
        assertEquals(listOf("1", "2"), ids(OverviewQuery(country = "DE", sortKey = "population")))
        assertEquals(listOf("2"), ids(OverviewQuery(search = "bon DE")))
        assertEquals(listOf("2"), ids(OverviewQuery(search = "unknown"))) // no population shows as "unknown"
        assertEquals(listOf("1"), ids(OverviewQuery(minRatings = RATING_KEYS.associateWith { 0 } + ("fun_factor" to 9))))
        assertEquals(listOf("1", "3", "2"), ids(OverviewQuery(sortKey = "last_visited"))) // without a date: always last
        assertEquals(listOf("3", "1", "2"), ids(OverviewQuery(sortKey = "last_visited", descending = false)))
        assertEquals(listOf("3", "1"), ids(OverviewQuery(populationMin = "500.000")))
        assertEquals(1, OverviewQuery(verdict = "Good").activeFilterCount())
        assertTrue(defaultDescending("population"))
        assertFalse(defaultDescending("city_name"))

        val stats = computeStatistics(entries)
        assertEquals(3, stats.cityCount)
        assertEquals(2, stats.countryCount)
        assertEquals("1", stats.largest!!.id)
        assertEquals("3", stats.smallest!!.id)
        assertEquals(listOf("DE" to 2, "NO" to 1), stats.perCountry.map { it.code to it.count })
        assertEquals("1", stats.bestPerCategory["fun_factor"]!!.id)
        assertEquals(33, stats.verdictPercents["Good"])
        val (best, worst) = topPlaces(entries)
        assertEquals(listOf("1", "2", "3"), best.map { it.id })
        assertTrue(worst.isEmpty())
    }

    @Test
    fun wishlistSorting() {
        val names = listOf("Paris", "rome", "Berlin")
        assertEquals(listOf("Berlin", "rome", "Paris"), sortWishlist(names, "newest"))
        assertEquals(names, sortWishlist(names, "oldest"))
        assertEquals(listOf("Berlin", "Paris", "rome"), sortWishlist(names, "az"))
        assertEquals(listOf("rome", "Paris", "Berlin"), sortWishlist(names, "za"))
        assertEquals(listOf("Rome", "Lima"), cleanWishlist(listOf("Rome", " rome ", "", "Lima")))
    }

    // --- Backup ---
    private class FakeFolder : BackupFolder {
        val files = LinkedHashMap<String, ByteArray>()
        var failing = false
        override fun listNames() = files.keys.toList()
        override fun write(name: String, content: ByteArray) {
            if (failing) throw java.io.IOException("disk full")
            files[name] = content
        }
        override fun delete(name: String) { files.remove(name) }
    }

    @Test
    fun backupWritesOnlyDataAndOnlyWhenNeeded() {
        val files = AppFiles(Files.createTempDirectory("travellog").toFile())
        val store = TravelStore(files)
        val settings = SettingsStore(files)
        val backup = BackupManager(settings, store)
        val folder = FakeFolder()
        assertEquals(BackupResult.NOTHING_TO_BACK_UP, backup.run(folder).result)

        store.putEntry(entry("a1", "A"))
        val first = backup.run(folder, now = LocalDateTime.of(2026, 1, 5, 12, 0))
        assertEquals(BackupResult.BACKED_UP, first.result)
        assertEquals("travellog_data_backup_20260105.zip", first.fileName)
        assertEquals(BackupResult.UNCHANGED, backup.run(folder).result)
        store.wishlist.add("Rome")
        assertEquals(BackupResult.BACKED_UP, backup.run(folder, now = LocalDateTime.of(2026, 1, 6, 12, 0)).result)

        val saved = File(files.stagingDir, "b.zip").also { it.writeBytes(folder.files.getValue("travellog_data_backup_20260105.zip")) }
        ZipFile(saved).use { assertEquals(listOf("travel_log_data.json"), it.entries().toList().map { e -> e.name }) }

        folder.failing = true
        store.wishlist.add("Lima")
        val failed = backup.run(folder)
        assertEquals(BackupResult.FAILED, failed.result)
        assertEquals("disk full", backup.lastError)
        folder.failing = false
        assertEquals(BackupResult.BACKED_UP, backup.run(folder).result) // retries although nothing changed since the failure
        assertEquals("", backup.lastError)
    }

    @Test
    fun backupKeepsTheNewestCopiesAndLeavesOtherFilesAlone() {
        val files = AppFiles(Files.createTempDirectory("travellog").toFile())
        val store = TravelStore(files)
        val backup = BackupManager(SettingsStore(files), store)
        val folder = FakeFolder()
        folder.files["notes.txt"] = ByteArray(1)
        for (day in 1..20) {
            store.wishlist.add("Place $day")
            backup.run(folder, now = LocalDateTime.of(2026, 3, day, 9, 0))
        }
        val copies = folder.files.keys.filter { it.startsWith("travellog_data_backup_") }.sorted()
        assertEquals(BackupManager.KEEP, copies.size)
        assertEquals("travellog_data_backup_20260320.zip", copies.last())
        assertTrue("notes.txt" in folder.files)
    }

    @Test
    fun settingsAreStoredAndDamagedSettingsFallBack() {
        val files = AppFiles(Files.createTempDirectory("travellog").toFile())
        val settings = SettingsStore(files)
        assertEquals("date_added", settings.getString(SettingsStore.SORT_KEY))
        assertEquals(1, settings.get(SettingsStore.OVERVIEW_COLUMNS)) // one card per row by default
        settings.set(SettingsStore.SORT_KEY, "population")
        assertEquals("population", SettingsStore(files).getString(SettingsStore.SORT_KEY))
        files.settingsFile.writeText("{ broken")
        assertEquals("date_added", SettingsStore(files).getString(SettingsStore.SORT_KEY))
    }
}
