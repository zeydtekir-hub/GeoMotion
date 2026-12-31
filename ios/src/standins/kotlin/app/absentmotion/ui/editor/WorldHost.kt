package app.absentmotion.ui.editor

import android.content.Desk
import app.absentmotion.R
import app.absentmotion.editor.EditorState
import app.absentmotion.editor.WorldLook
import app.absentmotion.editor.WorldNames
import app.absentmotion.editor.addWorld
import app.absentmotion.editor.landingFrame
import app.absentmotion.editor.withWorld
import app.absentmotion.editor.withWorldMorph
import app.absentmotion.editor.worldNames
import app.absentmotion.i18n.AppText
import app.absentmotion.ios.IosAppState
import app.absentmotion.ios.fromSwift
import app.absentmotion.model.Scene
import app.absentmotion.model.WorldAtlas
import app.absentmotion.model.WorldCountry
import app.absentmotion.model.WorldFrame
import app.absentmotion.model.WorldProjection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class WorldWish(val projection: Int, val look: Int, val picked: List<Int>, val left: Double, val top: Double, val part: Double, val morph: Boolean = false) {
    fun frame(width: Int, height: Int) = WorldFrame(WorldProjection.entries[projection], width, height, left, top, part)

    internal fun into(scene: Scene, atlas: WorldAtlas, at: Int, seconds: Int, names: WorldNames): Pair<Scene, Long>? {
        val frame = frame(scene.width, scene.height)
        val colours = WorldLook.entries[look]
        return if (morph && picked.size == 2) scene.withWorldMorph(atlas, frame, colours, picked[0], picked[1], at, seconds, names)
            else scene.withWorld(atlas, frame, colours, picked, at, seconds, names)
    }
}

object WorldHost {
    private val language get() = android.content.res.Configuration().locales[0].language

    fun name(country: WorldCountry): String = country.name(language)

    fun aspect(projection: Int): Double = WorldProjection.entries[projection].let { it.width / it.height }

    fun look(index: Int): List<Int> = WorldLook.entries[index].let { listOf(it.ocean, it.land, it.border, it.picked) }

    @Throws(Exception::class)
    suspend fun atlas(): WorldAtlas = fromSwift(Dispatchers.IO) {
        val assets = Desk.context.assets
        WorldAtlas.read(assets.open("geo/countries.tsv").use { it.readBytes() }.decodeToString(), assets.open("geo/countries.bin").use { it.readBytes() })
    }

    fun outlines(atlas: WorldAtlas, projection: Int, width: Int, height: Int, tolerance: Double): List<List<FloatArray>> {
        val frame = WorldFrame(WorldProjection.entries[projection], width, height)
        return atlas.countries.map { atlas.outline(it, frame, tolerance) }
    }

    @Throws(Exception::class)
    suspend fun create(app: IosAppState, atlas: WorldAtlas, wish: WorldWish, width: Int, height: Int): String? = fromSwift {
        val fps = app.settings.newProject.fps
        val names = worldNames(language)
        val scene = withContext(Dispatchers.Default) {
            wish.into(Scene.create(names.world, width, height, fps, WorldLook.entries[wish.look].ocean), atlas, 0, app.settings.defaultLayerDuration, names)?.first
        } ?: return@fromSwift null
        withContext(Dispatchers.IO) { app.store.create(scene) }
    }

    @Throws(Exception::class)
    suspend fun blank(app: IosAppState, width: Int, height: Int): String = fromSwift(Dispatchers.IO) {
        app.store.create(Scene.create(AppText.get(R.string.world_title), width, height, app.settings.newProject.fps, 0xFF000000.toInt()))
    }

    @Throws(Exception::class)
    suspend fun add(state: EditorState, atlas: WorldAtlas, wish: WorldWish): Boolean = fromSwift {
        val before = state.scene
        val at = state.landingFrame()
        val names = worldNames(language)
        val seconds = state.settings.defaultLayerDuration
        val made = withContext(Dispatchers.Default) { wish.into(before, atlas, at, seconds, names) }
        made != null && state.addWorld(made, before, at)
    }
}
