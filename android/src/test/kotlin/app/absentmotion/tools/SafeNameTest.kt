package app.absentmotion.tools

import org.junit.Assert.assertEquals
import org.junit.Test

class SafeNameTest {
    @Test fun aTitleBecomesAFileName() {
        assertEquals("a b c", safeName(" a/b:c? "))
        assertEquals("Download", safeName("..."))
        assertEquals(80, safeName("x".repeat(200)).length)
    }
}
