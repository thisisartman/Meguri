package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** Reports from an item's page are a ready email with a fixed subject and body (0.8.5, item pages phase 3). */
class CatalogueReportTest {
    private val card = Item(
        id = "c", type = ItemType.MANHOLE_CARD, code = "15-100-A001", nameJa = "新潟市 古町", nameRomaji = "Niigata Furumachi",
        origin = Origin.CSV_IMPORT, lat = 37.9226, lng = 139.0457, placeName = "新潟古町まちみなと情報館",
        municipality = "新潟市", address = "新潟県新潟市中央区古町通5番町", createdAt = 1, updatedAt = 1,
    )
    private val stamp = Item(
        id = "s", type = ItemType.EKI_STAMP, nameJa = "長岡駅", nameRomaji = "Nagaoka", origin = Origin.CSV_IMPORT,
        municipality = "長岡市", lat = 37.4473, lng = 138.8513, createdAt = 1, updatedAt = 1,
    )
    private val spot = Item(id = "u", type = ItemType.PLACE, nameJa = "My spot", origin = Origin.USER, createdAt = 1, updatedAt = 1)

    private fun report(
        issue: ReportIssue = ReportIssue.OUT_OF_STOCK,
        whenAt: ReportWhen = ReportWhen.Now,
        note: String = "",
        item: Item = card,
    ) = Report(issue, whenAt, note, item, appVersion = "0.8.5 (85)", today = LocalDate.of(2027, 1, 3))

    @Test fun subjectFollowsTheFixedFormat() =
        assertEquals("[Meguri feedback] Availability: 15-100-A001 新潟古町まちみなと情報館, out of stock", CatalogueReport.subject(report()))

    /** The owner's feedback collector picks mails by the feedback tag, so reports carry the same one. */
    @Test fun subjectStartsWithTheFeedbackTag() {
        assertEquals("[Meguri feedback]", CatalogueReport.MAIL_TAG)
        ReportIssue.entries.forEach { assertTrue(CatalogueReport.subject(report(issue = it)).startsWith(CatalogueReport.MAIL_TAG + " ")) }
    }

    @Test fun bodyHasEveryFieldInOrder() {
        val lines = CatalogueReport.body(report(whenAt = ReportWhen.Until(LocalDate.of(2027, 1, 10)), note = "箱が空")).lines()
        assertEquals(
            listOf("Issue:", "When:", "Note:", "Item:", "Code:", "Place:", "Address:", "App:", "Date:"),
            lines.filter { it.contains(':') }.map { it.substringBefore(':') + ":" }.take(9),
        )
        assertTrue("When: until 2027-01-10" in lines)
        assertTrue("Note: 箱が空" in lines)
        assertTrue("Item: 新潟市 古町 (Niigata Furumachi), 15-100-A001" in lines)
        assertTrue("App: Meguri 0.8.5 (85)" in lines)
        assertTrue("Date: 2027-01-03" in lines)
    }

    @Test fun gapsAndOddNotesStillGiveOneLineSubject() {
        val r = report(item = card.copy(code = null, placeName = null, municipality = null, address = null), note = "a, \"b\"\nc: d")
        val subject = CatalogueReport.subject(r)
        assertFalse('\n' in subject)
        assertEquals("[Meguri feedback] Availability: 新潟市 古町, out of stock", subject)
        val body = CatalogueReport.body(r)
        assertTrue(body.contains("Code: -"))
        assertTrue(body.contains("Place: -"))
        assertTrue(body.contains("Address: -"))
        assertTrue("the note stays on its own line", body.lines().contains("Note: a, \"b\" c: d"))
        assertEquals(9, body.lines().count { it.isNotBlank() })
    }

    @Test fun emptyNoteIsADash() = assertTrue(CatalogueReport.body(report()).lines().contains("Note: -"))

    @Test fun noPositionOfTheReporterIsSent() {
        ReportIssue.entries.forEach { issue ->
            assertFalse(issue.name, Regex("""\d+\.\d{4,}""").containsMatchIn(CatalogueReport.body(report(issue = issue)).substringBefore("Item:")))
        }
        assertFalse(CatalogueReport.body(report(issue = ReportIssue.HOURS_WRONG)).contains("Position:"))
    }

    @Test fun everyIssueNamesItsKindAndItself() {
        ReportIssue.entries.forEach { issue ->
            val subject = CatalogueReport.subject(report(issue = issue))
            assertTrue(subject, subject.startsWith("[Meguri feedback] " + issue.kind.mailLabel + ": "))
            assertTrue(subject, subject.endsWith(", " + issue.mailText))
            assertTrue(CatalogueReport.body(report(issue = issue)).lines().contains("Issue: " + issue.mailText))
        }
    }

    @Test fun whenIsWrittenForAvailabilityOnly() {
        val range = ReportWhen.Between(LocalDate.of(2027, 1, 10), LocalDate.of(2027, 1, 20))
        assertTrue(CatalogueReport.body(report(whenAt = range)).lines().contains("When: 2027-01-10 to 2027-01-20"))
        assertTrue(CatalogueReport.body(report()).lines().contains("When: now"))
        assertTrue(CatalogueReport.body(report(issue = ReportIssue.NAME, whenAt = range)).lines().contains("When: -"))
    }

    @Test fun aStationStampUsesItsNameAndTown() {
        assertEquals("[Meguri feedback] Correction: 長岡駅 長岡市, hours", CatalogueReport.subject(report(issue = ReportIssue.HOURS, item = stamp)))
        val lines = CatalogueReport.body(report(issue = ReportIssue.HOURS, item = stamp)).lines()
        assertTrue("Code: -" in lines)
        assertTrue("Place: 長岡市" in lines)
    }

    // Poco check, 2027-01-02: Urasa Station's report subject read "浦佐駅 浦佐駅"
    @Test fun aPlaceNamedLikeTheItemIsNotRepeated() {
        val urasa = stamp.copy(nameJa = "浦佐駅", placeName = "浦佐駅", municipality = null)
        val alone = CatalogueReport.subject(report(issue = ReportIssue.OTHER, item = urasa))
        assertTrue(alone, alone.endsWith("Availability: 浦佐駅, something else"))
        // The town stands in for a place named like the item
        val town = CatalogueReport.subject(report(issue = ReportIssue.OTHER, item = urasa.copy(municipality = "南魚沼市")))
        assertTrue(town, town.endsWith("Availability: 浦佐駅 南魚沼市, something else"))
    }

    @Test fun aSpotWithNothingKnownHasNoStraySpaces() {
        assertEquals("[Meguri feedback] Availability: My spot, something else", CatalogueReport.subject(report(issue = ReportIssue.OTHER, item = spot)))
        assertEquals("[Meguri feedback] Add: My spot, new place", CatalogueReport.subject(report(issue = ReportIssue.NEW_PLACE, item = spot)))
        assertTrue(CatalogueReport.body(report(issue = ReportIssue.NEW_PLACE, item = spot)).lines().contains("Position: -"))
    }

    @Test fun addCarriesTheItemsMapPositionAfterTheItem() {
        val body = CatalogueReport.body(report(issue = ReportIssue.NEW_ITEM))
        assertTrue(body.substringAfter("Item:").lines().contains("Position: 37.9226, 139.0457"))
    }

    @Test fun everyKindHasIssuesAndAvailabilityHasFive() {
        assertEquals(5, ReportIssue.of(ReportKind.AVAILABILITY).size)
        assertEquals(5, ReportIssue.of(ReportKind.CORRECTION).size)
        assertEquals(2, ReportIssue.of(ReportKind.ADD).size)
        ReportKind.entries.forEach { assertTrue(ReportIssue.of(it).isNotEmpty()) }
    }

    @Test fun labelNamesTheItem() {
        assertEquals("新潟市 古町 (Niigata Furumachi), 15-100-A001", CatalogueReport.label(card))
        assertEquals("彌彦神社", CatalogueReport.label(card.copy(code = null, nameRomaji = null, nameJa = "彌彦神社")))
    }

    @Test fun mailtoCarriesAddressSubjectAndBody() {
        val uri = CatalogueReport.mailto("a@b.c", "Availability: x, out of stock", "Issue: out of stock\nNote: 50% & more")
        assertEquals("mailto:a@b.c?subject=Availability%3A%20x%2C%20out%20of%20stock&body=Issue%3A%20out%20of%20stock%0ANote%3A%2050%25%20%26%20more", uri)
    }

    @Test fun itemPagesHaveNoGitHubLinkLeft() {
        listOf("ui/PlaceScreen.kt", "ui/ItemPageScreen.kt", "ui/StationTiles.kt").forEach { path ->
            val text = File("src/main/java/io/github/thisisartman/collectibles/$path").readText()
            assertFalse(path, text.contains("github.com"))
            assertFalse(path, text.contains("CatalogueReport.url"))
        }
    }
}
