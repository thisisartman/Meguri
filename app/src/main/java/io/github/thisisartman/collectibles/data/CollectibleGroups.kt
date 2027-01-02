package io.github.thisisartman.collectibles.data

/**
 * The groups collectibles sit in (owner, 2026-12-15, board 17): Stamps, Cards and Your own. Places and Spots hold
 * collectibles and are not in a group. Built-in categories have a fixed group; your own take the one picked when they
 * were made (`collection_type.group_key`), and older ones without it follow their icon.
 *
 * Ekitag is a digital stamp, so it sits in Stamps (owner, 2027-01-02); there was a Digital group before. A category of
 * your own saved in it keeps [LEGACY_DIGITAL] in the database and in backups, and is read as Stamps and as collected
 * on the phone ([CollectibleGroups.onPhone]); nothing is rewritten, so an older backup or app still reads it.
 */
enum class CollectibleGroup(val key: String?) {
    STAMPS("stamps"), CARDS("cards"), OWN(null);

    companion object {
        /** The order groups are listed in, Your own last. */
        val ORDER = listOf(STAMPS, CARDS, OWN)

        /** The stored key of the Digital group, folded into Stamps on 2027-01-02. */
        const val LEGACY_DIGITAL = "digital"

        fun ofKey(key: String?): CollectibleGroup =
            if (key == LEGACY_DIGITAL) STAMPS else entries.firstOrNull { it.key != null && it.key == key } ?: OWN
    }
}

/**
 * Whether an item is a card: a built-in card kind, or one of your own in the Cards group ([group]; pass
 * `CollectibleGroups.of(category)` for a CUSTOM item). Every card can hold its back (owner, 2026-12-21).
 */
fun isCardKind(type: ItemType, group: CollectibleGroup?): Boolean =
    CollectibleGroups.of(type) == CollectibleGroup.CARDS || (type == ItemType.CUSTOM && group == CollectibleGroup.CARDS)

object CollectibleGroups {
    /** Null for a Place or Spot, and for CUSTOM: a category of your own carries its group itself. */
    fun of(type: ItemType): CollectibleGroup? = when (type) {
        ItemType.EKI_STAMP, ItemType.MUSEUM_STAMP, ItemType.GOSHUIN, ItemType.ROADSIDE_STATION, ItemType.FERRY_STAMP, ItemType.EKITAG -> CollectibleGroup.STAMPS
        ItemType.MANHOLE_CARD, ItemType.DAM_CARD, ItemType.PLACE_CARD -> CollectibleGroup.CARDS
        ItemType.CUSTOM, ItemType.PLACE -> null
    }

    /** A category of your own: the group picked when it was made, else the one its icon suggests. */
    fun of(c: CollectionType): CollectibleGroup = when {
        c.groupKey != null -> CollectibleGroup.ofKey(c.groupKey)
        c.icon in setOf("card", "manhole", "dam") -> CollectibleGroup.CARDS
        c.icon in setOf("stamp", "museum", "station", "goshuin", "ekitag") -> CollectibleGroup.STAMPS
        else -> CollectibleGroup.OWN
    }

    /**
     * Collected on the phone, not on paper (an Ekitag): no opening hours, no sentence for the staff, and a phone mark
     * beside its name in Stamps. One of your own is when it sat in the Digital group: saved there, or made before groups
     * with the Ekitag icon (the icon decided then). One made in Stamps with the Ekitag icon stays a paper stamp, as before.
     */
    fun onPhone(type: ItemType, custom: CollectionType?): Boolean = when (type) {
        ItemType.EKITAG -> true
        ItemType.CUSTOM -> custom?.let { onPhone(it) } ?: false
        else -> false
    }

    fun onPhone(c: CollectionType): Boolean =
        c.groupKey == CollectibleGroup.LEGACY_DIGITAL || (c.groupKey == null && c.icon == "ekitag")

    /** The group of an item: a built-in type's own, else its category's ([custom], null when not known). */
    fun ofItem(type: ItemType, custom: CollectionType?): CollectibleGroup? = of(type) ?: custom?.let { of(it) }

    /** True for a sub-category (it has a parent), false for a category. */
    fun isSub(c: CollectionType) = c.parentType != null

    /** The sub-categories of a built-in type (parent = its name) or of a category of your own (parent = its id). */
    fun subsOf(parent: String, all: List<CollectionType>) = all.filter { it.parentType == parent }.sortedBy { it.createdAt }

    /** Ekitag starts with these two (Regular means none); station stamps and the rest start with none. */
    const val EKITAG_LIMITED = "sub:ekitag:limited"
    const val EKITAG_CUSTOM = "sub:ekitag:custom"

    fun builtInSubs(now: Long) = listOf(
        CollectionType(EKITAG_LIMITED, "Limited edition", "限定デザイン", 0xFFE0B252, "ekitag", hasCost = false, createdAt = now, parentType = ItemType.EKITAG.name),
        CollectionType(EKITAG_CUSTOM, "Custom design", "カスタムデザイン", 0xFFE0B252, "ekitag", hasCost = false, createdAt = now + 1, parentType = ItemType.EKITAG.name),
    )

    /** The built-in sub-categories missing from [have], by id, so a removed one is not seeded back by name. */
    fun missingBuiltIns(have: List<CollectionType>, now: Long, seeded: Boolean): List<CollectionType> =
        if (seeded) emptyList() else builtInSubs(now).filter { b -> have.none { it.id == b.id } }
}
