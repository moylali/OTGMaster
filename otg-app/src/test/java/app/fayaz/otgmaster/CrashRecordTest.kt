package app.fayaz.otgmaster

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashRecordTest {
    @Test
    fun `a crash line names the types and frames but never the message`() {
        val e = IllegalStateException("could not open /Documents/tax-2026.pdf",
            java.io.IOException("secret-folder/notes.txt"))
        val line = CrashRecord.describe(e, "engine's", now = 0)
        assertTrue(line, line.contains("in the engine's process: java.lang.IllegalStateException at "))
        assertTrue(line, line.contains("caused by java.io.IOException at "))
        assertTrue(line, line.contains("CrashRecordTest"))
        assertFalse(line, line.contains("tax-2026"))
        assertFalse(line, line.contains("secret-folder"))
    }
}
