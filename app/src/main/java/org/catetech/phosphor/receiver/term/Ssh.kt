// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver.term

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.Identity
import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.Session
import com.jcraft.jsch.SocketFactory
import com.jcraft.jsch.UserInfo
import org.catetech.phosphor.receiver.data.TermInfo
import org.catetech.phosphor.receiver.net.Tailnet
import org.catetech.phosphor.receiver.net.Trouble
import java.io.IOException
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.security.PrivateKey
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.util.Base64

/** SSH's own way of writing keys and signatures down (RFC 4251 and 5656). */
object SshWire {
    const val KIND = "ecdsa-sha2-nistp256"
    /** The kinds of key a PC may show that this app can check without extra libraries. */
    private val HOST_KINDS = mapOf(
        "ecdsa-sha2-nistp256" to listOf("ecdsa-sha2-nistp256"),
        "ecdsa-sha2-nistp384" to listOf("ecdsa-sha2-nistp384"),
        "ecdsa-sha2-nistp521" to listOf("ecdsa-sha2-nistp521"),
        "ssh-rsa" to listOf("rsa-sha2-512", "rsa-sha2-256"),
    )

    fun string(b: ByteArray): ByteArray = ByteBuffer.allocate(4 + b.size).putInt(b.size).put(b).array()

    /** The public key as SSH writes it: its kind, the curve, the point. */
    fun blob(pub: ECPublicKey): ByteArray {
        fun fixed(n: BigInteger): ByteArray {
            val b = n.toByteArray().dropWhile { it == 0.toByte() }.toByteArray()
            require(b.size <= 32) { "not a P-256 key" }
            return ByteArray(32 - b.size) + b
        }
        val point = byteArrayOf(4) + fixed(pub.w.affineX) + fixed(pub.w.affineY)
        return string(KIND.toByteArray()) + string("nistp256".toByteArray()) + string(point)
    }

    /** One line, as in a .pub file or in authorized_keys. */
    fun line(pub: ECPublicKey) = "$KIND ${Base64.getEncoder().encodeToString(blob(pub))}"

    /** Java signs in ASN.1: a SEQUENCE of two INTEGERs. */
    fun numbers(der: ByteArray): Pair<BigInteger, BigInteger> {
        var i = 0
        fun byte(): Int {
            require(i < der.size) { "a signature that ends too soon" }
            return der[i++].toInt() and 0xff
        }
        fun length(): Int {
            val b = byte()
            if (b < 0x80) return b
            require(b and 0x7f in 1..2) { "a signature of an impossible size" }
            var n = 0
            repeat(b and 0x7f) { n = (n shl 8) or byte() }
            return n
        }
        fun number(): BigInteger {
            require(byte() == 0x02) { "not a signature" }
            val n = length()
            require(n in 1..(der.size - i)) { "not a signature" }
            return BigInteger(der.copyOfRange(i, i + n)).also { i += n }
        }
        require(byte() == 0x30) { "not a signature" }
        require(length() == der.size - i) { "not a signature" }
        val r = number()
        val s = number()
        require(i == der.size && r.signum() > 0 && s.signum() > 0) { "not a signature" }
        return r to s
    }

    /** SSH wants the kind and the two numbers, each with its length in front. */
    fun signature(der: ByteArray): ByteArray {
        val (r, s) = numbers(der)
        return string(KIND.toByteArray()) + string(string(r.toByteArray()) + string(s.toByteArray()))
    }

    /** "kind base64": the key's own bytes, and how to ask the PC to prove it holds it.
     *  Nothing for a kind this app can't check, or for a line that isn't a key. */
    fun hostKey(line: String): Pair<List<String>, ByteArray>? {
        val p = line.trim().split(' ').filter { it.isNotEmpty() }
        if (p.size < 2) return null
        val ask = HOST_KINDS[p[0]] ?: return null
        val raw = runCatching { Base64.getDecoder().decode(p[1]) }.getOrNull() ?: return null
        // The key says its own kind again in its first field. They have to agree.
        val kind = p[0].toByteArray()
        if (raw.size < 4 + kind.size || !raw.copyOfRange(0, 4 + kind.size).contentEquals(string(kind))) return null
        return ask to raw
    }
}

/** This phone's SSH key. The private half stays in Android's key store; this only asks it to sign. */
class KeyIdentity(private val key: PrivateKey, pub: ECPublicKey) : Identity {
    private val blob = SshWire.blob(pub)
    override fun setPassphrase(passphrase: ByteArray?) = true
    override fun getPublicKeyBlob() = blob
    @Deprecated("the library's older call", ReplaceWith("getSignature(data, alg)"))
    override fun getSignature(data: ByteArray): ByteArray? = runCatching {
        SshWire.signature(Signature.getInstance("SHA256withECDSA").run { initSign(key); update(data); sign() })
    }.getOrNull()
    @Suppress("DEPRECATION")
    override fun getSignature(data: ByteArray, alg: String?): ByteArray? = getSignature(data)
    override fun getAlgName() = SshWire.KIND
    override fun getName() = "Phosphor Receiver"
    override fun isEncrypted() = false
    override fun clear() {}
}

/** The PC's own SSH keys, as it told them when it was paired. No others are accepted, and
 *  nobody is asked to compare fingerprints: pairing already proved which PC this is. */
class Pinned(lines: List<String>) : HostKeyRepository {
    private val keys = lines.mapNotNull(SshWire::hostKey)
    /** What to ask the PC to prove itself with, best first. */
    val ask: List<String> = keys.flatMap { it.first }.distinct().sortedBy { ORDER.indexOf(it).let { i -> if (i < 0) 99 else i } }

    override fun check(host: String?, key: ByteArray?) =
        if (key != null && keys.any { it.second.contentEquals(key) }) HostKeyRepository.OK else HostKeyRepository.CHANGED
    override fun add(hostkey: HostKey?, ui: UserInfo?) {}
    override fun remove(host: String?, type: String?) {}
    override fun remove(host: String?, type: String?, key: ByteArray?) {}
    override fun getKnownHostsRepositoryID() = "paired"
    override fun getHostKey(): Array<HostKey> = getHostKey(null, null)
    override fun getHostKey(host: String?, type: String?): Array<HostKey> =
        keys.mapNotNull { runCatching { HostKey(host ?: "pc", it.second) }.getOrNull() }.filter { type == null || it.type == type }.toTypedArray()

    private companion object {
        val ORDER = listOf("ecdsa-sha2-nistp256", "ecdsa-sha2-nistp384", "ecdsa-sha2-nistp521", "rsa-sha2-512", "rsa-sha2-256")
    }
}

object Ssh {
    /** What runs on the PC: tmux if it's there, so that the terminal outlives the connection
     *  and the same one comes back next time; the account's own shell if not. */
    fun command(session: String, mouse: Boolean): String {
        val name = session.filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' || it == '-' }.take(32).ifEmpty { "main" }
        // tmux's mouse mode is what lets a finger scroll back. It's set for this session only.
        val m = if (mouse) " \\; set-option -q mouse on" else ""
        return "exec /bin/sh -c 'command -v tmux >/dev/null 2>&1 && exec tmux -u new-session -A -s $name$m; exec \"\${SHELL:-/bin/sh}\" -l'"
    }

    /** Only the same addresses as for the screen: Tailscale's, and the home network if allowed. */
    private class Sockets(val lan: Boolean) : SocketFactory {
        override fun createSocket(host: String, port: Int): Socket {
            var last: IOException? = null
            for (a in Tailnet.find(host, lan)) {
                val s = Socket()
                try {
                    s.tcpNoDelay = true
                    s.connect(InetSocketAddress(a, port), 6000)
                    return s
                } catch (e: IOException) {
                    last = e
                    runCatching { s.close() }
                }
            }
            throw Trouble("The PC's terminal doesn't answer. Is the PC on and awake? Is Tailscale on for both? On the PC, Phosphor Remote shows whether its SSH server is on and the firewall lets your devices through. (${last?.message})")
        }
        override fun getInputStream(socket: Socket) = socket.getInputStream()
        override fun getOutputStream(socket: Socket) = socket.getOutputStream()
    }

    /** Connects and signs in. Blocks; not for the main thread. */
    fun connect(host: String, term: TermInfo, id: Identity, lan: Boolean): Session {
        val pinned = Pinned(term.keys)
        if (pinned.ask.isEmpty()) {
            throw Trouble("The PC only has SSH keys of a kind this app can't check yet (Ed25519). An ECDSA or RSA host key on the PC makes the terminal work; the screen works without.")
        }
        val j = JSch()
        j.hostKeyRepository = pinned
        j.addIdentity(id, null)
        val s = j.getSession(term.user, host, term.port)
        s.setSocketFactory(Sockets(lan))
        // What every Android since 10 can do by itself, and what the PC is asked to prove.
        s.setConfig("StrictHostKeyChecking", "yes")
        s.setConfig("PreferredAuthentications", "publickey")
        s.setConfig("PubkeyAcceptedAlgorithms", SshWire.KIND)
        s.setConfig("server_host_key", pinned.ask.joinToString(","))
        s.setConfig("kex", "ecdh-sha2-nistp256,ecdh-sha2-nistp384,ecdh-sha2-nistp521,diffie-hellman-group16-sha512,diffie-hellman-group14-sha256")
        for (way in listOf("c2s", "s2c")) {
            s.setConfig("cipher.$way", "aes256-gcm@openssh.com,aes128-gcm@openssh.com,aes256-ctr,aes128-ctr")
            s.setConfig("mac.$way", "hmac-sha2-256-etm@openssh.com,hmac-sha2-512-etm@openssh.com,hmac-sha2-256,hmac-sha2-512")
        }
        s.setServerAliveInterval(15_000)
        s.setServerAliveCountMax(3)
        try {
            s.connect(12_000)
        } catch (e: JSchException) {
            runCatching { s.disconnect() }
            throw trouble(e)
        }
        return s
    }

    /** A terminal on the connection, of the size the screen has. */
    fun shell(s: Session, command: String, cols: Int, rows: Int, w: Int, h: Int): ChannelExec {
        val c = s.openChannel("exec") as ChannelExec
        c.setPty(true)
        c.setPtyType("xterm-256color", cols, rows, w, h)
        c.setCommand(command)
        return c
    }

    fun trouble(e: Exception): Trouble {
        generateSequence(e as Throwable) { it.cause }.filterIsInstance<Trouble>().firstOrNull()?.let { return it }
        val m = e.message.orEmpty()
        return Trouble(
            when {
                m.contains("HostKey", true) || m.contains("host key", true) ->
                    "This isn't the PC you paired with: its SSH server shows another key. If the PC was set up anew, remove it here and pair once more."
                m.contains("Auth", true) || m.contains("USERAUTH", true) ->
                    "The PC didn't accept this phone's key for a terminal. On the PC, in Phosphor Remote, open this device and check that it may open a terminal, or pair it again."
                m.contains("timeout", true) || m.contains("timed out", true) -> "The PC's terminal didn't answer in time. Is the PC awake, and Tailscale on for both?"
                m.contains("Algorithm negotiation", true) ->
                    "The PC's SSH server and this app have no way of encrypting in common. ($m)"
                else -> "No terminal came about ($m)."
            },
        )
    }
}
