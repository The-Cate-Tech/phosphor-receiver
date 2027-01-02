// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver

import org.catetech.phosphor.receiver.net.Codec
import org.catetech.phosphor.receiver.net.Connection
import org.catetech.phosphor.receiver.net.Fp
import org.catetech.phosphor.receiver.net.Identity
import org.catetech.phosphor.receiver.net.MouseButton
import org.catetech.phosphor.receiver.net.Msg
import org.catetech.phosphor.receiver.net.Now
import org.catetech.phosphor.receiver.net.Pair
import org.catetech.phosphor.receiver.net.PairLink
import org.catetech.phosphor.receiver.net.Quality
import org.catetech.phosphor.receiver.net.Tailnet
import org.catetech.phosphor.receiver.net.Trouble
import org.catetech.phosphor.receiver.net.Wire
import org.catetech.phosphor.receiver.net.Words
import org.catetech.phosphor.receiver.net.tame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.Collections
import java.util.concurrent.TimeUnit

class NetTest {
    private val phone = Fp.of("viewer".toByteArray())
    private val pc = Fp.of("host".toByteArray())

    /** The same numbers as in phosphor-remote: docs/pairing-vector.txt and words.rs. */
    @Test fun agrees_with_the_pc() {
        assertEquals("a53d2ddd0b56210647da190266316578f6dfd0372d8f775dfb1bf69dfada0b16", Pair.mine("0123456789ABCDEF", phone, pc))
        assertEquals("tomato-quilt-beaver-onion-button-leopard", Words.of(Fp("0".repeat(64))))
        assertFalse("our own proof, sent back, proves nothing", Pair.theirsFits("0123456789ABCDEF", phone, pc, Pair.mine("0123456789ABCDEF", phone, pc)))
    }

    @Test fun codes_survive_people() {
        assertEquals("0000111111110123", Pair.tidy("oooo-iiii llll-0123"))
        assertNull(Pair.tidy("ABCD"))
        assertNull(Pair.tidy("UUUUUUUUUUUUUUUU"))
    }

    @Test fun links() {
        val k = "AB".repeat(32)
        val l = PairLink.read("phosphor+remote://pair?v=1&a=100.101.102.103&p=8769&k=$k&c=0123456789ABCDEF&n=B%C3%BCro%20%2B%20Co")!!
        assertEquals(PairLink("100.101.102.103", 8769, Fp(k), "0123456789ABCDEF", "Büro + Co"), l)
        assertEquals("fd7a:115c:a1e0::1", PairLink.read("phosphor+remote://pair?v=1&a=fd7a%3A115c%3Aa1e0%3A%3A1&p=1&k=$k&c=0123456789ABCDEF")!!.address)
        for (bad in listOf("", "https://example.org", "phosphor+remote://pair?v=2", "phosphor+remote://pair?v=1&a=evil.example&p=8769&k=$k&c=0123456789ABCDEF",
            "phosphor+remote://pair?v=1&a=100.64.0.0&p=0&k=$k&c=0123456789ABCDEF", "phosphor+remote://pair?v=1&a=100.64.0.0&p=1&k=zz&c=0123456789ABCDEF", "phosphor+remote://pair?v=1&a=%zz"))
            assertNull(bad, PairLink.read(bad))
    }

    @Test fun only_tailscale_unless_asked() {
        fun ip(s: String) = InetAddress.getByName(s)
        for (a in listOf("100.64.0.0", "100.127.255.255", "100.101.102.103", "fd7a:115c:a1e0::5")) assertTrue(a, Tailnet.allowed(ip(a), false))
        for (a in listOf("100.63.0.1", "100.128.0.1", "192.168.1.2", "8.8.8.8", "fd00::1", "127.0.0.1")) assertFalse(a, Tailnet.allowed(ip(a), false))
        assertTrue(Tailnet.allowed(ip("192.168.1.2"), true) && Tailnet.allowed(ip("fd00::1"), true))
        assertFalse(Tailnet.allowed(ip("8.8.8.8"), true) || Tailnet.allowed(ip("2001:db8::1"), true))
        assertThrows(Trouble::class.java) { Connection.pair(memoryIdentity(), "x", "192.168.1.2", 1, false, "0".repeat(16), null) }
        assertEquals("my-pc" to 99, Tailnet.split("my-pc:99"))
        assertEquals("fd7a:115c:a1e0::5" to Wire.PORT, Tailnet.split("fd7a:115c:a1e0::5"))
    }

    @Test fun messages_as_the_pc_writes_them() {
        assertEquals(Msg.Screens(listOf(org.catetech.phosphor.receiver.net.Screen(1600, 900)), 0), Wire.parse("""{"t":"screens","list":[{"w":1600,"h":900}],"current":0}""".toByteArray()))
        assertEquals(Msg.State(Now.LOCKED, ""), Wire.parse("""{"t":"state","now":"locked","text":""}""".toByteArray()))
        assertEquals(Msg.Other, Wire.parse("""{"t":"sound","hz":48000}""".toByteArray()))
        // Remote 0.1.0 answers a pairing with the proof alone; 0.2.0 with more, and later ones with more still.
        assertEquals(Msg.Paired("ab"), Wire.parse("""{"t":"paired","proof":"ab"}""".toByteArray()))
        val answer = Wire.parse("""{"t":"paired","proof":"ab","name":"desktop","term":{"user":"alex","port":22,"keys":["ssh-ed25519 AAAA"],"tmux":true,"later":1},"more":2}""".toByteArray()) as Msg.Paired
        assertEquals(org.catetech.phosphor.receiver.data.TermInfo("alex", 22, listOf("ssh-ed25519 AAAA"), true), answer.term)
        assertEquals("The terminal wasn't offered.", (Wire.parse("""{"t":"paired","proof":"ab","term_no":"The terminal wasn't offered."}""".toByteArray()) as Msg.Paired).termNo)
        // What this app sends when pairing: Remote 0.1.0 ignores the key it doesn't know about.
        assertEquals("""{"t":"hello","v":1,"name":"Fold","codecs":["vp8"],"max":[1920,1920],"quality":"balanced","proof":"ab","ssh":"ecdsa-sha2-nistp256 AAAA"}""",
            String(Wire.pack(Msg.Hello(1, "Fold", listOf(Codec.VP8), listOf(1920, 1920), Quality.BALANCED, "ab", "ecdsa-sha2-nistp256 AAAA")).drop(5).toByteArray()))
        assertEquals("a b", org.catetech.phosphor.receiver.net.plain(" a\n\u202eb "))
        assertThrows(IOException::class.java) { Wire.parse("{".toByteArray()) }
        assertThrows(IOException::class.java) { Wire.read(DataInputStream(byteArrayOf(0x7f, 0, 0, 0, 1).inputStream())) }
        val p = Wire.read(DataInputStream(Wire.pack(Msg.Button(MouseButton.RIGHT, true)).inputStream()))
        assertEquals("""{"t":"button","b":"right","down":true}""", String(p.data))
        assertEquals("Pixel 10 Fold", tame(" Pixel\n10\u202e Fold "))
    }

    /** Against the real Rust host: scripts/test-with-pc.sh starts it and sets the variable. */
    @Test fun with_a_real_phosphor_remote() {
        val l = pretendPc()
        assumeTrue("no PC to test with", l != null)
        l!!
        Tailnet.alsoAllowed = InetAddress.getByName(l.address)
        val me = memoryIdentity()
        fun pair(id: Identity, code: String, key: Fp?) = Connection.pair(id, "JVM", l.address, l.port, false, code, key)
        assertTrue(assertThrows(Trouble::class.java) { pair(me, "0".repeat(16), l.key) }.message!!.contains("code"))
        assertTrue(assertThrows(Trouble::class.java) { pair(me, l.code, Fp("00".repeat(32))) }.message!!.contains("another key"))
        val first = pair(me, l.code, null)
        assertEquals(l.key, first.pc)
        // Phosphor Remote 0.1.0 doesn't say its name yet; the link's name is used for it.
        if (OLD_PC) assertNull(first.name) else assertEquals("the PC says what it's called", "Pretend PC", first.name)
        assertNull("nobody asked for a terminal", first.term)
        assertThrows(Trouble::class.java) { pair(memoryIdentity(), l.code, l.key) }

        val said = Collections.synchronizedList(mutableListOf<Msg>())
        var keys = 0
        var pictures = 0
        var pointer = ""
        var end: String? = null
        lateinit var c: Connection
        val ear = object : Connection.Ear {
            override fun said(m: Msg) { said += m }
            override fun video(key: Boolean, pts: Long, data: ByteArray) { pictures++; if (key) keys++; c.say(Msg.Ack(pts)) }
            override fun pointer(w: Int, h: Int, hotX: Int, hotY: Int, rgba: ByteArray) { pointer = "$w x $h, $hotX $hotY, ${rgba.size}" }
            override fun ended(why: String) { end = why }
        }
        fun wait(what: String, f: () -> Boolean) {
            val t = System.nanoTime()
            while (!f()) {
                if (System.nanoTime() - t > 8_000_000_000) throw AssertionError("waited for $what; heard ${said.toList()}, $pictures pictures, ended $end")
                Thread.sleep(20)
            }
        }
        c = Connection.open(me, "JVM", l.address, l.port, false, l.key, listOf(Codec.H264, Codec.VP8), 1920, Quality.LIGHT)
        c.start(ear)
        wait("pictures") { pictures > 20 }
        assertEquals("the first stands alone, the rest build on it", 1, keys)
        assertEquals("2 x 2, 1 0, 16", pointer)
        assertEquals(Msg.Video(Codec.VP8, 1280, 720, 1280, 720), said.filterIsInstance<Msg.Video>().first())
        c.say(Msg.Refresh)
        wait("a fresh picture") { keys == 2 }
        for (i in 0..500) c.say(Msg.Move(i.toFloat(), 10f))
        c.say(Msg.Button(MouseButton.LEFT, true))
        c.say(Msg.Button(MouseButton.LEFT, false))
        c.say(Msg.Text("Grüße \uD83D\uDE00"))
        c.say(Msg.ClipSet("from the phone"))
        c.say(Msg.ClipGet)
        wait("the clipboard") { said.contains(Msg.Clip("from the phone")) }
        c.say(Msg.View(1))
        wait("the other screen") { said.any { it is Msg.Video && it.sw == 800 } }
        // Quiet for longer than the PC's patience would be without our pings
        val before = pictures
        Thread.sleep(6000)
        assertNull(end)
        assertTrue(pictures > before + 50)
        c.leave()
        Thread.sleep(700)
        val log = File(System.getenv("PHOSPHOR_REMOTE_LOG")).readText()
        assertTrue(log, log.contains("did move 0 500 10\n") && log.contains("did Left true\ndid Left false\ndid sym 0x47 true") && log.contains("did sym 0x101f600 true"))
    }

    companion object {
        /** The PC to test with is Phosphor Remote 0.1.0: scripts/test-with-pc.sh says how. */
        val OLD_PC = System.getenv("PHOSPHOR_REMOTE_IS") == "0.1.0"

        /** The pretend PC's newest pairing link: a code works once, and it prints the next one
         *  ("link ...") whenever a device was paired. Nothing when no test PC is running. */
        fun pretendPc(): PairLink? {
            val first = System.getenv("PHOSPHOR_REMOTE_LINK") ?: return null
            val newest = runCatching { File(System.getenv("PHOSPHOR_REMOTE_LOG")).readLines().lastOrNull { it.startsWith("link ") }?.removePrefix("link ") }.getOrNull()
            return PairLink.read(newest ?: first)
        }

        /** A throwaway key, made with the JDK's own tool. Phones make theirs in the Keystore. */
        fun memoryIdentity(): Identity {
            val f = File.createTempFile("receiver", ".p12").also { it.delete() }
            val tool = File(System.getProperty("java.home"), "bin/keytool").path
            val p = ProcessBuilder(tool, "-genkeypair", "-alias", "me", "-keyalg", "EC", "-groupname", "secp256r1", "-dname", "CN=Phosphor Receiver",
                "-validity", "36500", "-storetype", "PKCS12", "-keystore", f.path, "-storepass", "test-only").redirectErrorStream(true).start()
            val said = p.inputStream.bufferedReader().readText()
            check(p.waitFor(30, TimeUnit.SECONDS) && f.exists()) { said }
            val ks = KeyStore.getInstance("PKCS12").apply { f.inputStream().use { load(it, "test-only".toCharArray()) } }
            f.delete()
            return Identity(ks.getCertificate("me") as X509Certificate, ks.getKey("me", "test-only".toCharArray()) as PrivateKey)
        }
    }
}
