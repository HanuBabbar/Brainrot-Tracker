package com.rogue.brainrottracker.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.WindowManager

/**
 * Draws a full-screen translucent dimming scrim over the currently focused tracked app using an
 * AccessibilityService overlay window (TYPE_ACCESSIBILITY_OVERLAY needs no extra permission
 * beyond the accessibility service itself). Touch passes straight through to the app below.
 *
 * Note: An overlay window cannot apply a true color/grayscale matrix to pixels rendered by
 * another app, so this renders a subtle progressive dim scrim instead.
 *
 * All WindowManager and View mutations are marshaled onto the main thread.
 */
class ScreenFilterOverlay(private val service: AccessibilityService) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    @Volatile
    private var overlayView: FilterView? = null

    @Volatile
    private var intensity: Float = 0f

    private inner class FilterView(context: Context) : View(context) {
        @Volatile
        private var scrimColor: Int = Color.TRANSPARENT

        fun setIntensity(value: Float) {
            val alpha = (value * 90f).toInt().coerceIn(0, 90)
            scrimColor = Color.argb(alpha, 0, 0, 0)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawColor(scrimColor)
        }
    }

    private inline fun runOnMain(crossinline block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post { block() }
        }
    }

    fun show() {
        runOnMain {
            if (overlayView != null) {
                overlayView?.setIntensity(intensity)
                return@runOnMain
            }
            try {
                val view = FilterView(service).also { it.setIntensity(intensity) }
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                )
                windowManager.addView(view, params)
                overlayView = view
            } catch (e: Exception) {
                Log.e("BrainrotTracker", "Failed to add dim scrim overlay", e)
            }
        }
    }

    fun updateIntensity(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        intensity = clamped
        runOnMain {
            overlayView?.setIntensity(clamped)
        }
    }

    fun hide() {
        runOnMain {
            val view = overlayView ?: return@runOnMain
            try {
                windowManager.removeView(view)
            } catch (e: Exception) {
                Log.e("BrainrotTracker", "Failed to remove dim scrim overlay", e)
            }
            overlayView = null
        }
    }
}
