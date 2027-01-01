package com.example.tvremote.net

import android.content.Context
import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPair
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec

/** Saves the client certificate and key so pairing survives restarts. */
class IdentityStore(context: Context) {
    private val prefs = context.getSharedPreferences("tvremote", Context.MODE_PRIVATE)

    fun load(): ClientIdentity? {
        val keyB64 = prefs.getString(KEY_PRIVATE, null) ?: return null
        val certB64 = prefs.getString(KEY_CERT, null) ?: return null
        return runCatching {
            val privateKey = KeyFactory.getInstance("RSA")
                .generatePrivate(PKCS8EncodedKeySpec(Base64.decode(keyB64, Base64.DEFAULT)))
            val cert = CertificateFactory.getInstance("X.509")
                .generateCertificate(Base64.decode(certB64, Base64.DEFAULT).inputStream()) as X509Certificate
            ClientIdentity(KeyPair(cert.publicKey, privateKey), cert)
        }.getOrNull()
    }

    fun save(identity: ClientIdentity) {
        prefs.edit()
            .putString(KEY_PRIVATE, Base64.encodeToString(identity.privateKey.encoded, Base64.NO_WRAP))
            .putString(KEY_CERT, Base64.encodeToString(identity.certificate.encoded, Base64.NO_WRAP))
            .apply()
    }

    /** Hosts this app has already paired with, so they can reconnect without a new PIN. */
    fun pairedHosts(): Set<String> = prefs.getStringSet(KEY_PAIRED, emptySet()) ?: emptySet()

    fun markPaired(host: String) {
        prefs.edit().putStringSet(KEY_PAIRED, pairedHosts() + host).apply()
    }

    companion object {
        private const val KEY_PRIVATE = "client_private_key"
        private const val KEY_CERT = "client_cert"
        private const val KEY_PAIRED = "paired_hosts"
    }
}
