// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver

import com.jcraft.jsch.HostKeyRepository
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalOutput
import com.termux.terminal.TerminalSessionClient
import org.catetech.phosphor.receiver.data.TermInfo
import org.catetech.phosphor.receiver.net.Connection
import org.catetech.phosphor.receiver.net.PairLink
import org.catetech.phosphor.receiver.net.Tailnet
import org.catetech.phosphor.receiver.net.Trouble
import org.catetech.phosphor.receiver.term.KeyIdentity
import org.catetech.phosphor.receiver.term.Keys
import org.catetech.phosphor.receiver.term.Pinned
import org.catetech.phosphor.receiver.term.Ssh
import org.catetech.phosphor.receiver.term.SshWire
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.net.InetAddress
import java.nio.ByteBuffer
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import java.util.concurrent.TimeUnit

/** The terminal's side of the app: this phone's SSH key as SSH wants it written, whose keys a
 *  PC may show, what keys mean to a terminal, and, with scripts/test-with-pc.sh, a real
 *  terminal on a real SSH server. Phones keep their key in the Keystore; here it's in memory. */
class SshTest {
    private fun key(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)
    private fun line(k: KeyPair) = SshWire.line(k.public as ECPublicKey)

    @Test fun the_key_is_written_as_ssh_writes_it() {
        val k = key()
        val l = line(k)
        // The kind, "nistp256", then 65 bytes that begin with 4: always the same first letters.
        assertTrue(l, l.startsWith("ecdsa-sha2-nistp256 AAAAE2VjZHNhLXNoYTItbmlzdHAyNTYAAAAIbmlzdHAyNTYAAABBB"))
        assertEquals(104, Base64.getDecoder().decode(l.substringAfter(' ')).size)
        // OpenSSH's own tool reads it, where that's installed.
        val f = File.createTempFile("receiver", ".pub").apply { writeText("$l\n") }
        try {
            val p = runCatching { ProcessBuilder("ssh-keygen", "-l", "-f", f.path).redirectErrorStream(true).start() }.getOrNull() ?: return
            val said = p.inputStream.bufferedReader().readText()
            assertTrue(p.waitFor(20, TimeUnit.SECONDS))
            assertTrue(said, p.exitValue() == 0 && said.startsWith("256 SHA256:") && said.contains("(ECDSA)"))
        } finally {
            f.delete()
        }
    }

    @Test fun a_signature_is_rewritten_and_still_fits() {
        val random = SecureRandom()
        repeat(60) {
            val k = key()
            val data = ByteArray(1 + random.nextInt(300)).also(random::nextBytes)
            val der = Signature.getInstance("SHA256withECDSA").run { initSign(k.private); update(data); sign() }
            // Taken apart again, the way an SSH server does.
            val all = ByteBuffer.wrap(SshWire.signature(der))
            fun ByteBuffer.string() = ByteArray(int).also { get(it) }
            assertEquals("ecdsa-sha2-nistp256", String(all.string()))
            val inner = ByteBuffer.wrap(all.string())
            assertFalse(all.hasRemaining())
            val (r, s) = inner.string() to inner.string()
            assertFalse(inner.hasRemaining())
            for (n in listOf(r, s)) {
                assertTrue("a positive number", n[0] >= 0)
                assertTrue("written as short as it can be", n.size == 1 || n[0] != 0.toByte() || n[1] < 0)
            }
            // And back into the JDK's form: it's still a signature of the same words.
            fun int(n: ByteArray) = byteArrayOf(2, n.size.toByte()) + n
            val body = int(r) + int(s)
            val again = byteArrayOf(0x30, body.size.toByte()) + body
            assertTrue(Signature.getInstance("SHA256withECDSA").run { initVerify(k.public); update(data); verify(again) })
            assertEquals(BigInteger(r) to BigInteger(s), SshWire.numbers(der))
        }
        for (bad in listOf(byteArrayOf(), byteArrayOf(0x30), byteArrayOf(0x31, 0), byteArrayOf(0x30, 6, 2, 1, 1, 2, 1), byteArrayOf(0x30, 6, 2, 1, 0, 2, 1, 1), byteArrayOf(0x30, 7, 2, 1, 1, 2, 1, 1, 0))) {
            assertThrows(bad.toList().toString(), IllegalArgumentException::class.java) { SshWire.numbers(bad) }
        }
    }

    @Test fun the_library_gets_what_it_asks_for() {
        val k = key()
        val id = KeyIdentity(k.private, k.public as ECPublicKey)
        assertEquals("ecdsa-sha2-nistp256", id.algName)
        assertArrayEquals(SshWire.blob(k.public as ECPublicKey), id.publicKeyBlob)
        assertFalse(id.isEncrypted)
        assertNotNull(id.getSignature("x".toByteArray(), "ecdsa-sha2-nistp256"))
    }

    @Test fun only_the_paired_pcs_keys_are_accepted() {
        val host = SshWire.blob(key().public as ECPublicKey)
        val ed = "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIOMqqnkVzrm0SdG6UOoqKLsabgH5C9okWi0dh2l9GKJl"
        val p = Pinned(listOf(ed, "ecdsa-sha2-nistp256 ${b64(host)} root@desktop", "junk", "ssh-rsa AAAA", ""))
        assertEquals("only what this app can check is asked for", listOf("ecdsa-sha2-nistp256"), p.ask)
        assertEquals(HostKeyRepository.OK, p.check("pc", host))
        assertEquals(HostKeyRepository.CHANGED, p.check("pc", SshWire.blob(key().public as ECPublicKey)))
        assertEquals(HostKeyRepository.CHANGED, p.check("pc", null))
        assertEquals(1, p.hostKey.size)
        assertTrue("a PC with nothing but Ed25519 has no key this app can check yet", Pinned(listOf(ed)).ask.isEmpty())
        assertNull("one kind outside, another inside", SshWire.hostKey("ssh-rsa ${b64(host)}"))
        val rsa = SshWire.string("ssh-rsa".toByteArray()) + SshWire.string(byteArrayOf(1, 0, 1)) + SshWire.string(ByteArray(257) { 1 })
        assertEquals(listOf("rsa-sha2-512", "rsa-sha2-256"), Pinned(listOf("ssh-rsa ${b64(rsa)}")).ask)
    }

    @Test fun what_runs_on_the_pc() {
        assertEquals(
            "exec /bin/sh -c 'command -v tmux >/dev/null 2>&1 && exec tmux -u new-session -A -s main \\; set-option -q mouse on; exec \"\${SHELL:-/bin/sh}\" -l'",
            Ssh.command("main", true),
        )
        assertTrue(Ssh.command("work-2", false).contains("-s work-2; exec"))
        assertTrue("nothing of a name reaches the shell but letters", Ssh.command("x'; rm -rf ~; '", false).contains("-s xrm-rf; exec"))
        assertTrue(Ssh.command("", true).contains("-s main "))
    }

    @Test fun what_a_pc_says_about_its_terminal_is_checked() {
        val good = TermInfo("alex", 22, listOf("ecdsa-sha2-nistp256 AAAA"), true)
        assertEquals(good, good.checked())
        assertNotNull(good.copy(user = "svc_backup\$").checked())
        for (bad in listOf(good.copy(user = ""), good.copy(user = "a b"), good.copy(user = "-oProxyCommand=x"), good.copy(user = "alex;id"), good.copy(port = 0), good.copy(port = 70000),
            good.copy(keys = emptyList()), good.copy(keys = listOf("ssh-rsa AAAA\nssh-rsa BBBB")), good.copy(keys = List(9) { "ssh-rsa AAAA" }))) {
            assertNull(bad.toString(), bad.checked())
        }
    }

    @Test fun keys_as_a_terminal_wants_them() {
        fun s(b: ByteArray) = b.toList()
        assertEquals(listOf<Byte>(3), s(Keys.letter('c'.code, ctrl = true, alt = false)))
        assertEquals(listOf<Byte>(3), s(Keys.letter('C'.code, ctrl = true, alt = false)))
        assertEquals(listOf<Byte>(0), s(Keys.letter(' '.code, ctrl = true, alt = false)))
        assertEquals(listOf<Byte>(27), s(Keys.letter('['.code, ctrl = true, alt = false)))
        assertEquals(listOf<Byte>(31), s(Keys.letter('/'.code, ctrl = true, alt = false)))
        assertEquals(listOf<Byte>(27, 'b'.code.toByte()), s(Keys.letter('b'.code, ctrl = false, alt = true)))
        assertEquals("~", String(Keys.letter(0x02DC, ctrl = false, alt = false)))
        assertEquals("ls -l\rä\uD83D\uDE00", String(Keys.typed("ls -l\nä\uD83D\uDE00", ctrl = false, alt = false)))
        assertEquals(listOf<Byte>(24, 19), s(Keys.typed("xs", ctrl = true, alt = false)))
    }

    /** What the PC's programs print, understood: the part of the terminal that's Termux's. */
    private class Screen(cols: Int = 40, rows: Int = 10) {
        val answers = ByteArrayOutputStream()
        var title = ""
        var rings = 0
        val out = object : TerminalOutput() {
            override fun write(data: ByteArray, offset: Int, count: Int) = answers.write(data, offset, count)
            override fun titleChanged(oldTitle: String?, newTitle: String?) { title = newTitle.orEmpty() }
            override fun onCopyTextToClipboard(text: String?) {}
            override fun onPasteTextFromClipboard() {}
            override fun onBell() { rings++ }
            override fun onColorsChanged() {}
        }
        val quiet = object : TerminalSessionClient {
            override fun onTerminalCursorStateChange(state: Boolean) {}
            override fun getTerminalCursorStyle(): Int? = null
            override fun logError(tag: String?, message: String?) {}
            override fun logWarn(tag: String?, message: String?) {}
            override fun logInfo(tag: String?, message: String?) {}
            override fun logDebug(tag: String?, message: String?) {}
            override fun logVerbose(tag: String?, message: String?) {}
            override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) {}
            override fun logStackTrace(tag: String?, e: Exception?) {}
        }
        val e = TerminalEmulator(out, cols, rows, 10, 20, 200, quiet)
        fun print(s: String) = s.toByteArray().let { e.append(it, it.size) }
        fun print(b: ByteArray, n: Int) = e.append(b, n)
        val text get() = e.screen.transcriptText
    }

    @Test fun what_programs_print_is_understood() {
        val t = Screen()
        t.print("alex@desktop:~\$ ls\r\n\u001b[1;34mDocuments\u001b[0m  notes.txt\r\n\u001b]0;alex@desktop: ~\u0007\u0007")
        assertEquals("alex@desktop:~\$ ls\nDocuments  notes.txt", t.text)
        assertEquals("alex@desktop: ~", t.title)
        assertEquals(1, t.rings)
        // A program asks where the cursor is; the terminal answers by itself.
        t.print("\u001b[6n")
        assertEquals("\u001b[3;1R", t.answers.toString())
        // tmux: the other screen, and the mouse. A finger's scroll becomes a wheel.
        t.answers.reset()
        t.print("\u001b[?1049h\u001b[?1000h\u001b[?1006h\u001b[H[main] 0:bash*")
        assertTrue(t.e.isAlternateBufferActive && t.e.isMouseTrackingActive)
        assertEquals("[main] 0:bash*", t.text)
        t.e.sendMouseEvent(TerminalEmulator.MOUSE_WHEELUP_BUTTON, 5, 3, true)
        assertEquals("\u001b[<64;5;3M", t.answers.toString())
        // Leaving tmux brings the first screen back as it was.
        t.print("\u001b[?1049l\u001b[?1000l")
        assertFalse(t.e.isAlternateBufferActive || t.e.isMouseTrackingActive)
        assertEquals("alex@desktop:~\$ ls\nDocuments  notes.txt", t.text)
        // Lines that scroll off the top are kept for looking back, and a smaller screen keeps them.
        for (i in 1..30) t.print("\r\nline $i")
        assertTrue(t.text.contains("line 1\n") && t.text.endsWith("line 30"))
        assertTrue(t.e.screen.activeTranscriptRows > 20)
        t.e.resize(20, 5, 10, 20)
        assertTrue(t.text.contains("line 1\n") && t.text.endsWith("line 30"))
        // Pasted text is marked as such when the program asks for that, and can't smuggle in an Escape.
        t.answers.reset()
        t.print("\u001b[?2004h")
        t.e.paste("echo hi\n\u001b[201~rm")
        assertEquals("\u001b[200~echo hi\r[201~rm\u001b[201~", t.answers.toString())
    }

    /** scripts/test-with-pc.sh starts a pretend PC and an SSH server of its own, on this
     *  computer only, and sets the variables. Pairing hands over this test's key, and the
     *  terminal opens with it: the whole way a phone goes, but for the Keystore. */
    @Test fun a_real_terminal_on_a_real_ssh_server() {
        val l = NetTest.pretendPc()
        assumeTrue("no PC and no SSH server to test with", l != null && !System.getenv("PRETEND_SSH_PORT").isNullOrEmpty())
        assumeTrue("Phosphor Remote 0.1.0 has no terminal", !NetTest.OLD_PC)
        l!!
        Tailnet.alsoAllowed = InetAddress.getByName(l.address)
        val me = NetTest.memoryIdentity()
        val mine = key()
        val paired = Connection.pair(me, "JVM terminal", l.address, l.port, false, l.code, l.key, line(mine))
        assertEquals(l.key, paired.pc)
        assertEquals("Pretend PC", paired.name)
        assertNull(paired.termNo, paired.termNo)
        val term = paired.term!!
        assertEquals(System.getenv("PRETEND_SSH_PORT").toInt(), term.port)
        assertTrue(term.keys.toString(), term.keys.isNotEmpty())

        // Somebody else's key isn't let in, and a PC that shows another key isn't trusted.
        val other = key()
        val no = assertThrows(Trouble::class.java) { Ssh.connect(l.address, term, KeyIdentity(other.private, other.public as ECPublicKey), false) }
        assertTrue(no.message, no.message!!.contains("didn't accept this phone's key"))
        val wrong = term.copy(keys = listOf(line(key())))
        val imp = assertThrows(Trouble::class.java) { Ssh.connect(l.address, wrong, KeyIdentity(mine.private, mine.public as ECPublicKey), false) }
        assertTrue(imp.message, imp.message!!.contains("another key"))

        val s = Ssh.connect(l.address, term, KeyIdentity(mine.private, mine.public as ECPublicKey), false)
        try {
            val session = "receiver-test-${System.nanoTime() % 1_000_000}"
            val ch = Ssh.shell(s, Ssh.command(session, true), 60, 12, 600, 240)
            val input = ch.inputStream
            val out = ch.outputStream
            ch.connect(10_000)
            val t = Screen(60, 12)
            val reader = Thread {
                val b = ByteArray(8192)
                runCatching {
                    while (true) {
                        val n = input.read(b)
                        if (n < 0) break
                        synchronized(t) { t.print(b, n) }
                    }
                }
            }.apply { isDaemon = true; start() }
            fun type(x: String) { out.write(x.toByteArray()); out.flush() }
            fun wait(what: String, f: () -> Boolean) {
                val end = System.nanoTime() + 20_000_000_000
                while (!synchronized(t) { f() }) {
                    if (System.nanoTime() > end) throw AssertionError("waited for $what; the terminal shows:\n${synchronized(t) { t.text }}")
                    // What the terminal answers by itself (where the cursor is) goes back down the line.
                    val a = synchronized(t) { t.answers.toByteArray().also { t.answers.reset() } }
                    if (a.isNotEmpty()) { out.write(a); out.flush() }
                    Thread.sleep(50)
                }
            }
            type("echo it-is-\$((6*7))\r")
            wait("the command's answer") { t.text.contains("it-is-42") }
            type("stty size\r")
            wait("the size the terminal was opened with") { Regex("(?m)^1[12] 60$").containsMatchIn(t.text) }
            ch.setPtySize(50, 9, 500, 180)
            synchronized(t) { t.e.resize(50, 9, 10, 20) }
            type("clear; stty size\r")
            wait("the new size") { Regex("(?m)^[89] 50$").containsMatchIn(t.text) }
            val tmux = term.tmux
            if (tmux) {
                assertTrue("tmux follows the finger", synchronized(t) { t.e.isMouseTrackingActive && t.e.isAlternateBufferActive })
                type("echo \$TMUX_PANE\r")
                wait("tmux") { t.text.contains("%") }
                // Hang up in the middle of things, come back: tmux kept it.
                type("clear; echo still-here-\$((40+2))\r")
                wait("the marker") { t.text.contains("still-here-42") }
                ch.disconnect()
                reader.join(5000)
                val again = Ssh.shell(s, Ssh.command(session, true), 60, 12, 600, 240)
                val in2 = again.inputStream
                val out2 = again.outputStream
                again.connect(10_000)
                val t2 = Screen(60, 12)
                Thread { val b = ByteArray(8192); runCatching { while (true) { val n = in2.read(b); if (n < 0) break; synchronized(t2) { t2.print(b, n) } } } }.apply { isDaemon = true; start() }
                val end = System.nanoTime() + 20_000_000_000
                while (!synchronized(t2) { t2.text.contains("still-here-42") }) {
                    if (System.nanoTime() > end) throw AssertionError("tmux didn't bring the terminal back; it shows:\n${synchronized(t2) { t2.text }}")
                    Thread.sleep(50)
                }
                out2.write("tmux kill-session -t $session\r".toByteArray()); out2.flush()
                Thread.sleep(800)
                again.disconnect()
            } else {
                type("exit\r")
                reader.join(8000)
                assertEquals("the shell's own goodbye", 0, ch.exitStatus)
            }
        } finally {
            s.disconnect()
        }
    }
}
