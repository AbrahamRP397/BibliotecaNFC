package mx.edu.utez.bibliotecanfc.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

internal data class EncodedCover(val bytes: ByteArray, val preview: ImageBitmap)

internal object CoverImageUtils {
    private const val MAX_BYTES = 1_800_000
    private const val MAX_EDGE = 1280

    fun createTempImageFile(context: Context): File {
        val imageDirectory = File(context.cacheDir, "images")
        if (!imageDirectory.exists() && !imageDirectory.mkdirs()) {
            throw IOException("No fue posible preparar la cámara.")
        }
        return File.createTempFile("book-cover-", ".jpg", imageDirectory)
    }

    fun readAndCompress(context: Context, uri: Uri): EncodedCover {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: throw IOException("No se pudo abrir la imagen.")
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("El archivo no contiene una imagen válida.")

        val largestSide = max(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (largestSide / (sampleSize * 2) >= MAX_EDGE) sampleSize *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("No se pudo procesar la imagen.")

        var bitmap = decoded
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
            throw IOException("La imagen es demasiado grande para guardarla.")
        }
        return EncodedCover(jpeg, bitmap.asImageBitmap())
    }

    private fun encode(bitmap: Bitmap, quality: Int): ByteArray {
        val output = ByteArrayOutputStream()
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)) {
            throw IOException("No se pudo convertir la imagen.")
        }
        return output.toByteArray()
    }
}
