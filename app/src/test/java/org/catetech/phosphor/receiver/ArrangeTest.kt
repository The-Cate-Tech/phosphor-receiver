// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver

import org.catetech.phosphor.receiver.ui.Box4
import org.catetech.phosphor.receiver.ui.Places
import org.catetech.phosphor.receiver.ui.Shape
import org.catetech.phosphor.receiver.ui.Zoom
import org.catetech.phosphor.receiver.ui.arrange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArrangeTest {
    private fun check(p: Places, w: Float, h: Float, what: String) {
        val all = listOfNotNull("stage" to p.stage, "tools" to p.tools, "left" to p.left, "right" to p.right, "up" to p.up, "down" to p.down, p.pad?.let { "pad" to it }, p.keys?.let { "keys" to it })
        for ((n, b) in all) {
            assertTrue("$what: $n leaves the screen: $b in $w x $h", b.x >= -0.1f && b.y >= -0.1f && b.right <= w + 0.1f && b.bottom <= h + 0.1f)
            assertTrue("$what: $n is empty: $b", b.w > 0 && b.h > 0)
        }
        for (i in all.indices) for (j in i + 1 until all.size) assertTrue("$what: ${all[i]} covers ${all[j]}", !all[i].second.overlaps(all[j].second))
        for ((n, b) in all.filter { it.first in listOf("left", "right") }) assertTrue("$what: $n is too small to hit: $b", b.w >= 56 && b.h >= 38)
    }

    /** Every size from a folded phone to a tablet, every kind of monitor, all options. */
    @Test fun nothing_ever_covers_the_picture() {
        for (w in 320..1300 step 35) for (h in 320..1300 step 35) for (a in listOf(16f / 9, 21f / 9, 32f / 9, 4f / 3, 16f / 10, 9f / 16)) for (keys in listOf(false, true)) for (swap in listOf(false, true))
            check(arrange(w.toFloat(), h.toFloat(), a, null, keys, swap), w.toFloat(), h.toFloat(), "$w x $h, $a, keys $keys")
    }

    /** Pixel 10 Pro Fold: 2076 x 2152 at 390 dpi inside, 1080 x 2364 at 408 dpi outside. */
    @Test fun open_fold_gets_the_full_width_and_a_trackpad() {
        val w = 2076 / 2.4375f
        val h = 2152 / 2.4375f - 24
        val p = arrange(w, h, 16f / 9)
        assertEquals(Shape.BELOW, p.shape)
        assertEquals("the picture is as wide as the screen", w, p.picture.w, 0.5f)
        assertNotNull(p.pad)
        assertTrue("room for a real trackpad: ${p.pad}", p.pad!!.h > 150)
        assertTrue("like a mouse: left, wheel, right", p.left.right < p.up.x && p.up.right < p.right.x)
        // turned by a quarter
        assertEquals(Shape.BELOW, arrange(h, w, 16f / 9).shape)
    }

    @Test fun phone_on_its_side_loses_nothing() {
        for (r in listOf(20f / 9, 19.5f / 9, 2364f / 1080)) {
            val h = 400f
            val p = arrange(h * r, h, 16f / 9)
            assertEquals(Shape.SIDES, p.shape)
            assertTrue("almost the full height at $r: ${p.picture}", p.picture.h > h * 0.97f)
            assertTrue(p.up.right <= p.picture.x && p.left.x >= p.picture.right)
            val s = arrange(h * r, h, 16f / 9, swap = true)
            assertTrue(s.left.right <= s.picture.x && s.up.x >= s.picture.right)
        }
    }

    @Test fun half_open_puts_the_picture_above_the_hinge() {
        val p = arrange(882f, 850f, 16f / 9, 415f to 435f)
        assertTrue(p.picture.bottom <= 415.1f)
        listOf(p.left, p.right, p.up, p.down, p.tools).forEach { assertTrue(it.y >= 434.9f) }
        check(p, 882f, 850f, "half open")
        // A hinge at the very edge is no laptop.
        assertEquals(arrange(882f, 850f, 1.6f), arrange(882f, 850f, 1.6f, 0f to 0f))
    }

    @Test fun keyboard_takes_the_trackpad_not_the_buttons() {
        val p = arrange(850f, 520f, 16f / 9, keys = true)
        assertNotNull(p.keys)
        check(p, 850f, 520f, "typing")
        assertTrue(p.picture.h > 180)
        assertNull(arrange(850f, 420f, 16f / 9, keys = true).let { if (it.shape == Shape.SIDES) null else it.pad })
    }

    @Test fun zoom_follows_the_pointer_and_stays_inside() {
        var z = Zoom().by(2f, 0.5f, 0.5f)
        assertEquals(Zoom(2f, 0.25f, 0.25f), z)
        for (i in 0..100) {
            val x = i / 100f
            z = z.follow(x, 1 - x)
            assertTrue("$z at $x", x in z.x - 1e-4f..z.x + 0.5001f && 1 - x in z.y - 1e-4f..z.y + 0.5001f)
            assertTrue(z.x in 0f..0.5f && z.y in 0f..0.5f)
        }
        assertEquals(Zoom(), z.by(0.1f, 1f, 0f))
        assertEquals(6f, z.by(100f, 0.5f, 0.5f).factor)
        assertEquals("the place under the fingers stays", 0.3f, Zoom().by(3f, 0.3f, 0.3f).let { it.x + 0.3f / it.factor }, 1e-4f)
    }

    private fun Box4.same(o: Box4) = this == o
}
