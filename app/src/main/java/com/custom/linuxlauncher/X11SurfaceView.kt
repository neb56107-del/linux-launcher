package com.custom.linuxlauncher

import android.content.Context
import android.graphics.PixelFormat
import android.util.AttributeSet
import android.util.Log
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView

class X11SurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : SurfaceView(context, attrs, defStyleAttr), SurfaceHolder.Callback {

    companion object {
        private const val TAG = "X11SurfaceView"
        const val X11_CANVAS_WIDTH = 1280
        const val X11_CANVAS_HEIGHT = 720

        init {
            System.loadLibrary("native-lib")
        }
    }

    private external fun startFrameReader(surface: android.view.Surface, host: String, port: Int)
    private external fun stopFrameReader()
    private external fun sendNativeMotionEvent(action: Int, x: Float, y: Float)
    external fun sendNativeKeyEvent(keyCode: Int, isPressed: Boolean)

    @Volatile
    private var isFrameReaderRunning = false

    var x11Host: String = "127.0.0.1"
    var x11Port: Int = 6001

    init {
        Log.d(TAG, "X11SurfaceView: init")
        holder.addCallback(this)
        holder.setFormat(PixelFormat.RGBA_8888)
        setupTouchListener()
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        Log.i(TAG, "surfaceCreated — starting frame reader")
        val surface = holder.surface
        if (surface != null && surface.isValid) {
            isFrameReaderRunning = true
            startFrameReader(surface, x11Host, x11Port)
        } else {
            Log.e(TAG, "surfaceCreated — invalid surface")
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
        Log.d(TAG, "surfaceChanged — format=$format w=$w h=$h")
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        Log.i(TAG, "surfaceDestroyed — stopping frame reader")
        if (isFrameReaderRunning) {
            isFrameReaderRunning = false
            stopFrameReader()
        }
    }

    private fun setupTouchListener() {
        setOnTouchListener { view, event ->
            val vw = view.width
            val vh = view.height
            if (vw <= 0 || vh <= 0) return@setOnTouchListener true

            val x11X = (event.x / vw) * X11_CANVAS_WIDTH
            val x11Y = (event.y / vh) * X11_CANVAS_HEIGHT

            try {
                sendNativeMotionEvent(event.action, x11X, x11Y)
            } catch (e: Exception) {
                Log.e(TAG, "Error sending motion event", e)
            }
            true
        }
    }

    fun release() {
        if (isFrameReaderRunning) {
            isFrameReaderRunning = false
            stopFrameReader()
        }
        holder.removeCallback(this)
    }
}
