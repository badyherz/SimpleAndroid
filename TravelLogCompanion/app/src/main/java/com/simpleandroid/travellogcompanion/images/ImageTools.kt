package com.simpleandroid.travellogcompanion.images

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.simpleandroid.travellogcompanion.data.FlagCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** Reading, checking and scaling pictures with the Android image classes. */
object ImageTools {
    /** Width and height of the picture, or null if the file is not a readable image. */
    fun bounds(file: File): Pair<Int, Int>? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        return try {
            BitmapFactory.decodeFile(file.path, options)
            if (options.outWidth > 0 && options.outHeight > 0) options.outWidth to options.outHeight else null
        } catch (error: Exception) {
            null
        }
    }

    fun isValidImage(file: File): Boolean = bounds(file) != null

    /**
     * Saves a picture that Android can read but the desktop program cannot (HEIC from a camera, AVIF, ...) as a JPEG
     * of at most about 4096 pixels on its longer side, turned upright. Returns false if it cannot be read.
     */
    fun convertToJpeg(source: File, target: File): Boolean {
        val bitmap = decode(source, 4096, cover = false) ?: return false
        return try {
            FileOutputStream(target).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        } catch (error: IOException) {
            false
        }
    }

    private fun orientation(file: File): Int = try {
        ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } catch (error: Exception) {
        ExifInterface.ORIENTATION_NORMAL
    }

    private fun rotated(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
            else -> return bitmap
        }
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (error: OutOfMemoryError) {
            bitmap
        }
    }

    /**
     * Decodes the picture at most as large as needed: [maxSide] is the size in pixels that the shorter side
     * ([cover] = true, for cropped thumbnails) or the longer side ([cover] = false) should at least have.
     * The photo is turned upright using its EXIF data, like the desktop program does.
     */
    fun decode(file: File, maxSide: Int, cover: Boolean): Bitmap? {
        val (width, height) = bounds(file) ?: return null
        var sample = 1
        fun reference(w: Int, h: Int) = if (cover) minOf(w, h) else maxOf(w, h)
        while (reference(width / (sample * 2), height / (sample * 2)) >= maxSide) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return try {
            val bitmap = BitmapFactory.decodeFile(file.path, options) ?: return null
            rotated(bitmap, orientation(file))
        } catch (error: Exception) {
            null
        } catch (error: OutOfMemoryError) {
            null
        }
    }
}

/** Keeps decoded pictures so that scrolling back does not decode them again. */
object ImageCache {
    private val cache = object : LruCache<String, ImageBitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    fun get(key: String): ImageBitmap? = cache.get(key)
    fun put(key: String, value: ImageBitmap) { cache.put(key, value) }
    fun clear() = cache.evictAll()
}

/** A picture from a file; [placeholder] is shown while loading and when the file cannot be read. */
@Composable
fun PhotoImage(
    file: File?,
    maxSide: Int,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    placeholder: @Composable () -> Unit = {},
) {
    val cover = contentScale == ContentScale.Crop
    val key = remember(file) { file?.let { "${it.path}|${it.lastModified()}|${it.length()}|$maxSide|$cover" } }
    val bitmap by produceState<ImageBitmap?>(initialValue = key?.let { ImageCache.get(it) }, key) {
        // The state object survives a change of the file, so it must be reset here. Without this the
        // previous picture stayed visible (moved or removed pictures of a form showed the wrong image).
        value = key?.let { ImageCache.get(it) }
        if (value == null && file != null && key != null) {
            value = withContext(Dispatchers.IO) {
                ImageTools.decode(file, maxSide, cover)?.asImageBitmap()?.also { ImageCache.put(key, it) }
            }
        }
    }
    val image = bitmap
    if (image != null) {
        Image(bitmap = image, contentDescription = null, modifier = modifier, contentScale = contentScale)
    } else {
        Box(modifier, contentAlignment = Alignment.Center) { placeholder() }
    }
}

/** Reads and writes flag icons for the data layer. */
class AndroidFlagCodec : FlagCodec {
    override fun size(file: File): Pair<Int, Int>? = ImageTools.bounds(file)

    override fun writeScaledPng(source: File, target: File, width: Int, height: Int) {
        val bitmap = BitmapFactory.decodeFile(source.path) ?: throw IOException("not a readable image")
        val scaled = Bitmap.createScaledBitmap(bitmap, width, height, true)
        FileOutputStream(target).use { output ->
            if (!scaled.compress(Bitmap.CompressFormat.PNG, 100, output)) throw IOException("could not write the icon")
        }
    }
}
