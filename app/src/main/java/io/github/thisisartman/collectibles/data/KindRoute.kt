package io.github.thisisartman.collectibles.data

/**
 * Which thing a photo goes on once its kind is known (owner, 2026-12-31: an Ekitag was recorded as the station's stamp,
 * or a stamp as the Ekitag). A station has a stamp per company and an Ekitag per line or company, each a thing of its
 * own: an Ekitag photo picked for a station's stamp goes on the station's Ekitag, and a stamp photo picked for an
 * Ekitag goes on the station's stamp. The photo's kind decides, never the thing that happened to be picked or listed
 * first. Pure, for tests.
 */
object KindRoute {
    sealed interface To {
        /** The thing the photo goes on: the one picked, or the right one at its station. */
        data class Item(val id: String) : To
        /**
         * An Ekitag photo at a station with no Ekitag on the phone ("No Ekitag in the catalogue yet"): a new Ekitag of
         * your own at [stationId]'s station, as the station page files a screenshot ([io.github.thisisartman.collectibles.ui.MainViewModel.fileTagNow]).
         */
        data class NewTag(val stationId: String) : To
    }

    /**
     * Where a photo of [kind] picked for [item] goes. [here]: the things at the same place (the station's stamps and
     * Ekitags; [item] may be among them). Between several, the one of [item]'s company; a station's main stamp (no
     * company in its catalogue key) takes the main Ekitag; else the first, never a new one of your own beside them. A
     * stamp photo with no stamp to go to stays where it was picked.
     */
    fun route(item: io.github.thisisartman.collectibles.data.Item, kind: String, here: List<io.github.thisisartman.collectibles.data.Item>): To {
        val others = here.filter { it.id != item.id }
        return when {
            item.type == ItemType.EKI_STAMP && kind == PhotoKind.EKITAG ->
                others.filter { it.type == ItemType.EKITAG }.let { tags -> if (tags.isEmpty()) To.NewTag(item.id) else To.Item((pick(item, tags) ?: tags.first()).id) }
            item.type == ItemType.EKITAG && kind == PhotoKind.STAMP ->
                To.Item(pick(item, others.filter { it.type == ItemType.EKI_STAMP })?.id ?: item.id)
            else -> To.Item(item.id)
        }
    }

    /**
     * The Ekitag a station's [stamp] shows beside it, of the [tags] at its station: its own company's, chosen as a photo
     * is routed, and only when that tag picks this stamp back among the station's [stamps] (kind-swap leftover,
     * 2026-12-31: at a station of several companies every stamp showed the same company's tag, and the other tag had no
     * square). Null when it has none of its own; that tag then shows on its own.
     */
    fun tagOf(
        stamp: io.github.thisisartman.collectibles.data.Item, stamps: List<io.github.thisisartman.collectibles.data.Item>,
        tags: List<io.github.thisisartman.collectibles.data.Item>,
    ): io.github.thisisartman.collectibles.data.Item? {
        val tag = pick(stamp, tags) ?: return null
        return tag.takeIf { stamps.size <= 1 || pick(it, stamps)?.id == stamp.id }
    }

    private fun operator(i:io.github.thisisartman.collectibles.data.Item) = EkitagScreen.operatorOf(i.type, i.catalogKey, i.lineName)

    /** A station's main row: its catalogue key names no company (`EKI_STAMP:十日町駅`), and it splits from nothing. */
    private fun main(i: io.github.thisisartman.collectibles.data.Item) = i.parentItemId == null && i.catalogKey?.split(':')?.size == 2

    private fun pick(from: io.github.thisisartman.collectibles.data.Item, cands: List<io.github.thisisartman.collectibles.data.Item>): io.github.thisisartman.collectibles.data.Item? {
        cands.singleOrNull()?.let { return it }
        val op = operator(from)
        if (op != null) cands.filter { operator(it) == op }.singleOrNull()?.let { return it }
        if (main(from)) cands.filter(::main).singleOrNull()?.let { return it }
        return null
    }
}
