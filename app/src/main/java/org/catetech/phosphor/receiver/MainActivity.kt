// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver

import android.app.Application
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.catetech.phosphor.receiver.data.Pc
import org.catetech.phosphor.receiver.data.Prefs
import org.catetech.phosphor.receiver.data.Store
import org.catetech.phosphor.receiver.net.Connection
import org.catetech.phosphor.receiver.net.Fp
import org.catetech.phosphor.receiver.net.Msg
import org.catetech.phosphor.receiver.net.PairLink
import org.catetech.phosphor.receiver.net.Tailnet
import org.catetech.phosphor.receiver.net.Words
import org.catetech.phosphor.receiver.ui.App
import org.catetech.phosphor.receiver.ui.PhosphorTheme

class ReceiverApp : Application()

class Model(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    var pcs by mutableStateOf(store.pcs)
        private set
    var prefs by mutableStateOf(store.prefs)
        private set
    var session by mutableStateOf<Session?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)
    var tailscale by mutableStateOf(true)
        private set
    var words by mutableStateOf<String?>(null)
        private set
    private var resume: Pc? = null

    fun change(p: Prefs) {
        prefs = p
        store.prefs = p
    }

    fun say(t: String) = Toast.makeText(getApplication(), t, Toast.LENGTH_LONG).show()

    /** The PC's text, marked as private so that Android doesn't show it. */
    private fun copied(t: String) {
        val c = ClipData.newPlainText("From the PC", t)
        val extra = if (Build.VERSION.SDK_INT >= 33) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE"
        c.description.extras = PersistableBundle().apply { putBoolean(extra, true) }
        clipboard().setPrimaryClip(c)
        say("The PC's text is on this phone's clipboard")
    }
    private fun clipboard() = getApplication<Application>().getSystemService(ClipboardManager::class.java)

    fun sendClipboard() {
        val t = clipboard().primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(getApplication())?.toString()
        when {
            t.isNullOrEmpty() -> say("There's no text on this phone's clipboard")
            t.toByteArray().size > org.catetech.phosphor.receiver.net.Wire.MAX_CLIP -> say("This text is too long")
            else -> session?.say(Msg.ClipSet(t))
        }
    }

    fun open(pc: Pc) {
        session?.end()
        session = Session(pc, ::say, ::copied).also { it.start(Store::identity, prefs) }
    }
    fun close() {
        session?.end()
        session = null
        resume = null
    }

    fun remove(pc: Pc) {
        pcs = pcs - pc
        store.pcs = pcs
    }

    fun pairByCode(text: String) {
        val l = PairLink.read(text)
        if (l == null) problem = "This isn't a pairing code from Phosphor Remote."
        else pair(l.address, l.port, l.code, l.key, l.name)
    }
    fun pairByHand(address: String, typed: String) {
        val (h, port) = Tailnet.split(address)
        val code = org.catetech.phosphor.receiver.net.Pair.tidy(typed)
        if (h.isEmpty() || code == null) problem = "Type the address, and the code's 16 letters and numbers."
        else pair(h, port, code, null, h)
    }

    private fun pair(host: String, port: Int, code: String, key: Fp?, name: String) {
        if (busy) return
        busy = true
        problem = null
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Connection.pair(Store.identity(), prefs.name, host, port, prefs.lan, code, key) } }
            busy = false
            r.onSuccess {
                val pc = Pc(it.hex, name, host, port)
                pcs = (pcs.filter { o -> o.key != pc.key } + pc).sortedBy { o -> o.name.lowercase() }
                store.pcs = pcs
                open(pc)
            }.onFailure { problem = it.message ?: "Pairing didn't work." }
        }
    }

    fun loadWords() {
        if (words == null) viewModelScope.launch { words = withContext(Dispatchers.Default) { runCatching { Words.of(Store.identity().fp) }.getOrElse { "can't be read (${it.message})" } } }
    }

    /** Nothing goes on behind the person's back: out of sight means disconnected. */
    fun visible(on: Boolean) {
        if (on) {
            viewModelScope.launch { tailscale = withContext(Dispatchers.IO) { Tailnet.isOn() } }
            resume?.let { resume = null; open(it) }
        } else session?.let {
            val pc = it.pc
            it.end()
            session = null
            resume = pc
        }
    }

    override fun onCleared() { session?.end() }
}

class MainActivity : ComponentActivity() {
    private val model: Model by viewModels()
    /** The hinge, when the phone stands half open like a small laptop; in pixels, top to bottom */
    private var fold by mutableStateOf<Pair<Int, Int>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        // The list of recent apps would otherwise keep a picture of the PC's screen.
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                WindowInfoTracker.getOrCreate(this@MainActivity).windowLayoutInfo(this@MainActivity).collect { i ->
                    val f = i.displayFeatures.filterIsInstance<FoldingFeature>()
                        .find { it.state == FoldingFeature.State.HALF_OPENED && it.orientation == FoldingFeature.Orientation.HORIZONTAL }
                    fold = f?.bounds?.let { it.top to it.bottom }
                }
            }
        }
        setContent { PhosphorTheme { App(model, fold, ::immersed) } }
    }

    /** While a PC is shown: no system bars (a swipe brings them), and the screen stays on. */
    private fun immersed(on: Boolean) {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (on) c.hide(WindowInsetsCompat.Type.systemBars()) else c.show(WindowInsetsCompat.Type.systemBars())
        val keep = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        if (on) window.addFlags(keep) else window.clearFlags(keep)
        val secure = WindowManager.LayoutParams.FLAG_SECURE
        if (on && model.prefs.secret) window.addFlags(secure) else window.clearFlags(secure)
    }

    override fun onStart() { super.onStart(); model.visible(true) }
    override fun onStop() {
        if (!isChangingConfigurations) model.visible(false)
        super.onStop()
    }
}
