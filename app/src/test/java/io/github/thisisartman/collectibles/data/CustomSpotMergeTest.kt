package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.data.MatrixPictures.Look
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Custom spots on a phone with data (owner, 2027-01-02): a custom spot made as 0.8.4 made it, then a region download
 * that brings the place. Merge and Skip through the app's real repository on a fresh database.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CustomSpotMergeTest {
    private lateinit var w: MatrixWorld
    private val taken = System.currentTimeMillis() - 3 * 86_400_000L

    private val header = "type,catalog_key,code,name_ja,name_romaji,series,release_date,prefecture,municipality,place_name,address,place_phone,lat,lng,hours_text,closed_days,notes,source_url,line_id,line_name_ja,line_name_romaji,line_seq"
    private val niigata = "EKI_STAMP,,,越後湯沢駅,Echigo-Yuzawa Station,,,新潟県,湯沢町,越後湯沢駅,,,36.935878,138.809423,,,,,JR_JOETSU,上越線,Joetsu Line,20"
    private val saitama = "EKI_STAMP,,,飯能駅,Hannō Station,,,埼玉県,飯能市,飯能駅,,,35.850600,139.318100,,,,,SEIBU_IKEBUKURO,池袋線,Ikebukuro Line,30"

    @Before fun setUp() = runBlocking {
        w = MatrixWorld()
        w.catalogue.importCatalogText(header + "\n" + niigata)
        Unit
    }

    @After fun tearDown() = w.close()

    /** A custom spot as Add photos made one in 0.8.4: a Spot of your own, a station, a stamp photo on its find, a note. */
    private suspend fun oldSpot(name: String): Pair<String, String> {
        val id = w.repo.addItem(ItemType.PLACE, name, null)
        w.repo.setPlaceKind(id, "STATION")
        w.dao.upsertItem(w.dao.item(id)!!.copy(notes = "Stamp by the ticket gate"))
        val find = w.repo.addOldPhotoFind(id, w.photo(Look.STAMP_ON_PAPER, taken), taken, PhotoKind.STAMP, tag = "AddPhotos", timed = true)
        w.settle()
        return id to find!!
    }

    private suspend fun hanno() = w.dao.allItems().single { it.nameJa == "飯能駅" }.id

    @Test fun `a region download that brings the place asks, and Merge keeps the find on it`() = runBlocking {
        val (spot, find) = oldSpot("Hanno")
        assertTrue(w.repo.customMatches().isEmpty())
        w.catalogue.importCatalogText(header + "\n" + saitama)
        val station = hanno()
        assertEquals(listOf(CustomSpots.Match(spot, station)), w.repo.customMatches())
        // Asked, never moved by itself
        assertEquals(spot, w.dao.find(find)!!.itemId)

        w.repo.answerCustomMatch(CustomSpots.Match(spot, station), merge = true)
        assertNull(w.dao.item(spot))
        val moved = w.dao.find(find)!!
        assertEquals(station, moved.itemId)
        assertEquals(taken, moved.acquiredAt)
        assertEquals("Stamp by the ticket gate", moved.notes)
        assertEquals(1, w.dao.photosOfFind(find).size)
        assertEquals(PhotoKind.STAMP, w.dao.photosOfFind(find).single().role)
        // The station takes catalogue updates as before: merging is not an edit of its details
        assertNull(w.dao.item(station)!!.editedAt)
        assertTrue(w.repo.customMatches().isEmpty())
    }

    @Test fun `Skip keeps both and is not asked again, and the page menu still offers the merge`() = runBlocking {
        val (spot, find) = oldSpot("はんのう")
        w.catalogue.importCatalogText(header + "\n" + saitama)
        val station = hanno()
        val m = w.repo.customMatches().single()
        assertEquals(CustomSpots.Match(spot, station), m)
        w.repo.answerCustomMatch(m, merge = false)
        assertTrue(w.repo.customMatches().isEmpty())
        assertNotNull(w.dao.item(spot))
        assertEquals(spot, w.dao.find(find)!!.itemId)
        // An update of the region later still does not ask about the same pair
        w.catalogue.importCatalogText(header + "\n" + saitama)
        assertTrue(w.repo.customMatches().isEmpty())
        // The spot's page menu still offers Merge with the same place, and Merge from there works
        val later = w.repo.customMergeFor(spot)
        assertEquals(m, later?.match)
        w.repo.answerCustomMatch(later!!.match, merge = true)
        assertNull(w.dao.item(spot))
        assertEquals(station, w.dao.find(find)!!.itemId)
    }

    @Test fun `a custom spot nothing matches stays as it was after an update`() = runBlocking {
        val (spot, find) = oldSpot("Takedera")
        w.catalogue.importCatalogText(header + "\n" + saitama)
        assertTrue(w.repo.customMatches().isEmpty())
        assertEquals(spot, w.dao.find(find)!!.itemId)
        assertEquals("Takedera", w.dao.item(spot)!!.nameJa)
        assertEquals(1, w.dao.photosOfFind(find).size)
    }
}
