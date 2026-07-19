package com.custom.linuxlauncher
import android.content.Context; import android.util.AttributeSet; import android.util.Log
import android.view.*; import kotlinx.coroutines.*
class X11SurfaceView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null, defStyle: Int = 0) : SurfaceView(ctx, attrs, defStyle), SurfaceHolder.Callback {
    companion object { const val CW = 1280; const val CH = 720; init { System.loadLibrary("native-lib") } }
    private external fun startFrameReader(s: Surface, h: String, p: Int)
    private external fun stopFrameReader()
    private external fun sendNativeMotionEvent(a: Int, x: Float, y: Float)
    external fun sendNativeKeyEvent(kc: Int, pr: Boolean)
    private val vs = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    @Volatile private var active = false
    var x11Host = "127.0.0.1"; var x11Port = 6001
    init {
        holder.addCallback(this); holder.setFormat(PixelFormat.RGBA_8888)
        setOnTouchListener { v, e ->
            if (v.width <= 0 || v.height <= 0) return@setOnTouchListener true
            try { sendNativeMotionEvent(e.action, (e.x / v.width) * CW, (e.y / v.height) * CH) } catch (_: Exception) {}
            true
        }
    }
    override fun surfaceCreated(h: SurfaceHolder) { val s = h.surface; if (s != null && s.isValid) { active = true; startFrameReader(s, x11Host, x11Port) } }
    override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, h: Int) {}
    override fun surfaceDestroyed(h: SurfaceHolder) { if (active) { active = false; stopFrameReader() } }
    fun release() { if (active) { active = false; stopFrameReader() }; vs.cancel(); holder.removeCallback(this) }
}
