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
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import javax.security.auth.x500.X500Principal

@Serializable
data class Pc(val key: String, val name: String, val host: String, val port: Int)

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
