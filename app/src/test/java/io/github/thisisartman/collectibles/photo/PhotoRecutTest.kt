package io.github.thisisartman.collectibles.photo

import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Photo
import io.github.thisisartman.collectibles.data.PhotoKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Photos already in the book cut as new ones are (owner, 2026-12-18): what the pass touches, and what it never does. */
class PhotoRecutTest {
    private val after = EditOriginal.ORIGINALS_SINCE + 1

    private fun photo(id: String, role: String = PhotoKind.STAMP, uri: String = PhotoNames.copy(id), original: String? = null,
                      cleaned: Boolean? = null, lastEdit: String? = null, createdAt: Long = after) =
        Photo(id = id, acquisitionId = "f", contentUri = uri, role = role, createdAt = createdAt, originalUri = original,
              cleaned = cleaned, lastEdit = lastEdit, displayName = "$id.jpg")

    private fun src(p: Photo, originalExists: Boolean, contentExists: Boolean, type: ItemType = ItemType.EKI_STAMP) =
        PhotoRecut.source(p, type, originalExists, contentExists)

    /** The pass over [photos] as the app runs it, every file there, with [cut] for the import's cut (null: not sure). */
    private fun pass(photos: List<Photo>, cut: (Photo, PhotoRecut.Source) -> String?): List<Photo> = photos.map { p ->
        val s = src(p, originalExists = p.originalUri != null, contentExists = true) ?: return@map p
        cut(p, s)?.let { PhotoRecut.applied(p, s, it) } ?: p
    }

    private var clock = 100L
    private val cutEverything: (Photo, PhotoRecut.Source) -> String? = { p, _ -> PhotoNames.auto(p.id, clock++) }

    // (a) A hand edit is never touched

    @Test fun aPhotoEditedByHandIsLeft() {
        // Its last edit kept, Boost image set either way, or an edit's name from before edits were kept
        val o = PhotoNames.original("a")
        assertNull(src(photo("a", original = o, lastEdit = "1;0;0.0;FREE;0,0,1,1;-"), true, true))
        assertNull(src(photo("a", original = o, cleaned = true), true, true))
        assertNull(src(photo("a", original = o, cleaned = false), true, true))
        assertNull(src(photo("a", uri = PhotoNames.edited("a", 5), original = o), true, true))
        assertNull(src(photo("a", uri = PhotoNames.edited("a", 5)), false, true))
        // The same photo as it came in is cut
        assertNotNull(src(photo("a", original = o), true, true))
    }

    @Test fun aPassLeavesEveryHandEditAsItWas() {
        val book = listOf(
            photo("h1", original = PhotoNames.original("h1"), lastEdit = "1;1;2.0;CIRCLE;0.1,0.1,0.9,0.9;-"),
            photo("h2", uri = PhotoNames.edited("h2", 7), original = PhotoNames.original("h2")),
            photo("h3", cleaned = false),
        )
        assertEquals(book, pass(book, cutEverything))
    }

    @Test fun anEditKeepsItsNameThroughARestore() {
        // A backup's photo written back keeps an edit's name, so the pass still knows it as edited by hand
        assertEquals(PhotoNames.edited("p-1", 9), PhotoNames.restored(PhotoNames.edited("p-1", 9), "p-1"))
        assertEquals(PhotoNames.auto("p-1", 9), PhotoNames.restored(PhotoNames.auto("p-1", 9), "p-1"))
        assertEquals(PhotoNames.copy("p-1"), PhotoNames.restored(PhotoNames.copy("p-1"), "p-1"))
        assertEquals(PhotoNames.copy("p-1"), PhotoNames.restored("content://media/external/images/1", "p-1"))
        // Another photo's edit, or a path out of the photos folder, is never kept
        assertEquals(PhotoNames.copy("p-1"), PhotoNames.restored(PhotoNames.edited("p-2", 9), "p-1"))
        assertEquals(PhotoNames.copy("p-1"), PhotoNames.restored("app:photos/../p-1-e9.webp", "p-1"))
    }

    // (b) Once only

    @Test fun aSecondPassChangesNothing() {
        val book = listOf(
            photo("s1"), photo("s2", original = PhotoNames.original("s2")),
            photo("c1", role = PhotoKind.MANHOLE), photo("g1", role = PhotoKind.GOSHUIN), photo("e1", role = PhotoKind.EKITAG),
        )
        val once = pass(book, cutEverything)
        assertTrue(once.zip(book).all { (a, b) -> a != b })
        assertTrue(once.all { PhotoNames.isAuto(it.contentUri, it.id) })
        assertEquals(once, pass(once, cutEverything))
    }

    @Test fun aCutOfThePassIsNotAnEditByHand() {
        val uri = PhotoNames.auto("x", 3)
        assertTrue(PhotoNames.isAuto(uri, "x"))
        assertFalse(PhotoNames.isEdited(uri, "x"))
        assertFalse(PhotoRecut.byHand(photo("x", uri = uri, original = PhotoNames.copy("x"))))
        // A photo id that happens to end like an edit's name is still its plain copy
        assertFalse(PhotoNames.isEdited(PhotoNames.copy("ab-e123"), "ab-e123"))
    }

    @Test fun thePassRunsOncePerVersion() {
        val v = PhotoRecut.key("0.8.4 (23)")
        assertTrue(PhotoRecut.due(null, v))
        assertFalse(PhotoRecut.due(v, PhotoRecut.key("0.8.4 (23)")))
        assertTrue(PhotoRecut.due(PhotoRecut.key("0.8.3 (22)"), v))
        assertTrue(PhotoRecut.RAN in PhotoRecut.forget && PhotoRecut.LOOKED in PhotoRecut.forget)
    }

    // Owner, 2026-12-20: dev builds all carry one version name, so a new card finder never looked again at the photos
    // the pass had left (the Sado-shi cards under the box lid's glare)
    @Test fun aNewCardFinderLooksAgainOnTheSameVersion() {
        val dev = "0.8.3-devrelease (23)"
        assertTrue(PhotoRecut.due(PhotoRecut.key(dev, PhotoRecut.FINDER - 1), PhotoRecut.key(dev)))
        // A key stored before the finder had a version of its own counts as an older one
        assertTrue(PhotoRecut.due(dev, PhotoRecut.key(dev)))
        assertFalse(PhotoRecut.due(PhotoRecut.key(dev), PhotoRecut.key(dev)))
        // A photo the pass cut is not cut again by the new pass
        val p = photo("c", role = PhotoKind.STAMP)
        val s = src(p, originalExists = false, contentExists = true, ItemType.MANHOLE_CARD)!!
        val cut = PhotoRecut.applied(p, s, PhotoNames.auto("c", 1))
        assertNull(src(cut, originalExists = true, contentExists = true, ItemType.MANHOLE_CARD))
    }

    // (c) The original is kept, and the edit screen brings it back

    @Test fun aPhotoWithNoOriginalIsKeptAsItsOriginalFirst() {
        val p = photo("n")
        val s = src(p, originalExists = false, contentExists = true)!!
        assertEquals(p.contentUri, s.uri)
        assertEquals(p.contentUri, s.keepFirst)
        val cut = PhotoRecut.applied(p, s, PhotoNames.auto("n", 1))
        assertEquals(p.contentUri, cut.originalUri)
        assertNotEquals(p.contentUri, cut.contentUri)
        // Reset in the edit screen starts from the picture as it was before the pass
        assertEquals(p.contentUri, EditOriginal.plan(cut.contentUri, cut.originalUri, originalExists = true, inApp = true).source)
    }

    @Test fun aKeptOriginalIsCutFromAndStays() {
        val o = PhotoNames.original("k")
        val p = photo("k", original = o)
        val s = src(p, originalExists = true, contentExists = true)!!
        assertEquals(o, s.uri)
        assertNull(s.keepFirst)
        val cut = PhotoRecut.applied(p, s, PhotoNames.auto("k", 1))
        assertEquals(o, cut.originalUri)
        assertEquals(o, EditOriginal.plan(cut.contentUri, cut.originalUri, originalExists = true, inApp = true).source)
    }

    @Test fun aPhotoThatMayBeACutAlreadyIsLeft() {
        // Cutting the photo as it is would cut a cut: its original is gone, it came from a notebook page (no picture
        // name), or it came in after the app began cutting its kind but before originals were kept
        assertNull(src(photo("g", original = PhotoNames.original("g")), originalExists = false, contentExists = true))
        assertNull(src(photo("n").copy(displayName = null), originalExists = false, contentExists = true))
        assertNull(src(photo("o", createdAt = EditOriginal.ORIGINALS_SINCE - 1), originalExists = false, contentExists = true))
        assertNull(src(photo("c", createdAt = PhotoRecut.CARDS_CUT_SINCE), false, true, ItemType.MANHOLE_CARD))
        assertNull(src(photo("m", role = PhotoKind.MANHOLE, createdAt = PhotoRecut.COVERS_CUT_SINCE), false, true, ItemType.MANHOLE_CARD))
        // Before the app cut its kind, it came in whole: cut now
        assertNotNull(src(photo("s", createdAt = PhotoRecut.STAMPS_CUT_SINCE - 1), false, true))
        assertNotNull(src(photo("c", createdAt = PhotoRecut.CARDS_CUT_SINCE - 1), false, true, ItemType.MANHOLE_CARD))
        assertNotNull(src(photo("g", role = PhotoKind.GOSHUIN, createdAt = PhotoRecut.STAMPS_CUT_SINCE - 1), false, true, ItemType.GOSHUIN))
    }

    @Test fun onlyTheAppsOwnPicturesOfAKindItCutsAreLookedAt() {
        assertNull(src(photo("p", role = PhotoKind.PLACE), false, true))
        assertNull(src(photo("o", role = PhotoKind.OTHER), false, true))
        assertNull(src(photo("m", uri = "content://media/external/images/9"), false, true))
        assertNull(src(photo("x"), false, contentExists = false))
        assertNull(src(photo("x").copy(missing = true), false, true))
        // An Ekitag with an original was made again on its ink wash already (0.8.3)
        assertNull(src(photo("e", role = PhotoKind.EKITAG, original = PhotoNames.original("e")), true, true))
    }

    // (d) Not sure: left as it is

    @Test fun aCardIsCutOnlyWhenItsCodeIsReadAndIsThisCards() {
        val card = PhotoSort.Crop.CARD
        assertFalse(PhotoSort.sure(card, cut = true, cardCode = null, itemCode = "15-100-A001"))
        assertFalse(PhotoSort.sure(card, cut = true, cardCode = "15-100-A002", itemCode = "15-100-A001"))
        assertTrue(PhotoSort.sure(card, cut = true, cardCode = "15-100-A001", itemCode = "15-100-A001"))
        assertTrue(PhotoSort.sure(card, cut = true, cardCode = "15-100-A001", itemCode = null))
        assertFalse(PhotoSort.sure(PhotoSort.Crop.STAMP, cut = false, cardCode = null, itemCode = null))
        assertTrue(PhotoSort.sure(PhotoSort.Crop.STAMP, cut = true, cardCode = null, itemCode = null))
    }

    @Test fun aPictureWithNoCardFoundIsLeft() {
        // A plain grey picture: no card, so the sort keeps it whole and the pass leaves it
        val w = 240; val h = 320
        val found = CardTrim.find(IntArray(w * h) { 0xFF808080.toInt() }, w, h)
        assertNull(found.first)
        assertNotEquals(CardTrim.Result.OK, found.second)
        val d = PhotoSort.decide(ItemType.MANHOLE_CARD, PhotoKind.STAMP, PhotoSort.Facts(card = found.second))
        assertEquals(PhotoSort.Crop.NONE, d.crop)
        assertFalse(PhotoRecut.fits(PhotoKind.STAMP, d))
    }

    @Test fun thePassNeverMovesAPhoto() {
        // A cover photo that shows a card frame sorts to the card: the pass leaves it where it is
        val d = PhotoSort.decide(ItemType.MANHOLE_CARD, PhotoKind.MANHOLE, PhotoSort.Facts(card = CardTrim.Result.FRAME_CUT_OFF))
        assertEquals(PhotoKind.STAMP, d.kind)
        assertFalse(PhotoRecut.fits(PhotoKind.MANHOLE, d))
        assertTrue(PhotoRecut.fits(PhotoKind.MANHOLE, PhotoSort.decide(ItemType.MANHOLE_CARD, PhotoKind.MANHOLE, PhotoSort.Facts(card = CardTrim.Result.NO_FRAME))))
    }

    @Test fun aPassThatIsNotSureChangesNothing() {
        val book = listOf(photo("s1"), photo("s2", original = PhotoNames.original("s2")), photo("c", role = PhotoKind.MANHOLE))
        assertEquals(book, pass(book) { _, _ -> null })
    }

    // (e) The Boost image mark

    @Test fun theMarkShowsOnlyWithBoostOn() {
        val stamp = photo("s", original = PhotoNames.original("s"))
        // A stamp the app cut and cleaned on the way in, or by the pass
        assertTrue(BoostMark.on(ItemType.EKI_STAMP, stamp))
        assertTrue(BoostMark.on(ItemType.MUSEUM_STAMP, stamp))
        // A stamp kept whole: never cleaned
        assertFalse(BoostMark.on(ItemType.EKI_STAMP, photo("w")))
        // As saved in the edit screen, on or off, on any photo
        assertFalse(BoostMark.on(ItemType.EKI_STAMP, stamp.copy(cleaned = false)))
        assertTrue(BoostMark.on(ItemType.MANHOLE_CARD, photo("c", cleaned = true)))
        // A card or a goshuin page the app cut is not boosted
        assertFalse(BoostMark.on(ItemType.MANHOLE_CARD, stamp))
        assertFalse(BoostMark.on(ItemType.GOSHUIN, photo("g", role = PhotoKind.GOSHUIN, original = PhotoNames.original("g"))))
        assertFalse(BoostMark.on(ItemType.EKI_STAMP, photo("t", role = PhotoKind.EKITAG, original = PhotoNames.original("t"))))
    }
}
