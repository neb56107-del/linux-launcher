#!/bin/sh
set -e
cd ~/linux-launcher
echo "=== Fix Script ==="

echo "[1/5] Writing LinuxOrchestrationService.kt..."
cat > app/src/main/java/com/custom/linuxlauncher/LinuxOrchestrationService.kt << 'KOTLIN_END'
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
KOTLIN_END

    private suspend fun runPipeline() {
        try {
            sendStatus("EXTRACTING")
            val rd = File(filesDir, "linux_runtime")
            if (!File(rd, "rootfs").exists()) extractAssets(rd)
            sendStatus("STARTING_VIRGL")
            val vg = File(rd, "bin/virgl_server-arm32")
            if (vg.exists()) { val p = Runtime.getRuntime().exec(arrayOf(vg.absolutePath, "--gles", "--port", "5000")); processes["virgl"] = p; delay(2000); if (!p.isAlive) { Log.e(TAG, "VirGL exit ${p.exitValue()}"); sendStatus("ERROR_VIRGL"); return } } else Log.w(TAG, "VirGL placeholder")
            sendStatus("STARTING_XWAYLAND")
            val xw = File(rd, "bin/Xwayland-arm32")
            if (xw.exists()) { val p = Runtime.getRuntime().exec(arrayOf(xw.absolutePath, ":1", "-geometry", "1280x720", "-listen", "tcp")); processes["xwayland"] = p; delay(3000); if (!p.isAlive) { Log.e(TAG, "Xwayland exit ${p.exitValue()}"); sendStatus("ERROR_XWAYLAND"); return } } else Log.w(TAG, "Xwayland placeholder")
            sendStatus("STARTING_PROOT")
            val pr = File(rd, "bin/proot-arm32"); val rf = File(rd, "rootfs")
            if (pr.exists() && rf.exists()) {
                val p = ProcessBuilder(pr.absolutePath, "-0", "-b", "/dev:/dev", "-b", "/proc:/proc", "-b", "/sys:/sys", "-r", rf.absolutePath, "/bin/sh", "-c", "export DISPLAY=:1 GALLIUM_DRIVER=virpipe VRENDER_RENDERER=swrast VIRGL_SERVER_PORT=5000; exec fluxbox || exec openbox").directory(rd).redirectErrorStream(true).start()
                processes["proot"] = p
                serviceScope.launch { p.inputStream.bufferedReader().forEachLine { Log.d(TAG, "proot: $it") }; Log.i(TAG, "PRoot exit ${p.exitValue()}"); sendStatus("STOPPED"); running = false }
                sendStatus("RUNNING")
            } else { Log.e(TAG, "PRoot/rootfs missing"); sendStatus("ERROR_PROOT") }
        } catch (e: Exception) { Log.e(TAG, "Pipeline error", e); sendStatus("ERROR_UNCAUGHT"); running = false }
    }

    private fun extractAssets(rd: File) {
        rd.mkdirs(); File(rd, "bin").mkdirs()
        listOf("proot-arm32", "virgl_server-arm32", "Xwayland-arm32").forEach { n -> try { assets.open("bin/$n").use { i -> val o = File(rd, "bin/$n"); o.outputStream().use { i.copyTo(it) }; o.setExecutable(true) } } catch (e: Exception) { Log.w(TAG, "Extract $n: ${e.message}") } }
        try { assets.open("rootfs.tar.gz").use { i -> val t = ProcessBuilder("tar", "xzf", "-", "-C", rd.absolutePath).redirectErrorStream(true).start(); t.outputStream.use { i.copyTo(it) }; t.waitFor() } } catch (e: Exception) { Log.w(TAG, "Rootfs: ${e.message}") }
    }

    private fun stopPipeline() {
        processes.forEach { (n, p) -> try { if (p.isAlive) { p.destroy(); p.waitFor(2, TimeUnit.SECONDS); if (p.isAlive) { p.destroyForcibly(); p.waitFor(1, TimeUnit.SECONDS) } } } catch (e: Exception) { Log.e(TAG, "Stop $n err", e) } }
        processes.clear(); running = false
    }
}

echo "[2/5] Fixing native-lib.cpp..."
if ! grep -q 'hardwarebuffer.h' app/src/main/cpp/native-lib.cpp; then sed -i '/#include <android\/native_window.h>/i #include <android/hardwarebuffer.h>' app/src/main/cpp/native-lib.cpp; echo "  Added hardwarebuffer.h"; fi
if ! grep -q '<time.h>' app/src/main/cpp/native-lib.cpp; then sed -i '/#include <pthread.h>/i #include <time.h>' app/src/main/cpp/native-lib.cpp; echo "  Added time.h"; fi

echo "[3/5] Creating icons..."
B64="iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8/5+hHgAHggJ/PchI7wAAAABJRU5ErkJggg=="
for d in mdpi hdpi xhdpi xxhdpi xxxhdpi; do mkdir -p app/src/main/res/mipmap-$d; for n in ic_launcher.png ic_launcher_round.png; do echo "$B64" | base64 -d > app/src/main/res/mipmap-$d/$n; done; done
mkdir -p app/src/main/res/drawable
printf '<?xml version="1.0" encoding="utf-8"?>\n<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n<path android:fillColor="#FFFFFF" android:pathData="M30,30h48v6h-48z M30,42h36v6h-36z M30,54h48v6h-48z M30,66h24v6h-24z"/>\n</vector>' > app/src/main/res/drawable/ic_launcher_foreground.xml
mkdir -p app/src/main/res/values
printf '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n<color name="ic_launcher_background">#1A1A2E</color>\n</resources>' > app/src/main/res/values/colors.xml
mkdir -p app/src/main/res/mipmap-anydpi-v26
printf '<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n<background android:drawable="@color/ic_launcher_background"/>\n<foreground android:drawable="@drawable/ic_launcher_foreground"/>\n</adaptive-icon>' > app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml
cp app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml
echo "  Done."

echo "[4/5] Patching build.yml..."
if ! grep -q 'gradle-wrapper.jar' .github/workflows/build.yml; then
sed -i '/- name: Grant execute permission for gradlew/i\      - name: Ensure Gradle wrapper JAR exists\n        run: |\n          mkdir -p gradle/wrapper\n          if [ ! -f gradle/wrapper/gradle-wrapper.jar ]; then\n            curl -fSL -o gradle/wrapper/gradle-wrapper.jar "https://raw.githubusercontent.com/gradle/gradle/v8.9.0/gradle/wrapper/gradle-wrapper.jar"\n          fi' .github/workflows/build.yml
echo "  Added wrapper step"
fi

echo "[5/5] Done! Files changed:"
git diff --stat 2>/dev/null || echo "  (git stat unavailable)"
echo ""
echo "=== ALL FIXES APPLIED ==="
