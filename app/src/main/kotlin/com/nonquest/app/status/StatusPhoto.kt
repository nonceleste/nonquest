package com.nonquest.app.status

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

const val PHOTO_PX = 512

enum class PhotoShape(val label: String) { SQUARE("Square"), CIRCLE("Circle"), HEXAGON("Hexagon"), HEART("Heart") }

/** The whole photo, upright and no larger than needed. Null when it cannot be read. */
fun readPhoto(resolver: ContentResolver, uri: Uri): Bitmap? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val small = BitmapFactory.Options().apply { inSampleSize = sampleSize(minOf(bounds.outWidth, bounds.outHeight)) }
    val turn = resolver.openInputStream(uri)?.use { ExifInterface(it).turn() } ?: 0f
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, small) }?.let { if (turn == 0f) it else it.turned(turn) }
} catch (_: IOException) {
    null
} catch (_: SecurityException) {
    null
}

fun sampleSize(shortSide: Int): Int = generateSequence(1) { it * 2 }.first { shortSide / (it * 2) < 2 * PHOTO_PX }

private fun ExifInterface.turn() = when (getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
    else -> 0f
}

fun Bitmap.turned(degrees: Float): Bitmap = Bitmap.createBitmap(this, 0, 0, width, height, Matrix().apply { postRotate(degrees) }, true)

/** What the user framed, in the shape they chose. The rest is transparent. */
fun Bitmap.cut(crop: Crop, shape: PhotoShape): Bitmap {
    val out = Bitmap.createBitmap(PHOTO_PX, PHOTO_PX, Bitmap.Config.ARGB_8888)
    val window = crop.window(width, height)
    val scale = PHOTO_PX / window.side
    val place = RectF(-window.left * scale, -window.top * scale, (width - window.left) * scale, (height - window.top) * scale)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    Canvas(out).apply {
        drawPath(outline(shape, PHOTO_PX.toFloat()), paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        val layer = saveLayer(null, paint)
        drawBitmap(this@cut, null, place, Paint(Paint.FILTER_BITMAP_FLAG))
        restoreToCount(layer)
    }
    return out
}

fun outline(shape: PhotoShape, size: Float) = Path().apply {
    val half = size / 2
    when (shape) {
        PhotoShape.SQUARE -> addRect(0f, 0f, size, size, Path.Direction.CW)
        PhotoShape.CIRCLE -> addCircle(half, half, half, Path.Direction.CW)
        PhotoShape.HEXAGON -> {
            repeat(6) { corner ->
                val angle = PI / 3 * corner - PI / 2
                val x = half + half * cos(angle).toFloat()
                val y = half + half * sin(angle).toFloat()
                if (corner == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        PhotoShape.HEART -> {
            moveTo(half, size * 0.96f)
            cubicTo(size * -0.3f, size * 0.5f, size * 0.12f, size * -0.12f, half, size * 0.22f)
            cubicTo(size * 0.88f, size * -0.12f, size * 1.3f, size * 0.5f, half, size * 0.96f)
            close()
        }
    }
}

fun Bitmap.png(): ByteArray = ByteArrayOutputStream().also { compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
