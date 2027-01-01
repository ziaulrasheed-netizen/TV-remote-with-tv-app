package com.example.tvremote.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.tvremote.net.ActiveConnection
import com.example.tvremote.net.TvProtocol

/**
 * A small remote that floats over other apps. Drag the title bar to move it.
 * It uses the same TV connection as the main screen, and does nothing until a TV is connected.
 */
class FloatingRemoteService : Service() {
    private var windowManager: WindowManager? = null
    private var root: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (root == null) addOverlay()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        root?.let { runCatching { windowManager?.removeView(it) } }
        root = null
        super.onDestroy()
    }

    private fun startAsForeground() {
        val channelId = "floating_remote"
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(channelId, "Floating remote", NotificationManager.IMPORTANCE_LOW)
        )
        val stopIntent = PendingIntent.getService(
            this,
            0,
            Intent(this, FloatingRemoteService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Floating remote is on")
            .setContentText("Tap Stop to hide it.")
            .setOngoing(true)
            .addAction(0, "Stop", stopIntent)
            .build()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        )
    }

    private fun addOverlay() {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 300
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xEEF3F5FA.toInt())
            setPadding(12, 8, 12, 12)
        }

        // Title bar: drag to move the remote
        val handle = TextView(this).apply {
            text = "Remote  ⋮⋮"
            textSize = 13f
            setTextColor(0xFF5C6377.toInt())
            gravity = Gravity.CENTER
            setPadding(8, 6, 8, 6)
        }
        handle.setOnTouchListener(DragListener(params) { wm.updateViewLayout(column, params) })
        column.addView(handle)

        column.addView(row(key("Power", TvProtocol.KEY_POWER), key("Mute", TvProtocol.KEY_MUTE)))
        column.addView(row(key("Home", TvProtocol.KEY_HOME), key("Back", TvProtocol.KEY_BACK)))
        column.addView(row(key("Vol+", TvProtocol.KEY_VOLUME_UP), key("Vol-", TvProtocol.KEY_VOLUME_DOWN)))
        column.addView(row(blank(), key("▲", TvProtocol.KEY_DPAD_UP), blank()))
        column.addView(row(key("◀", TvProtocol.KEY_DPAD_LEFT), key("OK", TvProtocol.KEY_DPAD_CENTER), key("▶", TvProtocol.KEY_DPAD_RIGHT)))
        column.addView(row(blank(), key("▼", TvProtocol.KEY_DPAD_DOWN), blank()))

        root = column
        wm.addView(column, params)
    }

    private fun row(vararg views: View): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            views.forEach { addView(it, LinearLayout.LayoutParams(dp(64), dp(48))) }
        }

    private fun blank(): View = View(this)

    private fun key(label: String, code: Int): Button =
        Button(this).apply {
            text = label
            textSize = 12f
            isAllCaps = false
            minWidth = 0
            minHeight = 0
            setPadding(0, 0, 0, 0)
            setOnClickListener {
                if (!ActiveConnection.send(code)) {
                    Toast.makeText(this@FloatingRemoteService, "Connect to a TV first.", Toast.LENGTH_SHORT).show()
                }
            }
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    /** Moves the floating window when its title bar is dragged. */
    private class DragListener(
        private val params: WindowManager.LayoutParams,
        private val onMoved: () -> Unit
    ) : View.OnTouchListener {
        private var startX = 0f
        private var startY = 0f
        private var originX = 0
        private var originY = 0

        override fun onTouch(v: View, event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    startY = event.rawY
                    originX = params.x
                    originY = params.y
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = originX + (event.rawX - startX).toInt()
                    params.y = originY + (event.rawY - startY).toInt()
                    onMoved()
                }
            }
            return true
        }
    }

    companion object {
        const val ACTION_STOP = "com.example.tvremote.overlay.STOP"
        private const val NOTIFICATION_ID = 42
    }
}
