// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver.ui

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.catetech.phosphor.receiver.data.Prefs
import org.catetech.phosphor.receiver.term.Shell
import org.catetech.phosphor.receiver.term.ShellPhase
import org.catetech.phosphor.receiver.term.TermView
import kotlin.math.roundToInt

/** The keys a phone's keyboard doesn't have, in the places Termux has them. A key is a word
 *  for a letter, or a key code. */
private class Extra(val label: String, val says: String, val code: Int = 0, val letter: Char? = null, val again: Boolean = false)

private val ROWS = listOf(
    listOf(
        Extra("ESC", "Escape", KeyEvent.KEYCODE_ESCAPE), Extra("/", "Slash", letter = '/'), Extra("-", "Minus", letter = '-'),
        Extra("HOME", "Home", KeyEvent.KEYCODE_MOVE_HOME), Extra("\u2191", "Up", KeyEvent.KEYCODE_DPAD_UP, again = true),
        Extra("END", "End", KeyEvent.KEYCODE_MOVE_END), Extra("PGUP", "Page up", KeyEvent.KEYCODE_PAGE_UP, again = true),
    ),
    listOf(
        Extra("TAB", "Tab", KeyEvent.KEYCODE_TAB), Extra("CTRL", "Control"), Extra("ALT", "Alt"),
        Extra("\u2190", "Left", KeyEvent.KEYCODE_DPAD_LEFT, again = true), Extra("\u2193", "Down", KeyEvent.KEYCODE_DPAD_DOWN, again = true),
        Extra("\u2192", "Right", KeyEvent.KEYCODE_DPAD_RIGHT, again = true), Extra("PGDN", "Page down", KeyEvent.KEYCODE_PAGE_DOWN, again = true),
    ),
)

@Composable
private fun ExtraKeys(ctrl: Boolean, alt: Boolean, onCtrl: () -> Unit, onAlt: () -> Unit, press: (Extra) -> Unit) {
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().background(Modern.bg).padding(horizontal = 4.dp, vertical = 3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (row in ROWS) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (k in row) {
                val held = (k.label == "CTRL" && ctrl) || (k.label == "ALT" && alt)
                val act by rememberUpdatedState { if (k.label == "CTRL") onCtrl() else if (k.label == "ALT") onAlt() else press(k) }
                val r = RoundedCornerShape(8.dp)
                Box(
                    Modifier.weight(1f).height(38.dp).clip(r).background(if (held) Modern.deep else Modern.face).border(1.dp, Modern.edge, r)
                        .semantics(mergeDescendants = true) {
                            contentDescription = if (held) "${k.says}, held for the next key" else k.says
                            role = Role.Button
                            onClick { act(); true }
                        }
                        .pointerInput(k.label) {
                            awaitEachGesture {
                                awaitFirstDown()
                                act()
                                // Arrows go on while they're held, like on a real keyboard.
                                val going = if (k.again) scope.launch {
                                    delay(420)
                                    while (true) {
                                        act()
                                        delay(55)
                                    }
                                } else null
                                waitForUpOrCancellation()
                                going?.cancel()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) { Text(k.label, color = if (held) Color.White else Modern.label, fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace) }
            }
        }
    }
}

@Composable
private fun Bar(i: Icon, label: String, f: () -> Unit) = Box(
    Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).semantics { contentDescription = label; role = Role.Button }.pointerInput(label) {
        awaitEachGesture {
            awaitFirstDown()
            if (waitForUpOrCancellation() != null) f()
        }
    },
    contentAlignment = Alignment.Center,
) { Draw(i, Modern.label) }

/** Everything the terminal holds, as text that a finger can select. */
@Composable
private fun TextOut(text: String, copy: (String) -> Unit, close: () -> Unit) = Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
    val down = rememberScrollState()
    LaunchedEffect(text) { down.scrollTo(down.maxValue) }
    Column(Modifier.fillMaxSize().background(Modern.panel).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Hold a word to select", color = Modern.dim, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(start = 8.dp))
            TextButton({ copy(text); close() }) { Text("Copy all", color = Modern.green) }
            TextButton(close) { Text("Close", color = Modern.label) }
        }
        SelectionContainer(Modifier.weight(1f).fillMaxWidth().verticalScroll(down).horizontalScroll(rememberScrollState()).padding(10.dp)) {
            Text(text.ifEmpty { "Nothing yet." }, color = Modern.text, fontSize = 12.sp, lineHeight = 16.sp, fontFamily = FontFamily.Monospace, softWrap = false)
        }
    }
}

/**
 * A terminal on a PC. The letters get all the room there is; the keys a phone lacks sit just
 * above its keyboard. On a foldable standing half open, the terminal is the upper half and the
 * keys the lower, like a small laptop.
 */
@Composable
fun TerminalScreen(
    shell: Shell, prefs: Prefs, fold: Pair<Int, Int>?, onPrefs: (Prefs) -> Unit, clipboard: () -> String?, copy: (String) -> Unit,
    say: (String) -> Unit, onAgain: () -> Unit, onClose: () -> Unit, keyboardAtStart: Boolean = true,
) {
    val density = LocalDensity.current
    var view by remember { mutableStateOf<TermView?>(null) }
    var ctrl by remember { mutableStateOf(false) }
    var alt by remember { mutableStateOf(false) }
    var textOut by remember { mutableStateOf<String?>(null) }
    var sure by remember { mutableStateOf(false) }
    var top by remember { mutableIntStateOf(0) }
    val pref by rememberUpdatedState(prefs)
    val px = with(density) { prefs.font.coerceIn(8, 28).sp.toPx() }.roundToInt()
    val phase = shell.phase
    val tmux = shell.pc.term?.tmux == true
    // Without tmux, leaving ends whatever runs in the terminal. Say so before it happens.
    fun leave() { if (!tmux && phase == ShellPhase.Live) sure = true else onClose() }
    BackHandler { leave() }

    Column(Modifier.fillMaxSize().background(Modern.panel).windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.ime)).onGloballyPositioned { top = it.positionInWindow().y.roundToInt() }) {
        Row(Modifier.fillMaxWidth().height(48.dp).background(Modern.bg).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Bar(Icon.BACK, "Back", ::leave)
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(shell.pc.name, color = Modern.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val under = shell.title.ifBlank { shell.pc.term?.let { "${it.user} \u00b7 ${if (it.tmux) "tmux keeps it running" else "ends with the connection"}" }.orEmpty() }
                Text(under, color = Modern.dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Bar(Icon.PASTE, "Paste this phone's clipboard") { clipboard()?.let(shell::paste) ?: say("There's no text on this phone's clipboard") }
            Bar(Icon.COPY, "Select and copy text") { textOut = shell.text() }
            Bar(Icon.KEYBOARD, "Keyboard") { view?.keyboard(true) }
        }
        // Half open like a laptop: the terminal ends at the hinge, the keys begin below it.
        val upper = fold?.let { (hingeTop, _) -> with(density) { (hingeTop - top).toDp() - 48.dp } }?.takeIf { it > 120.dp }
        Box(if (upper != null) Modifier.fillMaxWidth().height(upper) else Modifier.fillMaxWidth().weight(1f)) {
            AndroidView(
                factory = { ctx ->
                    TermView(ctx, shell, px).also { v ->
                        v.onUsed = { ctrl = false; alt = false }
                        v.onTextSize = { wanted ->
                            val sp = (wanted / with(density) { 1.sp.toPx() }).roundToInt().coerceIn(8, 28)
                            if (sp != pref.font) onPrefs(pref.copy(font = sp))
                        }
                        v.onLongPress = { textOut = shell.text() }
                        view = v
                        if (keyboardAtStart) v.post { v.keyboard(true) }
                    }
                },
                update = { v ->
                    v.textPx = px
                    v.ctrl = ctrl
                    v.alt = alt
                },
                modifier = Modifier.fillMaxSize().padding(horizontal = 3.dp),
            )
            when (phase) {
                ShellPhase.Connecting -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    CircularProgressIndicator(color = Modern.green, strokeWidth = 3.dp, modifier = Modifier.size(30.dp))
                    Text("Opening a terminal on ${shell.pc.name}\u2026", color = Modern.label, fontSize = 15.sp)
                }
                is ShellPhase.Ended -> Column(
                    Modifier.align(Alignment.Center).padding(20.dp).widthIn(max = 460.dp).clip(RoundedCornerShape(16.dp)).background(Modern.face).border(1.dp, Modern.edge, RoundedCornerShape(16.dp)).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(phase.text, color = Modern.text, fontSize = 15.sp)
                    if (tmux) Text("What ran in it goes on running on the PC, in tmux. Opening it again brings it back as it was.", color = Modern.dim, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onAgain, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Modern.deep, contentColor = Color.White)) { Text("Open again") }
                        TextButton(onClose) { Text("Close", color = Modern.label) }
                    }
                }
                ShellPhase.Live -> {}
            }
        }
        if (upper != null) Spacer(Modifier.height(with(density) { ((fold?.second ?: 0) - (fold?.first ?: 0)).coerceAtLeast(0).toDp() }))
        if (!tmux && phase == ShellPhase.Live) {
            Text(
                "tmux isn't on this PC, so what runs here ends when the connection does. On the PC, Phosphor Remote's setup installs it.",
                color = Modern.amber, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().background(Modern.bg).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        ExtraKeys(ctrl, alt, { ctrl = !ctrl }, { alt = !alt }) { k ->
            val v = view ?: return@ExtraKeys
            if (k.letter != null) v.letter(k.letter) else v.key(k.code, 0)
        }
    }
    textOut?.let { TextOut(it, copy) { textOut = null } }
    if (sure) Ask("Close this terminal?", "What's running in it ends with it. With tmux on the PC it would go on; Phosphor Remote's setup there installs it.", "Close it", { sure = false }) { sure = false; onClose() }
}
