package de.klaranruf.dialer.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ContactPhotoCache {
    private val cache = LruCache<String, ImageBitmap>(64)

    fun getCached(uriString: String?): ImageBitmap? {
        if (uriString.isNullOrBlank()) return null
        return cache.get(uriString)
    }

    suspend fun load(context: Context, uriString: String?): ImageBitmap? {
        if (uriString.isNullOrBlank()) return null
        cache.get(uriString)?.let { return it }

        return withContext(Dispatchers.IO) {
            try {
                val uri = Uri.parse(uriString)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val bitmap = BitmapFactory.decodeStream(stream)
                    val img = bitmap?.asImageBitmap()
                    if (img != null) {
                        cache.put(uriString, img)
                    }
                    img
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}
