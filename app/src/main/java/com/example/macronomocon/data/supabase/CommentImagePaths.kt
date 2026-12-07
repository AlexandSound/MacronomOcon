package com.example.macronomocon.data.supabase

import java.net.URLDecoder

/**
 * Object paths inside the `comment-images` bucket, derived from the public URLs stored on
 * comments. Kept free of Android and Supabase types so it can be unit tested on the JVM.
 */
object CommentImagePaths {
    /**
     * Returns the object path of [imageUrl] when it is a public URL under [publicPrefix] (the
     * bucket's public URL for an empty path) and sits inside [ownerId]'s folder, or null for any
     * other URL: external images, other buckets, other users' folders, or paths that try to escape
     * the folder.
     */
    fun ownedPath(imageUrl: String, publicPrefix: String, ownerId: String): String? {
        if (ownerId.isBlank() || !publicPrefix.endsWith("/")) return null
        if (!imageUrl.startsWith(publicPrefix)) return null
        val encoded = imageUrl.removePrefix(publicPrefix).substringBefore('?').substringBefore('#')
        val path = runCatching { URLDecoder.decode(encoded, Charsets.UTF_8.name()) }
            .getOrNull() ?: return null
        val segments = path.split('/')
        val valid = segments.size >= 2 &&
            segments.first() == ownerId &&
            segments.none { it.isEmpty() || it == "." || it == ".." || '\\' in it }
        return path.takeIf { valid }
    }
}
