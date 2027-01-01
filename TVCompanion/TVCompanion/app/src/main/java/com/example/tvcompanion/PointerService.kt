package com.example.tvcompanion

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

/**
 * Shows a pointer on the TV and clicks where it is. Turned on by the user in the TV's
 * Accessibility settings. It only moves or clicks when the phone app sends a command.
 */
class PointerService : AccessibilityService() {
    private var windowManager: WindowManager? = null
    private var cursor: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var screenWidth = 1920
    private var screenHeight = 1080

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        val metrics = resources.displayMetrics
        screenWidth = metrics.widthPixels
        screenHeight = metrics.heightPixels

        val size = (CURSOR_DP * metrics.density).toInt()
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val view = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xCC1565C0.toInt())
                setStroke(3, 0xFFFFFFFF.toInt())
            }
        }
        val layout = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenWidth / 2
            y = screenHeight / 2
        }
        params = layout
        cursor = view
        wm.addView(view, layout)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        cursor?.let { runCatching { windowManager?.removeView(it) } }
        cursor = null
        super.onDestroy()
    }

    /** Moves the pointer by a number of pixels, keeping it on the screen. */
    fun moveBy(dx: Int, dy: Int) {
        val layout = params ?: return
        layout.x = (layout.x + dx).coerceIn(0, screenWidth)
        layout.y = (layout.y + dy).coerceIn(0, screenHeight)
        cursor?.let { runCatching { windowManager?.updateViewLayout(it, layout) } }
    }

    /** Taps where the pointer is. */
    fun click() {
        val layout = params ?: return
        val path = Path().apply {
            moveTo(layout.x.toFloat(), layout.y.toFloat())
            lineTo(layout.x.toFloat() + 1f, layout.y.toFloat() + 1f)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 60))
            .build()
        dispatchGesture(gesture, null, null)
    }

    companion object {
        private const val CURSOR_DP = 24
        @Volatile
        var instance: PointerService? = null
    }
}
