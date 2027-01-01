// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver.net

import java.net.Socket
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509ExtendedTrustManager

/** This phone's key. On a phone it lives in the Keystore and can't be read out, not even by
 *  this app (data/Identity.kt); tests have one in memory. */
class Identity(val cert: X509Certificate, val key: PrivateKey) {
    val fp = Fp.of(cert.encoded)
}

/** TLS where each side shows its own certificate. There's no authority: the key is who it is.
 *  The handshake itself checks that the other side holds the key it shows. */
object Tls {
    class OtherPc : CertificateException("the PC shows another key")

    private class Mine(val id: Identity) : X509ExtendedKeyManager() {
        override fun chooseClientAlias(t: Array<out String>?, i: Array<out Principal>?, s: Socket?) = "me"
        override fun chooseEngineClientAlias(t: Array<out String>?, i: Array<out Principal>?, e: SSLEngine?) = "me"
        override fun getCertificateChain(a: String?) = arrayOf(id.cert)
        override fun getPrivateKey(a: String?) = id.key
        override fun getClientAliases(t: String?, i: Array<out Principal>?) = arrayOf("me")
        override fun getServerAliases(t: String?, i: Array<out Principal>?): Array<String>? = null
        override fun chooseServerAlias(t: String?, i: Array<out Principal>?, s: Socket?): String? = null
    }

    /** With [expected], any other PC is refused before a word is said. Without it (pairing by
     *  typing), the pairing code proves the key a moment later. */
    private class ByKey(val expected: Fp?) : X509ExtendedTrustManager() {
        private fun check(c: Array<out X509Certificate>?) {
            val first = c?.firstOrNull() ?: throw CertificateException("no certificate")
            if (expected != null && Fp.of(first.encoded) != expected) throw OtherPc()
        }
        override fun checkServerTrusted(c: Array<out X509Certificate>?, a: String?) = check(c)
        override fun checkServerTrusted(c: Array<out X509Certificate>?, a: String?, s: Socket?) = check(c)
        override fun checkServerTrusted(c: Array<out X509Certificate>?, a: String?, e: SSLEngine?) = check(c)
        private fun never(): Nothing = throw CertificateException("this phone is never a server")
        override fun checkClientTrusted(c: Array<out X509Certificate>?, a: String?) = never()
        override fun checkClientTrusted(c: Array<out X509Certificate>?, a: String?, s: Socket?) = never()
        override fun checkClientTrusted(c: Array<out X509Certificate>?, a: String?, e: SSLEngine?) = never()
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    fun context(me: Identity, expected: Fp?): SSLContext =
        SSLContext.getInstance("TLSv1.3").apply { init(arrayOf(Mine(me)), arrayOf(ByKey(expected)), null) }
}
