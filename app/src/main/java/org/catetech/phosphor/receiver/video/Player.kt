// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver.video

import android.media.MediaCodec
import android.media.MediaCodecInfo.CodecCapabilities.FEATURE_LowLatency
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import org.catetech.phosphor.receiver.net.Codec
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/** Turns the PC's video into pictures on a surface, with the phone's own decoder. Shows each
 *  picture the moment it's ready. All of MediaCodec happens on one thread. */
class Player(private val shown: (Long) -> Unit, private val needFresh: () -> Unit, private val failed: (String) -> Unit) {
    private val thread = HandlerThread("player").apply { start() }
    private val h = Handler(thread.looper)
    private class Piece(val key: Boolean, val pts: Long, val data: ByteArray)

    // all of these only on [thread]
    private var surface: Surface? = null
    private var kind: Triple<Codec, Int, Int>? = null
    private var codec: MediaCodec? = null
    private val free = ArrayDeque<Int>()
    private val waiting = ArrayDeque<Piece>()
    private var clean = false
    private var asked = 0L
    private var failures = 0
    /** Pictures that may wait here; when it's used up, the line to the PC waits too. */
    private val room = Semaphore(12)

    fun surface(s: Surface?) {
        h.post {
            surface = s
            open()
        }
    }

    fun format(c: Codec, w: Int, height: Int) {
        h.post {
            kind = Triple(c, w, height)
            open()
        }
    }

    fun picture(key: Boolean, pts: Long, data: ByteArray) {
        room.tryAcquire(2, TimeUnit.SECONDS)
        h.post {
            when {
                // Not watched, or its beginning is missing. The PC still has to hear that it's
                // done, or it would wait.
                codec == null || (!clean && !key) -> {
                    room.release()
                    shown(pts)
                    if (codec != null) fresh()
                }
                else -> {
                    clean = true
                    waiting += Piece(key, pts, data)
                    feed()
                }
            }
        }
    }

    private fun fresh() {
        val now = System.nanoTime()
        if (now - asked > 700_000_000) {
            asked = now
            needFresh()
        }
    }

    private fun shut() {
        codec?.runCatching { release() }
        codec = null
        free.clear()
        waiting.forEach {
            shown(it.pts)
            room.release()
        }
        waiting.clear()
        clean = false
    }

    private fun open() {
        shut()
        val s = surface?.takeIf { it.isValid } ?: return
        val (c, w, height) = kind ?: return
        try {
            val mime = mime(c)
            val m = MediaCodec.createDecoderByType(mime)
            codec = m
            m.setCallback(object : MediaCodec.Callback() {
                override fun onInputBufferAvailable(mc: MediaCodec, i: Int) {
                    if (mc !== codec) return
                    free += i
                    feed()
                }
                override fun onOutputBufferAvailable(mc: MediaCodec, i: Int, b: MediaCodec.BufferInfo) {
                    if (mc !== codec) return
                    runCatching { mc.releaseOutputBuffer(i, true) }
                    failures = 0
                    shown(b.presentationTimeUs)
                }
                override fun onError(mc: MediaCodec, e: MediaCodec.CodecException) { if (mc === codec) broke(e) }
                override fun onOutputFormatChanged(mc: MediaCodec, f: MediaFormat) {}
            }, h)
            val f = MediaFormat.createVideoFormat(mime, w, height)
            f.setInteger(MediaFormat.KEY_PRIORITY, 0)
            if (Build.VERSION.SDK_INT >= 30 && m.codecInfo.getCapabilitiesForType(mime).isFeatureSupported(FEATURE_LowLatency)) {
                f.setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
            }
            // Some decoders keep a few pictures to themselves before they show the first, which
            // is lag, and was a standstill after every pause until Remote 0.2.0 learned to see
            // it. These are the chip makers' own switches for "show it at once"; a decoder that
            // doesn't know one ignores it.
            for ((k, v) in LOW_LATENCY) f.setInteger(k, v)
            m.configure(f, s, null, 0)
            m.start()
            asked = 0
            fresh()
        } catch (e: Exception) {
            broke(e)
        }
    }

    private fun broke(e: Exception) {
        shut()
        if (++failures > 3) return failed("This phone's video decoder doesn't work with this picture (${e.message ?: e.javaClass.simpleName}).")
        h.postDelayed({ if (codec == null) open() }, 300)
    }

    private fun feed() {
        val m = codec ?: return
        try {
            while (free.isNotEmpty() && waiting.isNotEmpty()) {
                val i = free.removeFirst()
                val p = waiting.removeFirst()
                room.release()
                val b = m.getInputBuffer(i)
                if (b == null || b.capacity() < p.data.size) {
                    m.queueInputBuffer(i, 0, 0, p.pts, 0)
                    shown(p.pts)
                    clean = false
                    continue
                }
                b.clear()
                b.put(p.data)
                m.queueInputBuffer(i, 0, p.data.size, p.pts, if (p.key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
            }
        } catch (e: IllegalStateException) {
            broke(e)
        }
    }

    fun close() {
        h.post {
            surface = null
            shut()
            thread.quitSafely()
        }
    }

    companion object {
        /** Qualcomm, Samsung Exynos, HiSilicon, MediaTek and Amlogic, in that order. */
        private val LOW_LATENCY = listOf(
            "vendor.qti-ext-dec-low-latency.enable" to 1, "vendor.qti-ext-dec-picture-order.enable" to 1,
            "vendor.rtc-ext-dec-low-latency.enable" to 1,
            "vendor.hisi-ext-low-latency-video-dec.video-scene-for-low-latency-req" to 1, "vendor.hisi-ext-low-latency-video-dec.video-scene-for-low-latency-rdy" to -1,
            "vdec-lowlatency" to 1, "vendor.low-latency.enable" to 1,
        )

        private fun mime(c: Codec) = when (c) {
            Codec.H264 -> MediaFormat.MIMETYPE_VIDEO_AVC
            Codec.VP8 -> MediaFormat.MIMETYPE_VIDEO_VP8
        }

        /** What this phone can show, and the longest side it manages for all of them. */
        fun able(): kotlin.Pair<List<Codec>, Int> {
            val all = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { !it.isEncoder }
            fun longest(c: Codec) = all.filter { mime(c) in it.supportedTypes }
                .mapNotNull { runCatching { it.getCapabilitiesForType(mime(c)).videoCapabilities?.supportedWidths?.upper }.getOrNull() }.maxOrNull()
            val able = Codec.entries.mapNotNull { c -> longest(c)?.let { c to it } }
            return able.map { it.first } to (able.minOfOrNull { it.second } ?: 1920).coerceIn(1280, 3840)
        }
    }
}
