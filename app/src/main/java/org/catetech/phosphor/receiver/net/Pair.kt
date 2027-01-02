// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver.net

import java.net.InetAddress
import java.net.URLDecoder
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** SHA-256 of a device's certificate: who it is. */
@JvmInline
value class Fp(val hex: String) {
    val bytes: ByteArray get() = ByteArray(32) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    companion object {
        fun of(cert: ByteArray) = Fp(hex(MessageDigest.getInstance("SHA-256").digest(cert)).uppercase())
        fun parse(t: String): Fp? = t.takeIf { it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F' } }?.let { Fp(it.uppercase()) }
    }
}

fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

/** Pairing, as in phosphor-remote's src/pair.rs: the code never travels, each side proves
 *  that it knows it, over both keys. */
object Pair {
    private const val LETTERS = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    const val SCHEME = "phosphor+remote://pair?"

    fun tidy(typed: String): String? = typed.filter { !it.isWhitespace() && it != '-' }.uppercase()
        .replace('O', '0').replace('I', '1').replace('L', '1')
        .takeIf { it.length == 16 && it.all { c -> c in LETTERS } }

    private fun proof(code: String, side: String, phone: Fp, pc: Fp): ByteArray {
        val m = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(code.toByteArray(), "HmacSHA256")) }
        m.update("phosphor remote pairing 1 $side".toByteArray())
        m.update(phone.bytes)
        return m.doFinal(pc.bytes)
    }
    fun mine(code: String, phone: Fp, pc: Fp) = hex(proof(code, "viewer", phone, pc))
    fun theirsFits(code: String, phone: Fp, pc: Fp, shown: String): Boolean =
        Fp.parse(shown)?.let { MessageDigest.isEqual(it.bytes, proof(code, "host", phone, pc)) } ?: false
}

/** What the QR code holds. */
data class PairLink(val address: String, val port: Int, val key: Fp, val code: String, val name: String) {
    companion object {
        fun read(t: String): PairLink? {
            val s = t.trim()
            if (!s.startsWith(Pair.SCHEME)) return null
            val q = s.removePrefix(Pair.SCHEME).split('&').mapNotNull { p ->
                val i = p.indexOf('=')
                // "+" is a plus here, not a space
                if (i < 0) null else runCatching { p.take(i) to URLDecoder.decode(p.substring(i + 1).replace("+", "%2B"), "UTF-8") }.getOrNull()
            }.toMap()
            if (q["v"] != "1") return null
            return PairLink(
                address = q["a"]?.takeIf { Tailnet.isAddress(it) } ?: return null,
                port = q["p"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null,
                key = Fp.parse(q["k"] ?: "") ?: return null,
                code = Pair.tidy(q["c"] ?: "") ?: return null,
                name = tame(q["n"] ?: ""),
            )
        }
    }
}

object Tailnet {
    /** Written as numbers, so that nothing is looked up. */
    fun isAddress(t: String) = Regex("""\d{1,3}(\.\d{1,3}){3}""").matches(t) || (t.contains(':') && t.all { it in "0123456789abcdefABCDEF:." })

    /** Tailscale's own ranges: 100.64.0.0/10 and fd7a:115c:a1e0::/48. */
    fun has(a: InetAddress): Boolean {
        val b = a.address.map { it.toInt() and 0xff }
        return when (b.size) {
            4 -> b[0] == 100 && b[1] and 0xc0 == 64
            16 -> b.take(6) == listOf(0xfd, 0x7a, 0x11, 0x5c, 0xa1, 0xe0)
            else -> false
        }
    }
    private fun home(a: InetAddress) = a.isSiteLocalAddress || a.isLinkLocalAddress || (a.address.size == 16 && a.address[0].toInt() and 0xfe == 0xfc)

    fun allowed(a: InetAddress, lan: Boolean) = has(a) || (lan && home(a))

    /** "100.1.2.3", "my-pc", "my-pc:8769" */
    fun split(t: String): kotlin.Pair<String, Int> {
        val s = t.trim()
        if (s.count { it == ':' } > 1 && !s.startsWith("[")) return s to Wire.PORT
        val p = s.substringAfterLast(':', "").toIntOrNull()
        return if (p != null && p in 1..65535) s.substringBeforeLast(':').trim('[', ']') to p else s.trim('[', ']') to Wire.PORT
    }

    /** For tests: an address that may be used although it isn't Tailscale's. */
    internal var alsoAllowed: InetAddress? = null

    /** Where a PC is, among the addresses this app connects to at all. */
    fun find(host: String, lan: Boolean): List<InetAddress> {
        alsoAllowed?.takeIf { it.hostAddress == host }?.let { return listOf(it) }
        val all = try {
            InetAddress.getAllByName(host).toList()
        } catch (_: java.io.IOException) {
            throw Trouble("There's no PC called \u201c$host\u201d on Tailscale. Is Tailscale on, here and there?")
        }
        return all.filter { allowed(it, lan) }.ifEmpty {
            throw Trouble("\u201c$host\u201d isn't on Tailscale. This app connects nowhere else, unless you allow your home network in Settings.")
        }
    }

    fun isOn(): Boolean = runCatching {
        java.net.NetworkInterface.getNetworkInterfaces().asSequence().filter { it.isUp }.flatMap { it.inetAddresses.asSequence() }.any { has(it) }
    }.getOrDefault(true)
}
