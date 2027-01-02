package app.absentmotion.ui.editor

import android.content.Desk
import app.absentmotion.R
import app.absentmotion.editor.EditorState
import app.absentmotion.editor.FlagPicture
import app.absentmotion.editor.WorldLook
import app.absentmotion.editor.WorldNames
import app.absentmotion.editor.addWorld
import app.absentmotion.editor.journeyBeats
import app.absentmotion.editor.label
import app.absentmotion.editor.landingFrame
import app.absentmotion.editor.withWorld
import app.absentmotion.editor.withWorldMorph
import app.absentmotion.editor.worldNames
import app.absentmotion.editor.yearName as writtenYear
import app.absentmotion.i18n.AppText
import app.absentmotion.ios.IosAppState
import app.absentmotion.ios.fromSwift
import app.absentmotion.library.AppSettings
import app.absentmotion.library.ProjectStore
import app.absentmotion.model.HistoryStep
import app.absentmotion.model.LandHistory
import app.absentmotion.model.Scene
import app.absentmotion.model.WorldAtlas
import app.absentmotion.model.WorldCountry
import app.absentmotion.model.WorldFrame
import app.absentmotion.model.WorldProjection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

class WorldWish(val projection: Int, val look: Int, val picked: List<WorldCountry>, val left: Double, val top: Double, val part: Double, val morph: Boolean = false, val flags: List<String> = emptyList(), val journey: JourneyWish? = null) {
    fun frame(width: Int, height: Int) = WorldFrame(WorldProjection.entries[projection], width, height, left, top, part)

    internal suspend fun made(settings: AppSettings, store: ProjectStore, project: String, scene: Scene, atlas: WorldAtlas, at: Int, beats: List<Int>, language: String): Pair<Scene, Long>? {
        if (journey != null) return journey.made(settings, store, project, scene, atlas, WorldLook.entries[look], flags, at, beats, language)
        val pictures = pictures(settings, store, project)
        return withContext(Dispatchers.Default) { into(scene, atlas, at, settings.defaultLayerDuration, worldNames(language), pictures) }
    }

    private fun into(scene: Scene, atlas: WorldAtlas, at: Int, seconds: Int, names: WorldNames, pictures: Map<WorldCountry, FlagPicture>): Pair<Scene, Long>? {
        val frame = frame(scene.width, scene.height)
        val colours = WorldLook.entries[look]
        return if (morph && picked.size > 1) scene.withWorldMorph(atlas, frame, colours, picked, at, seconds, names, pictures)
            else scene.withWorld(atlas, frame, colours, picked, at, seconds, names, pictures)
    }
}

private suspend fun WorldWish.pictures(settings: AppSettings, store: ProjectStore, project: String): Map<WorldCountry, FlagPicture> =
    picked.zip(flags).filter { it.second.isNotEmpty() }.associate { (country, key) ->
        country to (FlagHost.picture(settings, store, project, key) ?: error("flag $key"))
    }

object WorldHost {
    private val language get() = android.content.res.Configuration().locales[0].language

    fun name(country: WorldCountry): String = country.label(language)

    fun title(country: WorldCountry): String = listOfNotNull(country.name(language), country.ruler(language)).joinToString(" · ")

    fun yearName(year: Int): String = if (year == 0) AppText.get(R.string.world_today) else writtenYear(year)

    fun aspect(projection: Int): Double = WorldProjection.entries[projection].let { it.width / it.height }

    fun look(index: Int): List<Int> = WorldLook.entries[index].let { listOf(it.ocean, it.land, it.border, it.picked) }

    @Throws(Exception::class)
    suspend fun years(): List<Int> = fromSwift(Dispatchers.IO) { read("history/years.txt").decodeToString().lines().mapNotNull { it.toIntOrNull() } }

    @Throws(Exception::class)
    suspend fun atlas(year: Int): WorldAtlas = fromSwift(Dispatchers.IO) {
        val file = if (year == 0) "countries" else "history/$year"
        WorldAtlas.read(read("$file.tsv").decodeToString(), read("$file.bin"), year)
    }

    @Throws(Exception::class)
    suspend fun history(today: WorldCountry, progress: (Double) -> Unit): List<HistoryStep> = fromSwift(Dispatchers.Default) {
        val history = LandHistory(today)
        val all = years().sorted()
        all.forEachIndexed { i, year ->
            history.add(atlas(year))
            progress((i + 1.0) / all.size)
        }
        history.steps + HistoryStep(today, true)
    }

    private fun read(file: String) = Desk.context.assets.open("geo/$file").use { it.readBytes() }

    fun outline(country: WorldCountry, projection: Int, width: Int, height: Int, tolerance: Double): List<FloatArray> =
        WorldAtlas(emptyList()).outline(country, WorldFrame(WorldProjection.entries[projection], width, height), tolerance)

    fun outlines(atlas: WorldAtlas, projection: Int, width: Int, height: Int, tolerance: Double): List<List<FloatArray>> {
        val frame = WorldFrame(WorldProjection.entries[projection], width, height)
        return atlas.countries.map { atlas.outline(it, frame, tolerance) }
    }

    @Throws(Exception::class)
    suspend fun create(app: IosAppState, atlas: WorldAtlas, wish: WorldWish, width: Int, height: Int): String? = fromSwift {
        val fps = app.settings.newProject.fps
        val names = worldNames(language)
        val empty = Scene.create(names.world, width, height, fps, WorldLook.entries[wish.look].ocean)
        val id = withContext(Dispatchers.IO) { app.store.create(empty) }
        var made = false
        try {
            val scene = wish.made(app.settings, app.store, id, empty, atlas, 0, emptyList(), language)?.first
            if (scene != null) withContext(Dispatchers.IO) { app.store.save(id, scene) }
            made = scene != null
        } finally {
            if (!made) withContext(NonCancellable + Dispatchers.IO) { app.store.delete(id, null, keep = false) }
        }
        id.takeIf { made }
    }

    @Throws(Exception::class)
    suspend fun blank(app: IosAppState, width: Int, height: Int): String = fromSwift(Dispatchers.IO) {
        app.store.create(Scene.create(AppText.get(R.string.world_title), width, height, app.settings.newProject.fps, 0xFF000000.toInt()))
    }

    @Throws(Exception::class)
    suspend fun add(state: EditorState, atlas: WorldAtlas, wish: WorldWish): Boolean = fromSwift {
        val before = state.scene
        val at = state.landingFrame()
        val beats = if (wish.journey == null) emptyList() else state.journeyBeats(Desk.context, at)
        val made = wish.made(state.settings, state.store, state.projectId, before, atlas, at, beats, language)
        made != null && state.addWorld(made, before, at)
    }
}
