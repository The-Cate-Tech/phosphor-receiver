// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver.ui

import org.catetech.phosphor.receiver.net.Msg

/** X11's numbers for the keys that aren't letters */
object Syms {
    const val BACKSPACE = 0xff08
    const val TAB = 0xff09
    const val RETURN = 0xff0d
    const val ESCAPE = 0xff1b
    const val HOME = 0xff50
    const val LEFT = 0xff51
    const val UP = 0xff52
    const val RIGHT = 0xff53
    const val DOWN = 0xff54
    const val PAGE_UP = 0xff55
    const val PAGE_DOWN = 0xff56
    const val END = 0xff57
    const val F1 = 0xffbe
    const val SHIFT = 0xffe1
    const val CTRL = 0xffe3
    const val ALT = 0xffe9
    const val SUPER = 0xffeb
    const val DELETE = 0xffff

    fun of(c: Int): Int = when (c) {
        '\n'.code, '\r'.code -> RETURN
        '\t'.code -> TAB
        in 0x20..0x7e, in 0xa0..0xff -> c
        else -> 0x01000000 or c
    }
}

/** From the on-screen keyboard to the PC's. Ctrl, Alt and the others stay on for one key. No
 *  Android in here, so it can be tested. */
class Typing(private val say: (Msg) -> Unit) {
    var held = emptySet<Int>()
        private set
    private var composing = ""

    fun toggle(mod: Int) { held = if (mod in held) held - mod else held + mod }

    fun key(sym: Int) = with(held) {
        forEach { say(Msg.Sym(it, true)) }
        say(Msg.Sym(sym, true))
        say(Msg.Sym(sym, false))
        reversed().forEach { say(Msg.Sym(it, false)) }
        held = emptySet()
    }

    private fun write(s: String) {
        if (s.isEmpty()) return
        if (held.isEmpty()) return say(Msg.Text(s))
        // Ctrl and the letter c, not Ctrl and the word "copy"
        val first = s.codePointAt(0)
        key(Syms.of(Character.toLowerCase(first)))
        s.substring(Character.charCount(first)).takeIf { it.isNotEmpty() }?.let { say(Msg.Text(it)) }
    }

    /** Keyboards that correct words change them afterwards. The PC gets the difference. */
    fun compose(s: String) {
        val same = s.commonPrefixWith(composing)
        back(composing.codePointCount(same.length, composing.length))
        write(s.substring(same.length))
        composing = s
    }
    fun commit(s: String) {
        compose(s)
        composing = ""
    }
    fun finish() { composing = "" }

    fun back(n: Int) = repeat(n.coerceIn(0, 200)) {
        say(Msg.Sym(Syms.BACKSPACE, true))
        say(Msg.Sym(Syms.BACKSPACE, false))
    }
    fun delete(before: Int, after: Int) {
        if (held.isNotEmpty() && before == 1 && after == 0) return key(Syms.BACKSPACE)
        back(before)
        repeat(after.coerceIn(0, 200)) {
            say(Msg.Sym(Syms.DELETE, true))
            say(Msg.Sym(Syms.DELETE, false))
        }
    }
}
