package io.github.thisisartman.collectibles.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pages inside My book's tablet sheet (#301): what shows, what a tap opens, and Back one level at a time. */
class BookPagesTest {
    private val kinds = listOf("MANHOLE_CARD", "EKI_STAMP", "custom:abc")
    private val group = BookPage.Group("MANHOLE_CARD", "p:Niigata")
    private val item = BookPage.Item("m-15-001")

    @Test fun `the stack survives being saved, with keys that hold colons`() {
        val stack = listOf(BookPage.Kind("custom:abc"), BookPage.Group("custom:abc", "custom:abc"), BookPage.Line(""), item, BookPage.Timeline)
        assertEquals(stack, BookPages.decode(BookPages.encode(stack)))
        assertEquals(emptyList<BookPage>(), BookPages.decode(BookPages.encode(emptyList())))
    }

    @Test fun `sideways the first category shows until one is chosen, upright the list`() {
        assertEquals(listOf(BookPage.Kind("MANHOLE_CARD")), BookPages.shown(emptyList(), kinds, portrait = false))
        assertEquals(emptyList<BookPage>(), BookPages.shown(emptyList(), kinds, portrait = true))
    }

    @Test fun `a removed category falls back, the Timeline stays`() {
        val gone = listOf(BookPage.Kind("custom:gone"), BookPage.Group("custom:gone", "custom:gone"))
        assertEquals(listOf(BookPage.Kind("MANHOLE_CARD")), BookPages.shown(gone, kinds, portrait = false))
        assertEquals(emptyList<BookPage>(), BookPages.shown(gone, kinds, portrait = true))
        assertEquals(listOf(BookPage.Timeline, item), BookPages.shown(listOf(BookPage.Timeline, item), kinds, portrait = true))
    }

    @Test fun `a tap on the list starts over, a tap inside a page goes one deeper`() {
        val shown = BookPages.shown(emptyList(), kinds, portrait = false)
        val deeper = BookPages.push(shown, group)
        assertEquals(listOf(BookPage.Kind("MANHOLE_CARD"), group), deeper)
        assertEquals(listOf(BookPage.Kind("MANHOLE_CARD"), group, item), BookPages.push(deeper, item))
        assertEquals(listOf(BookPage.Timeline), BookPages.choose(BookPage.Timeline))
    }

    @Test fun `back steps out one level upright, down to the list`() {
        val stack = listOf(BookPage.Kind("MANHOLE_CARD"), group, item)
        assertEquals(listOf(BookPage.Kind("MANHOLE_CARD"), group), BookPages.back(stack, portrait = true))
        assertEquals(listOf(BookPage.Kind("MANHOLE_CARD")), BookPages.back(stack.take(2), portrait = true))
        assertEquals(emptyList<BookPage>(), BookPages.back(stack.take(1), portrait = true))
        // On the list itself Back leaves My book
        assertNull(BookPages.back(emptyList(), portrait = true))
    }

    @Test fun `sideways back stops at the first page, which sits beside the list`() {
        val stack = listOf(BookPage.Timeline, item)
        assertEquals(listOf(BookPage.Timeline), BookPages.back(stack, portrait = false))
        assertNull(BookPages.back(listOf(BookPage.Timeline), portrait = false))
    }

    @Test fun `with groups on My book, sideways shows the first group and a category opens on top of it`() {
        val shelves = listOf("stamps", "cards", "digital", "own")
        assertEquals(listOf(BookPage.Shelf("stamps")), BookPages.shown(emptyList(), kinds, portrait = false, shelves = shelves))
        assertEquals(emptyList<BookPage>(), BookPages.shown(emptyList(), kinds, portrait = true, shelves = shelves))
        val stack = BookPages.push(listOf(BookPage.Shelf("cards")), BookPage.Kind("MANHOLE_CARD"))
        assertEquals(stack, BookPages.shown(stack, kinds, portrait = false, shelves = shelves))
        assertEquals(listOf(BookPage.Shelf("cards")), BookPages.back(stack, portrait = false))
        assertEquals(stack, BookPages.decode(BookPages.encode(stack)))
        // A category's page chosen before the groups came (a stack kept across the update) still shows
        assertEquals(listOf(BookPage.Kind("EKI_STAMP")), BookPages.shown(listOf(BookPage.Kind("EKI_STAMP")), kinds, portrait = false, shelves = shelves))
    }

    @Test fun `Spots open from the Your own page and Back returns to it`() {
        val shelves = listOf("stamps", "cards", "digital", "own")
        val stack = BookPages.push(listOf(BookPage.Shelf("own")), BookPage.Kind("PLACE"))
        assertEquals(stack, BookPages.shown(stack, kinds, portrait = false, shelves = shelves))
        assertEquals(listOf(BookPage.Shelf("own")), BookPages.back(stack, portrait = false))
        assertEquals(stack, BookPages.decode(BookPages.encode(stack)))
    }

    @Test fun `the open pages are kept when the tablet turns`() {
        val stack = listOf(BookPage.Kind("EKI_STAMP"), BookPage.Line("jr-east-joetsu"))
        listOf(false, true).forEach { assertEquals(stack, BookPages.shown(stack, kinds, portrait = it)) }
    }
}
