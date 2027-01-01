package com.example.tvremote.net

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.Date

/** Client identity used for TLS with the TV. Generated once and persisted. */
class ClientIdentity(val keyPair: KeyPair, val certificate: X509Certificate) {
    val privateKey: PrivateKey get() = keyPair.private

    companion object {
        fun generate(): ClientIdentity {
            val kpg = KeyPairGenerator.getInstance("RSA")
            kpg.initialize(2048)
            val keyPair = kpg.generateKeyPair()
            val name = X500Name("CN=TVRemote")
            val notBefore = Date(System.currentTimeMillis() - 86_400_000L)
            val notAfter = Date(System.currentTimeMillis() + 20L * 365 * 86_400_000L)
            val builder = JcaX509v3CertificateBuilder(
                name,
                BigInteger(64, java.security.SecureRandom()).abs(),
                notBefore,
                notAfter,
                name,
                keyPair.public
            )
            val signer = JcaContentSignerBuilder("SHA256withRSA").build(keyPair.private)
            val cert = JcaX509CertificateConverter().getCertificate(builder.build(signer))
            return ClientIdentity(keyPair, cert)
        }
    }
}
