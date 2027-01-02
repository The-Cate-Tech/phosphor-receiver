// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver

import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.catetech.phosphor.receiver.data.Pc
import org.catetech.phosphor.receiver.data.Store
import org.catetech.phosphor.receiver.net.Connection
import org.catetech.phosphor.receiver.net.PairLink
import org.catetech.phosphor.receiver.net.Tailnet
import org.catetech.phosphor.receiver.term.ShellPhase
import org.catetech.phosphor.receiver.term.SshWire
import org.catetech.phosphor.receiver.term.TermView
import java.security.interfaces.ECPublicKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.InetAddress

/** On a real phone or an emulator, against Phosphor Remote's pretend PC:
 *  scripts/test-on-device.sh. The Keystore, Android's TLS, its video decoder and real touches. */
@RunWith(AndroidJUnit4::class)
class OnDeviceTest {
    private val args = InstrumentationRegistry.getArguments()
    private val patience = (args.getString("seconds") ?: "30").toLong() * 1000

    private fun wait(what: String, f: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + patience
        while (!f()) {
            if (SystemClock.elapsedRealtime() > end) throw AssertionError("waited for $what")
            Thread.sleep(100)
        }
    }
    private fun find(v: View): TextureView? = v as? TextureView ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
    private fun term(v: View): TermView? = v as? TermView ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { term(g.getChildAt(it)) } }

    /** A terminal on the PC, with the key from this device's Keystore and Android's own
     *  cryptography: opened in the real screen, typed into with real keys, left and found again. */
    private fun terminal(pc: Pc) {
        val i = InstrumentationRegistry.getInstrumentation()
        ActivityScenario.launch(MainActivity::class.java).use { a ->
            lateinit var m: Model
            a.onActivity {
                m = ViewModelProvider(it)[Model::class.java]
                m.change(m.prefs.copy(lock = -1, tmux = "receiver-device-test"))
                m.terminal(pc)
            }
            var said = ""
            fun shows(): String { var t = ""; a.onActivity { t = m.shell?.text().orEmpty(); said = "${m.shell?.phase}" }; return t }
            try {
                wait("a live terminal") { shows(); said == "Live" }
            } catch (e: AssertionError) {
                throw AssertionError("${e.message}; it says $said")
            }
            wait("the terminal's view") { var v: TermView? = null; a.onActivity { v = term(it.window.decorView) }; v != null }
            a.onActivity { term(it.window.decorView)!!.requestFocus() }
            Thread.sleep(1500)
            i.sendStringSync("echo it-is-\$((6*7))")
            i.sendKeySync(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_ENTER))
            i.sendKeySync(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_ENTER))
            wait("what the command printed") { shows().contains("it-is-42") }
            i.uiAutomation.takeScreenshot()?.let { s -> File(i.targetContext.filesDir, "terminal.png").outputStream().use { s.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            if (pc.term?.tmux == true) {
                // Away and back: it hangs up, and tmux on the PC has kept everything.
                a.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
                a.onActivity { assertEquals(null, m.shell) }
                a.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
                wait("the same terminal after coming back") { shows().contains("it-is-42") && said == "Live" }
                a.onActivity { m.shell?.send("tmux kill-session -t receiver-device-test\r") }
                wait("the end of the test's own tmux session") { shows(); said.startsWith("Ended") }
            }
            a.onActivity { m.closeTerminal(); m.change(m.prefs.copy(lock = 5, tmux = "main")) }
        }
    }

    @Test fun a_whole_visit() {
        val l = PairLink.read(args.getString("link") ?: "").also { assumeTrue("no PC to test with", it != null) }!!
        Tailnet.alsoAllowed = InetAddress.getByName(l.address)
        val me = Store.identity()
        assertEquals("the same key every time", me.fp, Store.identity().fp)
        assertEquals("AndroidKeyStore doesn't hand the key out", null, me.key.encoded)
        // The key for terminals is another one, and stays in the Keystore just the same.
        val ssh = Store.sshKey()
        assertEquals(null, ssh.private.encoded)
        assertEquals(SshWire.line(ssh.public as ECPublicKey), SshWire.line(Store.sshKey().public as ECPublicKey))
        val paired = Connection.pair(me, "Device test", l.address, l.port, false, l.code, l.key, SshWire.line(ssh.public as ECPublicKey))
        val key = paired.pc
        assertEquals(l.key, key)
        if (args.getString("terminal") == "yes") terminal(Pc(key.hex, "Pretend PC", l.address, l.port, paired.term.also { assertTrue("no terminal: ${paired.termNo}", it != null) }))
        ActivityScenario.launch(MainActivity::class.java).use { a ->
            lateinit var m: Model
            a.onActivity { m = ViewModelProvider(it)[Model::class.java]; m.open(Pc(key.hex, "Pretend PC", l.address, l.port)) }
            var said = ""
            try {
                wait("live") { a.onActivity { said = "${m.session?.phase}" }; said == "Live" }
            } catch (e: AssertionError) {
                throw AssertionError("${e.message}; it says $said")
            }
            var b: Bitmap? = null
            fun near(x: Float, y: Float, c: Int): Boolean {
                val p = b!!.getPixel((b!!.width * x).toInt(), (b!!.height * y).toInt())
                return listOf(Color.red(p) - Color.red(c), Color.green(p) - Color.green(c), Color.blue(p) - Color.blue(c)).all { kotlin.math.abs(it) < 50 }
            }
            fun colors() = near(.1f, .1f, Color.rgb(220, 20, 20)) && near(.9f, .1f, Color.rgb(20, 200, 20)) && near(.1f, .9f, Color.rgb(20, 40, 220)) && near(.9f, .9f, Color.rgb(235, 235, 235))
            wait("the right colors") { a.onActivity { b = find(it.window.decorView)?.bitmap }; b != null && colors() }
            // The app's own picture of itself, for a person to look at
            val i = InstrumentationRegistry.getInstrumentation()
            i.uiAutomation.takeScreenshot()?.let { s -> File(i.targetContext.filesDir, "live.png").outputStream().use { s.compress(Bitmap.CompressFormat.PNG, 100, it) } }

            // A finger slides on the picture.
            val at = IntArray(2)
            var w = 0
            a.onActivity { val t = find(it.window.decorView)!!; t.getLocationOnScreen(at); w = t.width }
            var before = 0f
            a.onActivity { before = m.session!!.x }
            val t0 = SystemClock.uptimeMillis()
            fun touch(action: Int, dx: Float) = i.sendPointerSync(MotionEvent.obtain(t0, SystemClock.uptimeMillis(), action, at[0] + w * .3f + dx, at[1] + 60f, 0))
            touch(MotionEvent.ACTION_DOWN, 0f)
            for (k in 1..15) touch(MotionEvent.ACTION_MOVE, k * w * .01f)
            touch(MotionEvent.ACTION_UP, w * .15f)
            var after = 0f
            a.onActivity { after = m.session!!.x }
            assertTrue("the pointer moved: $before to $after", after > before + 30)

            // Taps as quick as they get, and keys without places. The PC's log shows if they came.
            fun tap(label: String) {
                fun look(n: android.view.accessibility.AccessibilityNodeInfo?): android.graphics.Rect? = when {
                    n == null -> null
                    n.contentDescription?.toString() == label -> android.graphics.Rect().also(n::getBoundsInScreen)
                    else -> (0 until n.childCount).firstNotNullOfOrNull { look(n.getChild(it)) }
                }
                var r: android.graphics.Rect? = null
                wait(label) { r = look(i.uiAutomation.rootInActiveWindow); r != null }
                val t = SystemClock.uptimeMillis()
                for (k in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) i.sendPointerSync(MotionEvent.obtain(t, t + k * 10, k, r!!.exactCenterX(), r!!.exactCenterY(), 0))
            }
            listOf("Scroll up", "Scroll down", "Left click", "Right click").forEach(::tap)
            i.sendStringSync("o")
            Thread.sleep(2000)

            // Away and back: it disconnects, and connects again by itself.
            a.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            a.onActivity { assertEquals(null, m.session) }
            a.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            b = null
            wait("the picture after coming back") { a.onActivity { b = find(it.window.decorView)?.bitmap }; b != null && colors() }
            a.onActivity { m.close() }
        }
    }
}
