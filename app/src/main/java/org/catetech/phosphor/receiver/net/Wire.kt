// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver.net

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonClassDiscriminator
import kotlinx.serialization.modules.SerializersModule
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException

/** What the two sides say to each other: docs/PROTOCOL.md in phosphor-remote, and its
 *  src/wire.rs. A length (u32, big-endian), a byte for the kind, the content. */
object Wire {
    const val VERSION = 1
    const val PORT = 8769
    const val CONTROL = 1
    const val VIDEO = 2
    const val POINTER = 3
    private const val MAX = 16 shl 20
    const val MAX_CLIP = 256 * 1024

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        // something newer than this version: ignored, so 0.1 can talk to 0.2
        serializersModule = SerializersModule {
            polymorphicDefaultDeserializer(Msg::class) { Msg.Other.serializer() }
        }
    }

    fun pack(m: Msg): ByteArray {
        val b = json.encodeToString(Msg.serializer(), m).toByteArray()
        val n = b.size + 1
        return byteArrayOf((n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte(), CONTROL.toByte()) + b
    }

    class Packet(val kind: Int, val data: ByteArray)

    fun read(i: DataInputStream): Packet {
        val n = i.readInt()
        if (n < 1 || n > MAX) throw IOException("a message of an impossible size")
        val k = i.read()
        if (k < 0) throw EOFException()
        val b = ByteArray(n - 1)
        i.readFully(b)
        return Packet(k, b)
    }

    fun parse(b: ByteArray): Msg = try {
        json.decodeFromString(Msg.serializer(), String(b, Charsets.UTF_8))
    } catch (e: IllegalArgumentException) {
        throw IOException("the PC said something that makes no sense", e)
    }
}

@Serializable enum class Codec { @SerialName("h264") H264, @SerialName("vp8") VP8 }
@Serializable enum class MouseButton { @SerialName("left") LEFT, @SerialName("right") RIGHT, @SerialName("middle") MIDDLE }
@Serializable enum class Quality { @SerialName("sharp") SHARP, @SerialName("balanced") BALANCED, @SerialName("light") LIGHT }
@Serializable enum class Now {
    @SerialName("asking") ASKING, @SerialName("starting") STARTING, @SerialName("live") LIVE,
    @SerialName("locked") LOCKED, @SerialName("stuck") STUCK,
}
@Serializable enum class Why(val text: String) {
    @SerialName("unknown") UNKNOWN("The PC doesn't know this phone any more. Pair them again."),
    @SerialName("code") CODE("The code is wrong, used or too old. Show a new one on the PC."),
    @SerialName("busy") BUSY("Another device is connected to this PC."),
    @SerialName("denied") DENIED("Nobody said yes at the PC."),
    @SerialName("version") VERSION("Phosphor Remote on the PC and this app don't understand each other. Update both."),
    @SerialName("stopped") STOPPED("The PC's screen isn't shared right now. On the PC, open Phosphor Remote and switch on \u201cShare this PC's screen\u201d. A terminal works without it."),
}
@Serializable data class Screen(val w: Int, val h: Int)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("t")
sealed class Msg {
    // from the phone
    @Serializable @SerialName("hello")
    data class Hello(val v: Int, val name: String, val codecs: List<Codec>, val max: List<Int>,
                     val quality: Quality, val proof: String? = null,
                     /** Only when pairing: this phone's public SSH key, to get a terminal too */
                     val ssh: String? = null) : Msg()
    @Serializable @SerialName("move") data class Move(val x: Float, val y: Float) : Msg()
    @Serializable @SerialName("button") data class Button(val b: MouseButton, val down: Boolean) : Msg()
    @Serializable @SerialName("wheel") data class Wheel(val dx: Int, val dy: Int) : Msg()
    @Serializable @SerialName("scroll") data class Scroll(val dx: Float, val dy: Float) : Msg()
    @Serializable @SerialName("key") data class Key(val code: Int, val down: Boolean) : Msg()
    @Serializable @SerialName("sym") data class Sym(val sym: Int, val down: Boolean) : Msg()
    @Serializable @SerialName("text") data class Text(val s: String) : Msg()
    @Serializable @SerialName("ack") data class Ack(val pts: Long) : Msg()
    @Serializable @SerialName("view") data class View(val screen: Int) : Msg()
    @Serializable @SerialName("quality") data class SetQuality(val q: Quality) : Msg()
    @Serializable @SerialName("refresh") data object Refresh : Msg()
    @Serializable @SerialName("clip_get") data object ClipGet : Msg()
    @Serializable @SerialName("clip_set") data class ClipSet(val s: String) : Msg()
    @Serializable @SerialName("lock") data object Lock : Msg()

    // from the PC
    @Serializable @SerialName("paired")
    data class Paired(val proof: String, val name: String? = null, val term: org.catetech.phosphor.receiver.data.TermInfo? = null,
                      /** It asked for a terminal and doesn't get one: why, for the person */
                      @SerialName("term_no") val termNo: String? = null) : Msg()
    @Serializable @SerialName("welcome")
    data class Welcome(val v: Int, val name: String, val control: Boolean, val clipboard: Boolean) : Msg()
    @Serializable @SerialName("no") data class No(val why: Why) : Msg()
    @Serializable @SerialName("state") data class State(val now: Now, val text: String = "") : Msg()
    @Serializable @SerialName("screens") data class Screens(val list: List<Screen>, val current: Int) : Msg()
    @Serializable @SerialName("video") data class Video(val codec: Codec, val w: Int, val h: Int, val sw: Int, val sh: Int) : Msg()
    @Serializable @SerialName("cursor") data class Cursor(val x: Int, val y: Int, val shown: Boolean) : Msg()
    @Serializable @SerialName("clip") data class Clip(val s: String) : Msg()
    @Serializable @SerialName("notice") data class Notice(val text: String) : Msg()

    // both ways
    @Serializable @SerialName("ping") data object Ping : Msg()
    @Serializable @SerialName("pong") data object Pong : Msg()
    @Serializable @SerialName("bye") data object Bye : Msg()
    @Serializable @SerialName("_other") data object Other : Msg()
}

/** A sentence from the PC: no tricks with writing direction, not endless. */
fun plain(s: String, most: Int = 300): String = s.map { if (it.isWhitespace()) ' ' else it }
    .filter { !it.isISOControl() && it !in '\u200b'..'\u200f' && it !in '\u202a'..'\u202e' && it !in '\u2060'..'\u2069' && it != '\ufeff' }
    .joinToString("").take(most).trim()

/** A name from the PC: one line, no tricks with writing direction, not endless. */
fun tame(s: String): String = s.map { if (it.isWhitespace()) ' ' else it }
    .filter { !it.isISOControl() && it !in '\u200b'..'\u200f' && it !in '\u202a'..'\u202e' && it !in '\u2060'..'\u2069' && it != '\ufeff' }
    .joinToString("").take(40).trim().ifEmpty { "A PC without a name" }
