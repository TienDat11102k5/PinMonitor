package com.theodoipin.app.data.system

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolves app labels and icons while respecting manifest `<queries>` package visibility
 * (without QUERY_ALL_PACKAGES). Hidden or uninstalled packages cleanly fall back to their
 * raw packageName and null icon so they are never dropped from statistics.
 */
class AppInfoResolver(context: Context) {

    data class ResolvedAppInfo(
        val packageName: String,
        val displayName: String,
        val iconBitmap: ImageBitmap?,
        val isMetadataResolved: Boolean
    )

    private val packageManager: PackageManager = context.packageManager
    private val cache = ConcurrentHashMap<String, ResolvedAppInfo>()

    fun resolve(packageName: String): ResolvedAppInfo {
        cache[packageName]?.let { return it }

        val resolved = try {
            val appInfo = packageManager.getApplicationInfo(packageName, 0)
            val label = packageManager.getApplicationLabel(appInfo).toString()
                .ifBlank { packageName }
            val drawable = packageManager.getApplicationIcon(appInfo)
            ResolvedAppInfo(
                packageName = packageName,
                displayName = label,
                iconBitmap = drawable.toScaledImageBitmap(MAX_ICON_SIZE_PX),
                isMetadataResolved = true
            )
        } catch (_: PackageManager.NameNotFoundException) {
            ResolvedAppInfo(
                packageName = packageName,
                displayName = packageName,
                iconBitmap = null,
                isMetadataResolved = false
            )
        } catch (_: Exception) {
            ResolvedAppInfo(
                packageName = packageName,
                displayName = packageName,
                iconBitmap = null,
                isMetadataResolved = false
            )
        }

        cache[packageName] = resolved
        return resolved
    }

    private fun Drawable.toScaledImageBitmap(sizePx: Int): ImageBitmap? {
        return try {
            if (this is BitmapDrawable && bitmap != null) {
                if (bitmap.width <= sizePx && bitmap.height <= sizePx) {
                    return bitmap.asImageBitmap()
                }
                Bitmap.createScaledBitmap(bitmap, sizePx, sizePx, true).asImageBitmap()
            } else {
                val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                setBounds(0, 0, sizePx, sizePx)
                draw(canvas)
                bmp.asImageBitmap()
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val MAX_ICON_SIZE_PX = 96
    }
}
