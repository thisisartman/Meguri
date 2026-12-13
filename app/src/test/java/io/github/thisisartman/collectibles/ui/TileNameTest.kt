package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.ItemType
import org.junit.Assert.assertEquals
import org.junit.Test

class TileNameTest {
    // Owner, 2026-12-09: "Yairo" alone did not say it was a station
    @Test fun stationsKeepStation() = assertEquals("Echigo-Horinouchi Station", TileName.short("Echigo-Horinouchi Station", ItemType.EKI_STAMP, false))
    @Test fun anEkitagKeepsItsStationName() = assertEquals("Urasa Station", TileName.short("Urasa Station", ItemType.EKITAG, false))
    @Test fun roadsideStationsLoseThePrefix() = assertEquals("Kurosu Ten Tsuki", TileName.short("Michi-no-Eki Kurosu Ten Tsuki", ItemType.ROADSIDE_STATION, false))
    @Test fun japaneseRoadsideLosesItsPrefix() = assertEquals("ゆのたに", TileName.short("道の駅 ゆのたに", ItemType.ROADSIDE_STATION, true))
    @Test fun japaneseStationsKeep駅() = assertEquals("浦佐駅", TileName.short("浦佐駅", ItemType.EKI_STAMP, true))
    @Test fun cardsLoseTheBracketsSoTheCodeShows() = assertEquals("Niigata-ken A001", TileName.short("Niigata-ken (Ryuiki Gesuido) A001", ItemType.MANHOLE_CARD, false))
    @Test fun japaneseCardsLoseTheBracketsToo() = assertEquals("新潟県 A001", TileName.short("新潟県（流域下水道） A001", ItemType.MANHOLE_CARD, true))
    // Trial 0.8.2: no middle-dot joins on screen; the data keeps them, the tile shows a comma
    @Test fun cardsShowACommaForTheDot() = assertEquals("Nagaoka, Kaen doki", TileName.short("Nagaoka · Kaen doki", ItemType.MANHOLE_CARD, false))
}
