package com.example.macronomocon.data.repository

/** Uploads a photo the user picked for a comment, and removes it again when the comment goes. */
interface CommentImageStore {
    /** Uploads the image at [localUri] (a `content://` URI) and returns its public URL. */
    suspend fun upload(localUri: String): String

    /**
     * Deletes the stored photo behind [imageUrl], a URL previously returned by [upload]. URLs that
     * do not point into this store are ignored. Callers treat failures as non-fatal: the comment
     * itself is already gone, so an orphaned photo must not block the user.
     */
    suspend fun remove(imageUrl: String)
}
