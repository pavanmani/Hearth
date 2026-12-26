package com.pavanmani.hearth.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope

/** A plate that runs off the right edge, with two eggs on it, or a leaf for a dish without egg. */
@Composable
fun FoodDrawing(hasEgg: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier.clipToBounds()) {
        // Everything is measured from the box, so the drawing fits any size.
        val plate = size.height * 0.62f
        val middle = Offset(size.width - plate * 0.72f, size.height * 0.48f)
        drawCircle(Clay, plate, middle)
        if (hasEgg) {
            egg(middle.x - plate * 0.18f, middle.y, plate * 0.42f)
            egg(middle.x + plate * 0.46f, middle.y + plate * 0.2f, plate * 0.31f)
        } else {
            leaf(middle, plate * 0.62f)
        }
    }
}

/** @param r half the width of the egg. */
private fun DrawScope.egg(x: Float, y: Float, r: Float) {
    val white = Path().apply {
        moveTo(x, y - r * 1.25f)
        cubicTo(x + r * 0.62f, y - r * 1.25f, x + r, y - r * 0.4f, x + r, y + r * 0.2f)
        cubicTo(x + r, y + r * 1.4f, x - r, y + r * 1.4f, x - r, y + r * 0.2f)
        cubicTo(x - r, y - r * 0.4f, x - r * 0.62f, y - r * 1.25f, x, y - r * 1.25f)
    }
    drawPath(white, Surface)
    drawCircle(YolkDeep, r * 0.5f, Offset(x, y + r * 0.25f))
}

private fun DrawScope.leaf(middle: Offset, r: Float) {
    val tip = Offset(middle.x + r, middle.y - r)
    val stem = Offset(middle.x - r, middle.y + r * 0.7f)
    val shape = Path().apply {
        moveTo(stem.x, stem.y)
        cubicTo(stem.x, middle.y - r * 0.9f, middle.x, tip.y, tip.x, tip.y)
        cubicTo(tip.x, middle.y + r * 0.5f, middle.x + r * 0.2f, middle.y + r * 1.1f, stem.x, stem.y)
    }
    drawPath(shape, LeafBright)
    drawLine(Leaf, stem, Offset(middle.x + r * 0.6f, middle.y - r * 0.55f), strokeWidth = r * 0.07f, cap = StrokeCap.Round)
}
