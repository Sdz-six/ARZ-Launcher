package com.monettv.launcher.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

/**
 * Shared safe image loader/downsampler so 4K/48MP wallpapers never trigger OutOfMemoryError
 * on 1-2 GB RAM Android TVs & STBs.
 */
object WallpaperImageHelper {

    fun openStream(context: Context, uriStr: String?): InputStream? {
        if (uriStr.isNullOrBlank()) return null
        return runCatching {
            when {
                uriStr.startsWith("/") -> File(uriStr).takeIf { it.exists() }?.inputStream()
                uriStr.startsWith("file://") -> {
                    val path = Uri.parse(uriStr).path ?: return@runCatching null
                    File(path).takeIf { it.exists() }?.inputStream()
                }
                else -> context.contentResolver.openInputStream(Uri.parse(uriStr))
            }
        }.getOrNull()
    }

    fun decodeSampledBitmap(
        context: Context,
        uriStr: String?,
        maxWidth: Int = 1920,
        maxHeight: Int = 1080
    ): Bitmap? = runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openStream(context, uriStr)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
            ?: return null
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        var sample = 1
        while (boundsOpts.outWidth / sample > maxWidth || boundsOpts.outHeight / sample > maxHeight) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        openStream(context, uriStr)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
    }.getOrNull()

    fun saveDownsampledWallpaper(
        context: Context,
        sourceUriStr: String,
        prefix: String = "custom_wallpaper",
        maxWidth: Int = 1920,
        maxHeight: Int = 1080
    ): String? = runCatching {
        val dir = File(context.filesDir, "wallpapers").apply { mkdirs() }
        val dest = File(dir, "${prefix}_${System.currentTimeMillis()}.jpg")

        val bmp = decodeSampledBitmap(context, sourceUriStr, maxWidth, maxHeight)
        if (bmp != null) {
            FileOutputStream(dest).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            bmp.recycle()
        } else {
            // Fallback raw copy if BitmapFactory couldn't decode (e.g. unusual format)
            val ins = openStream(context, sourceUriStr) ?: return null
            ins.use { i -> FileOutputStream(dest).use { o -> i.copyTo(o) } }
        }

        dir.listFiles()?.forEach { old ->
            if (old.name.startsWith("${prefix}_") && old.name != dest.name) {
                runCatching { old.delete() }
            }
        }
        Uri.fromFile(dest).toString()
    }.getOrNull()

    fun saveDownsampledBytes(
        context: Context,
        rawBytes: ByteArray,
        prefix: String = "wall",
        maxWidth: Int = 1920,
        maxHeight: Int = 1080
    ): String {
        val dir = File(context.filesDir, "wallpapers").apply { mkdirs() }
        val dest = File(dir, "${prefix}_${System.currentTimeMillis()}.jpg")

        val saved = runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
            if (boundsOpts.outWidth > 0 && boundsOpts.outHeight > 0) {
                var sample = 1
                while (boundsOpts.outWidth / sample > maxWidth || boundsOpts.outHeight / sample > maxHeight) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                if (bmp != null) {
                    FileOutputStream(dest).use { out ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
                    }
                    bmp.recycle()
                    true
                } else {
                    false
                }
            } else {
                false
            }
        }.getOrDefault(false)

        if (!saved) {
            dest.writeBytes(rawBytes)
        }
        dir.listFiles()?.forEach { old ->
            if (old.name.startsWith("${prefix}_") && old.name != dest.name) {
                runCatching { old.delete() }
            }
        }
        return Uri.fromFile(dest).toString()
    }
}
