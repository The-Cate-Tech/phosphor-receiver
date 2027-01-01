// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver.ui

import org.catetech.phosphor.receiver.net.MouseButton
import kotlin.math.abs
import kotlin.math.hypot

/** What fingers mean. No Android in here, so it can be tested.
 *
 *  One finger moves the pointer, like on a laptop, and clicks only if that's switched on. Two
 *  fingers scroll, or zoom when they move apart. Distances are dp, times are milliseconds. */
class TouchPad(private val out: Out) {
    interface Out {
        /** In dp of finger movement, sped up */
        fun moveBy(dx: Float, dy: Float)
        /** Only with [jump] */
        fun moveTo(x: Float, y: Float)
        fun button(b: MouseButton, down: Boolean)
        fun scroll(dx: Float, dy: Float)
        fun scrollEnd()
        fun zoom(change: Float)
    }

    var tapToClick = false
    /** The pointer goes where the finger is, instead of from where it was. */
    var jump = false
    /** 1 is the finger's own distance. */
    var speed = 1.4f

    private class Finger(val id: Long, var x: Float, var y: Float) {
        val startX = x
        val startY = y
    }
    private enum class Two { UNSURE, SCROLL, ZOOM }

    private val fingers = mutableListOf<Finger>()
    private var begin = 0L
    private var most = 0
    private var moved = false
    private var two = Two.UNSURE
    private var spread = 0f
    private var midX = 0f
    private var midY = 0f
    private var lastTime = 0L
    private var lastTap = -1000L
    private var holding = false

    fun down(id: Long, x: Float, y: Float, t: Long) {
        if (fingers.isEmpty()) {
            begin = t
            most = 0
            moved = false
            two = Two.UNSURE
            lastTime = t
            // Tap, and touch again right away: hold and drag.
            if (tapToClick && t - lastTap < 250) {
                holding = true
                out.button(MouseButton.LEFT, true)
            }
        }
        fingers += Finger(id, x, y)
        most = maxOf(most, fingers.size)
        if (fingers.size == 1 && jump) out.moveTo(x, y)
        if (fingers.size == 2) measure()
    }

    private fun measure() {
        val (a, b) = fingers
        spread = hypot(a.x - b.x, a.y - b.y).coerceAtLeast(1f)
        midX = (a.x + b.x) / 2
        midY = (a.y + b.y) / 2
    }

    /** Everything that moved since last time, in one go. */
    fun move(places: List<Triple<Long, Float, Float>>, t: Long) {
        var dx = 0f
        var dy = 0f
        for ((id, x, y) in places) {
            val f = fingers.find { it.id == id } ?: continue
            if (f === fingers.first()) {
                dx = x - f.x
                dy = y - f.y
            }
            f.x = x
            f.y = y
        }
        when (fingers.size) {
            1 -> one(dx, dy, t)
            2 -> both()
        }
        lastTime = t
    }

    private fun one(dx: Float, dy: Float, t: Long) {
        // After two fingers, the one that's left isn't meant.
        if (most > 1) return
        val f = fingers.first()
        if (!moved) {
            // A tap is never quite still. Until this is more than a tap, nothing moves.
            if (hypot(f.x - f.startX, f.y - f.startY) < SLOP) return
            moved = true
            if (jump) out.moveTo(f.x, f.y) else out.moveBy(f.x - f.startX, f.y - f.startY)
            return
        }
        if (jump) return out.moveTo(f.x, f.y)
        // Slow is exact, quick goes far.
        val v = hypot(dx, dy) / (t - lastTime).coerceIn(1, 50)
        val k = speed * (1f + ((v - 0.25f).coerceIn(0f, 2f)) * 1.1f)
        out.moveBy(dx * k, dy * k)
    }

    private fun both() {
        val (s, x, y) = Triple(spread, midX, midY)
        measure()
        if (two == Two.UNSURE) {
            val apart = abs(spread - s)
            val along = hypot(midX - x, midY - y)
            if (apart < SLOP * 1.5f && along < SLOP) {
                spread = s
                midX = x
                midY = y
                return
            }
            moved = true
            two = if (apart > along) Two.ZOOM else Two.SCROLL
        }
        when (two) {
            Two.ZOOM -> out.zoom(spread / s)
            // The page goes with the fingers.
            Two.SCROLL -> out.scroll(x - midX, y - midY)
            Two.UNSURE -> {}
        }
    }

    fun up(id: Long, t: Long) {
        fingers.removeAll { it.id == id }
        if (fingers.isNotEmpty()) return
        if (two == Two.SCROLL) out.scrollEnd()
        val tap = !moved && t - begin < 260
        if (holding) {
            holding = false
            out.button(MouseButton.LEFT, false)
            lastTap = -1000
        } else if (tap && tapToClick) {
            val b = if (most == 2) MouseButton.RIGHT else MouseButton.LEFT
            if (most <= 2) {
                out.button(b, true)
                out.button(b, false)
            }
            lastTap = if (most == 1) t else -1000
        }
    }

    fun cancel() {
        fingers.clear()
        if (two == Two.SCROLL) out.scrollEnd()
        two = Two.UNSURE
        if (holding) out.button(MouseButton.LEFT, false)
        holding = false
        lastTap = -1000
    }

    private companion object { const val SLOP = 6f }
}
