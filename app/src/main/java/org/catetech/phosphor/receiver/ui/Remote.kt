// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.os.SystemClock
import android.text.InputType
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.catetech.phosphor.receiver.Phase
import org.catetech.phosphor.receiver.Session
import org.catetech.phosphor.receiver.data.Prefs
import org.catetech.phosphor.receiver.net.MouseButton
import org.catetech.phosphor.receiver.net.Msg
import org.catetech.phosphor.receiver.net.Quality
import kotlin.math.roundToInt

/** Where the phone's own text goes: straight to the PC. Nothing is kept or suggested. */
@SuppressLint("ViewConstructor")
class KeyCatcher(ctx: Context, private val s: Session) : View(ctx) {
    private val manager = ctx.getSystemService(InputMethodManager::class.java)

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }
    override fun onCheckIsTextEditor() = true
    override fun onCreateInputConnection(o: EditorInfo): InputConnection {
        o.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        o.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_ACTION_NONE
        return object : BaseInputConnection(this, false) {
            override fun setComposingText(t: CharSequence, p: Int): Boolean { s.typing.compose(t.toString()); return true }
            override fun commitText(t: CharSequence, p: Int): Boolean { s.typing.commit(t.toString()); return true }
            override fun finishComposingText(): Boolean { s.typing.finish(); return true }
            override fun deleteSurroundingText(b: Int, a: Int): Boolean { s.typing.delete(b, a); return true }
            override fun performEditorAction(a: Int): Boolean { s.typing.key(Syms.RETURN); return true }
            // Some keyboards delete and press Enter this way.
            override fun sendKeyEvent(e: KeyEvent): Boolean { if (e.action == KeyEvent.ACTION_DOWN) soft(e); return true }
        }
    }
    private fun soft(e: KeyEvent) {
        when (e.keyCode) {
            KeyEvent.KEYCODE_DEL -> s.typing.delete(1, 0)
            KeyEvent.KEYCODE_FORWARD_DEL -> s.typing.key(Syms.DELETE)
            KeyEvent.KEYCODE_ENTER -> s.typing.key(Syms.RETURN)
            else -> e.unicodeChar.takeIf { it > 0 }?.let { s.typing.commit(String(Character.toChars(it))) }
        }
    }

    /** A real keyboard: its keys' places go over as they are, Linux to Linux. */
    private fun hard(e: KeyEvent, down: Boolean): Boolean {
        if (e.keyCode in MINE) return false
        if (e.scanCode == 0) {
            // Not from a real keyboard; it only has meanings, no places.
            if (down) soft(e)
            return true
        }
        if (e.repeatCount == 0) s.say(Msg.Key(e.scanCode, down))
        return true
    }
    override fun onKeyDown(k: Int, e: KeyEvent) = hard(e, true) || super.onKeyDown(k, e)
    override fun onKeyUp(k: Int, e: KeyEvent) = hard(e, false) || super.onKeyUp(k, e)

    fun show(on: Boolean) {
        requestFocus()
        if (on) post { manager.showSoftInput(this, 0) } else manager.hideSoftInputFromWindow(windowToken, 0)
    }

    private companion object {
        val MINE = setOf(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_VOLUME_MUTE)
    }
}

/** The PC's picture. Keeps its surface through folding and turning. */
@Composable
fun Video(s: Session, modifier: Modifier) = AndroidView(
    factory = { ctx ->
        TextureView(ctx).apply {
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                private var mine: Surface? = null
                override fun onSurfaceTextureAvailable(t: SurfaceTexture, w: Int, h: Int) { mine = Surface(t).also(s::surface) }
                override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, w: Int, h: Int) {}
                override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean { s.surface(null); mine?.release(); return true }
                override fun onSurfaceTextureUpdated(t: SurfaceTexture) {}
            }
        }
    },
    modifier = modifier,
)

/**
 * A PC on the phone. The picture is never covered: the mouse buttons and the scroll arrows are
 * below it on an open foldable and beside it on a phone held sideways (Arrange.kt).
 */
@Composable
fun RemoteScreen(
    s: Session, prefs: Prefs, fold: Pair<Int, Int>?, onPrefs: (Prefs) -> Unit, onSendClipboard: () -> Unit,
    onAgain: () -> Unit, onClose: () -> Unit, video: @Composable (Modifier) -> Unit = { Video(s, it) },
    startWithKeys: Boolean = false,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    var typing by remember { mutableStateOf(startWithKeys) }
    var catcher by remember { mutableStateOf<KeyCatcher?>(null) }
    var top by remember { mutableIntStateOf(0) }
    val ime = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val pref by rememberUpdatedState(prefs)
    fun buzz() { if (pref.buzz) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
    BackHandler { if (typing) { typing = false; catcher?.show(false) } else onClose() }

    Box(Modifier.fillMaxSize().background(Modern.bg).windowInsetsPadding(WindowInsets.displayCutout.union(WindowInsets.ime).union(WindowInsets.navigationBars))
        .onGloballyPositioned { top = it.positionInWindow().y.roundToInt() }) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val hinge = with(density) { fold?.let { (it.first - top).toDp().value to (it.second - top).toDp().value } }
            val a = arrange(maxWidth.value, maxHeight.value, s.aspect, hinge.takeIf { ime == 0.dp }, typing, prefs.swap)

            Stage(s, a, prefs, video)
            a.pad?.let { Pad(it, s, prefs) }
            Tools(a, s, prefs, typing, onPrefs, onSendClipboard, onClose) { typing = !typing; catcher?.show(typing) }
            if (s.control) {
                Click(a.left, "Left click", MouseButton.LEFT, s, ::buzz)
                Click(a.right, "Right click", MouseButton.RIGHT, s, ::buzz)
                Arrow(a.up, Icon.UP, "Scroll up", -1, s, ::buzz)
                Arrow(a.down, Icon.DOWN, "Scroll down", 1, s, ::buzz)
                a.keys?.let { KeyRow(it, s, ::buzz) }
            }
            if (s.phase != Phase.Live) Waiting(a.stage, s.phase, onAgain, onClose)
        }
        if (!LocalInspection()) AndroidView(factory = { KeyCatcher(it, s).also { k -> catcher = k; k.post { k.requestFocus() } } }, modifier = Modifier.size(1.dp))
    }
}

@Composable
private fun LocalInspection() = androidx.compose.ui.platform.LocalInspectionMode.current

private fun Modifier.at(b: Box4) = offset(b.x.dp, b.y.dp).size(b.w.dp, b.h.dp)

@Composable
private fun Stage(s: Session, a: Places, prefs: Prefs, video: @Composable (Modifier) -> Unit) {
    val p = a.picture
    Box(Modifier.at(a.stage).background(Color.Black).clipToBounds().fingers(s, prefs, a, onPicture = true)) {
        Box(Modifier.offset((p.x - a.stage.x).dp, (p.y - a.stage.y).dp).size(p.w.dp, p.h.dp).clipToBounds()) {
            val z = s.zoom
            video(Modifier.fillMaxSize().graphicsLayer {
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = z.factor
                scaleY = z.factor
                translationX = -z.x * size.width * z.factor
                translationY = -z.y * size.height * z.factor
            })
            val shape = s.pointer
            if (s.phase == Phase.Live && s.shown) Canvas(Modifier.fillMaxSize()) {
                val x = (s.x / s.screen.w - z.x) * z.factor * size.width
                val y = (s.y / s.screen.h - z.y) * z.factor * size.height
                if (shape != null) {
                    // As large as on the PC, but never too small to find
                    val f = (size.width / s.real * z.factor).coerceAtLeast(0.55f * this.density / 1f)
                    drawImage(shape.image, dstOffset = IntOffset((x - shape.hotX * f).roundToInt(), (y - shape.hotY * f).roundToInt()),
                        dstSize = IntSize((shape.image.width * f).roundToInt().coerceAtLeast(1), (shape.image.height * f).roundToInt().coerceAtLeast(1)), filterQuality = FilterQuality.Medium)
                } else {
                    drawCircle(Color.Black, 5.dp.toPx(), Offset(x, y))
                    drawCircle(Color.White, 4.dp.toPx(), Offset(x, y))
                }
            }
        }
    }
}

@Composable
private fun Pad(b: Box4, s: Session, prefs: Prefs) {
    Box(Modifier.at(b).clip(RoundedCornerShape(14.dp)).background(Modern.panel).border(1.dp, Modern.edge, RoundedCornerShape(14.dp)).fingers(s, prefs, null, onPicture = false),
        contentAlignment = Alignment.Center) {
        if (b.h > 90) Text("Slide here or on the picture\nTwo fingers scroll or zoom", color = Modern.disabled, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}

/** Touches to the pad's logic. On the picture, a jump goes to the place under the finger. */
private fun Modifier.fingers(s: Session, prefs: Prefs, a: Places?, onPicture: Boolean) = pointerInput(s, prefs, a, onPicture) {
    val pad = TouchPad(object : TouchPad.Out {
        // Finger and pointer go the same way on the glass; zoomed in, the pointer gets finer.
        override fun moveBy(dx: Float, dy: Float) {
            val wide = a?.picture?.w ?: (size.width / density)
            val f = s.screen.w / (wide * s.zoom.factor)
            s.moveTo(s.x + dx * f, s.y + dy * f)
        }
        override fun moveTo(x: Float, y: Float) {
            val p = a?.picture ?: return
            val px = (x - (p.x - a.stage.x)) / p.w / s.zoom.factor + s.zoom.x
            val py = (y - (p.y - a.stage.y)) / p.h / s.zoom.factor + s.zoom.y
            s.moveTo(px * s.screen.w, py * s.screen.h)
        }
        override fun button(b: MouseButton, down: Boolean) { if (s.control) s.say(Msg.Button(b, down)) }
        override fun scroll(dx: Float, dy: Float) { if (s.control) s.say(Msg.Scroll(dx * 1.6f, dy * 1.6f)) }
        override fun scrollEnd() { if (s.control) s.say(Msg.Scroll(0f, 0f)) }
        override fun zoom(change: Float) { s.zoom = s.zoom.by(change, s.x / s.screen.w, s.y / s.screen.h) }
    }).apply {
        tapToClick = prefs.tapToClick
        jump = prefs.jump && onPicture
        speed = prefs.speed
    }
    try {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Main)
                val t = e.changes.maxOf { it.uptimeMillis }
                e.changes.filter { it.changedToDown() }.forEach { pad.down(it.id.value, it.position.x / density, it.position.y / density, t) }
                val m = e.changes.filter { it.pressed && it.previousPressed && it.position != it.previousPosition }
                if (m.isNotEmpty()) pad.move(m.map { Triple(it.id.value, it.position.x / density, it.position.y / density) }, t)
                e.changes.filter { it.changedToUp() }.forEach { pad.up(it.id.value, t) }
                e.changes.forEach { it.consume() }
            }
        }
    } finally {
        pad.cancel()
    }
}

/** Pressed while the finger is on it, so holding it and sliding with another finger drags. */
private fun Modifier.held(vararg key: Any?, change: (Boolean) -> Unit) = pointerInput(*key) {
    awaitEachGesture {
        awaitFirstDown().consume()
        change(true)
        try {
            do {
                val e = awaitPointerEvent()
                e.changes.forEach { it.consume() }
            } while (e.changes.any { it.pressed })
        } finally {
            change(false)
        }
    }
}

@Composable
private fun Click(b: Box4, label: String, which: MouseButton, s: Session, buzz: () -> Unit) {
    var down by remember { mutableStateOf(false) }
    val face by animateColorAsState(if (down) Modern.deep else Modern.face, label = "face")
    val r = RoundedCornerShape(16.dp)
    Box(
        Modifier.at(b).clip(r).background(face).border(1.dp, if (down) Modern.green else Modern.edge, r)
            .held(s) { down = it; if (it) buzz(); s.say(Msg.Button(which, it)) }
            .semantics { role = Role.Button; contentDescription = label; onClick { s.say(Msg.Button(which, true)); s.say(Msg.Button(which, false)); true } },
        contentAlignment = Alignment.Center,
    ) {
        Text(label.replace(" ", if (b.w < 110) "\n" else " "), color = if (down) Color.White else Modern.label, fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Arrow(b: Box4, icon: Icon, label: String, way: Int, s: Session, buzz: () -> Unit) {
    var down by remember { mutableStateOf(false) }
    LaunchedEffect(down) {
        if (!down) return@LaunchedEffect
        // The first step goes out with the touch itself: a quick tap is over before this starts.
        delay(350)
        var wait = 90L
        while (true) {
            s.say(Msg.Wheel(0, way))
            delay(wait)
            wait = (wait - 4).coerceAtLeast(35)
        }
    }
    val face by animateColorAsState(if (down) Modern.deep else Modern.face, label = "face")
    val r = RoundedCornerShape(14.dp)
    Box(
        Modifier.at(b).clip(r).background(face).border(1.dp, if (down) Modern.green else Modern.edge, r).held(s) { down = it; if (it) { buzz(); s.say(Msg.Wheel(0, way)) } }
            .semantics { role = Role.Button; contentDescription = label; onClick { s.say(Msg.Wheel(0, way)); true } },
        contentAlignment = Alignment.Center,
    ) { Draw(icon, if (down) Color.White else Modern.label, minOf(b.w, b.h, 40f).dp * 0.75f) }
}

@Composable
private fun Tool(icon: Icon, label: String, on: Boolean = false, click: () -> Unit) {
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(if (on) Modern.deep else Color.Transparent).clickable(onClick = click).semantics { contentDescription = label; role = Role.Button },
        contentAlignment = Alignment.Center) { Draw(icon, if (on) Color.White else Modern.label, 22.dp) }
}

@Composable
private fun Tools(a: Places, s: Session, prefs: Prefs, typing: Boolean, onPrefs: (Prefs) -> Unit, sendClip: () -> Unit, close: () -> Unit, type: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var lock by remember { mutableStateOf(false) }
    val wide = a.shape == Shape.BELOW
    val rest: @Composable () -> Unit = {
        if (s.control) Tool(Icon.KEYBOARD, "Keyboard", typing, type)
        Box {
            Tool(Icon.MORE, "More") { menu = true }
            DropdownMenu(menu, { menu = false }, containerColor = Modern.face) {
                @Composable fun item(t: String, color: Color = Modern.text, f: () -> Unit) = DropdownMenuItem({ Text(t, color = color, fontSize = 15.sp) }, { menu = false; f() })
                // On a phone held sideways there's only room for two buttons: the rest is in here.
                if (!wide) {
                    if (s.screens.size > 1) item("The next screen") { s.say(Msg.View((s.current + 1) % s.screens.size)) }
                    if (s.control && s.clipboard) {
                        item("Bring the PC's text here") { s.say(Msg.ClipGet) }
                        item("Send this phone's text") { sendClip() }
                    }
                }
                if (s.zoom.factor > 1.01f) item("Show the whole screen") { s.zoom = Zoom() }
                Quality.entries.forEach { q ->
                    val t = when (q) { Quality.SHARP -> "Sharp picture"; Quality.BALANCED -> "Balanced picture"; Quality.LIGHT -> "Light, for a slow line" }
                    item((if (prefs.quality == q) "\u2022 " else "   ") + t, if (prefs.quality == q) Modern.green else Modern.text) { onPrefs(prefs.copy(quality = q)); s.quality(q) }
                }
                item("Lock the PC\u2026", Modern.amber) { lock = true }
                item("Disconnect") { close() }
            }
        }
    }
    if (wide) Row(Modifier.at(a.tools).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Tool(Icon.CLOSE, "Disconnect", click = close)
        Text(s.name, color = Modern.label, fontSize = 15.sp, maxLines = 1, modifier = Modifier.weight(1f).padding(horizontal = 6.dp))
        if (s.zoom.factor > 1.01f) Tool(Icon.ZOOM, "Show the whole screen") { s.zoom = Zoom() }
        if (s.screens.size > 1) Tool(Icon.SCREENS, "The next screen") { s.say(Msg.View((s.current + 1) % s.screens.size)) }
        if (s.control && s.clipboard) {
            Tool(Icon.COPY, "Bring the PC's copied text here") { s.say(Msg.ClipGet) }
            Tool(Icon.PASTE, "Send this phone's copied text to the PC", click = sendClip)
        }
        rest()
    } else if (a.tools.w >= 92f) Row(Modifier.at(a.tools), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) { rest() }
    else Column(Modifier.at(a.tools), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) { rest() }
    if (lock) Ask("Lock the PC?", "The picture stops, and you can't unlock it from here. Somebody has to do that at the PC.", "Lock it", { lock = false }) { lock = false; s.say(Msg.Lock) }
}

@Composable
private fun KeyRow(b: Box4, s: Session, buzz: () -> Unit) {
    var held by remember { mutableStateOf(emptySet<Int>()) }
    // Typing on the phone's keyboard lets go of Ctrl too.
    LaunchedEffect(s) { while (true) { delay(150); held = s.typing.held } }
    Row(Modifier.at(b).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        @Composable fun cap(t: String, on: Boolean = false, f: () -> Unit) = Box(
            Modifier.height(38.dp).widthIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(if (on) Modern.deep else Modern.face).border(1.dp, if (on) Modern.green else Modern.edge, RoundedCornerShape(10.dp))
                .clickable { buzz(); f(); held = s.typing.held }.padding(horizontal = 10.dp), contentAlignment = Alignment.Center,
        ) { Text(t, color = if (on) Color.White else Modern.label, fontSize = 13.sp, maxLines = 1) }
        for ((t, m) in listOf("Ctrl" to Syms.CTRL, "Alt" to Syms.ALT, "Super" to Syms.SUPER, "Shift" to Syms.SHIFT)) cap(t, m in held) { s.typing.toggle(m) }
        for ((t, k) in listOf("Esc" to Syms.ESCAPE, "Tab" to Syms.TAB, "\u2190" to Syms.LEFT, "\u2193" to Syms.DOWN, "\u2191" to Syms.UP, "\u2192" to Syms.RIGHT, "Del" to Syms.DELETE,
            "Home" to Syms.HOME, "End" to Syms.END, "PgUp" to Syms.PAGE_UP, "PgDn" to Syms.PAGE_DOWN)) cap(t) { s.typing.key(k) }
        for (n in 1..12) cap("F$n") { s.typing.key(Syms.F1 + n - 1) }
    }
}

@Composable
private fun Waiting(b: Box4, p: Phase, again: () -> Unit, close: () -> Unit) {
    val (title, text) = when (p) {
        Phase.Connecting, Phase.Live -> "Connecting\u2026" to ""
        Phase.Asking -> "Waiting for a yes" to "Somebody has to let you in at the PC."
        Phase.Locked -> "The PC is locked" to "It has to be unlocked there. Then the picture comes back by itself."
        is Phase.Stuck -> "There's no picture" to p.text
        is Phase.Ended -> "Not connected" to p.text
    }
    Column(Modifier.at(b).background(Color.Black.copy(alpha = 0.82f)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        if (p == Phase.Connecting || p == Phase.Asking) CircularProgressIndicator(color = Modern.green, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
        if (p == Phase.Locked) Draw(Icon.LOCK, Modern.amber, 40.dp)
        Text(title, color = Modern.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
        if (text.isNotEmpty()) Text(text, color = Modern.label, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp).widthIn(max = 460.dp))
        if (p is Phase.Ended) Row(Modifier.padding(top = 14.dp)) {
            TextButton(close) { Text("Back", color = Modern.label) }
            Button(again, colors = ButtonDefaults.buttonColors(containerColor = Modern.deep, contentColor = Color.White)) { Text("Connect again") }
        }
    }
}
