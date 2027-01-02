package io.github.thisisartman.collectibles.data

object CustomSpots {
    const val DECLINED = "custom_merge_declined"
    data class Match(val spotId: String, val catalogItemId: String) { val key: String get() = "$spotId>$catalogItemId" }
    data class Plan(val moves: List<StationRepair.Change.FindItem>, val notes: Pair<String, String>?, val cover: String?, val drop: String?)
    fun nameKey(name: String): String = name
    fun alike(aJa: String, aEn: String?, bJa: String, bEn: String?, metres: Double?): Boolean = false
    fun fits(type: ItemType, roles: Set<String>, placeKind: String?): Boolean = false
    fun matches(d: StationRepair.Data, declined: Set<String> = emptySet()): List<Match> = emptyList()
    fun merge(d: StationRepair.Data, m: Match): Plan = Plan(emptyList(), null, null, null)
}
