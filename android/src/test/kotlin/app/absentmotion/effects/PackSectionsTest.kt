package app.absentmotion.effects

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.lang.reflect.Proxy

class PackSectionsTest {
    @get:Rule val temp = TemporaryFolder()

    private fun effect(id: String, category: String, creator: String = "") =
        EffectDefinition(id = id, key = id.substringAfterLast('.'), name = id.substringAfterLast('.'), category = category, description = "", params = emptyList(), addedCreator = creator)

    private val builtIn = effect("absent.box", "3d")
    private val anvil = effect("user.studio.anvil", "3d", "studio")
    private val arrow = effect("user.studio.arrow", "3d", "studio")
    private val glow = effect("user.studio.glow", "blur", "studio")
    private val sway = effect("user.second.sway", "3d", "second")
    private val creators = mapOf("second" to listOf(sway), "studio" to listOf(anvil, arrow, glow))
    private val names = mapOf("studio" to "Studio Pack", "second" to "Second Pack")

    private fun prefs(): SharedPreferences {
        val saved = mutableMapOf<String, Set<String>>()
        val editor = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SharedPreferences.Editor::class.java)) { proxy, method, args ->
            when (method.name) {
                "putStringSet" -> { saved[args[0] as String] = (args[1] as Set<*>).filterIsInstance<String>().toSet(); proxy }
                "apply" -> null
                else -> error(method.name)
            }
        }
        return Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SharedPreferences::class.java)) { _, method, args ->
            when (method.name) {
                "getStringSet" -> saved[args[0]] ?: args[1]
                "edit" -> editor
                else -> error(method.name)
            }
        } as SharedPreferences
    }

    private fun EffectCatalog.sections(category: String, all: Boolean = false) =
        packSections(category, creators, { names.getValue(it) }, all).map { (key, effects) -> key to effects.map { it.id } }

    @Test fun packsJoinCategoriesOnlyWhenChosenInAStableOrder() {
        val store = AddedEffectStore(temp.root, prefs())
        val catalog = EffectCatalog(listOf(builtIn, anvil, arrow, glow, sway))
        assertTrue(catalog.sections("3d").isEmpty())
        assertEquals(listOf("studio" to listOf(anvil.id, arrow.id), "second" to listOf(sway.id)), catalog.sections("3d", all = true))

        val second = catalog.mergePacks(store, listOf("second"), true)
        assertEquals(listOf("second" to listOf(sway.id)), second.sections("3d"))
        assertTrue(second.sections("blur").isEmpty())

        val blur = second.mergePacks(store, listOf(EffectCatalog.mergedKey("studio", "blur")), true)
        assertEquals(listOf("studio" to listOf(glow.id)), blur.sections("blur"))
        assertEquals(listOf("second" to listOf(sway.id)), blur.sections("3d"))

        val single = blur.placeAddedEffect(store, arrow.id, true)
        assertEquals(listOf("studio" to listOf(arrow.id), "second" to listOf(sway.id)), single.sections("3d"))

        val reopened = EffectCatalog(listOf(builtIn, anvil, arrow, glow, sway), shownAddedEffects = store.shownEffects, mergedPacks = store.mergedPacks)
        assertEquals(single.sections("3d"), reopened.sections("3d"))
        assertEquals(single.sections("blur"), reopened.sections("blur"))

        val off = reopened.mergePacks(store, listOf("second"), false).placeAddedEffect(store, arrow.id, false)
        assertTrue(off.sections("3d").isEmpty())
        assertEquals(listOf("studio" to listOf(glow.id)), off.sections("blur"))
    }
}
