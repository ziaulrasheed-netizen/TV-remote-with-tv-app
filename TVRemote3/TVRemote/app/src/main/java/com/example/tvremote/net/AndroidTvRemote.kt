package com.example.tvremote.net

import java.math.BigInteger
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/*
 * Android TV Remote Protocol v2 client.
 *
 * Ports: 6467 = pairing (shows a 6-digit PIN on the TV), 6466 = remote control.
 * Both are TLS with mutual authentication. The TV's own certificate is not
 * verified against a CA because it is self-signed on the device; we pin it
 * through the pairing secret instead.
 *
 * Message field numbers below follow the public protocol definitions used by
 * open-source clients (e.g. androidtvremote2). They have not been verified
 * against a live TV in this build; check them first if pairing or keys fail.
 */
object TvProtocol {
    const val REMOTE_PORT = 6466
    const val PAIRING_PORT = 6467

    // KeyEvent codes (android.view.KeyEvent)
    const val KEY_HOME = 3
    const val KEY_BACK = 4
    const val KEY_DPAD_UP = 19
    const val KEY_DPAD_DOWN = 20
    const val KEY_DPAD_LEFT = 21
    const val KEY_DPAD_RIGHT = 22
    const val KEY_DPAD_CENTER = 23
    const val KEY_VOLUME_UP = 24
    const val KEY_VOLUME_DOWN = 25
    const val KEY_POWER = 26
    const val KEY_MENU = 82
    const val KEY_MEDIA_PLAY_PAUSE = 85
    const val KEY_MEDIA_STOP = 86
    const val KEY_MEDIA_NEXT = 87
    const val KEY_MEDIA_PREVIOUS = 88
    const val KEY_MEDIA_REWIND = 89
    const val KEY_MEDIA_FAST_FORWARD = 90
    const val KEY_MUTE = 164
    const val KEY_CHANNEL_UP = 166
    const val KEY_CHANNEL_DOWN = 167
    const val KEY_0 = 7 // KEYCODE_0..KEYCODE_9 are consecutive: 7..16
    const val KEY_COMMA = 55
    const val KEY_DEL = 67 // backspace
    const val KEY_SEARCH = 84 // opens the TV's search / assistant

    // Key injection directions
    const val DIRECTION_SHORT = 3
}

/** Trust-all TLS context for LAN TVs. The TV's cert is self-signed; see file header. */
private fun tlsContext(identity: ClientIdentity): SSLContext {
    val ks = KeyStore.getInstance(KeyStore.getDefaultType())
    ks.load(null, null)
    ks.setKeyEntry("client", identity.privateKey, CharArray(0), arrayOf<java.security.cert.Certificate>(identity.certificate))
    val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
    kmf.init(ks, CharArray(0))
    val trustAll = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?) {}
        override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?) {}
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
    return SSLContext.getInstance("TLS").apply {
        init(kmf.keyManagers, arrayOf(trustAll), SecureRandom())
    }
}

private fun openTls(host: String, port: Int, identity: ClientIdentity): SSLSocket {
    val socket = tlsContext(identity).socketFactory.createSocket(host, port) as SSLSocket
    socket.soTimeout = 15_000
    socket.startHandshake()
    return socket
}

/** Unsigned big-endian bytes of an RSA modulus/exponent, without the sign byte. */
private fun unsignedBytes(value: BigInteger): ByteArray {
    val b = value.toByteArray()
    return if (b.size > 1 && b[0] == 0.toByte()) b.copyOfRange(1, b.size) else b
}

/** Thrown when the TV rejects the PIN or the pairing fails. */
class PairingException(message: String) : Exception(message)

object TvPairing {
    /**
     * Pairs with the TV. [enterPin] is called once the TV shows its 6-digit code
     * and must return that code as a hex string. Throws PairingException on failure.
     */
    suspend fun pair(
        host: String,
        identity: ClientIdentity,
        clientName: String,
        enterPin: suspend () -> String
    ) = withContext(Dispatchers.IO) {
        val socket = openTls(host, TvProtocol.PAIRING_PORT, identity)
        socket.use { s ->
            val out = s.outputStream
            val input = s.inputStream

            fun send(msg: ByteArray) {
                out.write(PbWriter.frame(msg))
                out.flush()
            }

            fun expectOk(): PbMessage {
                val msg = PbMessage.parse(input.readFrame())
                if (msg.int(2) != null && msg.int(2) != 200L) {
                    throw PairingException("TV returned status ${msg.int(2)}")
                }
                return msg
            }

            // Pairing request
            send(
                PbWriter()
                    .int(1, 2) // protocol_version
                    .int(2, 200) // status
                    .message(
                        10,
                        PbWriter()
                            .string(1, "atvremote")
                            .string(2, clientName)
                            .toByteArray()
                    )
                    .toByteArray()
            )
            expectOk()

            // Options: hexadecimal PIN, input role
            val hexEncoding = PbWriter().int(1, 3).int(2, 6).toByteArray()
            send(
                PbWriter()
                    .int(1, 2)
                    .int(2, 200)
                    .message(
                        20,
                        PbWriter()
                            .message(1, hexEncoding)
                            .int(3, 1)
                            .toByteArray()
                    )
                    .toByteArray()
            )
            expectOk()

            // Configuration: confirm the encoding and our role
            send(
                PbWriter()
                    .int(1, 2)
                    .int(2, 200)
                    .message(
                        30,
                        PbWriter()
                            .message(1, hexEncoding)
                            .int(2, 1)
                            .toByteArray()
                    )
                    .toByteArray()
            )
            expectOk()

            // User reads the PIN off the TV and types it in
            val pin = enterPin().trim()
            if (pin.length != 6 || pin.any { it.digitToIntOrNull(16) == null }) {
                throw PairingException("PIN must be 6 hex digits")
            }

            val clientPub = identity.certificate.publicKey as RSAPublicKey
            val serverCert = s.session.peerCertificates[0] as X509Certificate
            val serverPub = serverCert.publicKey as RSAPublicKey

            val nonce = pin.substring(2).chunked(2).map { it.toInt(16).toByte() }.toByteArray()
            val digest = MessageDigest.getInstance("SHA-256").apply {
                update(unsignedBytes(clientPub.modulus))
                update(unsignedBytes(clientPub.publicExponent))
                update(unsignedBytes(serverPub.modulus))
                update(unsignedBytes(serverPub.publicExponent))
                update(nonce)
            }.digest()

            // The first byte of the digest must match the first two PIN digits.
            if (digest[0].toInt() and 0xFF != pin.substring(0, 2).toInt(16)) {
                throw PairingException("Wrong PIN, please try again")
            }

            send(
                PbWriter()
                    .int(1, 2)
                    .int(2, 200)
                    .message(40, PbWriter().bytes(1, digest).toByteArray())
                    .toByteArray()
            )
            expectOk()
        }
    }
}

/** Live connection to the TV's remote control channel. */
class TvRemoteClient(
    private val host: String,
    private val identity: ClientIdentity,
    private val scope: CoroutineScope,
    /** Called when the TV drops the connection without us asking. Not called after close(). */
    private val onLost: () -> Unit = {}
) {
    private var socket: SSLSocket? = null
    private var readJob: Job? = null
    private val writeLock = Mutex()
    @Volatile private var closing = false

    val isConnected: Boolean get() = socket?.isConnected == true && socket?.isClosed == false

    suspend fun connect() = withContext(Dispatchers.IO) {
        val s = openTls(host, TvProtocol.REMOTE_PORT, identity)
        socket = s
        // Configure: protocol code 622 and our device description
        sendRaw(
            PbWriter()
                .message(
                    1,
                    PbWriter()
                        .int(1, 622)
                        .message(
                            2,
                            PbWriter()
                                .string(1, "TVRemote")
                                .string(2, "Android")
                                .int(3, 1)
                                .string(4, "1")
                                .string(5, "com.example.tvremote")
                                .string(6, "1.0")
                                .toByteArray()
                        )
                        .toByteArray()
                )
                .toByteArray()
        )
        // Wait for the TV's configure reply, then mark us as active
        PbMessage.parse(s.inputStream.readFrame())
        sendRaw(PbWriter().message(2, PbWriter().int(1, 622).toByteArray()).toByteArray())
        readJob = scope.launch(Dispatchers.IO) { readLoop() }
    }

    suspend fun sendKey(keyCode: Int, direction: Int = TvProtocol.DIRECTION_SHORT) = withContext(Dispatchers.IO) {
        sendRaw(
            PbWriter()
                .message(
                    10,
                    PbWriter()
                        .int(1, keyCode)
                        .int(2, direction)
                        .toByteArray()
                )
                .toByteArray()
        )
    }

    /** Opens an app on the TV from a deep link, e.g. "vnd.youtube://" or "https://www.netflix.com/". */
    suspend fun launchApp(link: String) = withContext(Dispatchers.IO) {
        sendRaw(PbWriter().message(90, PbWriter().string(1, link).toByteArray()).toByteArray())
    }

    fun close() {
        closing = true
        readJob?.cancel()
        runCatching { socket?.close() }
        socket = null
    }

    private suspend fun sendRaw(payload: ByteArray) = writeLock.withLock {
        val s = socket ?: throw java.io.IOException("Not connected")
        withContext(Dispatchers.IO) {
            s.outputStream.write(PbWriter.frame(payload))
            s.outputStream.flush()
        }
    }

    /** Answers the TV's keep-alive pings so the connection stays open. */
    private fun readLoop() {
        val s = socket ?: return
        try {
            while (!s.isClosed) {
                val msg = PbMessage.parse(s.inputStream.readFrame())
                val ping = msg.bytes(8)
                if (ping != null) {
                    val value = PbMessage.parse(ping).int(1) ?: 0L
                    scope.launch(Dispatchers.IO) {
                        sendRaw(PbWriter().message(9, PbWriter().int(1, value.toInt()).toByteArray()).toByteArray())
                    }
                }
            }
        } catch (_: Exception) {
            if (!closing) onLost()
            close()
        }
    }
}
