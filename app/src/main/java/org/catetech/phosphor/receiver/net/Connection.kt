// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver.net

import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread

/** Something to tell the person as it is. */
class Trouble(message: String) : IOException(message)

/** One TLS connection to a PC. Sending never blocks the caller; what arrives goes to [Ear] on
 *  the reading thread. */
class Connection private constructor(private val s: SSLSocket, val pc: Fp) {
    interface Ear {
        fun said(m: Msg)
        /** A picture. May block: that's how the PC learns to slow down. */
        fun video(key: Boolean, pts: Long, data: ByteArray)
        fun pointer(w: Int, h: Int, hotX: Int, hotY: Int, rgba: ByteArray)
        fun ended(why: String)
    }

    private val out = LinkedBlockingDeque<Msg>(4000)
    private val input = DataInputStream(BufferedInputStream(s.inputStream, 128 * 1024))
    @Volatile private var over = false

    fun say(m: Msg) {
        if (over) return
        // Only the newest place counts while the line is slow.
        if (m is Msg.Move) synchronized(out) {
            if (out.peekLast() is Msg.Move) out.pollLast()
            out.offer(m)
        } else out.offer(m)
    }

    fun start(ear: Ear) {
        thread(name = "say") {
            try {
                var last = System.nanoTime()
                while (!over) {
                    val m = out.poll(1, TimeUnit.SECONDS)
                    val now = System.nanoTime()
                    if (m != null) {
                        write(m)
                        if (m == Msg.Bye) break
                        last = now
                    } else if (now - last > 4_000_000_000) {
                        write(Msg.Ping)
                        last = now
                    }
                }
            } catch (_: IOException) {
                // the reading side says why
            } finally {
                close()
            }
        }
        thread(name = "hear") {
            val why = try {
                hear(ear)
            } catch (_: SocketTimeoutException) {
                "The PC went silent."
            } catch (e: Trouble) {
                e.message!!
            } catch (_: IOException) {
                "The connection to the PC is gone."
            }
            val mine = over
            close()
            if (!mine) ear.ended(why)
        }
    }

    private fun hear(ear: Ear): String {
        // Somebody may have to say yes at the PC.
        s.soTimeout = 75_000
        while (true) {
            val p = Wire.read(input)
            when (p.kind) {
                Wire.CONTROL -> when (val m = Wire.parse(p.data)) {
                    is Msg.No -> return m.why.text
                    Msg.Bye -> return "The PC ended the connection."
                    Msg.Pong, Msg.Other -> {}
                    Msg.Ping -> say(Msg.Pong)
                    is Msg.Welcome -> {
                        s.soTimeout = 20_000
                        ear.said(m.copy(name = tame(m.name)))
                    }
                    is Msg.Video -> {
                        if (m.w !in 1..8192 || m.h !in 1..8192) return "The PC sent a picture of an impossible size."
                        ear.said(m)
                    }
                    else -> ear.said(m)
                }
                Wire.VIDEO -> if (p.data.size > 9) {
                    var t = 0L
                    for (i in 1..8) t = (t shl 8) or (p.data[i].toLong() and 0xff)
                    ear.video(p.data[0].toInt() and 1 == 1, t, p.data.copyOfRange(9, p.data.size))
                }
                Wire.POINTER -> if (p.data.size > 8) {
                    fun n(i: Int) = ((p.data[i].toInt() and 0xff) shl 8) or (p.data[i + 1].toInt() and 0xff)
                    val (w, h) = n(0) to n(2)
                    if (w in 1..512 && h in 1..512 && p.data.size == 8 + w * h * 4) {
                        ear.pointer(w, h, n(4).coerceIn(0, w - 1), n(6).coerceIn(0, h - 1), p.data.copyOfRange(8, p.data.size))
                    }
                }
            }
        }
    }

    private fun write(m: Msg) {
        s.outputStream.write(Wire.pack(m))
        s.outputStream.flush()
    }

    /** Says goodbye first, if there's time. */
    fun leave() {
        out.offerFirst(Msg.Bye)
        thread { Thread.sleep(400); close() }
    }

    fun close() {
        over = true
        runCatching { s.close() }
    }

    companion object {
        private fun find(host: String, lan: Boolean): List<InetAddress> {
            val all = try {
                InetAddress.getAllByName(host).toList()
            } catch (_: IOException) {
                throw Trouble("There's no PC called \u201c$host\u201d on Tailscale. Is Tailscale on, here and there?")
            }
            return all.filter { Tailnet.allowed(it, lan) }.ifEmpty {
                throw Trouble("\u201c$host\u201d isn't on Tailscale. This app connects nowhere else, unless you allow your home network in Settings.")
            }
        }

        /** For tests: an address that may be used although it isn't Tailscale's. */
        internal var alsoAllowed: InetAddress? = null

        private fun dial(me: Identity, host: String, port: Int, lan: Boolean, key: Fp?): Connection {
            val to = alsoAllowed?.takeIf { it.hostAddress == host }?.let { listOf(it) } ?: find(host, lan)
            var last: IOException? = null
            for (a in to) {
                val raw = Socket()
                try {
                    raw.tcpNoDelay = true
                    raw.connect(InetSocketAddress(a, port), 6000)
                } catch (e: IOException) {
                    last = e
                    runCatching { raw.close() }
                    continue
                }
                try {
                    raw.soTimeout = 10_000
                    raw.keepAlive = true
                    val s = Tls.context(me, key).socketFactory.createSocket(raw, "phosphor-remote", port, true) as SSLSocket
                    s.sslParameters = s.sslParameters.apply {
                        protocols = arrayOf("TLSv1.3")
                        applicationProtocols = arrayOf("phosphor-remote/1")
                        // the name means nothing here, the key does
                        serverNames = emptyList()
                    }
                    s.startHandshake()
                    val pc = Fp.of(s.session.peerCertificates.first().encoded)
                    if (key != null && pc != key) throw Tls.OtherPc()
                    return Connection(s, pc)
                } catch (e: Exception) {
                    runCatching { raw.close() }
                    if (generateSequence(e as Throwable) { it.cause }.any { it is Tls.OtherPc }) {
                        throw Trouble("This isn't the PC you paired with: it shows another key. If Phosphor Remote was set up again there, remove the PC here and pair once more.")
                    }
                    if (e is SSLException || e is IOException || e is java.security.GeneralSecurityException) {
                        throw Trouble("The PC answered, but no safe connection came about (${e.message}).")
                    }
                    throw e
                }
            }
            throw Trouble("The PC doesn't answer. Is it on and awake? Is Tailscale on for both? Is sharing on in Phosphor Remote, and does the PC's firewall let it through? (${last?.message})")
        }

        /** Pair once. Gives the PC's key, which is all that's needed from then on. */
        fun pair(me: Identity, name: String, host: String, port: Int, lan: Boolean, code: String, key: Fp?): Fp {
            val c = dial(me, host, port, lan, key)
            try {
                c.write(Msg.Hello(Wire.VERSION, name, listOf(Codec.VP8), listOf(1920, 1920), Quality.BALANCED, Pair.mine(code, me.fp, c.pc)))
                val p = Wire.read(c.input)
                val m = if (p.kind == Wire.CONTROL) Wire.parse(p.data) else Msg.Other
                return when {
                    m is Msg.Paired && Pair.theirsFits(code, me.fp, c.pc, m.proof) -> c.pc
                    m is Msg.Paired -> throw Trouble("The PC couldn't prove that it knows the code. Somebody may be in between. Nothing was saved.")
                    m is Msg.No -> throw Trouble(m.why.text)
                    else -> throw Trouble("The PC answered something else.")
                }
            } catch (e: Trouble) {
                throw e
            } catch (e: IOException) {
                throw Trouble("The connection broke while pairing (${e.message}).")
            } finally {
                c.close()
            }
        }

        fun open(me: Identity, name: String, host: String, port: Int, lan: Boolean, key: Fp, codecs: List<Codec>, longest: Int, q: Quality): Connection {
            val c = dial(me, host, port, lan, key)
            try {
                c.write(Msg.Hello(Wire.VERSION, name, codecs, listOf(longest, longest), q))
            } catch (_: IOException) {
                c.close()
                throw Trouble("The connection to the PC is gone.")
            }
            return c
        }
    }
}
