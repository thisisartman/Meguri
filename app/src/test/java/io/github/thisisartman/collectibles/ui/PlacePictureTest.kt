package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Origin
import io.github.thisisartman.collectibles.data.PhotoKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** #293 (owner, 2026-11-30): a place's picture comes from what you collected there. */
class PlacePictureTest {
    private fun row(
        id: String, type: ItemType, firstAt: Long? = null, first: String? = null,
        cover: String? = null, coverRole: String? = null,
    ) = ItemRow(
        Item(id = id, type = type, nameJa = id, origin = Origin.USER, lat = 37.0, lng = 139.0, createdAt = 1, updatedAt = 1),
        findCount = if (firstAt != null) 1 else 0, lastAt = firstAt, photoUri = cover ?: first,
        firstAt = firstAt, coverUri = cover, coverRole = coverRole, firstPhotoUri = first,
    )

    @Test fun nothingCollectedKeepsTheIcon() {
        assertNull(Places.picture(listOf(row("stamp", ItemType.MUSEUM_STAMP), row("goshuin", ItemType.GOSHUIN))))
    }

    @Test fun theThingCollectedFirstGivesThePicture() {
        // Hakkaisan Ropeway: the stamp first, the goshuin a day later, whatever order the place lists them in
        val things = listOf(
            row("goshuin", ItemType.GOSHUIN, firstAt = 200, first = "goshuin.jpg"),
            row("stamp", ItemType.MUSEUM_STAMP, firstAt = 100, first = "stamp.jpg"),
        )
        assertEquals("stamp.jpg", Places.picture(things))
    }

    @Test fun aCoverTheAppSetDoesNotBeatTheFirstFind() {
        // The goshuin's page became its cover by itself (AutoCover); the stamp was still collected first
        val things = listOf(
            row("stamp", ItemType.MUSEUM_STAMP, firstAt = 100, first = "stamp.jpg"),
            row("goshuin", ItemType.GOSHUIN, firstAt = 200, first = "goshuin.jpg", cover = "goshuin.jpg", coverRole = PhotoKind.STAMP),
        )
        assertEquals("stamp.jpg", Places.picture(things))
    }

    @Test fun aCoverYouChoseWinsAndIsKept() {
        val things = listOf(
            row("stamp", ItemType.MUSEUM_STAMP, firstAt = 100, first = "stamp.jpg"),
            row("goshuin", ItemType.GOSHUIN, firstAt = 200, first = "goshuin.jpg", cover = "view.jpg", coverRole = PhotoKind.PLACE),
        )
        assertEquals("view.jpg", Places.picture(things))
    }

    @Test fun twoChosenCoversTheFirstFindsWins() {
        val things = listOf(
            row("goshuin", ItemType.GOSHUIN, firstAt = 200, cover = "b.jpg", coverRole = PhotoKind.OTHER),
            row("stamp", ItemType.MUSEUM_STAMP, firstAt = 100, cover = "a.jpg", coverRole = PhotoKind.STAMP),
        )
        assertEquals("a.jpg", Places.picture(things))
    }

    @Test fun theFirstThingsOwnCoverStandsForIt() {
        val things = listOf(
            row("card", ItemType.MANHOLE_CARD, firstAt = 100, first = "card.jpg", cover = "card-auto.jpg", coverRole = PhotoKind.STAMP),
            row("stamp", ItemType.MUSEUM_STAMP, firstAt = 200, first = "stamp.jpg"),
        )
        assertEquals("card-auto.jpg", Places.picture(things))
    }

    @Test fun removingTheFirstFindFallsToTheNext() {
        val before = listOf(
            row("stamp", ItemType.MUSEUM_STAMP, firstAt = 100, first = "stamp.jpg"),
            row("goshuin", ItemType.GOSHUIN, firstAt = 200, first = "goshuin.jpg"),
            row("card", ItemType.MANHOLE_CARD, firstAt = 300, first = "card.jpg"),
        )
        assertEquals("stamp.jpg", Places.picture(before))
        val after = listOf(row("stamp", ItemType.MUSEUM_STAMP)) + before.drop(1)
        assertEquals("goshuin.jpg", Places.picture(after))
    }

    @Test fun aFirstFindWithNoPhotoFallsToTheNextWithOne() {
        val things = listOf(
            row("stamp", ItemType.MUSEUM_STAMP, firstAt = 100),
            row("goshuin", ItemType.GOSHUIN, firstAt = 200, first = "goshuin.jpg"),
        )
        assertEquals("goshuin.jpg", Places.picture(things))
    }

    @Test fun sameDayKeepsThePlacesOrder() {
        val things = listOf(
            row("stamp", ItemType.EKI_STAMP, firstAt = 100, first = "stamp.jpg"),
            row("card", ItemType.MANHOLE_CARD, firstAt = 100, first = "card.jpg"),
        )
        assertEquals("stamp.jpg", Places.picture(things))
    }

    @Test fun aStationsEkitagComesBeforeItsStamp() {
        // 0.8.3 (owner, 2026-12-08): the Ekitag's plain cut is the station's picture, even when the stamp came first
        val things = listOf(
            row("stamp", ItemType.EKI_STAMP, firstAt = 100, first = "stamp.jpg"),
            row("tag", ItemType.EKITAG, firstAt = 200, first = "tag.jpg"),
        )
        assertEquals("tag.jpg", Places.picture(things))
    }

    @Test fun anEkitagKeptAsTheStampsCoverCounts() {
        // Urasa (Poco, 2026-12-08): the plain cut sits on the stamp as its cover, an older titled one on the Ekitag
        val things = listOf(
            row("stamp", ItemType.EKI_STAMP, firstAt = 100, first = "stamp.jpg", cover = "plain.jpg", coverRole = PhotoKind.EKITAG),
            row("tag", ItemType.EKITAG, firstAt = 200, first = "titled.jpg"),
        )
        assertEquals("plain.jpg", Places.picture(things))
    }

    @Test fun aCoverYouChoseStillBeatsTheEkitag() {
        val things = listOf(
            row("stamp", ItemType.EKI_STAMP, firstAt = 100, first = "stamp.jpg", cover = "platform.jpg", coverRole = PhotoKind.PLACE),
            row("tag", ItemType.EKITAG, firstAt = 200, first = "tag.jpg"),
        )
        assertEquals("platform.jpg", Places.picture(things))
    }

    @Test fun anEkitagWithNoPictureFallsToTheStamp() {
        val things = listOf(
            row("stamp", ItemType.EKI_STAMP, firstAt = 100, first = "stamp.jpg"),
            row("tag", ItemType.EKITAG, firstAt = 200),
        )
        assertEquals("stamp.jpg", Places.picture(things))
    }

    @Test fun aLonePlaceShowsItsFirstStampEverywhere() {
        // Hakkaisan as one Place: the stamp photo first, a goshuin later (the latest photo, its photoUri)
        val place = row("ropeway", ItemType.PLACE, firstAt = 100, first = "stamp.jpg").copy(photoUri = "goshuin.jpg")
        assertEquals("stamp.jpg", Places.picture(listOf(place)))
        assertEquals("stamp.jpg", Places.ownPicture(place).photoUri)
        assertEquals("stamp.jpg", Places.asPlace(place, Places.pictures(listOf(place))).photoUri)
    }

    @Test fun aPlaceThingInMyBookShowsItsPlacesPicture() {
        val place = row("ropeway", ItemType.PLACE, firstAt = 200, first = "ropeway-latest.jpg")
        val goshuin = row("goshuin", ItemType.GOSHUIN, firstAt = 100, first = "goshuin.jpg")
        val pictures = Places.pictures(listOf(place, goshuin))
        assertEquals("goshuin.jpg", Places.asPlace(place, pictures).photoUri)
        // Anything else keeps its own picture
        assertEquals("goshuin.jpg", Places.asPlace(goshuin, pictures).photoUri)
        assertEquals(goshuin, Places.asPlace(goshuin, pictures))
    }
}
