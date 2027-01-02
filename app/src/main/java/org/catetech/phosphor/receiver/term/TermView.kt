// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver.term

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Typeface
import android.text.InputType
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import com.termux.terminal.KeyHandler
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TextStyle
import com.termux.view.TerminalRenderer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** What a key press means to a terminal: which letters go down the line. On its own, so that
 *  it can be tested without a phone. */
object Keys {
    /** A letter with Ctrl or Alt held, as terminals have done it since the VT102. */
    fun letter(codePoint: Int, ctrl: Boolean, alt: Boolean): ByteArray {
        var c = codePoint
        if (ctrl) {
            c = when {
                c in 'a'.code..'z'.code -> c - 'a'.code + 1
                c in 'A'.code..'Z'.code -> c - 'A'.code + 1
                c == ' '.code || c == '2'.code -> 0
                c == '['.code || c == '3'.code -> 27
                c == '\\'.code || c == '4'.code -> 28
                c == ']'.code || c == '5'.code -> 29
                c == '^'.code || c == '6'.code -> 30
                c == '_'.code || c == '7'.code || c == '/'.code -> 31
                c == '8'.code -> 127
                else -> c
            }
        }
        // Some keyboards send look-alikes for these three.
        c = when (c) {
            0x02DC -> '~'.code
            0x02CB -> '`'.code
            0x02C6 -> '^'.code
            else -> c
        }
        val text = if (c == 0) "\u0000" else String(Character.toChars(c))
        // Alt is Escape first: that's what makes Alt+B and Alt+F work in a shell.
        return (if (alt) "\u001b$text" else text).toByteArray()
    }

    /** Text from an on-screen keyboard. Those send Enter as a line feed; a terminal wants a
     *  carriage return. */
    fun typed(text: CharSequence, ctrl: Boolean, alt: Boolean): ByteArray {
        var out = ByteArray(0)
        var i = 0
        while (i < text.length) {
            val c = Character.codePointAt(text, i)
            i += Character.charCount(c)
            out += letter(if (c == '\n'.code) '\r'.code else c, ctrl, alt)
        }
        return out
    }
}

/** The terminal itself: draws what [Shell] holds, and turns touches and keys into what a
 *  terminal sends. The drawing and the understanding of what programs print are Termux's
 *  (com.termux, see its README there); the rest is here. */
@SuppressLint("ViewConstructor")
class TermView(ctx: Context, private val shell: Shell, textPx: Int) : View(ctx) {
    private var renderer = TerminalRenderer(textPx, Typeface.MONOSPACE)
    /** 0: the newest lines. Below 0: that many lines back. */
    private var top = 0
    private var dragged = 0f
    /** Ctrl and Alt from the row of keys on the screen: held for the next key only. */
    var ctrl = false
    var alt = false
    /** Ctrl or Alt was used up. */
    var onUsed: () -> Unit = {}
    /** Two fingers made the letters bigger or smaller: the new size, in pixels */
    var onTextSize: (Int) -> Unit = {}
    var onLongPress: () -> Unit = {}

    var textPx: Int = textPx
        set(v) {
            if (v == field) return
            field = v
            renderer = TerminalRenderer(v, Typeface.MONOSPACE)
            grid()
        }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        shell.changed = ::screenChanged
    }

    private val emulator: TerminalEmulator? get() = shell.emulator

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = grid()

    private fun grid() {
        if (width <= 0 || height <= 0) return
        val cols = max(4, (width / renderer.fontWidth).toInt())
        val rows = max(2, (height - renderer.fontLineSpacingAndAscent) / renderer.fontLineSpacing)
        shell.size(cols, rows, renderer.fontWidth.toInt(), renderer.fontLineSpacing)
        top = 0
        invalidate()
    }

    /** New output. Someone who scrolled back keeps looking at the same lines. */
    private fun screenChanged() {
        val e = emulator ?: return
        val moved = e.scrollCounter
        e.clearScrollCounter()
        if (top != 0) top = max(-e.screen.activeTranscriptRows, top - moved)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        // Whatever is drawn here stays inside this view, also where nobody else sees to that.
        canvas.save()
        canvas.clipRect(0, 0, width, height)
        val e = emulator
        canvas.drawColor(e?.mColors?.mCurrentColors?.get(TextStyle.COLOR_INDEX_BACKGROUND) ?: 0xFF0D0F13.toInt())
        if (e != null) renderer.render(e, canvas, top, -1, -1, -1, -1)
        canvas.restore()
    }

    // ---- touch

    private fun cell(ev: MotionEvent): Pair<Int, Int> {
        val e = emulator!!
        val col = (ev.x / renderer.fontWidth).toInt() + 1
        val row = ((ev.y - renderer.fontLineSpacingAndAscent) / renderer.fontLineSpacing).toInt() + 1
        return col.coerceIn(1, e.mColumns) to row.coerceIn(1, e.mRows)
    }

    /** A finger moved up or down by whole lines. tmux and other programs that follow the mouse
     *  get a wheel; a pager gets arrow keys; otherwise it's this terminal's own lines. */
    private fun scroll(ev: MotionEvent, rowsDown: Int) {
        val e = emulator ?: return
        val up = rowsDown < 0
        repeat(abs(rowsDown)) {
            when {
                e.isMouseTrackingActive -> {
                    val (c, r) = cell(ev)
                    e.sendMouseEvent(if (up) TerminalEmulator.MOUSE_WHEELUP_BUTTON else TerminalEmulator.MOUSE_WHEELDOWN_BUTTON, c, r, true)
                }
                e.isAlternateBufferActive -> key(if (up) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN, 0)
                else -> {
                    top = min(0, max(-e.screen.activeTranscriptRows, top + if (up) -1 else 1))
                    invalidate()
                }
            }
        }
    }

    private val gestures = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onSingleTapUp(ev: MotionEvent): Boolean {
            keyboard(true)
            val e = emulator ?: return true
            // tmux with its mouse mode on: a tap picks the pane or the window in the status line.
            if (e.isMouseTrackingActive) {
                val (c, r) = cell(ev)
                e.sendMouseEvent(TerminalEmulator.MOUSE_LEFT_BUTTON, c, r, true)
                e.sendMouseEvent(TerminalEmulator.MOUSE_LEFT_BUTTON, c, r, false)
            }
            return true
        }
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (scaling.isInProgress) return true
            dragged += dy
            val rows = (dragged / renderer.fontLineSpacing).toInt()
            dragged -= rows * renderer.fontLineSpacing
            if (rows != 0) scroll(e2, rows)
            return true
        }
        override fun onLongPress(e: MotionEvent) {
            if (scaling.isInProgress) return
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onLongPress()
        }
    })

    private var stretched = 1f
    private val scaling: ScaleGestureDetector = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            stretched *= d.scaleFactor
            if (stretched > 1.12f || stretched < 0.89f) {
                val step = max(1, (this@TermView.textPx * 0.08f).toInt())
                onTextSize(this@TermView.textPx + if (stretched > 1f) step else -step)
                stretched = 1f
            }
            return true
        }
    })

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (!hasFocus()) requestFocus()
        scaling.onTouchEvent(ev)
        gestures.onTouchEvent(ev)
        return true
    }

    /** A mouse wheel, on a tablet with a mouse or a trackpad. */
    override fun onGenericMotionEvent(ev: MotionEvent): Boolean {
        if (ev.action == MotionEvent.ACTION_SCROLL && ev.isFromSource(android.view.InputDevice.SOURCE_CLASS_POINTER)) {
            val v = ev.getAxisValue(MotionEvent.AXIS_VSCROLL)
            if (v != 0f) scroll(ev, if (v > 0) -3 else 3)
            return true
        }
        return super.onGenericMotionEvent(ev)
    }

    // ---- keys

    fun keyboard(show: Boolean) {
        val imm = context.getSystemService(InputMethodManager::class.java) ?: return
        if (show) {
            requestFocus()
            imm.showSoftInput(this, 0)
        } else imm.hideSoftInputFromWindow(windowToken, 0)
    }

    private fun used() {
        if (ctrl || alt) {
            ctrl = false
            alt = false
            onUsed()
        }
    }

    private fun write(b: ByteArray) {
        // Typing means looking at the newest lines again.
        if (top != 0) {
            top = 0
            invalidate()
        }
        shell.send(b)
    }

    /** A key that isn't a letter: arrows, Escape, Tab, Home, F5. From a real keyboard, and
     *  from the row of keys on the screen. */
    fun key(code: Int, mods: Int): Boolean {
        val e = emulator ?: return false
        var m = mods
        if (ctrl) m = m or KeyHandler.KEYMOD_CTRL
        if (alt) m = m or KeyHandler.KEYMOD_ALT
        val s = KeyHandler.getCode(code, m, e.isCursorKeysApplicationMode, e.isKeypadApplicationMode) ?: return false
        write(s.toByteArray())
        used()
        return true
    }

    /** A letter, from the row of keys on the screen. */
    fun letter(c: Char) {
        write(Keys.letter(c.code, ctrl, alt))
        used()
    }

    override fun onCheckIsTextEditor() = true

    override fun onCreateInputConnection(out: EditorInfo): InputConnection {
        // No suggestions, no corrections, no learning of what's typed: this is a terminal.
        out.inputType = InputType.TYPE_NULL
        out.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        return object : BaseInputConnection(this, true) {
            private fun flush() {
                val t = editable ?: return
                if (t.isEmpty()) return
                write(Keys.typed(t, ctrl, alt))
                used()
                t.clear()
            }
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                super.commitText(text, newCursorPosition)
                flush()
                return true
            }
            override fun finishComposingText(): Boolean {
                super.finishComposingText()
                flush()
                return true
            }
            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                repeat(beforeLength.coerceIn(0, 64)) { key(KeyEvent.KEYCODE_DEL, 0) }
                return super.deleteSurroundingText(beforeLength, afterLength)
            }
        }
    }

    override fun onKeyDown(keyCode: Int, ev: KeyEvent): Boolean {
        val e = emulator ?: return super.onKeyDown(keyCode, ev)
        if (keyCode == KeyEvent.KEYCODE_BACK || (ev.isSystem && keyCode != KeyEvent.KEYCODE_ESCAPE)) return super.onKeyDown(keyCode, ev)
        // Shift+PageUp and Shift+PageDown look back, as in other terminals.
        if (ev.isShiftPressed && (keyCode == KeyEvent.KEYCODE_PAGE_UP || keyCode == KeyEvent.KEYCODE_PAGE_DOWN) && !e.isAlternateBufferActive) {
            top = min(0, max(-e.screen.activeTranscriptRows, top + if (keyCode == KeyEvent.KEYCODE_PAGE_UP) -e.mRows else e.mRows))
            invalidate()
            return true
        }
        var mods = 0
        if (ev.isCtrlPressed) mods = mods or KeyHandler.KEYMOD_CTRL
        if (ev.isAltPressed) mods = mods or KeyHandler.KEYMOD_ALT
        if (ev.isShiftPressed) mods = mods or KeyHandler.KEYMOD_SHIFT
        if (ev.isNumLockOn) mods = mods or KeyHandler.KEYMOD_NUM_LOCK
        if (!ev.isFunctionPressed && key(keyCode, mods)) return true
        // A letter. Ctrl and the left Alt are the terminal's business; the right Alt (AltGr)
        // is the keyboard's, for letters like @ and € on some layouts.
        val without = ev.metaState and (KeyEvent.META_CTRL_MASK or KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON).inv()
        val c = ev.getUnicodeChar(without)
        if (c == 0) return super.onKeyDown(keyCode, ev)
        val plain = if (c and KeyCharacterMap.COMBINING_ACCENT != 0) c and KeyCharacterMap.COMBINING_ACCENT_MASK else c
        val leftAlt = ev.metaState and KeyEvent.META_ALT_LEFT_ON != 0
        write(Keys.letter(plain, ev.isCtrlPressed || ctrl, leftAlt || alt))
        used()
        return true
    }

    override fun onKeyUp(keyCode: Int, ev: KeyEvent): Boolean =
        if (keyCode == KeyEvent.KEYCODE_BACK || ev.isSystem) super.onKeyUp(keyCode, ev) else true

    override fun onDetachedFromWindow() {
        if (shell.changed == ::screenChanged) shell.changed = null
        super.onDetachedFromWindow()
    }
}
