// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver.term

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.Identity
import com.jcraft.jsch.Session
import com.termux.terminal.TerminalColors
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalOutput
import com.termux.terminal.TerminalSessionClient
import com.termux.terminal.TextStyle
import org.catetech.phosphor.receiver.data.Pc
import org.catetech.phosphor.receiver.data.Prefs
import org.catetech.phosphor.receiver.net.Trouble
import java.io.OutputStream
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** What the terminal's screen shows instead of the terminal */
sealed interface ShellPhase {
    data object Connecting : ShellPhase
    data object Live : ShellPhase
    /** [lost]: the connection broke; the terminal itself may still run on the PC, in tmux. */
    data class Ended(val text: String, val lost: Boolean) : ShellPhase
}

/** One terminal on one PC: an SSH connection, and what the PC's programs have drawn so far.
 *  Its state is Compose's and the emulator's, and both only change on the main thread. */
open class Shell(
    val pc: Pc,
    private val prefs: Prefs,
    private val copied: (String) -> Unit = {},
    private val bell: () -> Unit = {},
) {
    var phase by mutableStateOf<ShellPhase>(ShellPhase.Connecting)
    var title by mutableStateOf("")
    var emulator: TerminalEmulator? = null
        private set
    /** Something new is on the screen: the view draws it. */
    var changed: (() -> Unit)? = null

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private var io: ExecutorService? = null
    @Volatile private var session: Session? = null
    @Volatile private var channel: ChannelExec? = null
    @Volatile private var out: OutputStream? = null
    @Volatile private var gone = false
    private val arrived = ConcurrentLinkedQueue<ByteArray>()
    private val waiting = AtomicBoolean(false)
    private var cols = 0
    private var rows = 0
    private var cell = 0 to 0
    private var identity: (() -> Identity)? = null
    private var dialled = false

    private val output = object : TerminalOutput() {
        // What a program asked for and the terminal answers by itself, like where the cursor is.
        override fun write(data: ByteArray, offset: Int, count: Int) = send(data.copyOfRange(offset, offset + count))
        override fun titleChanged(oldTitle: String?, newTitle: String?) { title = newTitle.orEmpty().take(80) }
        override fun onCopyTextToClipboard(text: String?) { text?.takeIf { it.isNotEmpty() }?.let(copied) }
        // A program may put text on this phone's clipboard (tmux does, when you copy there).
        // None may read it: pasting is only ever the person's own press.
        override fun onPasteTextFromClipboard() {}
        override fun onBell() = bell()
        override fun onColorsChanged() { changed?.invoke() }
    }

    private val quiet = object : TerminalSessionClient {
        override fun onTerminalCursorStateChange(state: Boolean) {}
        override fun getTerminalCursorStyle(): Int? = null
        override fun logError(tag: String?, message: String?) {}
        override fun logWarn(tag: String?, message: String?) {}
        override fun logInfo(tag: String?, message: String?) {}
        override fun logDebug(tag: String?, message: String?) {}
        override fun logVerbose(tag: String?, message: String?) {}
        override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) {}
        override fun logStackTrace(tag: String?, e: Exception?) {}
    }

    /** Who this phone is, for the PC's SSH server. Asked for on another thread. */
    fun start(key: () -> Identity) {
        identity = key
        if (cols > 0) connect()
    }

    /** The view says how many letters fit. The terminal on the PC is made that size from the
     *  start, so the connection waits for the first call. */
    fun size(c: Int, r: Int, cellW: Int, cellH: Int) {
        if (c < 4 || r < 2 || (c == cols && r == rows)) return
        val first = emulator == null
        cols = c
        rows = r
        cell = cellW to cellH
        if (first) {
            look()
            emulator = TerminalEmulator(output, c, r, cellW, cellH, SCROLLBACK, quiet)
            show()
            if (identity != null) connect()
        } else {
            emulator?.resize(c, r, cellW, cellH)
            val ch = channel
            io?.execute { runCatching { ch?.setPtySize(c, r, c * cellW, r * cellH) } }
        }
        changed?.invoke()
    }

    private fun connect() {
        val term = pc.term ?: return ended("This PC was paired without a terminal. Pair it again, with the terminal switched on at the PC.", false)
        val key = identity ?: return
        if (dialled || gone) return
        dialled = true
        phase = ShellPhase.Connecting
        val (c, r) = cols to rows
        val (w, h) = cell
        val worker = Executors.newSingleThreadExecutor { Thread(it, "ssh-write") }
        io = worker
        thread(name = "ssh-connect") {
            try {
                val s = Ssh.connect(pc.host, term, key(), prefs.lan)
                session = s
                val ch = Ssh.shell(s, Ssh.command(prefs.tmux, prefs.tmuxMouse), c, r, c * w, r * h)
                val input = ch.inputStream
                val o = ch.outputStream
                ch.connect(10_000)
                if (gone) {
                    s.disconnect()
                    return@thread
                }
                channel = ch
                out = o
                main.post {
                    if (gone) return@post
                    phase = ShellPhase.Live
                    // The view may have been turned while the connection came about.
                    if (cols != c || rows != r) worker.execute { runCatching { ch.setPtySize(cols, rows, cols * cell.first, rows * cell.second) } }
                }
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    if (n == 0) continue
                    arrived.add(buf.copyOf(n))
                    if (waiting.compareAndSet(false, true)) main.post(::take)
                }
                val code = ch.exitStatus
                val lost = !s.isConnected || code < 0
                s.disconnect()
                main.post {
                    take()
                    ended(if (lost) "The connection to the PC is gone." else "The terminal was closed.", lost)
                }
            } catch (e: Exception) {
                runCatching { session?.disconnect() }
                val t = (e as? Trouble) ?: Ssh.trouble(e)
                main.post { ended(t.message ?: "No terminal came about.", true) }
            }
        }
    }

    /** On the main thread: what arrived goes through the emulator onto the screen. */
    private fun take() {
        waiting.set(false)
        val e = emulator ?: return
        while (true) {
            val b = arrived.poll() ?: break
            e.append(b, b.size)
        }
        changed?.invoke()
    }

    private fun ended(text: String, lost: Boolean) {
        if (gone || phase is ShellPhase.Ended) return
        phase = ShellPhase.Ended(text, lost)
        close()
    }

    /** Keys and pasted text, to the PC. Never blocks the caller. */
    fun send(b: ByteArray) {
        val o = out ?: return
        io?.execute {
            try {
                o.write(b)
                o.flush()
            } catch (_: Exception) {
                // the reading side says why
            }
        }
    }
    fun send(text: String) = send(text.toByteArray())

    /** Text from this phone's clipboard, the way the program on the PC wants pasted text. */
    fun paste(text: String) { emulator?.paste(text) }

    /** Everything the terminal still holds, for copying out of. Inside tmux that's what's on
     *  the screen; tmux keeps the rest. */
    fun text(): String = emulator?.screen?.transcriptText.orEmpty()

    val live get() = phase == ShellPhase.Live

    /** For pictures of the app and for tests: a terminal with this on it, and no PC behind it.
     *  The text is shown as soon as the view has said how big the terminal is. */
    internal fun pretend(printed: String, under: String, then: ShellPhase) {
        shown = Triple(printed, under, then)
        show()
    }
    private var shown: Triple<String, String, ShellPhase>? = null
    private fun show() {
        val e = emulator ?: return
        val (printed, under, then) = shown ?: return
        shown = null
        val b = (printed + "\u001b7\u001b[${e.mRows};1H\u001b[30;42m" + under.padEnd(e.mColumns).take(e.mColumns) + "\u001b[0m\u001b8").toByteArray()
        e.append(b, b.size)
        phase = then
        changed?.invoke()
    }

    private fun close() {
        val s = session
        val w = io
        session = null
        channel = null
        out = null
        io = null
        // Hanging up talks to the network, so not from the main thread.
        thread(name = "ssh-close") {
            runCatching { s?.disconnect() }
            w?.shutdownNow()
        }
    }

    /** Hangs up. With tmux on the PC the terminal itself goes on there. */
    fun end() {
        gone = true
        close()
    }

    companion object {
        /** Lines kept for scrolling back, when tmux isn't doing that. */
        const val SCROLLBACK = 3000

        /** The suite's colours for a terminal. */
        fun look() {
            val d = TerminalColors.COLOR_SCHEME.mDefaultColors
            d[TextStyle.COLOR_INDEX_FOREGROUND] = 0xFFE3E6EC.toInt()
            d[TextStyle.COLOR_INDEX_BACKGROUND] = 0xFF0D0F13.toInt()
            d[TextStyle.COLOR_INDEX_CURSOR] = 0xFF4ADE80.toInt()
        }
    }
}
