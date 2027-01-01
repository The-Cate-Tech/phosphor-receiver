// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import org.catetech.phosphor.receiver.BuildConfig
import org.catetech.phosphor.receiver.Model
import org.catetech.phosphor.receiver.data.Pc
import org.catetech.phosphor.receiver.data.Prefs
import kotlin.math.roundToInt

const val HOME_PAGE = "https://github.com/The-Cate-Tech/phosphor-receiver"
const val REMOTE_PAGE = "https://github.com/The-Cate-Tech/phosphor-remote"

@Composable
fun App(m: Model, fold: Pair<Int, Int>?, immersed: (Boolean) -> Unit) {
    var page by rememberSaveable { mutableStateOf("home") }
    val s = m.session
    LaunchedEffect(s != null, m.prefs.secret) { immersed(s != null) }
    if (s != null) {
        androidx.compose.runtime.key(s) { RemoteScreen(s, m.prefs, fold, m::change, m::sendClipboard, onAgain = { m.open(s.pc) }, onClose = m::close) }
        return
    }
    val scan = rememberLauncherForActivityResult(ScanContract()) { r -> r.contents?.let(m::pairByCode) }
    val ctx = LocalContext.current
    when (page) {
        "settings" -> { BackHandler { page = "home" }; SettingsScreen(m.prefs, m.words, m::loadWords, m::change) { page = "home" } }
        "add" -> {
            BackHandler { page = "home"; m.problem = null }
            AddScreen(m.busy, m.problem, onScan = {
                scan.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt("The code is on the PC, under \u201cPair a device\u201d").setBeepEnabled(false).setOrientationLocked(false))
            }, onType = m::pairByHand) { page = "home"; m.problem = null }
        }
        else -> HomeScreen(m.pcs, m.tailscale, onOpen = m::open, onRemove = m::remove, onAdd = { page = "add" }, onSettings = { page = "settings" }, onTailscale = { tailscale(ctx) })
    }
}

private fun tailscale(ctx: Context) {
    val i = ctx.packageManager.getLaunchIntentForPackage("com.tailscale.ipn") ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://tailscale.com/download/android"))
    runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
private fun Page(title: String, back: (() -> Unit)?, end: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Modern.bg).safeDrawingPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max = 720.dp).fillMaxWidth().height(60.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (back != null) Press(Icon.BACK, "Back", back)
            Text(title, color = Modern.text, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
            end()
        }
        Column(Modifier.weight(1f).widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        Text("Phosphor Receiver ${BuildConfig.VERSION_NAME} \u00b7 By Dennis Godowsky, a.k.a. Cate-Tech", color = Modern.dim, fontSize = 11.sp, modifier = Modifier.padding(8.dp))
    }
}

@Composable
private fun Press(i: Icon, label: String, f: () -> Unit) = Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = f).semantics { contentDescription = label; role = Role.Button }, contentAlignment = Alignment.Center) { Draw(i, Modern.label) }

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val r = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(r).background(Modern.face).border(1.dp, Modern.edge, r).then(modifier).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
private fun Green(t: String, enabled: Boolean = true, f: () -> Unit) = Button(f, enabled = enabled, shape = RoundedCornerShape(12.dp),
    colors = ButtonDefaults.buttonColors(containerColor = Modern.deep, contentColor = Color.White, disabledContainerColor = Modern.edge, disabledContentColor = Modern.dim)) { Text(t) }

@Composable
fun Ask(title: String, text: String, yes: String, no: () -> Unit, done: () -> Unit) = AlertDialog(
    onDismissRequest = no, containerColor = Modern.face, titleContentColor = Modern.text, textContentColor = Modern.label,
    title = { Text(title) }, text = { Text(text, fontSize = 15.sp) },
    confirmButton = { TextButton(done) { Text(yes, color = Modern.amber) } }, dismissButton = { TextButton(no) { Text("Cancel", color = Modern.label) } },
)

@Composable
fun HomeScreen(pcs: List<Pc>, tailscale: Boolean, onOpen: (Pc) -> Unit, onRemove: (Pc) -> Unit, onAdd: () -> Unit, onSettings: () -> Unit, onTailscale: () -> Unit) {
    var out by remember { mutableStateOf<Pc?>(null) }
    Page("Phosphor Receiver", null, end = { Press(Icon.GEAR, "Settings", onSettings) }) {
        if (!tailscale) Card {
            Text("Tailscale is off on this phone", color = Modern.amber, fontWeight = FontWeight.SemiBold)
            Text("Your PCs are reached through it.", color = Modern.label, fontSize = 14.sp)
            OutlinedButton(onTailscale, shape = RoundedCornerShape(12.dp)) { Text("Open Tailscale", color = Modern.text) }
        }
        pcs.forEach { pc ->
            Card(Modifier.clickable { onOpen(pc) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Draw(Icon.PC, Modern.green, 30.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(pc.name, color = Modern.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                        Text(pc.host, color = Modern.dim, fontSize = 13.sp)
                    }
                    Press(Icon.CLOSE, "Remove ${pc.name}") { out = pc }
                }
            }
        }
        if (pcs.isEmpty()) Card {
            Text("See and control your PC from here", color = Modern.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text("1. On the PC, install Phosphor Remote and switch sharing on.\n2. Put Tailscale on both, with the same account.\n3. Press \u201cPair a device\u201d there, and \u201cAdd a PC\u201d here.", color = Modern.label, fontSize = 15.sp, lineHeight = 23.sp)
        }
        Green(if (pcs.isEmpty()) "Add a PC" else "Add another PC", f = onAdd)
    }
    out?.let { pc -> Ask("Remove ${pc.name}?", "You need a new code to add it again. To keep this phone out for good, also remove it in Phosphor Remote on the PC.", "Remove", { out = null }) { onRemove(pc); out = null } }
}

@Composable
fun AddScreen(busy: Boolean, problem: String?, onScan: () -> Unit, onType: (String, String) -> Unit, onBack: () -> Unit) {
    var address by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    Page("Add a PC", onBack) {
        problem?.let { Card { Text(it, color = Modern.amber, fontSize = 15.sp) } }
        Card {
            Text("On the PC, in Phosphor Remote, press \u201cPair a device\u201d. Then:", color = Modern.label, fontSize = 15.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Green("Scan the code", !busy, onScan)
                if (busy) CircularProgressIndicator(color = Modern.green, strokeWidth = 3.dp, modifier = Modifier.padding(start = 16.dp).size(26.dp))
            }
        }
        Card {
            Text("Or type it", color = Modern.text, fontWeight = FontWeight.Medium)
            OutlinedTextField(address, { address = it }, label = { Text("Address") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri))
            OutlinedTextField(code, { code = it }, label = { Text("Code") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
                textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, color = Modern.text))
            Green("Pair", !busy) { onType(address, code) }
        }
        Text("Only add a PC that's yours, or whose owner asked you to.", color = Modern.dim, fontSize = 13.sp)
    }
}

@Composable
private fun Choice(title: String, text: String, on: Boolean, f: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().clickable(role = Role.Switch) { f(!on) }, verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) {
        Text(title, color = Modern.text, fontSize = 16.sp)
        Text(text, color = Modern.dim, fontSize = 13.sp)
    }
    Switch(on, f, colors = SwitchDefaults.colors(checkedTrackColor = Modern.deep, checkedThumbColor = Color.White, uncheckedTrackColor = Modern.input, uncheckedBorderColor = Modern.edge, uncheckedThumbColor = Modern.dim))
}

@Composable
fun SettingsScreen(p: Prefs, words: String?, loadWords: () -> Unit, change: (Prefs) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    var licences by remember { mutableStateOf(false) }
    var lan by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { loadWords() }
    Page("Settings", back) {
        Card {
            Text("Touch", color = Modern.green, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Choice("Tap to click", "A tap is a left click, a tap with two fingers a right click. Off: only the buttons click.", p.tapToClick) { change(p.copy(tapToClick = it)) }
            Choice("Pointer jumps to the finger", "Off: it moves like on a laptop's trackpad.", p.jump) { change(p.copy(jump = it)) }
            Column {
                Text("Pointer speed: ${(p.speed * 100).roundToInt()}%", color = Modern.text, fontSize = 16.sp)
                Slider(p.speed, { change(p.copy(speed = (it * 10).roundToInt() / 10f)) }, valueRange = 0.6f..3f, colors = SliderDefaults.colors(thumbColor = Modern.green, activeTrackColor = Modern.green, inactiveTrackColor = Modern.edge))
            }
            Choice("Left-handed", "Swaps the left and right buttons, and the sides on a phone held sideways.", p.swap) { change(p.copy(swap = it)) }
            Choice("Vibrate", "A short tick when a button is pressed.", p.buzz) { change(p.copy(buzz = it)) }
        }
        Card {
            Text("Privacy", color = Modern.green, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Choice("Block screenshots", "Also hides the PC's screen from screen recording on this phone.", p.secret) { change(p.copy(secret = it)) }
            Choice("Also on my home network", "For a PC that isn't on Tailscale. It has to allow that too.", p.lan) { if (it) lan = true else change(p.copy(lan = false)) }
        }
        Card {
            Text("This phone", color = Modern.green, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(p.name, { change(p.copy(name = it.take(40))) }, label = { Text("What PCs call it") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("Its key, as six words. Phosphor Remote shows the same ones for this phone:", color = Modern.dim, fontSize = 13.sp)
            Text(words ?: "\u2026", color = Modern.text, fontSize = 15.sp, fontFamily = FontFamily.Monospace)
        }
        Card {
            Text("About", color = Modern.green, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("Free software, GPL-3.0-or-later. No account, no telemetry. It talks to the PCs you pair it with, and to nothing else.", color = Modern.label, fontSize = 14.sp)
            fun open(u: String) { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton({ open(HOME_PAGE) }) { Text("Source and updates", color = Modern.green) }
                TextButton({ licences = true }) { Text("Licences", color = Modern.green) }
            }
        }
    }
    if (licences) LicencesScreen { licences = false }
    if (lan) Ask("Use the home network too?", "Then this app also connects to private addresses like 192.168.1.20. Every connection is still encrypted, and the PC still has to show the key you paired with.", "Allow it", { lan = false }) { lan = false; change(p.copy(lan = true)) }
}
