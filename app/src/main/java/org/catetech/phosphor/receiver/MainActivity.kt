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
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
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
import org.catetech.phosphor.receiver.term.KeyIdentity
import org.catetech.phosphor.receiver.term.Shell
import org.catetech.phosphor.receiver.term.ShellPhase
import org.catetech.phosphor.receiver.term.SshWire
import org.catetech.phosphor.receiver.ui.App
import org.catetech.phosphor.receiver.ui.PhosphorTheme
import org.catetech.phosphor.receiver.ui.Showing
import java.security.interfaces.ECPublicKey

class ReceiverApp : Application()

class Model(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    var pcs by mutableStateOf(store.pcs)
        private set
    var prefs by mutableStateOf(store.prefs)
        private set
    var session by mutableStateOf<Session?>(null)
        private set
    var shell by mutableStateOf<Shell?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)
    /** Good news on the first page: what pairing brought. */
    var notice by mutableStateOf<String?>(null)
    /** Goes up with every pairing, so that the pages can go back to the first one. */
    var pairedCount by mutableStateOf(0)
        private set
    var tailscale by mutableStateOf(true)
        private set
    var words by mutableStateOf<String?>(null)
        private set
    /** Nothing of a PC is shown until this phone's unlock was given. */
    var covered by mutableStateOf(false)
    private var resume: Pc? = null
    private var resumeShell: Pc? = null
    /** When this phone's unlock was last given here; below 0: not since the app started */
    private var unlockedAt = -1L

    fun unlocked() { unlockedAt = SystemClock.elapsedRealtime() }
    /** Was the unlock given lately enough? A few seconds always count, or "every time" would
     *  ask again for the very thing it was just given for. */
    fun fresh(): Boolean {
        val since = SystemClock.elapsedRealtime() - unlockedAt
        return unlockedAt >= 0 && since < maxOf(prefs.lock * 60_000L, 15_000L)
    }
    /** Something of a PC is open or about to come back. */
    fun hasOpen() = resume != null || resumeShell != null || shell != null || session != null
    fun leaveAll() {
        close()
        closeTerminal()
    }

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

    fun clipboardText(): String? =
        clipboard().primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(getApplication())?.toString()?.takeIf { it.isNotEmpty() }

    /** Text the person picked out of a terminal, or an address. Marked private like the PC's. */
    fun copyOut(t: String) {
        val c = ClipData.newPlainText("From Phosphor Receiver", t)
        val extra = if (Build.VERSION.SDK_INT >= 33) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE"
        c.description.extras = PersistableBundle().apply { putBoolean(extra, true) }
        clipboard().setPrimaryClip(c)
        // Android 13 and later say so themselves.
        if (Build.VERSION.SDK_INT < 33) say("Copied")
    }

    private fun bell() {
        if (!prefs.buzz) return
        runCatching { getApplication<Application>().getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createOneShot(25, VibrationEffect.DEFAULT_AMPLITUDE)) }
    }

    fun sendClipboard() {
        val t = clipboardText()
        when {
            t.isNullOrEmpty() -> say("There's no text on this phone's clipboard")
            t.toByteArray().size > org.catetech.phosphor.receiver.net.Wire.MAX_CLIP -> say("This text is too long")
            else -> session?.say(Msg.ClipSet(t))
        }
    }

    fun open(pc: Pc) {
        closeTerminal()
        session?.end()
        session = Session(pc, ::say, ::copied).also { it.start(Store::identity, prefs) }
    }
    fun close() {
        session?.end()
        session = null
        resume = null
    }

    /** A terminal on the PC, over SSH, with this phone's own key. */
    fun terminal(pc: Pc) {
        close()
        shell?.end()
        shell = Shell(pc, prefs, ::copied, ::bell).also { s ->
            s.start { Store.sshKey().let { KeyIdentity(it.private, it.public as ECPublicKey) } }
        }
    }
    fun closeTerminal() {
        shell?.end()
        shell = null
        resumeShell = null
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
    /** The link that "phosphor-remote pair" prints, copied from a terminal. */
    fun pairByClipboard() {
        val l = clipboardText()?.lineSequence()?.map { it.trim() }?.firstNotNullOfOrNull(PairLink::read)
        if (l == null) problem = "There's no pairing link on this phone's clipboard. On the PC, phosphor-remote pair prints one: a line that starts with phosphor+remote://"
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
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    // This phone's key for terminals goes along. Without one (a key store that
                    // fails), the screen is still paired.
                    val ssh = runCatching { SshWire.line(Store.sshKey().public as ECPublicKey) }.getOrNull()
                    Connection.pair(Store.identity(), prefs.name, host, port, prefs.lan, code, key, ssh)
                }
            }
            busy = false
            r.onSuccess {
                val pc = Pc(it.pc.hex, it.name ?: name, host, port, it.term)
                pcs = (pcs.filter { o -> o.key != pc.key } + pc).sortedBy { o -> o.name.lowercase() }
                store.pcs = pcs
                notice = when {
                    it.term != null -> "${pc.name} is paired. Its terminal and its screen are ready."
                    it.termNo != null -> "${pc.name} is paired, for its screen. No terminal: ${it.termNo}"
                    else -> "${pc.name} is paired, for its screen."
                }
                problem = null
                pairedCount++
            }.onFailure { problem = it.message ?: "Pairing didn't work." }
        }
    }

    fun loadWords() {
        if (words == null) viewModelScope.launch { words = withContext(Dispatchers.Default) { runCatching { Words.of(Store.identity().fp) }.getOrElse { "can't be read (${it.message})" } } }
    }

    /** Nothing goes on behind the person's back: out of sight means disconnected. A terminal
     *  comes back as it was, because tmux keeps it on the PC. Without tmux there, hanging up
     *  would end what runs in it, so that one stays for as long as Android lets it. */
    fun visible(on: Boolean) {
        if (on) {
            viewModelScope.launch { tailscale = withContext(Dispatchers.IO) { Tailnet.isOn() } }
            resume?.let { resume = null; open(it) }
            resumeShell?.let { resumeShell = null; terminal(it) }
        } else {
            session?.let {
                val pc = it.pc
                it.end()
                session = null
                resume = pc
            }
            shell?.let {
                if (it.pc.term?.tmux == true && it.phase !is ShellPhase.Ended) {
                    val pc = it.pc
                    it.end()
                    shell = null
                    resumeShell = pc
                }
            }
        }
    }

    override fun onCleared() {
        session?.end()
        shell?.end()
    }
}

class MainActivity : FragmentActivity() {
    private val model: Model by viewModels()
    /** The hinge, when the phone stands half open like a small laptop; in pixels, top to bottom */
    private var fold by mutableStateOf<Pair<Int, Int>?>(null)
    private var asking = false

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
        setContent { PhosphorTheme { App(model, fold, ::showing) { why, then -> unlock(why, then) {} } } }
    }

    /** A PC's screen: no system bars (a swipe brings them), and the screen stays on.
     *  A terminal keeps the bars, and the phone may dim as it always does: tmux keeps the
     *  terminal, and it's back when the phone is. */
    private fun showing(what: Showing) {
        val on = what == Showing.SCREEN
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (on) c.hide(WindowInsetsCompat.Type.systemBars()) else c.show(WindowInsetsCompat.Type.systemBars())
        val keep = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        if (on) window.addFlags(keep) else window.clearFlags(keep)
        val secure = WindowManager.LayoutParams.FLAG_SECURE
        if (what != Showing.PAGES && model.prefs.secret) window.addFlags(secure) else window.clearFlags(secure)
    }

    /** This phone's own unlock (fingerprint, face or PIN) before a PC is opened, unless it was
     *  given a moment ago or switched off in Settings. A phone without a screen lock can't be
     *  asked; Settings says what that means. */
    private fun unlock(why: String, then: () -> Unit, cancelled: () -> Unit) {
        val kinds = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
        val can = BiometricManager.from(this).canAuthenticate(kinds) == BiometricManager.BIOMETRIC_SUCCESS
        if (model.prefs.lock < 0 || !can || model.fresh()) return then()
        if (asking) return
        asking = true
        val heard = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                asking = false
                model.unlocked()
                then()
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                asking = false
                cancelled()
            }
        }
        val ask = BiometricPrompt.PromptInfo.Builder().setTitle("Phosphor Receiver").setSubtitle(why).setAllowedAuthenticators(kinds).setConfirmationRequired(false).build()
        runCatching { BiometricPrompt(this, ContextCompat.getMainExecutor(this), heard).authenticate(ask) }.onFailure {
            asking = false
            cancelled()
        }
    }

    override fun onResume() {
        super.onResume()
        // Coming back to a PC that was open: the unlock first, if it's due. Until then
        // nothing of the PC is on the screen.
        if (model.covered || (model.hasOpen() && !model.fresh() && model.prefs.lock >= 0)) {
            model.covered = true
            unlock("Go back to your PC", then = { model.covered = false; model.visible(true) }, cancelled = { model.leaveAll(); model.covered = false; model.visible(true) })
        } else model.visible(true)
    }

    override fun onStop() {
        if (!isChangingConfigurations) model.visible(false)
        super.onStop()
    }
}
