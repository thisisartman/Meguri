package io.github.thisisartman.collectibles.photo

/**
 * The names of a photo's files, in the app and in a backup (#79, #66, #208). Pure, for tests.
 *  - The shown copy: `app:photos/<id>.webp`; after an edit `app:photos/<id>-e<time>.webp`, a new name each time,
 *    so nothing keeps showing the picture from before; cut by the pass over photos already in the book
 *    `app:photos/<id>-a<time>.webp`.
 *  - The original, kept beside a copy the app cut on its own (a card, a stamp, a cover, an Ekitag):
 *    `app:photos/<id>.orig.webp`.
 *  - In a backup with photos: `photos/<id>` and `originals/<id>`.
 */
object PhotoNames {
    const val SCHEME = "app:"
    const val DIR = "photos"
    const val BACKUP_PHOTOS = "photos/"
    const val BACKUP_ORIGINALS = "originals/"
    private val ID = Regex("[A-Za-z0-9-]{1,64}")

    fun copy(photoId: String) = "$SCHEME$DIR/$photoId.webp"
    fun edited(photoId: String, at: Long) = "$SCHEME$DIR/$photoId-e$at.webp"
    fun original(photoId: String) = "$SCHEME$DIR/$photoId.orig.webp"

    /** A photo cut by the pass over photos already in the book ([PhotoRecut]): `app:photos/<id>-a<time>.webp`. */
    fun auto(photoId: String, at: Long) = "$SCHEME$DIR/$photoId-a$at.webp"

    /** Whether [uri] is an edit of [photoId] saved in the edit screen ([edited]). */
    fun isEdited(uri: String, photoId: String) = Regex(Regex.escape("$SCHEME$DIR/$photoId-e") + "\\d+\\.webp").matches(uri)

    /** Whether [uri] is a cut of [photoId] made by the pass over photos already in the book ([auto]). */
    fun isAuto(uri: String, photoId: String) = Regex(Regex.escape("$SCHEME$DIR/$photoId-a") + "\\d+\\.webp").matches(uri)

    /**
     * The name a restored photo's copy is written under: an edit's name, or the pass's, stays as it was, so a photo
     * edited by hand is still known as one after a restore and the pass leaves it alone ([PhotoRecut]); any other
     * address gets the plain copy name.
     */
    fun restored(uri: String, photoId: String) =
        if ((isEdited(uri, photoId) || isAuto(uri, photoId)) && inPhotos(uri)) uri else copy(photoId)

    fun backupPhoto(photoId: String) = BACKUP_PHOTOS + photoId
    fun backupOriginal(photoId: String) = BACKUP_ORIGINALS + photoId

    /** A backup entry's photo id and whether it is an original; null when it is neither, or the name isn't an id. */
    fun parseBackup(entry: String): Pair<String, Boolean>? = when {
        entry.startsWith(BACKUP_PHOTOS) -> entry.removePrefix(BACKUP_PHOTOS).takeIf { ID.matches(it) }?.let { it to false }
        entry.startsWith(BACKUP_ORIGINALS) -> entry.removePrefix(BACKUP_ORIGINALS).takeIf { ID.matches(it) }?.let { it to true }
        else -> null
    }

    /**
     * Whether an address is one of the app's own photo files: `app:photos/` and a plain file name (A5), never a
     * path into another folder ("/", "\" or "..").
     */
    fun inPhotos(uri: String): Boolean {
        val prefix = "$SCHEME$DIR/"
        return uri.startsWith(prefix) && io.github.thisisartman.collectibles.data.SafeFiles.plainName(uri.removePrefix(prefix))
    }

    /** The file names in the photos folder that some photo still points at, its copy or its original. */
    fun wanted(uris: List<String?>): Set<String> =
        uris.filterNotNull().filter { it.startsWith(SCHEME) }.map { it.removePrefix(SCHEME).substringAfterLast('/') }.toSet()
}
