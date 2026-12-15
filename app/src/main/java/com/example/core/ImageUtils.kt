package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.min

object ImageUtils {

    private const val TARGET_AVATAR_PX = 192
    private const val MAX_BASE64_DATA_URL_CHARS = 120_000

    suspend fun encodeAvatarUriToBase64(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val rawBitmap = decodeScaledBitmap(context, uri)
                ?: throw IllegalStateException("Could not read selected image.")

            val side = min(rawBitmap.width, rawBitmap.height).coerceAtLeast(1)
            val offsetX = ((rawBitmap.width - side) / 2).coerceAtLeast(0)
            val offsetY = ((rawBitmap.height - side) / 2).coerceAtLeast(0)
            val cropped = Bitmap.createBitmap(rawBitmap, offsetX, offsetY, side, side)
            if (cropped !== rawBitmap) rawBitmap.recycle()

            val scaled = if (cropped.width != TARGET_AVATAR_PX || cropped.height != TARGET_AVATAR_PX) {
                Bitmap.createScaledBitmap(cropped, TARGET_AVATAR_PX, TARGET_AVATAR_PX, true).also {
                    if (it !== cropped) cropped.recycle()
                }
            } else {
                cropped
            }

            var quality = 80
            var dataUrl: String
            do {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                dataUrl = "data:image/jpeg;base64,$b64"
                quality -= 12
            } while (dataUrl.length > MAX_BASE64_DATA_URL_CHARS && quality >= 30)

            scaled.recycle()
            require(dataUrl.length <= 135_000) { "Selected image is too large. Please pick a smaller photo." }
            dataUrl
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val maxDim = maxOf(info.size.width, info.size.height).coerceAtLeast(1)
                if (maxDim > 512) {
                    val scale = 512f / maxDim.toFloat()
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1)
                    )
                }
            }
        } else {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            var sampleSize = 1
            while (boundsOpts.outWidth / sampleSize > 512 || boundsOpts.outHeight / sampleSize > 512) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }
    }

    fun decodeAvatarBase64(dataUrlOrBase64: String?): ImageBitmap? {
        if (dataUrlOrBase64.isNullOrBlank()) return null
        return runCatching {
            val cleanBase64 = if (dataUrlOrBase64.startsWith("data:", ignoreCase = true)) {
                dataUrlOrBase64.substringAfter("base64,", "")
            } else {
                dataUrlOrBase64
            }
            if (cleanBase64.isBlank()) return null
            val bytes = Base64.decode(cleanBase64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
}
