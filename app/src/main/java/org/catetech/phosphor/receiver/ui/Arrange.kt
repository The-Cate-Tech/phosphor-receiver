// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver.ui

/** Where things go, in dp. No Android in here, so every fold and turn can be tested. */
data class Box4(val x: Float, val y: Float, val w: Float, val h: Float) {
    val right get() = x + w
    val bottom get() = y + h
    fun overlaps(o: Box4) = x < o.right - 0.01f && o.x < right - 0.01f && y < o.bottom - 0.01f && o.y < bottom - 0.01f
}

enum class Shape {
    /** Open foldable, or a phone held upright: everything is under the picture. */
    BELOW,
    /** Phone on its side: a strip left and right of the picture. */
    SIDES,
}

/**
 * [stage] is where the picture may be (it's centred inside and keeps its shape); [picture] is
 * where it is before zooming. [left], [right], [up] and [down] are the buttons. [pad] is empty
 * space that also moves the pointer. [tools] is the row with everything else.
 */
data class Places(
    val shape: Shape, val stage: Box4, val picture: Box4, val pad: Box4?, val tools: Box4,
    val left: Box4, val right: Box4, val up: Box4, val down: Box4, val keys: Box4?,
)

private const val TOOLS = 48f
private const val KEYS = 46f
private const val GAP = 8f

private fun fit(b: Box4, aspect: Float): Box4 {
    val w = minOf(b.w, b.h * aspect)
    val h = w / aspect
    return Box4(b.x + (b.w - w) / 2, b.y + (b.h - h) / 2, w, h)
}

/**
 * [w] and [h] are what's left inside the system bars and above the on-screen keyboard.
 * [fold] is set when the phone stands half open like a small laptop: from where to where the
 * hinge goes, top to bottom. [keys]: the row with Ctrl, Esc and the arrows is shown.
 * [swap]: for left-handed people.
 */
fun arrange(w: Float, h: Float, aspect: Float, fold: Pair<Float, Float>? = null, keys: Boolean = false, swap: Boolean = false): Places {
    val a = aspect.coerceIn(0.2f, 6f)
    val upper = fold?.takeIf { it.first > h * 0.25f && it.second < h * 0.75f }
    // What the buttons need under the picture, at least
    val need = TOOLS + 64f + GAP * 2 + if (keys) KEYS else 0f
    val beside = upper == null && w > h * 1.25f
    return if (beside) sides(w, h, a, keys, swap) else below(w, h, a, upper, need, keys, swap)
}

private fun below(w: Float, h: Float, a: Float, fold: Pair<Float, Float>?, need: Float, keys: Boolean, swap: Boolean): Places {
    val top: Box4
    var y: Float
    if (fold != null) {
        top = Box4(0f, 0f, w, fold.first)
        y = fold.second
    } else {
        // The picture gets its full size if it can; the buttons always get theirs.
        val ph = minOf(w / a, (h - need).coerceAtLeast(h * 0.35f))
        top = Box4(0f, 0f, w, ph)
        y = ph
    }
    val tools = Box4(0f, y, w, TOOLS)
    y += TOOLS
    val k = if (keys) Box4(0f, y, w, KEYS).also { y += KEYS } else null
    val room = h - y
    // Thumbs rest at the bottom. What's over in between is a trackpad.
    val rowH = (room - GAP * 2).coerceAtMost(if (room > 260f) 112f else 88f).coerceAtLeast(40f)
    val row = Box4(GAP, h - rowH - GAP, w - GAP * 2, rowH)
    val padH = row.y - y - GAP
    val pad = if (padH >= 56f) Box4(GAP, y, w - GAP * 2, padH) else null
    // Like a mouse: a button on each side, the wheel in the middle.
    val wheel = (row.w * 0.18f).coerceIn(56f, 120f)
    val bw = (row.w - wheel - GAP * 2) / 2
    val one = Box4(row.x, row.y, bw, rowH)
    val two = Box4(row.right - bw, row.y, bw, rowH)
    val wx = one.right + GAP
    val half = (rowH - GAP / 2) / 2
    return Places(
        Shape.BELOW, top, fit(top, a), pad, tools,
        left = if (swap) two else one, right = if (swap) one else two,
        up = Box4(wx, row.y, wheel, half), down = Box4(wx, row.y + half + GAP / 2, wheel, half), keys = k,
    )
}

private fun sides(w: Float, h: Float, a: Float, keys: Boolean, swap: Boolean): Places {
    val ph = h - if (keys) KEYS else 0f
    // Most phones are longer than a PC's screen, so the strips cost nothing. If they would,
    // the picture gives way, never the buttons.
    val strip = ((w - ph * a) / 2).coerceIn(68f, 132f)
    val stage = Box4(strip, 0f, w - strip * 2, ph)
    val edge = GAP / 2
    val sw = strip - GAP
    val clicks = if (swap) edge else w - strip + edge
    val other = if (swap) w - strip + edge else edge
    val half = (ph - GAP * 3) / 2
    // The wheel's side also has the tools, above the arrows: two beside or above each other.
    val toolsH = minOf(if (sw >= 92f) TOOLS else TOOLS * 2, ph * 0.34f)
    val arrow = (ph - toolsH - GAP * 4) / 2
    return Places(
        Shape.SIDES, stage, fit(stage, a), null, tools = Box4(other, GAP, sw, toolsH),
        left = Box4(clicks, GAP, sw, half), right = Box4(clicks, GAP * 2 + half, sw, half),
        up = Box4(other, GAP * 2 + toolsH, sw, arrow), down = Box4(other, GAP * 3 + toolsH + arrow, sw, arrow),
        keys = if (keys) Box4(0f, ph, w, KEYS) else null,
    )
}

/** Zoom into the picture, and follow the pointer so that it's never lost. */
data class Zoom(val factor: Float = 1f, val x: Float = 0f, val y: Float = 0f) {
    /** [x], [y]: how much of the picture (0 to 1) is cut off at the left and the top. */
    private fun kept(): Zoom {
        val f = factor.coerceIn(1f, 6f)
        val most = 1f - 1f / f
        return Zoom(f, x.coerceIn(0f, most), y.coerceIn(0f, most))
    }

    fun by(change: Float, atX: Float, atY: Float): Zoom {
        val f = (factor * change).coerceIn(1f, 6f)
        // the place [at] stays where it is under the fingers
        val sx = (atX - x) * factor
        val sy = (atY - y) * factor
        return Zoom(f, atX - sx / f, atY - sy / f).kept()
    }

    /** Moves just enough to keep the pointer out of the outer sixth. */
    fun follow(px: Float, py: Float): Zoom {
        if (factor <= 1.001f) return Zoom()
        val part = 1f / factor
        val m = part / 6
        fun one(o: Float, p: Float) = if (p < o + m) p - m else if (p > o + part - m) p - part + m else o
        return Zoom(factor, one(x, px), one(y, py)).kept()
    }
}
