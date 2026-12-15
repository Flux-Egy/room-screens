package com.roomscreens.environments

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.util.concurrent.ConcurrentHashMap

/**
 * Loads bundled CC0 1.0 360-degree equirectangular environment panoramas and preview thumbnails
 * from Android `assets/environments/`, with safe fallback to [ProceduralPanoramaGenerator].
 */
object EnvironmentAssetLoader {

    const val ASSETS_DIRECTORY: String = "environments"

    private val thumbnailCache = ConcurrentHashMap<EnvironmentScene, Bitmap>()

    /**
     * Returns the relative Android asset path (e.g. `environments/beach.jpg`) for [scene],
     * or null when [scene] uses live camera passthrough ([EnvironmentScene.YOUR_ROOM]).
     */
    fun panoramaAssetPath(scene: EnvironmentScene): String? = scene.panoramaAssetPath

    /**
     * Returns the relative Android asset path (e.g. `environments/thumb_beach.jpg`) for [scene],
     * or null when [scene] uses live camera passthrough ([EnvironmentScene.YOUR_ROOM]).
     */
    fun thumbnailAssetPath(scene: EnvironmentScene): String? = scene.thumbnailAssetPath

    /**
     * Decodes the bundled 2048x1024 CC0 equirectangular JPEG for [scene] in ARGB_8888
     * (optimal for OpenGL ES 3.0 texture upload with smooth sky/shadow gradients).
     *
     * Call off the main thread (e.g. `Dispatchers.IO`). Falls back cleanly to
     * [ProceduralPanoramaGenerator.generate] if [scene] is [EnvironmentScene.YOUR_ROOM]
     * or if the asset cannot be opened or decoded.
     */
    fun loadPanoramaBitmap(context: Context, scene: EnvironmentScene): Bitmap {
        val path = scene.panoramaAssetPath ?: return ProceduralPanoramaGenerator.generate(scene)
        return decodeAssetBitmap(context, path, Bitmap.Config.ARGB_8888)
            ?: ProceduralPanoramaGenerator.generate(scene)
    }

    /**
     * Decodes and caches the crisp 320x180 preview thumbnail JPEG for [scene] from
     * `assets/environments/thumb_<id>.jpg`, or returns null for [EnvironmentScene.YOUR_ROOM]
     * or if the thumbnail asset is unavailable.
     */
    fun loadThumbnailBitmap(context: Context, scene: EnvironmentScene): Bitmap? {
        val path = scene.thumbnailAssetPath ?: return null
        val cached = thumbnailCache[scene]
        if (cached != null && !cached.isRecycled) {
            return cached
        }
        val decoded = decodeAssetBitmap(context, path, Bitmap.Config.ARGB_8888) ?: return null
        thumbnailCache[scene] = decoded
        return decoded
    }

    /** Clears cached thumbnail bitmaps (useful when responding to trim-memory callbacks). */
    fun clearThumbnailCache() {
        thumbnailCache.clear()
    }

    private fun decodeAssetBitmap(
        context: Context,
        assetPath: String,
        config: Bitmap.Config,
    ): Bitmap? = runCatching {
        val assetContext = context.applicationContext ?: context
        assetContext.assets.open(assetPath).use { stream ->
            val options = BitmapFactory.Options().apply {
                inPreferredConfig = config
                inScaled = false
            }
            BitmapFactory.decodeStream(stream, null, options)
        }
    }.getOrNull()
}
