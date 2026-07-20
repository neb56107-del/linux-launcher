package com.custom.linuxlauncher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import java.io.File
import java.util.concurrent.TimeUnit

class LinuxOrchestrationService : Service() {

    companion object {
        private const val TAG = "LinuxService"
        private const val CHANNEL_ID = "linux_runtime"
        private const val NOTIFICATION_ID = 1
        const val ACTION_START = "com.custom.linuxlauncher.START"
        const val ACTION_STOP = "com.custom.linuxlauncher.STOP"
        const val BROADCAST_STATUS = "com.custom.linuxlauncher.STATUS"
        const val EXTRA_STATUS = "status"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var running = false
    private val processes = mutableMapOf<String, Process>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "Linux Runtime", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        Log.i(TAG, "Service created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                startForeground(NOTIFICATION_ID, buildNotification("STARTING"))
                if (!running) {
                    running = true
                    serviceScope.launch { runPipeline() }
                }
            }
            ACTION_STOP -> {
                stopPipeline()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        stopPipeline()
        serviceScope.cancel()
    }

    private fun buildNotification(status: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Linux Desktop")
            .setContentText(status)
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setOngoing(true)
            .build()
    }

    private fun sendStatus(status: String) {
        Log.i(TAG, status)
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(status))
        sendBroadcast(Intent(BROADCAST_STATUS).putExtra(EXTRA_STATUS, status))
    }

    private suspend fun runPipeline() {
        try {
            sendStatus("EXTRACTING")
            val runtimeDir = File(filesDir, "linux_runtime")
            if (!File(runtimeDir, "rootfs").exists()) {
                extractAssets(runtimeDir)
            }

            sendStatus("STARTING_VIRGL")
            val virgl = File(runtimeDir, "bin/virgl_server-arm32")
            if (virgl.exists()) {
                val p = Runtime.getRuntime().exec(arrayOf(virgl.absolutePath, "--gles", "--port", "5000"))
                processes["virgl"] = p
                delay(2000)
                if (!p.isAlive) {
                    Log.e(TAG, "VirGL exited code ${p.exitValue()}")
                    sendStatus("ERROR_VIRGL")
                    return
                }
            } else {
                Log.w(TAG, "VirGL binary not found (placeholder)")
            }

            sendStatus("STARTING_XWAYLAND")
            val xwl = File(runtimeDir, "bin/Xwayland-arm32")
            if (xwl.exists()) {
                val p = Runtime.getRuntime().exec(arrayOf(xwl.absolutePath, ":1", "-geometry", "1280x720", "-listen", "tcp"))
                processes["xwayland"] = p
                delay(3000)
                if (!p.isAlive) {
                    Log.e(TAG, "Xwayland exited code ${p.exitValue()}")
                    sendStatus("ERROR_XWAYLAND")
                    return
                }
            } else {
                Log.w(TAG, "Xwayland binary not found (placeholder)")
            }

            sendStatus("STARTING_PROOT")
            val proot = File(runtimeDir, "bin/proot-arm32")
            val rootfs = File(runtimeDir, "rootfs")
            if (proot.exists() && rootfs.exists()) {
                val p = ProcessBuilder(
                    proot.absolutePath, "-0",
                    "-b", "/dev:/dev", "-b", "/proc:/proc", "-b", "/sys:/sys",
                    "-r", rootfs.absolutePath,
                    "/bin/sh", "-c",
                    "export DISPLAY=:1 GALLIUM_DRIVER=virpipe VRENDER_RENDERER=swrast VIRGL_SERVER_PORT=5000; exec fluxbox || exec openbox"
                ).directory(runtimeDir).redirectErrorStream(true).start()
                processes["proot"] = p
                serviceScope.launch {
                    p.inputStream.bufferedReader().forEachLine { Log.d(TAG, "proot: $it") }
                    Log.i(TAG, "PRoot exited code ${p.exitValue()}")
                    sendStatus("STOPPED")
                    running = false
                }
                sendStatus("RUNNING")
            } else {
                Log.e(TAG, "PRoot or rootfs not found")
                sendStatus("ERROR_PROOT")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Pipeline error", e)
            sendStatus("ERROR_UNCAUGHT")
            running = false
        }
    }

    private fun extractAssets(runtimeDir: File) {
        runtimeDir.mkdirs()
        val binDir = File(runtimeDir, "bin")
        binDir.mkdirs()
        listOf("proot-arm32", "virgl_server-arm32", "Xwayland-arm32").forEach { name ->
            try {
                assets.open("bin/$name").use { inp ->
                    val out = File(binDir, name)
                    out.outputStream().use { inp.copyTo(it) }
                    out.setExecutable(true)
                    Log.d(TAG, "Extracted $name")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to extract $name: ${e.message}")
            }
        }
        try {
            assets.open("rootfs.tar.gz").use { inp ->
                val tp = ProcessBuilder("tar", "xzf", "-", "-C", runtimeDir.absolutePath)
                    .redirectErrorStream(true).start()
                tp.outputStream.use { inp.copyTo(it) }
                tp.waitFor()
                Log.d(TAG, "Rootfs extracted (exit ${tp.exitValue()})")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to extract rootfs: ${e.message}")
        }
    }

    private fun stopPipeline() {
        processes.forEach { (name, proc) ->
            try {
                if (proc.isAlive) {
                    proc.destroy()
                    proc.waitFor(2, TimeUnit.SECONDS)
                    if (proc.isAlive) {
                        proc.destroyForcibly()
                        proc.waitFor(1, TimeUnit.SECONDS)
                    }
                    Log.i(TAG, "Stopped $name")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error stopping $name", e)
            }
        }
        processes.clear()
        running = false
    }
}
