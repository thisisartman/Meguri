package io.github.thisisartman.collectibles.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * One Back closes the mark sheet (second Poco pass, 2027-01-02: after Not here the first Back left it open). Setting a
 * mark adds "Use the catalogue" under the row, the sheet grows past half the screen and gains a half-open stop, and a
 * Material sheet that is fully open with a half-open stop takes the first Back to go half open. Both line sheets skip
 * the half-open stop, so Back always closes them, in English and Japanese alike.
 */
class LineSheetsBackTest {
    private val src = File("src/main/java/io/github/thisisartman/collectibles/ui/LineMarkSheets.kt").readText()

    private fun body(name: String): String {
        val start = src.indexOf("fun $name(")
        assertTrue("$name not found", start >= 0)
        val next = src.indexOf("\nfun ", start + 1).let { if (it < 0) src.length else it }
        return src.substring(start, next)
    }

    @Test fun bothLineSheetsCloseAtTheFirstBack() {
        for (name in listOf("LineMarkSheet", "HiddenLinesSheet")) {
            val b = body(name)
            assertTrue("$name: no half-open stop", b.contains("rememberModalBottomSheetState(skipPartiallyExpanded = true)"))
            assertTrue("$name: the sheet uses that state", Regex("""ModalBottomSheet\(onDismissRequest = onDismiss, sheetState = \w+\)""").containsMatchIn(b))
        }
        assertEquals(2, Regex("""ModalBottomSheet\(""").findAll(src).count())
    }
}
