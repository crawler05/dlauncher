package com.ddex.launcher.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.ddex.launcher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

object WallpaperHelper {
    private const val TAG = "DdexWallpaper"
    private const val MAX_BITMAP_DIMENSION = 2048

    fun applyDefaultWallpaper(context: Context): Boolean = try {
        WallpaperManager.getInstance(context).setResource(R.drawable.default_wallpaper)
        true
    } catch (e: Exception) {
        Log.w(TAG, "Unable to apply default wallpaper", e)
        false
    } catch (t: Throwable) {
        Log.w(TAG, "Unable to apply default wallpaper", t)
        false
    }

    suspend fun setWallpaperFromUri(context: Context, uri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val bitmap = decodeBitmap(context, uri) ?: return@withContext false
                try {
                    WallpaperManager.getInstance(context).setBitmap(bitmap)
                    true
                } finally {
                    bitmap.recycle()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to set gallery wallpaper", e)
                false
            } catch (t: Throwable) {
                Log.w(TAG, "Unable to set gallery wallpaper", t)
                false
            }
        }

    private fun decodeBitmap(context: Context, uri: Uri): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val maxDimension = maxBitmapDimension(context)
            var sampleSize = 1
            while (sampleSize < 1024 &&
                (bounds.outWidth / sampleSize > maxDimension ||
                        bounds.outHeight / sampleSize > maxDimension)
            ) {
                sampleSize *= 2
            }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, options)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to decode gallery wallpaper", e)
            null
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to decode gallery wallpaper", t)
            null
        }
    }

    private fun maxBitmapDimension(context: Context): Int {
        val display = context.resources.displayMetrics
        return max(1, min(MAX_BITMAP_DIMENSION, max(display.widthPixels, display.heightPixels)))
    }
}
