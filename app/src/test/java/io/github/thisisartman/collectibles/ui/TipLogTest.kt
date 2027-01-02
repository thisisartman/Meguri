package io.github.thisisartman.collectibles.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TipLogTest {
    @Test fun `a tip shows the first time only`() {
        var log = TipLog()
        assertTrue(log.canShow(TipId.PLUS))
        log = log.open(TipId.PLUS)
        assertEquals(TipId.PLUS, log.showing)
        log = log.close(TipId.PLUS)
        assertFalse(log.canShow(TipId.PLUS))
        assertEquals(log, log.open(TipId.PLUS))
    }

    @Test fun `one tip at a time`() {
        var log = TipLog().open(TipId.BOOK)
        assertFalse(log.canShow(TipId.PLUS))
        assertEquals(TipId.BOOK, log.open(TipId.PLUS).showing)
        log = log.close(TipId.BOOK)
        assertNull(log.showing)
        assertTrue(log.canShow(TipId.PLUS))
    }

    @Test fun `closing one tip leaves another that is up`() {
        val log = TipLog().open(TipId.TRIP).close(TipId.BACKUP)
        assertEquals(TipId.TRIP, log.showing)
        assertEquals(setOf(TipId.BACKUP), log.seen)
    }

    @Test fun `Nearby's help takes the one place without being marked seen, and gives it back`() {
        var log = TipLog().claim(TipId.NEARBY_HELP)
        assertEquals(TipId.NEARBY_HELP, log.showing)
        assertFalse(log.canShow(TipId.BOOK))
        log = log.release(TipId.NEARBY_HELP)
        assertNull(log.showing)
        assertTrue(TipId.NEARBY_HELP !in log.seen)
        // Not while another tip is up, unless asked for with ?
        val up = TipLog().open(TipId.BOOK)
        assertEquals(TipId.BOOK, up.claim(TipId.NEARBY_HELP).showing)
        assertEquals(TipId.NEARBY_HELP, up.claim(TipId.NEARBY_HELP, force = true).showing)
    }

    @Test fun `show tips again brings every tip back`() {
        val log = TipLog(setOf(TipId.PLUS, TipId.PLACE, TipId.BACKUP)).reset()
        assertTrue(log.canShow(TipId.PLUS))
        assertTrue(log.canShow(TipId.BACKUP))
    }
}
