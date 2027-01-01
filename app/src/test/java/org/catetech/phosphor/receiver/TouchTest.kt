// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver

import org.catetech.phosphor.receiver.net.MouseButton
import org.catetech.phosphor.receiver.net.Msg
import org.catetech.phosphor.receiver.ui.Syms
import org.catetech.phosphor.receiver.ui.TouchPad
import org.catetech.phosphor.receiver.ui.Typing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TouchTest {
    private class Log : TouchPad.Out {
        val said = mutableListOf<String>()
        var x = 0f
        var y = 0f
        var zoom = 1f
        override fun moveBy(dx: Float, dy: Float) { x += dx; y += dy }
        override fun moveTo(x: Float, y: Float) { said += "to ${x.toInt()},${y.toInt()}" }
        override fun button(b: MouseButton, down: Boolean) { said += "$b $down" }
        override fun scroll(dx: Float, dy: Float) { said += "scroll ${dx.toInt()},${dy.toInt()}" }
        override fun scrollEnd() { said += "end" }
        override fun zoom(change: Float) { zoom *= change }
    }

    private fun TouchPad.tap(t: Long, n: Int = 1) {
        for (i in 1..n) down(i.toLong(), 50f * i, 50f, t)
        move(listOf(Triple(1L, 52f, 51f)), t + 30)
        for (i in 1..n) up(i.toLong(), t + 80)
    }

    @Test fun touching_only_moves_unless_told_otherwise() {
        val l = Log()
        val p = TouchPad(l)
        p.tap(0)
        p.tap(100, 2)
        assertTrue("no click: ${l.said}", l.said.isEmpty())
        assertEquals("and a tap doesn't move the pointer", 0f, l.x)
        p.down(1, 10f, 10f, 1000)
        for (i in 1..20) p.move(listOf(Triple(1L, 10f + i * 5, 10f)), 1000 + i * 16L)
        p.up(1, 1400)
        assertTrue("moved ${l.x}", l.x > 100 && abs(l.y) < 0.1f)
    }

    @Test fun slow_is_exact_and_quick_goes_far() {
        fun run(step: Long): Float {
            val l = Log()
            val p = TouchPad(l).apply { speed = 1f }
            p.down(1, 0f, 0f, 0)
            for (i in 1..50) p.move(listOf(Triple(1L, i * 2f, 0f)), i * step)
            return l.x
        }
        assertEquals(100f, run(30), 8f)
        assertTrue(run(2) > 150)
    }

    @Test fun taps_click_when_switched_on() {
        val l = Log()
        val p = TouchPad(l).apply { tapToClick = true }
        p.tap(0)
        assertEquals(listOf("LEFT true", "LEFT false"), l.said)
        l.said.clear()
        p.tap(2000, 2)
        assertEquals(listOf("RIGHT true", "RIGHT false"), l.said)
        l.said.clear()
        // tap, touch again and slide: drag
        p.tap(4000)
        p.down(1, 50f, 50f, 4200)
        p.move(listOf(Triple(1L, 90f, 50f)), 4300)
        p.up(1, 4400)
        assertEquals(listOf("LEFT true", "LEFT false", "LEFT true", "LEFT false"), l.said)
        l.said.clear()
        // a long touch is no tap
        p.down(1, 0f, 0f, 9000)
        p.up(1, 9900)
        assertTrue(l.said.isEmpty())
    }

    @Test fun two_fingers_scroll_or_zoom_never_both() {
        val l = Log()
        val p = TouchPad(l)
        p.down(1, 100f, 300f, 0)
        p.down(2, 160f, 300f, 5)
        for (i in 1..10) p.move(listOf(Triple(1L, 100f, 300f - i * 6), Triple(2L, 160f, 300f - i * 6)), i * 16L)
        p.up(2, 200)
        // the last finger leaves late and slides: not meant
        p.move(listOf(Triple(1L, 300f, 300f)), 210)
        p.up(1, 220)
        assertEquals("fingers go up, the page goes down", "scroll 0,6", l.said[3])
        assertEquals("end", l.said.last())
        assertEquals(1f, l.zoom)
        assertEquals(0f, l.x)
        l.said.clear()
        p.down(1, 100f, 100f, 1000)
        p.down(2, 200f, 100f, 1000)
        for (i in 1..10) p.move(listOf(Triple(1L, 100f - i * 5, 100f), Triple(2L, 200f + i * 5, 100f)), 1000 + i * 16L)
        p.up(1, 1300)
        p.up(2, 1300)
        assertEquals("twice as far apart", 2f, l.zoom, 0.05f)
        assertTrue(l.said.isEmpty())
    }

    @Test fun a_drag_that_is_interrupted_lets_go() {
        val l = Log()
        val p = TouchPad(l).apply { tapToClick = true }
        p.tap(0)
        p.down(1, 0f, 0f, 100)
        p.cancel()
        assertEquals("LEFT false", l.said.last())
    }

    private fun typed(f: Typing.() -> Unit): List<String> {
        val l = mutableListOf<String>()
        Typing { l += when (it) { is Msg.Text -> it.s; is Msg.Sym -> "%x%s".format(it.sym, if (it.down) "+" else "-"); else -> "?" } }.f()
        return l
    }

    @Test fun letters_arrive_once_however_the_keyboard_works() {
        assertEquals(listOf("h", "i"), typed { commit("h"); commit("i") })
        // a keyboard that composes: h, he, hel, then "hello " at once
        assertEquals(listOf("h", "e", "l", "lo "), typed { compose("h"); compose("he"); compose("hel"); commit("hello ") })
        // it corrects "teh" to "the"
        assertEquals(listOf("teh", "ff08+", "ff08-", "ff08+", "ff08-", "he"), typed { compose("teh"); commit("the") })
        assertEquals("an emoji is one key", 2, typed { compose("\uD83D\uDE00"); compose("") }.drop(1).size)
    }

    @Test fun ctrl_holds_for_one_key() {
        assertEquals(listOf("ffe3+", "63+", "63-", "ffe3-", "x"), typed { toggle(Syms.CTRL); commit("C"); commit("x") })
        assertEquals(listOf("ffe3+", "ffe9+", "ff54+", "ff54-", "ffe9-", "ffe3-"), typed { toggle(Syms.CTRL); toggle(Syms.ALT); key(Syms.DOWN) })
        assertEquals(listOf("a"), typed { toggle(Syms.CTRL); toggle(Syms.CTRL); commit("a") })
    }
}
