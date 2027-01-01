package com.example.tvremote.net

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

/** One installed app on the TV, as reported by the TV Companion app. */
data class TvApp(val packageName: String, val label: String)

/**
 * Talks to the TV Companion app (port 1029) over the local network. Messages are a 4-byte length
 * followed by UTF-8 JSON, the same framing the companion uses. The TV must show the 6-digit code,
 * which the user enters here once per connection.
 */
class CompanionClient(private val host: String) : Closeable {
    private var socket: Socket? = null
    private var input: DataInputStream? = null
    private var output: DataOutputStream? = null
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Opens the connection and checks the code. Throws if the code is wrong or the TV can't be reached. */
    suspend fun connect(code: String) = withContext(Dispatchers.IO) {
        val s = Socket()
        s.connect(InetSocketAddress(host, PORT), CONNECT_TIMEOUT_MS)
        s.soTimeout = READ_TIMEOUT_MS
        socket = s
        input = DataInputStream(BufferedInputStream(s.getInputStream()))
        output = DataOutputStream(BufferedOutputStream(s.getOutputStream()))
        val reply = request(JSONObject().put("type", "hello").put("code", code))
        if (reply.optString("type") != "hello_ok") {
            close()
            throw IOException(reply.optString("message", "The TV didn't accept the code."))
        }
    }

    val isOpen: Boolean get() = socket?.isConnected == true && socket?.isClosed == false

    suspend fun listApps(): List<TvApp> = withContext(Dispatchers.IO) {
        val reply = request(JSONObject().put("type", "list_apps"))
        val array: JSONArray = reply.optJSONArray("apps") ?: JSONArray()
        (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            TvApp(item.optString("package"), item.optString("label"))
        }
    }

    /** Opens an app on the TV. Throws with the TV's message when the app can't be opened. */
    suspend fun launch(packageName: String) = withContext(Dispatchers.IO) {
        val reply = request(JSONObject().put("type", "launch").put("package", packageName))
        if (reply.optString("type") == "error") throw IOException(reply.optString("message", "Could not open the app."))
    }

    /** Moves the pointer on the TV. Not waited on, so drags stay smooth. */
    fun move(dx: Int, dy: Int) {
        send(JSONObject().put("type", "move").put("dx", dx).put("dy", dy))
    }

    fun click() {
        send(JSONObject().put("type", "click"))
    }

    /** Sends a file to the TV. It is saved in the companion's Transfers folder. */
    suspend fun sendFile(file: File): String = withContext(Dispatchers.IO) {
        lock.withLock {
            val out = output ?: throw IOException("Not connected to the TV companion.")
            val inp = input ?: throw IOException("Not connected to the TV companion.")
            writeFrame(out, JSONObject().put("type", "file").put("name", file.name).put("size", file.length()).toString().toByteArray(Charsets.UTF_8))
            FileInputStream(file).use { fin ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = fin.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                }
            }
            out.flush()
            val reply = JSONObject(String(readFrame(inp), Charsets.UTF_8))
            if (reply.optString("type") == "error") throw IOException(reply.optString("message"))
            reply.optString("path")
        }
    }

    private fun send(json: JSONObject) {
        scope.launch {
            runCatching {
                lock.withLock {
                    val out = output ?: return@withLock
                    writeFrame(out, json.toString().toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    private suspend fun request(json: JSONObject): JSONObject = lock.withLock {
        val out = output ?: throw IOException("Not connected to the TV companion.")
        val inp = input ?: throw IOException("Not connected to the TV companion.")
        writeFrame(out, json.toString().toByteArray(Charsets.UTF_8))
        JSONObject(String(readFrame(inp), Charsets.UTF_8))
    }

    private fun writeFrame(out: DataOutputStream, bytes: ByteArray) {
        out.writeInt(bytes.size)
        out.write(bytes)
        out.flush()
    }

    private fun readFrame(inp: DataInputStream): ByteArray {
        val length = inp.readInt()
        if (length < 0 || length > MAX_MESSAGE) throw IOException("Bad message from the TV")
        val bytes = ByteArray(length)
        inp.readFully(bytes)
        return bytes
    }

    override fun close() {
        runCatching { socket?.close() }
        socket = null
        input = null
        output = null
    }

    companion object {
        const val PORT = 1029
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val READ_TIMEOUT_MS = 10_000
        private const val MAX_MESSAGE = 1_000_000
    }
}

/** The companion connection the Apps and Remote screens share. */
object ActiveCompanion {
    @Volatile
    var client: CompanionClient? = null
}
