package com.focuslock.presentation.ui.launcher

import android.content.Context
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lightweight in-memory LRU cache for installed app launcher icons.
 * Avoids repeated PackageManager/Bitmap decoding during scrolling or recomposition.
 */
object LauncherIconCache {
    private const val MAX_ENTRIES = 120
    private const val ICON_SIZE_PX = 128

    private val cache = object : LruCache<String, ImageBitmap>(MAX_ENTRIES) {}

    fun getCached(packageName: String): ImageBitmap? = cache.get(packageName)

    suspend fun load(context: Context, packageName: String): ImageBitmap? {
        cache.get(packageName)?.let { return it }
        return withContext(Dispatchers.IO) {
            cache.get(packageName)?.let { return@withContext it }
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(packageName)
                val bitmap = drawable.toBitmap(ICON_SIZE_PX, ICON_SIZE_PX).asImageBitmap()
                cache.put(packageName, bitmap)
                bitmap
            }.getOrNull()
        }
    }

    fun evict(packageName: String) {
        cache.remove(packageName)
    }

    fun clear() {
        cache.evictAll()
    }
}
