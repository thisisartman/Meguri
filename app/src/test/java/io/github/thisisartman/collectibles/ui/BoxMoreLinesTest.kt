package io.github.thisisartman.collectibles.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The box beside the top picture (Poco, Ueno, 2027-01-02): "Joetsu Shinkansen, Keihin-Tohoku Line, U…" with the
 * "+6 more" cut off, as the names and the count were one two-line text ended by an ellipsis. The count is its own text
 * under the names, never cut: only the names give way, in English and in Japanese (ほか6路線), at any text size.
 */
class BoxMoreLinesTest {
    private val more = { n: Int -> "+$n more" }

    @Test fun theCountIsApartFromTheNames() {
        val ueno = BoxLine.Tag("Joetsu Shinkansen, Keihin-Tohoku Line, Utsunomiya Line, Yamanote Line", TagIcon.LINE, 6)
        val (names, count) = ueno.parts(more)
        assertEquals(ueno.text, names)
        assertEquals("+6 more", count)
        assertFalse(names.contains("more"))
        val ja = BoxLine.Tag("上越新幹線・京浜東北線・宇都宮線・山手線", TagIcon.LINE, 6).parts { n -> "ほか${n}路線" }
        assertEquals("ほか6路線", ja.second)
        // Four lines or fewer: no count
        assertNull(BoxLine.Tag("Joban Line", TagIcon.LINE).parts(more).second)
    }

    @Test fun onlyTheNamesAreCut() {
        val src = File("src/main/java/io/github/thisisartman/collectibles/ui/ItemPageScreen.kt").readText()
        val start = src.indexOf("private fun BoxMore(")
        assertTrue("BoxMore not found", start >= 0)
        val body = src.substring(start, src.indexOf("\n}\n", start))
        // The count wraps if it must, but is never ended by an ellipsis
        assertFalse(body.contains("TextOverflow.Ellipsis"))
        assertFalse(body.contains("maxLines"))
        assertTrue(src.contains("is BoxLine.Tag -> {"))
    }
}
