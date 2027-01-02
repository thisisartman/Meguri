package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.AddPhotos

/**
 * Add photos as one screen in three steps (0.8.4 rework, owner 2026-12-23, round 2 Flow): the photos are read, then
 * reviewed in groups ([AddPhotos.plan]), then the same screen stays as the list of what was added. Kept in the view
 * model, so opening an item's page from the list and coming Back finds the list as it was, at the same place.
 *
 * [shots] null while reading ([read] of [total] done). [regionUpdate]: for each region a name read is in (not on the
 * phone yet), true when it is an update, false a download. [before]: the items picked, as they are before Add.
 * [added]: the rows after Add (null before); [photosAdded] the photos copied. [scrollIndex]/[scrollOffset]: where the
 * list after Add was when a row was opened.
 */
data class AddPhotosState(
    val total: Int, val read: Int = 0, val shots: List<AddPhotos.P>? = null,
    val regionUpdate: Map<String, Boolean> = emptyMap(),
    val before: Map<String, AddPhotos.Before> = emptyMap(),
    val added: List<AddPhotos.Added>? = null, val photosAdded: Int = 0,
    val scrollIndex: Int = 0, val scrollOffset: Int = 0,
) {
    enum class Phase { READING, REVIEW, RESULT }

    val phase: Phase get() = when {
        added != null -> Phase.RESULT
        shots == null -> Phase.READING
        else -> Phase.REVIEW
    }

    /** The review's rows, grouped by what will happen. */
    fun rows(now: Long = System.currentTimeMillis(), typeOf: (String) -> io.github.thisisartman.collectibles.data.ItemType? = { null }): List<AddPhotos.Row> =
        AddPhotos.plan(shots.orEmpty(), before, now, typeOf)

    /** The items picked whose state before Add is not known yet. */
    val missing: Set<String> get() = shots.orEmpty().filter { !it.skipped }
        .flatMap { p -> listOfNotNull(p.chosen?.itemId) + p.cands.mapNotNull { it.itemId } }.filter { it !in before }.toSet()

    /** One photo changed (an answer, the sheet's Done, Skip, Put back). */
    fun change(uri: String, f: (AddPhotos.P) -> AddPhotos.P): AddPhotosState =
        if (added != null) this else copy(shots = shots?.map { if (it.uri == uri) f(it) else it })

    /** After Add: the screen stays, as the list of what was added, from its top. */
    fun addedAs(rows: List<AddPhotos.Added>, photos: Int): AddPhotosState =
        copy(added = rows, photosAdded = photos, scrollIndex = 0, scrollOffset = 0)

    /** A row of the list after Add opened: where the list was, for Back from the item's page. */
    fun opening(index: Int, offset: Int): AddPhotosState = copy(scrollIndex = index, scrollOffset = offset)

    /**
     * The list after Add without the rows whose finds are all in [gone] (Poco retest of 0.8.5: a find removed from its
     * page was still listed on Back), their photos off the count.
     */
    fun withoutGone(gone: Set<String>): AddPhotosState {
        val rows = added ?: return this
        val (left, out) = rows.partition { a -> a.finds.isEmpty() || !gone.containsAll(a.finds) }
        if (out.isEmpty()) return this
        return copy(added = left, photosAdded = (photosAdded - out.sumOf { it.photos }).coerceAtLeast(0))
    }
}
