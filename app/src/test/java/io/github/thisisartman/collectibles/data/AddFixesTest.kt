package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.data.MatrixPictures.Look
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The adding matrix's findings that need the repository (AddMatrixTest, 2026-12-31), on the same world: the app's real
 * repository on a fresh database, a pretend gallery and the matrix's small catalogue. In the usual test run.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AddFixesTest {
    private lateinit var w: MatrixWorld
    private lateinit var fx: Fixture
    private val taken = System.currentTimeMillis() - 2 * 86_400_000L

    @Before fun setUp() = runBlocking { w = MatrixWorld(); fx = Fixture.seed(w) }

    @After fun tearDown() = w.close()

    private suspend fun onItem(p: Photo) = w.dao.find(p.acquisitionId)!!.itemId

    @Test fun `a photo picked again on an item page is known as already there`() = runBlocking {
        val uri = w.photo(Look.STAMP_ON_PAPER, taken)
        val f = w.repo.logFindFromPhoto(fx["yuzawa"], uri)
        w.repo.attachFromGallery(w.ctx, f, uri, PhotoKind.STAMP)
        assertTrue(w.repo.pickedAlreadyHere(fx["yuzawa"], uri))
        // The station's Ekitag is at the same place: the picture is there already too, as a share finds it
        assertTrue(w.repo.pickedAlreadyHere(fx["yuzawaTag"], uri))
        assertFalse(w.repo.pickedAlreadyHere(fx["yuzawa"], w.photo(Look.STAMP_ON_PAPER, taken)))
    }

    @Test fun `Meguri closed while an added photo is copied leaves no find without it`() = runBlocking {
        // Poco, 2027-01-01: closed right after Add 1 photo, Yairo Station was collected with no photo
        val id = fx["yuzawa"]
        assertEquals(0, w.dao.findCount(id))
        val uri = w.photo(Look.STAMP_ON_PAPER, taken)
        val job = launch(Dispatchers.IO, start = CoroutineStart.LAZY) {
            w.repo.addOldPhoto(id, uri, taken, PhotoKind.STAMP, tag = "AddPhotos", timed = true)
        }
        // Closed as soon as the picture is first read
        MatrixGallery.onOpen = { job.cancel() }
        try { job.start(); job.join() } finally { MatrixGallery.onOpen = null }
        assertEquals(0, w.dao.findCount(id))
        assertEquals(0, w.dao.allPhotos().size)
        // Added again, the find and its photo are both there
        assertTrue(w.repo.addOldPhoto(id, uri, taken, PhotoKind.STAMP, tag = "AddPhotos", timed = true))
        assertEquals(1, w.dao.findCount(id))
        assertEquals(id, onItem(w.dao.allPhotos().single()))
    }

    @Test fun `an Ekitag screen added as a station stamp by hand stays a stamp photo on the stamp`() = runBlocking {
        // Owner, 2027-01-01: a Type picked by hand is kept
        val id = fx["yuzawa"]
        assertTrue(w.repo.addOldPhoto(id, w.photo(Look.SCREENSHOT, taken), taken, PhotoKind.STAMP, tag = "AddPhotos", timed = true, asked = true))
        val p = w.dao.allPhotos().single()
        assertEquals(id, onItem(p))
        assertEquals(PhotoKind.STAMP, p.role)
        // Not picked by hand, a screenshot for the stamp goes on the station's Ekitag as before
        assertTrue(w.repo.addOldPhoto(id, w.photo(Look.SCREENSHOT, taken), taken, PhotoKind.EKITAG, tag = "AddPhotos", timed = true))
        assertEquals(fx["yuzawaTag"], onItem(w.dao.allPhotos().single { it.id != p.id }))
    }

    @Test fun `a photo that can't be copied adds no find`() = runBlocking {
        val id = fx["yuzawa"]
        MatrixGallery.entries["gone"] = MatrixGallery.Entry(java.io.File(w.ctx.cacheDir, "gone.jpg"), "PXL_gone.jpg", taken, "DCIM/Camera/", "image/jpeg")
        assertFalse(w.repo.addOldPhoto(id, MatrixGallery.uri("gone"), taken, PhotoKind.STAMP, tag = "AddPhotos", timed = true))
        assertEquals(0, w.dao.findCount(id))
    }

    @Test fun `the same notebook stamp picture saved twice is added once`() = runBlocking {
        val uri = w.photo(Look.STAMP_ON_PAPER, null)
        assertTrue(w.repo.addNotebookStamp(fx["yuzawa"], uri, taken))
        assertFalse(w.repo.addNotebookStamp(fx["yuzawa"], uri, taken))
        assertEquals(1, w.dao.allPhotos().size)
    }

    @Test fun `a card photo chosen after its cover on one visit joins the cover find and collects the card`() = runBlocking {
        val card = fx["card"]
        val cover = w.photo(Look.COVER, taken)
        val f1 = w.repo.findOf(card, taken, timed = true, kind = PhotoKind.MANHOLE)
        w.repo.attachFromGallery(w.ctx, f1, cover, PhotoKind.MANHOLE)
        assertEquals(0, w.dao.collectingFindCount(card))
        val photo = w.photo(Look.CARD, taken + 3 * 60_000L)
        val f2 = w.repo.logFindFromPhoto(card, photo, PhotoKind.STAMP)
        w.repo.attachFromGallery(w.ctx, f2, photo, PhotoKind.STAMP)
        assertEquals(f1, f2)
        assertEquals(1, w.dao.findCount(card))
        assertEquals(1, w.dao.collectingFindCount(card))
    }

    @Test fun `a cover shared to a card not collected is a cover photo that leaves the card to get`() = runBlocking {
        val card = fx["card"]
        w.repo.addShared(card, listOf(w.repo.readShared(w.photo(Look.COVER, taken))), null, PhotoKind.OTHER)
        w.settle()
        assertEquals(PhotoKind.MANHOLE, w.dao.allPhotos().single().role)
        assertEquals(0, w.dao.collectingFindCount(card))
    }

    @Test fun `a screenshot shared to a station's stamp goes on its Ekitag`() = runBlocking {
        val shot = w.photo(Look.SCREENSHOT, taken)
        val paper = w.photo(Look.STAMP_ON_PAPER, taken)
        w.repo.addShared(fx["yuzawa"], listOf(w.repo.readShared(shot), w.repo.readShared(paper)), null, PhotoKind.OTHER)
        w.settle()
        val byName = w.dao.allPhotos().associateBy { it.displayName }
        val s = byName.getValue(MatrixGallery.entries[shot.lastPathSegment]!!.name)
        assertEquals(fx["yuzawaTag"], onItem(s))
        assertEquals(PhotoKind.EKITAG, s.role)
        // The stamp on paper stays on the stamp
        assertEquals(fx["yuzawa"], onItem(byName.getValue(MatrixGallery.entries[paper.lastPathSegment]!!.name)))
    }

    @Test fun `a screenshot chosen on New collectible for a station stamp goes on an Ekitag`() = runBlocking {
        val shot = w.photo(Look.SCREENSHOT, taken)
        val (itemId, findId) = w.repo.addItemWithFind(ItemType.EKI_STAMP, "越後湯沢駅", null, null, null, null, fromPhoto = shot)
        w.repo.addNewItemPhoto(w.ctx, itemId, findId, shot)
        w.settle()
        val p = w.dao.allPhotos().single()
        assertEquals(ItemType.EKITAG, w.dao.item(onItem(p))!!.type)
        assertEquals(PhotoKind.EKITAG, p.role)
    }

    @Test fun `a catalogue row can't change the kind of a collected thing, and says so`() = runBlocking {
        w.repo.logFind(fx["matsudai"], Via.MANUAL)
        val r = w.catalogue.importCatalogText("type,catalog_key,name_ja,prefecture,lat,lng\nGOSHUIN,EKI_STAMP:まつだい駅,まつだい駅,新潟県,37.132214,138.613731")
        assertEquals(ItemType.EKI_STAMP, w.dao.item(fx["matsudai"])!!.type)
        assertEquals(1, r.skipped.size)
        assertEquals(1, r.kindsKept)
        assertTrue(r.skipped.single(), r.skipped.single().contains("EKI_STAMP:まつだい駅"))
    }

    @Test fun `a find added by Add photos and then removed is known as gone`() = runBlocking {
        // Poco retest of 0.8.5: removed from its page, the find was still listed after Add on Back
        val id = fx["yuzawa"]
        val find = w.repo.addOldPhotoFind(id, w.photo(Look.STAMP_ON_PAPER, taken), taken, PhotoKind.STAMP, tag = "AddPhotos", timed = true)!!
        assertEquals(id, w.dao.find(find)!!.itemId)
        assertTrue(w.repo.goneFinds(listOf(find)).isEmpty())
        w.repo.removeItem(id, alsoItem = false)
        assertEquals(setOf(find), w.repo.goneFinds(listOf(find)))
    }
}
