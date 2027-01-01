package com.example.tvcompanion

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.pm.PackageManager
import android.os.Environment
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.ServerSocket
import java.net.Socket

/**
 * Listens on the local network for the TV Remote phone app.
 *
 * Every message is a 4-byte length followed by UTF-8 JSON. The phone must send the 6-digit code
 * shown on this TV before it can do anything else. Without the code, the connection is closed.
 */
class CompanionService : Service() {
    private var serverThread: Thread? = null
    @Volatile private var running = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!running) {
            running = true
            serverThread = Thread({ serve() }, "tvcompanion-server").apply { start() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        runCatching { serverSocket?.close() }
        super.onDestroy()
    }

    private fun startAsForeground() {
        val channelId = "companion"
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channelId, "TV Companion", NotificationManager.IMPORTANCE_LOW)
        )
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("TV Companion is running")
            .setContentText("Waiting for the TV Remote phone app.")
            .setOngoing(true)
            .build()
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    }

    @Volatile private var serverSocket: ServerSocket? = null

    private fun serve() {
        try {
            val server = ServerSocket(PORT)
            serverSocket = server
            while (running) {
                val socket = try {
                    server.accept()
                } catch (e: IOException) {
                    break
                }
                handle(socket)
            }
        } catch (e: IOException) {
            // The port is in use or the server was closed. Nothing else to do.
        } finally {
            running = false
        }
    }

    private fun handle(socket: Socket) {
        socket.use { s ->
            val input = DataInputStream(BufferedInputStream(s.getInputStream()))
            val output = DataOutputStream(BufferedOutputStream(s.getOutputStream()))
            var authorized = false
            try {
                while (running) {
                    val length = input.readInt()
                    if (length < 0 || length > MAX_MESSAGE) break
                    val bytes = ByteArray(length)
                    input.readFully(bytes)
                    val message = JSONObject(String(bytes, Charsets.UTF_8))
                    val type = message.optString("type")

                    if (!authorized) {
                        if (type == "hello" && message.optString("code") == code) {
                            authorized = true
                            send(output, JSONObject().put("type", "hello_ok"))
                        } else {
                            send(output, JSONObject().put("type", "error").put("message", "Wrong code"))
                            break
                        }
                        continue
                    }

                    when (type) {
                        "list_apps" -> send(output, JSONObject().put("type", "apps").put("apps", listApps()))
                        "launch" -> send(output, launch(message.optString("package")))
                        "move" -> PointerService.instance?.moveBy(message.optInt("dx"), message.optInt("dy"))
                        "click" -> PointerService.instance?.click()
                        "file" -> send(output, receiveFile(input, message))
                        else -> send(output, JSONObject().put("type", "error").put("message", "Unknown command"))
                    }
                }
            } catch (e: Exception) {
                // The phone disconnected or sent something unreadable. Close this connection.
            }
        }
    }

    private fun listApps(): JSONArray {
        val pm = packageManager
        val apps = LinkedHashMap<String, String>()
        for (category in listOf(android.content.Intent.CATEGORY_LEANBACK_LAUNCHER, android.content.Intent.CATEGORY_LAUNCHER)) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
            for (info in pm.queryIntentActivities(intent, 0)) {
                val pkg = info.activityInfo.packageName
                if (pkg == packageName) continue
                apps.getOrPut(pkg) { info.loadLabel(pm).toString() }
            }
        }
        val array = JSONArray()
        apps.entries.sortedBy { it.value.lowercase() }.forEach { (pkg, label) ->
            array.put(JSONObject().put("package", pkg).put("label", label))
        }
        return array
    }

    private fun launch(packageName: String): JSONObject {
        val intent = try {
            packageManager.getLaunchIntentForPackage(packageName)
        } catch (e: Exception) {
            null
        }
        return if (intent == null) {
            JSONObject().put("type", "error").put("message", "That app isn't installed on this TV.")
        } else {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            JSONObject().put("type", "ok")
        }
    }

    /** Reads the file bytes that follow the message and saves them in this app's Transfers folder. */
    private fun receiveFile(input: DataInputStream, message: JSONObject): JSONObject {
        val size = message.optLong("size", -1L)
        val safeName = message.optString("name").replace(Regex("[^A-Za-z0-9._ -]"), "_").take(120)
        if (size < 0 || safeName.isBlank()) {
            return JSONObject().put("type", "error").put("message", "Bad file details")
        }
        val dir = getExternalFilesDir("Transfers") ?: filesDir
        dir.mkdirs()
        val target = File(dir, safeName)
        FileOutputStream(target).use { out ->
            val buffer = ByteArray(64 * 1024)
            var remaining = size
            while (remaining > 0) {
                val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                if (read < 0) throw IOException("Connection closed during transfer")
                out.write(buffer, 0, read)
                remaining -= read
            }
        }
        return JSONObject().put("type", "file_saved").put("path", target.absolutePath)
    }

    private fun send(output: DataOutputStream, json: JSONObject) {
        val bytes = json.toString().toByteArray(Charsets.UTF_8)
        output.writeInt(bytes.size)
        output.write(bytes)
        output.flush()
    }

    companion object {
        const val PORT = 1029
        private const val NOTIFICATION_ID = 7
        private const val MAX_MESSAGE = 1_000_000

        /** The 6-digit code the phone must enter. Shown on the TV's screen. */
        @Volatile
        var code: String = newCode()
            private set

        fun newCode(): String = (100_000..999_999).random().toString()

        fun regenerateCode(): String {
            code = newCode()
            return code
        }
    }
}
