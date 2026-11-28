package mx.edu.utez.bibliotecanfc.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

internal data class EncodedCover(val bytes: ByteArray, val preview: ImageBitmap)

internal enum class CoverImageIssue {
    ACCESS_DENIED,
    FILE_UNAVAILABLE,
    INVALID_IMAGE,
    SOURCE_TOO_LARGE,
    ENCODING_FAILED
}

internal class CoverImageException(
    val issue: CoverImageIssue,
    cause: Throwable? = null
) : IOException(cause)

internal object CoverImageUtils {
    private const val MAX_BYTES = 1_800_000
    private const val MAX_SOURCE_BYTES = 32L * 1024L * 1024L
    private const val MAX_EDGE = 1280

    fun createTempImageFile(context: Context): File {
        val imageDirectory = File(context.cacheDir, "images")
        if (!imageDirectory.exists() && !imageDirectory.mkdirs()) {
            throw IOException("No fue posible preparar la cámara.")
        }
        return File.createTempFile("book-cover-", ".jpg", imageDirectory)
    }

    fun readAndCompress(context: Context, uri: Uri): EncodedCover {
        val stagedImage = File.createTempFile("cover-read-", ".image", context.cacheDir)
        try {
            copyUriToFile(context, uri, stagedImage)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            FileInputStream(stagedImage).use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                throw CoverImageException(CoverImageIssue.INVALID_IMAGE)
            }

            val largestSide = max(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            while (largestSide.toLong() / (sampleSize.toLong() * 2L) >= MAX_EDGE) sampleSize *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            var bitmap = FileInputStream(stagedImage).use { BitmapFactory.decodeStream(it, null, options) }
                ?: throw CoverImageException(CoverImageIssue.INVALID_IMAGE)

            val currentEdge = max(bitmap.width, bitmap.height)
            if (currentEdge > MAX_EDGE) {
                val ratio = MAX_EDGE.toFloat() / currentEdge
                val scaled = Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * ratio).roundToInt().coerceAtLeast(1),
                    (bitmap.height * ratio).roundToInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== bitmap) bitmap.recycle()
                bitmap = scaled
            }

            var quality = 88
            var jpeg = encode(bitmap, quality)
            while (jpeg.size > MAX_BYTES && quality > 48) {
                quality -= 8
                jpeg = encode(bitmap, quality)
            }
            while (jpeg.size > MAX_BYTES && max(bitmap.width, bitmap.height) > 256) {
                val scaled = Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * 0.78f).roundToInt().coerceAtLeast(1),
                    (bitmap.height * 0.78f).roundToInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== bitmap) bitmap.recycle()
                bitmap = scaled
                quality = 82
                jpeg = encode(bitmap, quality)
                while (jpeg.size > MAX_BYTES && quality > 40) {
                    quality -= 8
                    jpeg = encode(bitmap, quality)
                }
            }
            if (jpeg.size > MAX_BYTES) {
                bitmap.recycle()
                throw CoverImageException(CoverImageIssue.ENCODING_FAILED)
            }
            return EncodedCover(jpeg, bitmap.asImageBitmap())
        } finally {
            stagedImage.delete()
        }
    }

    private fun copyUriToFile(context: Context, uri: Uri, destination: File) {
        val input = try {
            context.contentResolver.openInputStream(uri)
        } catch (error: SecurityException) {
            throw CoverImageException(CoverImageIssue.ACCESS_DENIED, error)
        } catch (error: FileNotFoundException) {
            throw CoverImageException(CoverImageIssue.FILE_UNAVAILABLE, error)
        } ?: throw CoverImageException(CoverImageIssue.FILE_UNAVAILABLE)

        try {
            input.use { source ->
                FileOutputStream(destination).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var totalBytes = 0L
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        totalBytes += count
                        if (totalBytes > MAX_SOURCE_BYTES) {
                            throw CoverImageException(CoverImageIssue.SOURCE_TOO_LARGE)
                        }
                        output.write(buffer, 0, count)
                    }
                    if (totalBytes == 0L) throw CoverImageException(CoverImageIssue.INVALID_IMAGE)
                }
            }
        } catch (error: CoverImageException) {
            throw error
        } catch (error: SecurityException) {
            throw CoverImageException(CoverImageIssue.ACCESS_DENIED, error)
        } catch (error: FileNotFoundException) {
            throw CoverImageException(CoverImageIssue.FILE_UNAVAILABLE, error)
        } catch (error: IOException) {
            throw CoverImageException(CoverImageIssue.FILE_UNAVAILABLE, error)
        }
    }

    private fun encode(bitmap: Bitmap, quality: Int): ByteArray {
        val output = ByteArrayOutputStream()
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)) {
            throw CoverImageException(CoverImageIssue.ENCODING_FAILED)
        }
        return output.toByteArray()
    }
}
