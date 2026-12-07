package com.example.macronomocon.data.supabase

import org.junit.Assert.*
import org.junit.Test

class CommentImagePathsTest {
    private val prefix = "https://project.supabase.co/storage/v1/object/public/comment-images/"

    private fun path(url: String, owner: String = "user-1") =
        CommentImagePaths.ownedPath(url, prefix, owner)

    @Test
    fun publicUrlInTheOwnersFolderMapsToItsObjectPath() {
        assertEquals("user-1/abc.jpg", path("${prefix}user-1/abc.jpg"))
    }

    @Test
    fun queryStringsAndFragmentsAreIgnored() {
        assertEquals("user-1/abc.jpg", path("${prefix}user-1/abc.jpg?t=123#x"))
    }

    @Test
    fun encodedPathsAreDecoded() {
        assertEquals("user-1/a b.jpg", path("${prefix}user-1/a%20b.jpg"))
    }

    @Test
    fun otherUsersFoldersAreRejected() {
        assertNull(path("${prefix}user-2/abc.jpg"))
    }

    @Test
    fun urlsOutsideTheBucketAreRejected() {
        assertNull(path("https://example.com/photo.jpg"))
        assertNull(
            path("https://project.supabase.co/storage/v1/object/public/avatars/user-1/a.jpg")
        )
        assertNull(
            path("https://evil.example/storage/v1/object/public/comment-images/user-1/a.jpg")
        )
    }

    @Test
    fun pathTraversalAndMalformedPathsAreRejected() {
        assertNull(path("${prefix}user-1/../user-2/abc.jpg"))
        assertNull(path("${prefix}user-1/%2E%2E/user-2/abc.jpg"))
        assertNull(path("${prefix}user-1//abc.jpg"))
        assertNull(path("${prefix}user-1"))
        assertNull(path("${prefix}user-1/"))
        assertNull(path("${prefix}user-1/a%ZZ.jpg"))
        assertNull(path(prefix))
    }

    @Test
    fun blankOwnerOrUnterminatedPrefixIsRejected() {
        assertNull(path("${prefix}user-1/abc.jpg", owner = ""))
        assertNull(
            CommentImagePaths.ownedPath("${prefix}user-1/a.jpg", prefix.dropLast(1), "user-1")
        )
    }
}
