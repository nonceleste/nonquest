package com.nonquest.app.status

/** The part of a photo that shows. [zoom] is 1 when the short side fills the square, and [x] and [y] are its middle, from 0 to 1. */
data class Crop(val zoom: Float = 1f, val x: Float = 0.5f, val y: Float = 0.5f)

/** A square on the photo, in its pixels. It is larger than the photo when the whole photo fits in. */
data class CropWindow(val left: Float, val top: Float, val side: Float)

const val MAX_ZOOM = 6f

/** Small enough to show all of the photo. */
fun minZoom(width: Int, height: Int): Float = minOf(width, height).toFloat() / maxOf(width, height)

fun Crop.window(width: Int, height: Int): CropWindow {
    val side = minOf(width, height) / zoom
    return CropWindow(middle(x, width, side) - side / 2, middle(y, height, side) - side / 2, side)
}

private fun middle(at: Float, length: Int, side: Float) = if (side >= length) length / 2f else (at * length).coerceIn(side / 2, length - side / 2)

/** [dx] and [dy] are how far the finger moved, as a part of the square on the screen. */
fun Crop.moved(dx: Float, dy: Float, scale: Float, width: Int, height: Int): Crop {
    val next = copy(zoom = (zoom * scale).coerceIn(minZoom(width, height), MAX_ZOOM))
    val side = minOf(width, height) / next.zoom
    val now = window(width, height)
    return next.copy(
        x = middle((now.left + now.side / 2 - dx * side) / width, width, side) / width,
        y = middle((now.top + now.side / 2 - dy * side) / height, height, side) / height
    )
}
