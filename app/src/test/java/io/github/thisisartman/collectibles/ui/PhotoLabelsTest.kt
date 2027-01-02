package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Photo
import io.github.thisisartman.collectibles.data.PhotoKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Item pages, Task 5.7: a label on every photo, default labels per kind of place, and labels you type joining the list. */
class PhotoLabelsTest {
    private fun photo(role: String, label: String? = null) = Photo(id = "p", acquisitionId = "f", contentUri = "content://p", role = role, createdAt = 1, label = label)

    @Test fun stationDefaultsInOrder() {
        val want = listOf(PhotoKind.STAMP, PhotoKind.EKITAG, PhotoKind.PLACE, PhotoKind.SIGN)
        assertEquals(want, defaultLabels(ItemType.EKI_STAMP, card = false))
        assertEquals(want, defaultLabels(ItemType.EKITAG, card = false))
    }

    @Test fun cardPlaceDefaults() {
        assertEquals(listOf(PhotoKind.STAMP, PhotoKind.BACK, PhotoKind.MANHOLE, PhotoKind.PLACE), defaultLabels(ItemType.MANHOLE_CARD, card = true))
        assertEquals(listOf(PhotoKind.STAMP, PhotoKind.BACK, PhotoKind.MANHOLE, PhotoKind.PLACE), defaultLabels(ItemType.DAM_CARD, card = true))
    }

    @Test fun otherKindsStartWithTheirOwnPhotoSlots() {
        assertEquals(photoKinds(ItemType.GOSHUIN), defaultLabels(ItemType.GOSHUIN, card = false))
        assertEquals(photoKinds(ItemType.ROADSIDE_STATION), defaultLabels(ItemType.ROADSIDE_STATION, card = false))
        assertEquals(photoKinds(ItemType.PLACE), defaultLabels(ItemType.PLACE, card = false))
    }

    @Test fun aTypedLabelJoinsTheChoicesForStationsOnly() {
        val used = listOf(UsedLabel("Platform sign", ItemType.EKI_STAMP, card = false))
        assertTrue(LabelChoice.Typed("Platform sign") in labelChoices(ItemType.EKITAG, false, used))
        assertFalse(LabelChoice.Typed("Platform sign") in labelChoices(ItemType.GOSHUIN, false, used))
        assertFalse(LabelChoice.Typed("Platform sign") in labelChoices(ItemType.MANHOLE_CARD, true, used))
        // The defaults come first, then each typed label once
        val choices = labelChoices(ItemType.EKI_STAMP, false, used + used)
        assertEquals(LabelChoice.Role(PhotoKind.STAMP), choices.first())
        assertEquals(1, choices.count { it == LabelChoice.Typed("Platform sign") })
    }

    @Test fun labelTextPrefersTheTypedLabel() {
        assertEquals(LabelText.Typed("Platform sign"), labelText(photo(PhotoKind.PLACE, "Platform sign"), ItemType.EKI_STAMP))
        assertEquals(LabelText.Kind(R.string.kind_station), labelText(photo(PhotoKind.PLACE), ItemType.EKI_STAMP))
        assertEquals(LabelText.Typed("Gundam"), labelText(photo(OTHER_PREFIX + "Gundam"), ItemType.EKI_STAMP))
    }

    @Test fun typingALabelOnACoverKeepsItACover() {
        val (role, label) = applyLabel(photo(PhotoKind.MANHOLE), LabelChoice.Typed(" My cover "))
        assertEquals(PhotoKind.MANHOLE, role)
        assertEquals("My cover", label)
    }

    @Test fun pickingADefaultSetsTheRoleAndClearsTheLabel() {
        val (role, label) = applyLabel(photo(PhotoKind.PLACE, "Platform sign"), LabelChoice.Role(PhotoKind.SIGN))
        assertEquals(PhotoKind.SIGN, role)
        assertNull(label)
    }

    @Test fun theChoiceAPhotoShowsAsPicked() {
        assertEquals(LabelChoice.Typed("Platform sign"), currentChoice(photo(PhotoKind.PLACE, "Platform sign")))
        assertEquals(LabelChoice.Role(PhotoKind.STAMP), currentChoice(photo(PhotoKind.STAMP)))
    }
}
