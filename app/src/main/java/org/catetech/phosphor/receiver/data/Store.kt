// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver.data

import android.content.Context
import android.provider.Settings.Global
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.catetech.phosphor.receiver.net.Identity
import org.catetech.phosphor.receiver.net.Quality
import org.catetech.phosphor.receiver.net.tame
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import javax.security.auth.x500.X500Principal

/** How to open a terminal on a PC, as the PC said when it was paired: the account, the SSH
 *  server's port, and the PC's own SSH keys. No others are accepted afterwards. */
@Serializable
data class TermInfo(val user: String, val port: Int, val keys: List<String>, val tmux: Boolean = false) {
    /** Only what can be what it says it is. The PC is trusted, but a damaged answer isn't used. */
    fun checked(): TermInfo? = takeIf {
        Regex("[A-Za-z_][A-Za-z0-9_.-]{0,63}\\$?").matches(user) && port in 1..65535 && keys.size in 1..8 &&
            keys.all { k -> k.length <= 2048 && Regex("[a-z0-9@.-]+ [A-Za-z0-9+/=]+").matches(k) }
    }
}

@Serializable
data class Pc(val key: String, val name: String, val host: String, val port: Int, val term: TermInfo? = null)

@Serializable
data class Prefs(
    /** What PCs call this phone */
    val name: String = "",
    val tapToClick: Boolean = false,
    /** The pointer goes to the finger instead of moving like on a trackpad. */
    val jump: Boolean = false,
    val speed: Float = 1.4f,
    val swap: Boolean = false,
    val buzz: Boolean = true,
    val quality: Quality = Quality.BALANCED,
    val lan: Boolean = false,
    /** Android shows no picture of the app and allows no screenshots of it. */
    val secret: Boolean = false,
    /** Minutes until this phone's unlock is asked for again before a PC is opened.
     *  0: every time. Below 0: never. */
    val lock: Int = 5,
    /** The terminal's letters, in sp */
    val font: Int = 13,
    /** Which tmux session the terminal opens or comes back to */
    val tmux: String = "main",
    /** A finger scrolls back in tmux (its mouse mode, for that session) */
    val tmuxMouse: Boolean = true,
)

/** Everything this app remembers: the PCs it's paired with (no secrets: their public keys'
 *  fingerprints and addresses) and the settings. Excluded from backups. */
class Store(private val ctx: Context) {
    private val p = ctx.getSharedPreferences("receiver", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    var pcs: List<Pc>
        get() = p.getString("pcs", null)?.let { runCatching { json.decodeFromString<List<Pc>>(it) }.getOrNull() } ?: emptyList()
        set(v) = p.edit().putString("pcs", json.encodeToString(v)).apply()

    var prefs: Prefs
        get() {
            val s = p.getString("prefs", null)?.let { runCatching { json.decodeFromString<Prefs>(it) }.getOrNull() } ?: Prefs()
            return if (s.name.isBlank()) s.copy(name = phoneName()) else s
        }
        set(v) = p.edit().putString("prefs", json.encodeToString(v)).apply()

    private fun phoneName(): String =
        tame(Global.getString(ctx.contentResolver, Global.DEVICE_NAME)?.takeIf { it.isNotBlank() } ?: Build.MODEL ?: "My phone")

    companion object {
        private const val ALIAS = "phosphor-receiver"
        private const val SSH = "phosphor-receiver-ssh"

        /** This phone's key for terminals, a second one of its own. Its public half goes to a
         *  PC when pairing, into that account's authorized_keys; the private half never leaves
         *  Android's key store. Slow the first time; not on the main thread. */
        @Synchronized
        fun sshKey(): KeyPair {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (!ks.containsAlias(SSH)) {
                KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
                    initialize(
                        KeyGenParameterSpec.Builder(SSH, KeyProperties.PURPOSE_SIGN)
                            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                            .setDigests(KeyProperties.DIGEST_SHA256)
                            .setCertificateSubject(X500Principal("CN=Phosphor Receiver terminal"))
                            .build(),
                    )
                }.generateKeyPair()
            }
            return KeyPair(ks.getCertificate(SSH).publicKey, ks.getKey(SSH, null) as PrivateKey)
        }

        /** This phone's key, made once inside Android's Keystore. It can sign, and can't be
         *  read out by anyone, this app included. Slow the first time; not on the main thread. */
        @Synchronized
        fun identity(): Identity {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (!ks.containsAlias(ALIAS)) {
                KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
                    initialize(
                        KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                            // TLS hashes by itself and asks for a plain signature
                            .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512)
                            .setCertificateSubject(X500Principal("CN=Phosphor Receiver"))
                            .build(),
                    )
                }.generateKeyPair()
            }
            return Identity(ks.getCertificate(ALIAS) as X509Certificate, ks.getKey(ALIAS, null) as PrivateKey)
        }
    }
}
