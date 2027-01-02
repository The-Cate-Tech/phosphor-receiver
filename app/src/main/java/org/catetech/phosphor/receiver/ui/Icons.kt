// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The app's own line drawings, on a grid of 24. */
enum class Icon { BACK, KEYBOARD, COPY, PASTE, SCREENS, LOCK, CLOSE, MORE, UP, DOWN, ZOOM, PC, GEAR, TERMINAL }

@Composable
fun Draw(icon: Icon, color: Color, size: Dp = 24.dp, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) { draw(icon, color) }

private fun DrawScope.draw(i: Icon, c: Color) {
    val u = size.minDimension / 24f
    val s = Stroke(1.7f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun line(vararg p: Float) {
        val path = Path().apply {
            moveTo(p[0] * u, p[1] * u)
            for (k in 2 until p.size step 2) lineTo(p[k] * u, p[k + 1] * u)
        }
        drawPath(path, c, style = s)
    }
    fun box(x: Float, y: Float, w: Float, h: Float, r: Float = 2f) =
        drawRoundRect(c, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(r * u), style = s)
    fun dot(x: Float, y: Float, r: Float = 1.1f) = drawCircle(c, r * u, Offset(x * u, y * u))
    when (i) {
        Icon.BACK -> line(15f, 5f, 8f, 12f, 15f, 19f)
        Icon.KEYBOARD -> {
            box(2.5f, 6f, 19f, 12f)
            for (x in listOf(6.5f, 10.2f, 13.8f, 17.5f)) dot(x, 10f, 0.9f)
            line(8f, 14.3f, 16f, 14.3f)
        }
        Icon.COPY -> { box(4f, 4f, 11f, 13f); line(18.5f, 8f, 20f, 8f, 20f, 20f, 9f, 20f, 9f, 19.5f); line(9.5f, 7.5f, 9.5f, 13f, 7f, 10.8f); line(9.5f, 13f, 12f, 10.8f) }
        Icon.PASTE -> { box(4f, 4f, 11f, 13f); line(18.5f, 8f, 20f, 8f, 20f, 20f, 9f, 20f, 9f, 19.5f); line(9.5f, 13f, 9.5f, 7.5f, 7f, 9.7f); line(9.5f, 7.5f, 12f, 9.7f) }
        Icon.SCREENS -> { box(2.5f, 5f, 12f, 9f); line(17.5f, 9f, 21.5f, 9f, 21.5f, 18f, 9.5f, 18f, 9.5f, 17f) }
        Icon.LOCK -> { box(5.5f, 10.5f, 13f, 9.5f); drawArc(c, 180f, 180f, false, Offset(8f * u, 4f * u), Size(8f * u, 9f * u), style = s); line(8f, 8.5f, 8f, 10.5f); line(16f, 8.5f, 16f, 10.5f) }
        Icon.CLOSE -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
        Icon.MORE -> { dot(12f, 5.5f, 1.5f); dot(12f, 12f, 1.5f); dot(12f, 18.5f, 1.5f) }
        Icon.UP -> line(5.5f, 15f, 12f, 8.5f, 18.5f, 15f)
        Icon.DOWN -> line(5.5f, 9f, 12f, 15.5f, 18.5f, 9f)
        Icon.ZOOM -> { drawCircle(c, 6f * u, Offset(10.5f * u, 10.5f * u), style = s); line(15f, 15f, 20f, 20f); line(8f, 10.5f, 13f, 10.5f) }
        Icon.PC -> { box(3f, 4.5f, 18f, 12f); line(12f, 16.5f, 12f, 20f); line(8f, 20f, 16f, 20f) }
        Icon.TERMINAL -> { box(2.5f, 4.5f, 19f, 15f); line(6.5f, 9f, 10f, 12f, 6.5f, 15f); line(12.5f, 15f, 17f, 15f) }
        Icon.GEAR -> { line(4f, 7f, 20f, 7f); line(4f, 12f, 20f, 12f); line(4f, 17f, 20f, 17f); dot(9f, 7f, 2.2f); dot(15f, 12f, 2.2f); dot(7f, 17f, 2.2f) }
    }
}
