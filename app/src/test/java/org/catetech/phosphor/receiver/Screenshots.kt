// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver

import android.graphics.BitmapFactory
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.catetech.phosphor.receiver.data.Pc
import org.catetech.phosphor.receiver.data.Prefs
import org.catetech.phosphor.receiver.net.Screen
import org.catetech.phosphor.receiver.ui.AddScreen
import org.catetech.phosphor.receiver.ui.HomeScreen
import org.catetech.phosphor.receiver.ui.PhosphorTheme
import org.catetech.phosphor.receiver.ui.RemoteScreen
import org.catetech.phosphor.receiver.ui.SettingsScreen
import org.catetech.phosphor.receiver.ui.Zoom
import org.junit.Rule
import org.junit.Test

/** The README's pictures: the real screens, drawn on a computer in the sizes of a Pixel 10 Pro
 *  Fold. The PC's picture is one that Phosphor Remote really sent, from a test PC.
 *  scripts/screenshots.sh writes them to docs/screenshots. */
class Screenshots {
    private companion object {
        val inside = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 2076, screenHeight = 2152, xdpi = 373, ydpi = 373, density = Density.create(390), softButtons = false)
        val outside = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1080, screenHeight = 2364, xdpi = 408, ydpi = 408, density = Density.create(420), softButtons = false)
        val sideways = outside.copy(screenWidth = 2364, screenHeight = 1080, orientation = ScreenOrientation.LANDSCAPE)
    }

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = inside, theme = "android:Theme.Material.NoActionBar", showSystemUi = false)

    private val pc = Pc("AB".repeat(32), "workstation", "100.101.102.103", 8769)
    private fun session(p: Phase = Phase.Live) = Session(pc).apply {
        phase = p; screens = listOf(Screen(1600, 900)); real = 1600f; shown = true; x = 1010f; y = 268f
    }

    private fun shot(d: DeviceConfig, name: String, content: @Composable () -> Unit) {
        paparazzi.unsafeUpdateConfig(d)
        paparazzi.snapshot(name) {
            val back = object : OnBackPressedDispatcherOwner, LifecycleOwner {
                override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
                override val onBackPressedDispatcher = OnBackPressedDispatcher {}
            }
            CompositionLocalProvider(LocalInspectionMode provides true, LocalOnBackPressedDispatcherOwner provides back) { PhosphorTheme(content) }
        }
    }

    private val desktop by lazy { javaClass.getResourceAsStream("/desktop.png")!!.use { BitmapFactory.decodeStream(it) }.asImageBitmap() }

    @Composable
    private fun Remote(s: Session, prefs: Prefs = Prefs(name = "x"), fold: Pair<Int, Int>? = null, keys: Boolean = false) =
        RemoteScreen(s, prefs, fold, {}, {}, {}, {}, video = { Image(desktop, null, it, contentScale = ContentScale.FillBounds) }, startWithKeys = keys)

    @Test fun open() = shot(inside, "1-open") { Remote(session()) }
    @Test fun side() = shot(sideways, "2-sideways") { Remote(session()) }
    @Test fun half() = shot(inside.copy(screenWidth = 2152, screenHeight = 2076), "3-half-open") { Remote(session(), fold = 1038 to 1038) }
    @Test fun zoomed() = shot(inside, "4-zoomed") { Remote(session().apply { zoom = Zoom(2f).by(1f, 0.6f, 0.3f).follow(0.63f, 0.3f) }, keys = true) }
    @Test fun upright() = shot(outside, "5-upright") { Remote(session()) }
    @Test fun locked() = shot(inside, "6-locked") { Remote(session(Phase.Locked)) }
    @Test fun home() = shot(inside, "7-home") { HomeScreen(listOf(pc, pc.copy(key = "x", name = "laptop", host = "100.101.102.110")), true, {}, {}, {}, {}, {}) }
    @Test fun first() = shot(outside, "8-first") { HomeScreen(emptyList(), false, {}, {}, {}, {}, {}) }
    @Test fun add() = shot(outside, "9-add") { AddScreen(false, null, {}, { _, _ -> }, {}) }
    @Test fun settings() = shot(inside, "10-settings") { SettingsScreen(Prefs(name = "Pixel 10 Pro Fold"), "tomato-quilt-beaver-onion-button-leopard", {}, {}, {}) }
}
