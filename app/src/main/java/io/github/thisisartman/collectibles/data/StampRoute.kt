package io.github.thisisartman.collectibles.data

/**
 * Where a photo sorted as a stamp or a goshuin goes when it was meant for your own Place (#296, owner 2026-12-01,
 * options (a) and (b)). A Place no longer keeps a stamp or a goshuin as a photo of its own: grouping by place does
 * that job. So the photo goes to the thing at the place that collects it ([Route.To]), or, when there is none, the
 * import review offers to add your own stamp or goshuin there ([Route.Offer]). Any other photo stays where it was
 * meant ([Route.Stay]). Pure, for tests.
 */
object StampRoute {
    sealed interface Route {
        /** Not a Place's stamp or goshuin: added as before. */
        data object Stay : Route

        /** To [itemId], the thing at the place that collects it, as its main photo ([kind]). */
        data class To(val itemId: String, val kind: String) : Route

        /** Nothing at the place collects it: a new item of [type] of your own could, its main photo being [kind]. */
        data class Offer(val type: ItemType, val kind: String) : Route
    }

    /** The things a stamp is collected as: a station stamp, a museum stamp or a roadside station's stamp. */
    val STAMP_TYPES = setOf(ItemType.EKI_STAMP, ItemType.MUSEUM_STAMP, ItemType.ROADSIDE_STATION, ItemType.FERRY_STAMP)

    /** The types that collect a photo of [kind], or null for a kind that isn't a stamp or a goshuin. */
    fun collectors(kind: String): Set<ItemType>? = when (kind.trim().lowercase()) {
        PhotoKind.STAMP -> STAMP_TYPES
        PhotoKind.GOSHUIN -> setOf(ItemType.GOSHUIN)
        else -> null
    }

    /** Your own item made for [kind] when nothing at the place collects it: a stamp is a museum stamp (as a photo's text suggests one). */
    fun ownType(kind: String): ItemType = if (kind.trim().lowercase() == PhotoKind.GOSHUIN) ItemType.GOSHUIN else ItemType.MUSEUM_STAMP

    /**
     * Where a photo of [kind] meant for [target] goes. [here] is everything at [target]'s place, in the place page's
     * order (a station's stamp first); [target] itself may be in it. Of several things that collect it, the first in
     * that order is chosen, so the same file always goes to the same thing. The photo is that thing's main photo,
     * [PhotoKind.STAMP], which is a goshuin's own square too.
     */
    fun route(target: Item, kind: String, here: List<Item>): Route {
        if (target.type != ItemType.PLACE) return Route.Stay
        val want = collectors(kind) ?: return Route.Stay
        val to = here.firstOrNull { it.id != target.id && it.type in want }
        return if (to != null) Route.To(to.id, PhotoKind.STAMP) else Route.Offer(ownType(kind), PhotoKind.STAMP)
    }

    /**
     * One Place's stamp or goshuin photos in a photo file, for the review (#296): [photos] of [kind] meant for
     * [place], going [to] the thing there, or, with [to] null, offered as your own [offer] there.
     */
    data class PlaceRoute(val place: Item, val kind: String, val photos: Int, val to: Item?, val offer: ItemType?) {
        val key: String get() = key(place.id, kind)
    }

    fun key(placeId: String, kind: String) = placeId + "|" + kind.trim().lowercase()

    /**
     * The routes for a photo file's [rows] (#296): only rows meant for one of your own Places already on the phone
     * ([own], by type and name, as the file names them), filed as a stamp or a goshuin. A Place the file itself adds
     * has nothing beside it yet, so its photos stay. [all] is every thing on the phone, grouped into places as Nearby does.
     */
    fun plan(rows: List<PhotoBundle.Row>, own: Map<Pair<ItemType, String>, Item>, all: List<ItemRow>): List<PlaceRoute> {
        val meant = rows.mapNotNull { r ->
            val t = r.target as? PhotoBundle.Target.Own ?: return@mapNotNull null
            val place = own[t.type to t.name]?.takeIf { it.type == ItemType.PLACE } ?: return@mapNotNull null
            if (collectors(r.kind) == null) null else place to r.kind.trim().lowercase()
        }
        if (meant.isEmpty()) return emptyList()
        val places = io.github.thisisartman.collectibles.ui.Places.group(all)
        return meant.groupBy { it }.map { (k, list) ->
            val (place, kind) = k
            val here = places.firstOrNull { p -> p.things.any { it.item.id == place.id } }?.things?.map { it.item }.orEmpty()
            when (val r = route(place, kind, here)) {
                is Route.To -> PlaceRoute(place, kind, list.size, here.first { it.id == r.itemId }, null)
                is Route.Offer -> PlaceRoute(place, kind, list.size, null, r.type)
                Route.Stay -> PlaceRoute(place, kind, list.size, null, null)
            }
        }
    }

    /** The name of your own stamp or goshuin made at [placeName]: "八海山ロープウェーのスタンプ", "Mt. Hakkai Ropeway stamp". */
    fun ownName(kind: String, placeName: String, japanese: Boolean): String {
        val goshuin = kind.trim().lowercase() == PhotoKind.GOSHUIN
        val name = placeName.trim()
        return if (japanese) name + (if (goshuin) "の御朱印" else "のスタンプ") else name + (if (goshuin) " goshuin" else " stamp")
    }
}
