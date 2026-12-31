package app.absentmotion.ui.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.absentmotion.R
import app.absentmotion.fonts.FontCatalog
import app.absentmotion.model.withFont
import app.absentmotion.model.withoutStillFontAxes
import app.absentmotion.fonts.FontEntry
import app.absentmotion.fonts.FontLibrary
import app.absentmotion.fonts.FontName
import app.absentmotion.fonts.FontResults
import app.absentmotion.fonts.FontSource
import app.absentmotion.fonts.GoogleFamily
import app.absentmotion.ios.IosPick
import app.absentmotion.ios.screenScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FontNotice(val title: Int, val body: Int, val detail: String)

class FontBrowserHost(val library: FontLibrary, val onSelect: (String) -> Unit, sample: String?) {
    private val scope = screenScope()
    var categories by mutableStateOf(library.browserCategories)
    var sorting by mutableStateOf(library.browserSorting)
    var language by mutableIntStateOf(library.browserLanguage)
    var source by mutableStateOf(FontSource.All)
    var search by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
    var downloading by mutableStateOf<String?>(null)
    var deleting by mutableStateOf<FontEntry?>(null)
    var notice by mutableStateOf<FontNotice?>(null)
    var revision by mutableIntStateOf(0)
    private var google by mutableStateOf(emptyList<GoogleFamily>())
    private var device by mutableStateOf(emptyList<FontName>())
    val example = fontSample(sample)
    val sortings = SortingLabels.entries.map { it.key to it.value }
    val languageIds = FontCatalog.languages.keys.toList()
    val drawerCategories = listOf(2, 1, 3, 4, 5, 110, 100)

    init {
        scope.launch { device = withContext(Dispatchers.IO) { library.deviceFonts() } }
    }

    fun categoryLabel(id: Int) = CategoryLabels.getValue(id)
    fun languageLabel(id: Int) = LanguageLabels[id]
    fun sourceLabel(option: FontSource) = SourceLabels.getValue(option)

    val title: Int? get() = when {
        source == FontSource.Recent -> R.string.font_source_recent
        categories.isEmpty() || categories.containsAll(AllCategories) -> if (LanguageLabels[language] != null && language in TitledLanguages) null else R.string.font_title_all
        language == 0 && categories.size == 1 -> null
        else -> R.string.font_title_filtered
    }

    val titleLanguage: Int? get() = if (source != FontSource.Recent && (categories.isEmpty() || categories.containsAll(AllCategories)) && language in TitledLanguages) LanguageLabels[language] else null
    val titleCategory: Int? get() = if (source != FontSource.Recent && !(categories.isEmpty() || categories.containsAll(AllCategories)) && language == 0 && categories.size == 1) CategoryLabels.getValue(categories.single()) else null

    fun setSearch(text: String?) {
        search = text
        if (!text.isNullOrBlank() && google.isEmpty()) scope.launch { google = library.googleFonts() }
    }

    fun toggle(category: Int) {
        categories = if (category in categories) categories - category else categories + category
        remember()
    }

    fun sort(option: String) { sorting = option; remember() }

    fun pickLanguage(id: Int) { language = id; remember() }

    private fun remember() { library.browserCategories = categories; library.browserSorting = sorting; library.browserLanguage = language }

    val results: FontResults get() = fontResults(library, library.importedFonts().also { revision }, library.favourites.toSet(), categories, sorting, language, search, source, google, device)
    val favourites: Set<String> get() = library.favourites.toSet().also { revision }

    fun needsDownload(entry: FontEntry): Boolean = !entry.bundled && entry.category != 100 && library.localFile(entry.name.xml) == null

    fun favourite(name: String) { library.favourite(name); revision++ }

    fun choose(name: String) {
        if (loading) return
        scope.launch {
            loading = true
            val file = library.resolve(name, download = true)
            loading = false
            if (file != null || FontName.parse(name).source != "googlefonts") onSelect(name)
            else notice = FontNotice(R.string.font_load_failed_title, R.string.font_load_failed_body, "")
        }
    }

    fun chooseFamily(family: GoogleFamily) {
        if (downloading != null) return
        scope.launch {
            val name = family.regular.xml
            downloading = family.family
            val file = library.resolve(name, download = true)
            downloading = null
            if (file != null) onSelect(name) else notice = FontNotice(R.string.font_load_failed_title, R.string.font_load_failed_body, "")
        }
    }

    fun importFonts() {
        IosPick.files(listOf("*/*"), true) { uris ->
            if (uris.isNotEmpty()) scope.launch {
                val (_, problem) = importFontFiles(library, uris)
                if (problem != null) notice = FontNotice(problem.title, problem.body, problem.detail)
                revision++
            }
        }
    }

    fun delete(entry: FontEntry) { library.deleteImported(entry.name.xml); deleting = null; revision++ }

    fun close() { scope.cancel() }
}

class TextFonts(val state: app.absentmotion.editor.EditorState, val library: FontLibrary, val failed: () -> Unit) {
    private val scope = screenScope()
    private val cache = FontStripCache()

    fun strip(current: String): List<List<String>> = cache.lists(library, current).let { listOf(it.first, it.second) }

    fun pick(name: String) {
        val id = state.selected?.id ?: return
        scope.launch {
            if (library.resolve(name, download = true) == null && FontName.parse(name).source == "googlefonts") failed()
            else { library.remember(name); state.edit { it.update(id, state.sampleMs) { l -> l.withFont(name).withoutStillFontAxes() } } }
        }
    }

    fun weight(pick: String, current: String) {
        if (pick == current) return
        scope.launch {
            if (library.resolve(pick, download = true) == null && FontName.parse(pick).source == "googlefonts") failed()
            else state.editSelected("font-weight") { it.withFont(pick) }
        }
    }

    fun chosen(name: String) {
        library.remember(name)
        state.editSelected { it.withFont(name).withoutStillFontAxes() }
    }

    fun choices(font: String): app.absentmotion.fonts.FontChoices = library.choices(font)

    fun close() { scope.cancel() }
}
