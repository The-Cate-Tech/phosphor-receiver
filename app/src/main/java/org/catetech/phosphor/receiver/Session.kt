// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import org.catetech.phosphor.receiver.data.Pc
import org.catetech.phosphor.receiver.data.Prefs
import org.catetech.phosphor.receiver.net.Connection
import org.catetech.phosphor.receiver.net.Fp
import org.catetech.phosphor.receiver.net.Identity
import org.catetech.phosphor.receiver.net.Msg
import org.catetech.phosphor.receiver.net.Now
import org.catetech.phosphor.receiver.net.Quality
import org.catetech.phosphor.receiver.net.Screen
import org.catetech.phosphor.receiver.ui.Typing
import org.catetech.phosphor.receiver.ui.Zoom
import org.catetech.phosphor.receiver.video.Player
import java.nio.ByteBuffer
import kotlin.concurrent.thread

data class PointerShape(val image: ImageBitmap, val hotX: Int, val hotY: Int)

/** What the screen shows instead of the picture */
sealed interface Phase {
    data object Connecting : Phase
    data object Asking : Phase
    data object Live : Phase
    data object Locked : Phase
    data class Stuck(val text: String) : Phase
    data class Ended(val text: String) : Phase
}

/** One PC on this phone's screen. Its state is Compose's, and only changes on the main thread. */
open class Session(val pc: Pc, private val note: (String) -> Unit = {}, private val clip: (String) -> Unit = {}) {
    var phase by mutableStateOf<Phase>(Phase.Connecting)
    var name by mutableStateOf(pc.name)
    var control by mutableStateOf(true)
    var clipboard by mutableStateOf(true)
    var screens by mutableStateOf(listOf(Screen(16, 9)))
    var current by mutableStateOf(0)
    /** The screen's real pixels across */
    var real by mutableFloatStateOf(1920f)
    var pointer by mutableStateOf<PointerShape?>(null)
    var x by mutableFloatStateOf(0f)
    var y by mutableFloatStateOf(0f)
    var shown by mutableStateOf(false)
    var zoom by mutableStateOf(Zoom())
    private var moved = 0L

    val screen get() = screens.getOrElse(current) { Screen(16, 9) }
    val aspect get() = screen.w.coerceAtLeast(1).toFloat() / screen.h.coerceAtLeast(1)

    private val main by lazy { Handler(Looper.getMainLooper()) }
    @Volatile private var line: Connection? = null
    private var player: Player? = null
    private var surface: Surface? = null
    private var gone = false
    val typing = Typing(::say)

    fun say(m: Msg) { line?.say(m) }

    fun surface(s: Surface?) {
        surface = s
        player?.surface(s)
    }

    fun start(me: () -> Identity, prefs: Prefs) {
        phase = Phase.Connecting
        val p = Player(shown = { say(Msg.Ack(it)) }, needFresh = { say(Msg.Refresh) }, failed = { t -> main.post { stop(); phase = Phase.Ended(t) } })
        player = p
        p.surface(surface)
        thread(name = "connect") {
            try {
                val (codecs, longest) = Player.able()
                val key = Fp.parse(pc.key) ?: throw java.io.IOException("This PC's entry is damaged. Remove it and pair again.")
                val c = Connection.open(me(), prefs.name, pc.host, pc.port, prefs.lan, key, codecs, longest, prefs.quality)
                main.post {
                    if (gone) c.close() else {
                        line = c
                        c.start(ear(p))
                    }
                }
            } catch (e: Exception) {
                main.post { if (!gone) { stop(); phase = Phase.Ended(e.message ?: "It didn't work (${e.javaClass.simpleName}).") } }
            }
        }
    }

    private fun ear(p: Player) = object : Connection.Ear {
        override fun said(m: Msg) {
            if (m is Msg.Video) p.format(m.codec, m.w, m.h)
            main.post { if (!gone) heard(m) }
        }
        override fun video(key: Boolean, pts: Long, data: ByteArray) = p.picture(key, pts, data)
        override fun pointer(w: Int, h: Int, hotX: Int, hotY: Int, rgba: ByteArray) {
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            b.copyPixelsFromBuffer(ByteBuffer.wrap(rgba))
            val s = PointerShape(b.asImageBitmap(), hotX, hotY)
            main.post { pointer = s }
        }
        override fun ended(why: String) { main.post { if (!gone) { stop(); phase = Phase.Ended(why) } } }
    }

    private fun heard(m: Msg) {
        when (m) {
            is Msg.Welcome -> { name = m.name; control = m.control; clipboard = m.clipboard }
            is Msg.State -> phase = when (m.now) {
                Now.ASKING -> Phase.Asking
                Now.STARTING -> if (phase == Phase.Live) Phase.Live else Phase.Connecting
                Now.LIVE -> Phase.Live
                Now.LOCKED -> Phase.Locked
                Now.STUCK -> Phase.Stuck(m.text)
            }
            is Msg.Screens -> if (m.list.isNotEmpty()) {
                val first = screens.size == 1 && screens[0].w == 16
                val other = m.current != current
                screens = m.list
                current = m.current.coerceIn(0, m.list.size - 1)
                if (first || other) { x = screen.w / 2f; y = screen.h / 2f; zoom = Zoom() }
            }
            is Msg.Video -> real = m.sw.toFloat()
            // While the finger moves, the pointer is where the finger put it, not where it was.
            is Msg.Cursor -> if (System.nanoTime() - moved > 400_000_000) {
                shown = m.shown
                if (m.shown) place(m.x.toFloat(), m.y.toFloat())
            }
            is Msg.Clip -> clip(m.s)
            is Msg.Notice -> note(m.text)
            else -> {}
        }
    }

    private fun place(nx: Float, ny: Float) {
        x = nx.coerceIn(0f, screen.w - 1f)
        y = ny.coerceIn(0f, screen.h - 1f)
        zoom = zoom.follow(x / screen.w, y / screen.h)
    }

    /** In the PC's own measure */
    fun moveTo(nx: Float, ny: Float) {
        if (!control) return
        moved = System.nanoTime()
        shown = true
        place(nx, ny)
        say(Msg.Move(x, y))
    }

    fun quality(q: Quality) = say(Msg.SetQuality(q))

    /** Keeps the last state on screen. */
    private fun stop() {
        line?.leave()
        line = null
        player?.close()
        player = null
    }

    fun end() {
        gone = true
        stop()
    }
}
