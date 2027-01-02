package app.absentmotion.ui.editor

import android.content.Desk
import android.graphics.Bitmap
import android.net.Uri
import app.absentmotion.R
import app.absentmotion.editor.JourneyFlag
import app.absentmotion.editor.JourneyLook
import app.absentmotion.editor.JourneyMaker
import app.absentmotion.editor.JourneyMaps
import app.absentmotion.editor.JourneyNames
import app.absentmotion.editor.JourneyPlan
import app.absentmotion.editor.JourneyTiming
import app.absentmotion.editor.WorldLook
import app.absentmotion.editor.keepCopy
import app.absentmotion.editor.worldNames
import app.absentmotion.editor.yearName
import app.absentmotion.i18n.AppText
import app.absentmotion.ios.fromSwift
import app.absentmotion.library.AppSettings
import app.absentmotion.library.ProjectStore
import app.absentmotion.media.mediaDeclaration
import app.absentmotion.model.LandPicture
import app.absentmotion.model.MediaDeclaration
import app.absentmotion.model.Scene
import app.absentmotion.model.WorldAtlas
import app.absentmotion.model.WorldCountry
import app.absentmotion.model.WorldProjection
import java.io.File
import kotlin.math.PI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class JourneyWish(val plan: JourneyPlan, val titled: Boolean, val today: Int, val maps: List<String>, val credit: String, val grunge: Boolean, val progress: (Double) -> Unit) {
    internal suspend fun made(settings: AppSettings, store: ProjectStore, project: String, scene: Scene, atlas: WorldAtlas, look: WorldLook, keys: List<String>, at: Int, beats: List<Int>, language: String): Pair<Scene, Long>? {
        val context = Desk.context
        suspend fun kept(file: File): MediaDeclaration = try {
            mediaDeclaration(context, Uri.fromFile(file))?.let { keepCopy(context, settings, store, project, it, null, always = true) }?.takeIf { store.inMediaFolder(it.uri) } ?: error("picture ${file.name}")
        } finally {
            withContext(Dispatchers.IO) { file.delete() }
        }
        val steps = plan.stations.size - 1
        val growths = List(steps) { i ->
            val file = File(context.cacheDir, "land-$project-$i.png")
            withContext(Dispatchers.Default) { write(plan.growth(i), file) }
            kept(file).also { progress((i + 1.0) / steps) }
        }
        val flags = keys.associateWith { key -> if (key.isEmpty()) null else FlagHost.forJourney(settings, store, project, key) ?: error("flag $key") }
        val shown: List<JourneyFlag?> = plan.stations.indices.map { flags[keys.getOrElse(it) { "" }] }
        val pictures = if (maps.isEmpty()) null else JourneyMaps(maps.map { kept(File(it)) }, kept(File(credit)))
        val texture = if (!grunge) null else File(context.cacheDir, "grunge-$project.jpg").let { file ->
            withContext(Dispatchers.IO) { file.writeBytes(context.assets.open("geo/grunge.jpg").use { it.readBytes() }) }
            kept(file)
        }
        val names = JourneyNames(AppText.get(R.string.map_move_layer), AppText.get(R.string.journey_land), AppText.get(R.string.map_title), AppText.get(R.string.map_detail_layer), AppText.get(R.string.map_credit_layer),
            AppText.get(R.string.journey_year), AppText.get(R.string.world_grunge), worldNames(language), { it.name(language) }, ::yearName)
        return withContext(Dispatchers.Default) {
            JourneyMaker(scene, plan, JourneyTiming.of(plan.stations.size, scene.fps, at, beats), growths, shown, JourneyLook(look, atlas, pictures, titled, today, texture), names).made()
        }
    }

    private fun write(picture: LandPicture, file: File) {
        val image = Bitmap.createBitmap(picture.pixels, picture.width, picture.height, Bitmap.Config.ARGB_8888)
        check(file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }) { "land picture" }
    }
}

object JourneyHost {
    @Throws(Exception::class)
    suspend fun plan(stations: List<WorldCountry>, projection: Int, satellite: Boolean, width: Int, height: Int, titled: Boolean): JourneyPlan? = fromSwift(Dispatchers.Default) {
        JourneyPlan.of(stations, if (satellite) WorldProjection.Mercator else WorldProjection.entries[projection], width, height, titled)
    }

    fun areas(plan: JourneyPlan): List<List<Double>> = plan.pictures.map { area ->
        listOf(0.5 + area.left / (2 * PI), 0.5 - area.top / (2 * PI), area.width / (2 * PI), area.height / (2 * PI))
    }
}
