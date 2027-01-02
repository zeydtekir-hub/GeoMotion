package app.absentmotion.ui.editor

import android.content.Desk
import android.net.Uri
import app.absentmotion.R
import app.absentmotion.editor.EditorPanel
import app.absentmotion.editor.EditorState
import app.absentmotion.editor.FlagGrounds
import app.absentmotion.editor.FlagPicture
import app.absentmotion.editor.JourneyFlag
import app.absentmotion.editor.flagAt
import app.absentmotion.editor.flaggedLayer
import app.absentmotion.editor.keepCopy
import app.absentmotion.editor.withFlag
import app.absentmotion.editor.withoutFlag
import app.absentmotion.i18n.AppText
import app.absentmotion.ios.fromSwift
import app.absentmotion.library.AppSettings
import app.absentmotion.library.ProjectStore
import app.absentmotion.media.mediaDeclaration
import app.absentmotion.model.Layer
import app.absentmotion.model.MediaDeclaration
import app.absentmotion.model.WorldCountry
import app.absentmotion.model.WorldFlag
import app.absentmotion.model.WorldFlags
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object FlagHost {
    private val language get() = android.content.res.Configuration().locales[0].language
    private val flags by lazy { WorldFlags(read("list.tsv").decodeToString(), read("rules.tsv").decodeToString()) }

    private val grounds by lazy { FlagGrounds(read("grounds.tsv").decodeToString()) }

    private fun read(file: String) = Desk.context.assets.open("geo/flags/$file").use { it.readBytes() }

    fun all(): List<WorldFlag> = flags.all.sortedBy { it.name(language).lowercase() }

    fun name(flag: WorldFlag): String = flag.name(language)

    fun key(country: WorldCountry): String? = flags.of(country)?.key

    fun owner(layer: Layer): Long = layer.flaggedLayer ?: layer.id

    fun has(state: EditorState, layer: Layer): Boolean = state.scene.flagAt(owner(layer), state.frame) != null

    internal suspend fun forJourney(settings: AppSettings, store: ProjectStore, project: String, key: String): JourneyFlag? {
        val ground = grounds[key] ?: return picture(settings, store, project, key)?.let { JourneyFlag(it, null) }
        if (ground.plain) return JourneyFlag(null, ground.colour)
        return kept(settings, store, project, key, "emblems/")?.let { JourneyFlag(it, ground.colour) }
    }

    @Throws(Exception::class)
    suspend fun picture(settings: AppSettings, store: ProjectStore, project: String, key: String): FlagPicture? = fromSwift { kept(settings, store, project, key, "") }

    private suspend fun kept(settings: AppSettings, store: ProjectStore, project: String, key: String, folder: String): FlagPicture? {
        val context = Desk.context
        val flag = flags[key] ?: return null
        val file = File(context.cacheDir, "flag-$key.png")
        val media = try {
            withContext(Dispatchers.IO) { file.writeBytes(read("$folder$key.png")) }
            mediaDeclaration(context, Uri.fromFile(file))?.let { keepCopy(context, settings, store, project, it, null, always = true) }
        } finally {
            withContext(Dispatchers.IO) { file.delete() }
        }
        return media?.takeIf { store.inMediaFolder(it.uri) }?.let { named(it, flag.name(language)) }
    }

    private fun named(media: MediaDeclaration, name: String) = FlagPicture(MediaDeclaration(media.node.with("title", name)), AppText.get(R.string.flag_layer, name))

    @Throws(Exception::class)
    suspend fun set(state: EditorState, layer: Layer, key: String): Boolean = fromSwift {
        val flag = picture(state.settings, state.store, state.projectId, key) ?: return@fromSwift false
        show(state, owner(layer), flag)
    }

    @Throws(Exception::class)
    suspend fun setOwn(state: EditorState, layer: Layer, path: String): Boolean = fromSwift {
        val file = File(path)
        val media = try {
            mediaDeclaration(Desk.context, Uri.fromFile(file))?.let { state.keepCopy(Desk.context, it, always = true) }
        } finally {
            withContext(Dispatchers.IO) { file.delete() }
        }
        if (media == null || !state.store.inMediaFolder(media.uri)) return@fromSwift false
        show(state, owner(layer), named(media, AppText.get(R.string.flag_own)))
    }

    private fun show(state: EditorState, id: Long, flag: FlagPicture): Boolean {
        val frame = state.frame
        val next = state.scene.withFlag(id, flag, frame) ?: return false
        state.edit { next }
        state.selectedId = next.flagAt(id, frame)?.id ?: id
        state.panel = EditorPanel.Tools
        return true
    }

    fun remove(state: EditorState, layer: Layer) {
        val id = owner(layer)
        val frame = state.frame
        state.edit { it.withoutFlag(id, frame) }
        state.selectedId = id
        state.panel = EditorPanel.Tools
    }
}
