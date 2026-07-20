package com.custom.linuxlauncher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> { startForeground(NOTIFICATION_ID, buildNotification("STARTING")); if (!running) { running = true; serviceScope.launch { runPipeline() } } }
            ACTION_STOP -> { stopPipeline(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
        }
        return START_STICKY
    }
    override fun onDestroy() { super.onDestroy(); stopPipeline(); serviceScope.cancel() }
    private fun buildNotification(s: String) = NotificationCompat.Builder(this, CHANNEL_ID).setContentTitle("Linux Desktop").setContentText(s).setSmallIcon(android.R.drawable.ic_menu_manage).setOngoing(true).build()
    private fun sendStatus(s: String) { Log.i(TAG, s); getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(s)); sendBroadcast(Intent(BROADCAST_STATUS).putExtra(EXTRA_STATUS, s)) }
