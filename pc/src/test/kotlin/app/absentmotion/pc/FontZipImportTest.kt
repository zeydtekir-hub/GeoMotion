package app.absentmotion.pc

import androidx.compose.ui.test.*
import app.absentmotion.fonts.FontLibrary
import app.absentmotion.fonts.FontProblem
import app.absentmotion.fonts.MAX_FONT_BYTES
import app.absentmotion.platform.Context
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@OptIn(ExperimentalTestApi::class)
class FontZipImportTest {
    private val root = File("build/font-zip-data").also { it.deleteRecursively(); it.mkdirs() }
    init { System.setProperty("am.data", root.absolutePath) }
    private val font = File("../shared/assets/fonts").walk().first { it.isFile && it.extension == "ttf" }.readBytes()
    private val shots = File("build/ui-shots/font-zip").also { it.mkdirs() }

    private fun zip(name: String, vararg entries: Pair<String, ByteArray>) = File(root, name).also { file ->
        ZipOutputStream(file.outputStream()).use { zip -> for ((entry, bytes) in entries) { zip.putNextEntry(ZipEntry(entry)); zip.write(bytes); zip.closeEntry() } }
    }

    @Test fun aZipImportsEveryFontInsideAndReportsTheRest() {
        val library = FontLibrary(Context())
        val second = font + byteArrayOf(1, 2, 3)
        val file = zip("two.zip", "Pack/Fonts/First.ttf" to font, "Pack/Second.otf" to second, "Pack/notes.txt" to "x".toByteArray(), "__MACOSX/._First.ttf" to font, "Pack/Broken.ttf" to ByteArray(200))
        val result = runBlocking { library.importAll(android.net.Uri.fromFile(file)) }
        assertEquals(2, result.fonts.size)
        assertEquals(listOf("Broken.ttf" to FontProblem.NotFont), result.failures)
        assertEquals(2, library.importedFonts().size)
        result.fonts.forEach { assertTrue(library.localFile(it.xml) != null) }
        val again = runBlocking { library.importAll(android.net.Uri.fromFile(file)) }
        assertEquals(0, again.fonts.size)
        assertTrue(again.failures.any { it.second == FontProblem.AlreadyImported })
    }

    @Test fun aZipWithNoFontsAndAnOversizedEntryGiveClearProblems() {
        val library = FontLibrary(Context())
        assertEquals(listOf("empty.zip" to FontProblem.NoFonts), runBlocking { library.importAll(android.net.Uri.fromFile(zip("empty.zip", "a.txt" to ByteArray(5)))) }.failures)
        assertEquals(listOf("big.zip" to FontProblem.ZipTooBig), runBlocking { library.importAll(android.net.Uri.fromFile(zip("big.zip", "Big.ttf" to ByteArray(MAX_FONT_BYTES + 1)))) }.failures)
    }
}
