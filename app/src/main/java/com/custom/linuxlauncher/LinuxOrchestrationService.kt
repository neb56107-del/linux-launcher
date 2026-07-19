package com.custom.linuxlauncher
import android.app.*; import android.content.*; import android.os.*; import android.util.Log
import android.widget.Toast; import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*; java.io.*; java.net.*; java.util.concurrent.*
import java.util.concurrent.atomic.AtomicBoolean

class LinuxOrchestrationService : Service() {
    companion object {
        private const val TAG = "LinuxOrch"
        private const val CID = "linux_rt_ch", CNAME = "Linux Runtime", NID = 1001
        private const val RT = "linux_runtime", BIN = "bin", ROOT = "rootfs"
        private const val P_ROOT = "proot-arm32", P_VIRGL = "virgl_server-arm32", P_XWL = "Xwayland-arm32", ROOTFS = "rootfs.tar.gz"
        private const val DISP = "127.0.0.1:1", DNUM = ":1", GEOM = "1280x720", VPORT = "5000"
        private const val GD = "virpipe", VR = "virgl", WM = "fluxbox"
        const val A_START = "com.custom.linuxlauncher.ACTION_START"
        const val A_STOP = "com.custom.linuxlauncher.ACTION_STOP"
        const val E_STATUS = "com.custom.linuxlauncher.EXTRA_STATUS"
        const val B_STATUS = "com.custom.linuxlauncher.BROADCAST_STATUS"
    }
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var rtDir: File, binDir: File, rootDir: File, nm: NotificationManager
    private val procs = ConcurrentHashMap<String, Process>()
    private val running = AtomicBoolean(false)

    override fun onCreate() {
        super.onCreate()
        rtDir = File(filesDir, RT); binDir = File(rtDir, BIN); rootDir = File(rtDir, ROOT)
        nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CID, CNAME, NotificationManager.IMPORTANCE_LOW).apply { description="Keeps Linux alive"; setShowBadge(false); setSound(null,null); enableVibration(false) })
    }
    override fun onStartCommand(i: Intent?, f: Int, s: Int): Int {
        when (i?.action) {
            A_START -> { startForeground(NID, notif("Initializing...")); running.set(true); scope.launch { pipeline() } }
            A_STOP -> { shutdown(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); running.set(false) }
            else -> { startForeground(NID, notif("Ready")); scope.launch { pipeline() } }
        }
        return START_STICKY
    }
    override fun onDestroy() { shutdown(); scope.cancel(); running.set(false) }
    override fun onBind(i: Intent?) = null

    private fun notif(t: String): Notification {
        val pi = PendingIntent.getService(this, 0, Intent(this, LinuxOrchestrationService::class.java).apply { action = A_STOP }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CID).setContentTitle("Linux Runtime").setContentText(t).setSmallIcon(android.R.drawable.ic_menu_manage).setOngoing(true).setSilent(true).setPriority(NotificationCompat.PRIORITY_LOW).addAction(android.R.drawable.ic_delete, "Stop", pi).build()
    }
    private fun upd(t: String) { nm.notify(NID, notif(t)) }
    private fun bcast(s: String) { sendBroadcast(Intent(B_STATUS).apply { putExtra(E_STATUS, s); setPackage(packageName) }) }

    private suspend fun pipeline() {
        try {
            upd("Stage 1/4: Extracting..."); bcast("EXTRACTING")
            if (!extract()) { upd("ERROR: Extract failed"); bcast("ERROR"); checkPPK(); return }
            upd("Stage 2/4: VirGL..."); bcast("VIRGL")
            if (!startVirgl()) { upd("ERROR: VirGL failed"); bcast("ERROR"); checkPPK(); return }
            delay(1500)
            upd("Stage 3/4: Xwayland..."); bcast("XWAYLAND")
            if (!startXwl()) { upd("ERROR: Xwayland failed"); bcast("ERROR"); checkPPK(); return }
            delay(2000)
            upd("Stage 4/4: Booting..."); bcast("PROOT")
            if (!startProot()) { upd("ERROR: Boot failed"); bcast("ERROR"); checkPPK(); return }
            upd("Linux desktop running"); bcast("RUNNING")
        } catch (e: CancellationException) { upd("Stopped"); bcast("STOPPED") }
        catch (e: Exception) { upd("ERROR: ${e.message}"); bcast("ERROR"); checkPPK() }
    }

    private suspend fun extract(): Boolean = withContext(Dispatchers.IO) {
        var ok = true; binDir.mkdirs(); rootDir.mkdirs()
        for (n in listOf(P_ROOT, P_VIRGL, P_XWL)) {
            val o = File(binDir, n)
            if (o.exists() && o.length() > 0) continue
            try { assets.open("bin/$n").use { i -> o.outputStream().use { p -> i.copyTo(p) } }; o.setExecutable(true, false) }
            catch (e: IOException) { Log.e(TAG, "Extract $n failed", e); ok = false }
        }
        if (!File(rootDir, ".extracted").exists()) {
            try {
                val tb = File(rtDir, ROOTFS)
                if (!tb.exists()) assets.open(ROOTFS).use { i -> tb.outputStream().use { o -> i.copyTo(o) } }
                val p = ProcessBuilder("tar", "xzf", tb.absolutePath, "-C", rootDir.absolutePath).redirectErrorStream(true).start()
                p.inputStream.readBytes(); if (p.waitFor() == 0) { File(rootDir, ".ex
cat > app/src/main/java/com/custom/linuxlauncher/LinuxOrchestrationService.kt << 'SVCEOF'
package com.custom.linuxlauncher
import android.app.*; import android.content.*; import android.os.*; import android.util.Log
import android.widget.Toast; import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*; java.io.*; java.net.*; java.util.concurrent.*
import java.util.concurrent.atomic.AtomicBoolean

class LinuxOrchestrationService : Service() {
    companion object {
        private const val TAG = "LinuxOrch"
        private const val CID = "linux_rt_ch", CNAME = "Linux Runtime", NID = 1001
        private const val RT = "linux_runtime", BIN = "bin", ROOT = "rootfs"
        private const val P_ROOT = "proot-arm32", P_VIRGL = "virgl_server-arm32", P_XWL = "Xwayland-arm32", ROOTFS = "rootfs.tar.gz"
        private const val DISP = "127.0.0.1:1", DNUM = ":1", GEOM = "1280x720", VPORT = "5000"
        private const val GD = "virpipe", VR = "virgl", WM = "fluxbox"
        const val A_START = "com.custom.linuxlauncher.ACTION_START"
        const val A_STOP = "com.custom.linuxlauncher.ACTION_STOP"
        const val E_STATUS = "com.custom.linuxlauncher.EXTRA_STATUS"
        const val B_STATUS = "com.custom.linuxlauncher.BROADCAST_STATUS"
    }
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var rtDir: File, binDir: File, rootDir: File, nm: NotificationManager
    private val procs = ConcurrentHashMap<String, Process>()
    private val running = AtomicBoolean(false)

    override fun onCreate() {
        super.onCreate()
        rtDir = File(filesDir, RT); binDir = File(rtDir, BIN); rootDir = File(rtDir, ROOT)
        nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CID, CNAME, NotificationManager.IMPORTANCE_LOW).apply { description="Keeps Linux alive"; setShowBadge(false); setSound(null,null); enableVibration(false) })
    }
    override fun onStartCommand(i: Intent?, f: Int, s: Int): Int {
        when (i?.action) {
            A_START -> { startForeground(NID, notif("Initializing...")); running.set(true); scope.launch { pipeline() } }
            A_STOP -> { shutdown(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); running.set(false) }
            else -> { startForeground(NID, notif("Ready")); scope.launch { pipeline() } }
        }
        return START_STICKY
    }
    override fun onDestroy() { shutdown(); scope.cancel(); running.set(false) }
    override fun onBind(i: Intent?) = null

    private fun notif(t: String): Notification {
        val pi = PendingIntent.getService(this, 0, Intent(this, LinuxOrchestrationService::class.java).apply { action = A_STOP }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CID).setContentTitle("Linux Runtime").setContentText(t).setSmallIcon(android.R.drawable.ic_menu_manage).setOngoing(true).setSilent(true).setPriority(NotificationCompat.PRIORITY_LOW).addAction(android.R.drawable.ic_delete, "Stop", pi).build()
    }
    private fun upd(t: String) { nm.notify(NID, notif(t)) }
    private fun bcast(s: String) { sendBroadcast(Intent(B_STATUS).apply { putExtra(E_STATUS, s); setPackage(packageName) }) }

    private suspend fun pipeline() {
        try {
            upd("Stage 1/4: Extracting..."); bcast("EXTRACTING")
            if (!extract()) { upd("ERROR: Extract failed"); bcast("ERROR"); checkPPK(); return }
            upd("Stage 2/4: VirGL..."); bcast("VIRGL")
            if (!startVirgl()) { upd("ERROR: VirGL failed"); bcast("ERROR"); checkPPK(); return }
            delay(1500)
            upd("Stage 3/4: Xwayland..."); bcast("XWAYLAND")
            if (!startXwl()) { upd("ERROR: Xwayland failed"); bcast("ERROR"); checkPPK(); return }
            delay(2000)
            upd("Stage 4/4: Booting..."); bcast("PROOT")
            if (!startProot()) { upd("ERROR: Boot failed"); bcast("ERROR"); checkPPK(); return }
            upd("Linux desktop running"); bcast("RUNNING")
        } catch (e: CancellationException) { upd("Stopped"); bcast("STOPPED") }
        catch (e: Exception) { upd("ERROR: ${e.message}"); bcast("ERROR"); checkPPK() }
    }

    private suspend fun extract(): Boolean = withContext(Dispatchers.IO) {
        var ok = true; binDir.mkdirs(); rootDir.mkdirs()
        for (n in listOf(P_ROOT, P_VIRGL, P_XWL)) {
            val o = File(binDir, n)
            if (o.exists() && o.length() > 0) continue
            try { assets.open("bin/$n").use { i -> o.outputStream().use { p -> i.copyTo(p) } }; o.setExecutable(true, false) }
            catch (e: IOException) { Log.e(TAG, "Extract $n failed", e); ok = false }
        }
        if (!File(rootDir, ".extracted").exists()) {
            try {
                val tb = File(rtDir, ROOTFS)
                if (!tb.exists()) assets.open(ROOTFS).use { i -> tb.outputStream().use { o -> i.copyTo(o) } }
                val p = ProcessBuilder("tar", "xzf", tb.absolutePath, "-C", rootDir.absolutePath).redirectErrorStream(true).start()
                p.inputStream.readBytes(); if (p.waitFor() == 0) { File(rootDir, ".extracted").writeText("done"); tb.delete() } else ok = false
            } catch (e: IOException) { Log.e(TAG, "Untar failed", e); ok = false }
        }
        ok
    }

    private suspend fun startVirgl(): Boolean = withContext(Dispatchers.IO) {
        try {
            val b = File(binDir, P_VIRGL); if (!b.exists()) return@withContext false
            val p = ProcessBuilder(b.absolutePath, "--gles", "--port", VPORT).apply { environment()["HOME"]=filesDir.absolutePath; environment()["TMPDIR"]=cacheDir.absolutePath; redirectErrorStream(false) }.start()
            procs["virgl"] = p; pump("v", p.inputStream); pump("ve", p.errorStream); delay(500); p.isAlive
        } catch (e: IOException) { false }
    }

    private suspend fun startXwl(): Boolean = withContext(Dispatchers.IO) {
        try {
            val b = File(binDir, P_XWL); if (!b.exists()) return@withContext false
            val d = File(rtDir, "tmp"); d.mkdirs()
            val p = ProcessBuilder(b.absolutePath, DNUM, "-geometry", GEOM, "-listen", "tcp").apply { environment()["HOME"]=filesDir.absolutePath; environment()["TMPDIR"]=d.absolutePath; environment()["XDG_RUNTIME_DIR"]=d.absolutePath; redirectErrorStream(false) }.start()
            procs["xwl"] = p; pump("x", p.inputStream); pump("xe", p.errorStream); delay(1000); p.isAlive
        } catch (e: IOException) { false }
    }

    private suspend fun startProot(): Boolean = withContext(Dispatchers.IO) {
        try {
            val b = File(binDir, P_ROOT); if (!b.exists() || !rootDir.exists()) return@withContext false
            val s = """
#!/bin/sh
export DISPLAY="$DISP" GALLIUM_DRIVER="$GD" VRENDER_RENDERER="$VR" VIRGL_SERVER_PORT="$VPORT"
export HOME=/root PATH=/usr/bin:/usr/sbin:/bin:/sbin TERM=xterm-256color
echo "[LL] Checking rendering..."; command -v glxinfo >/dev/null 2>&1 && glxinfo 2>/dev/null | grep -i "direct rendering"
echo "[LL] Starting $WM..."
if command -v startfluxbox >/dev/null 2>&1; then startfluxbox
elif command -v $WM >/dev/null 2>&1; then $WM
elif command -v openbox >/dev/null 2>&1; then openbox
else echo "[LL] No WM found. apk add fluxbox"; exec /bin/sh; fi""".trimIndent()
            val p = ProcessBuilder(b.absolutePath, "-r", rootDir.absolutePath, "-b", "/dev", "-b", "/proc", "-b", "/sys", "/bin/sh", "-c", s).apply {
                environment()["DISPLAY"]=DISP; environment()["GALLIUM_DRIVER"]=GD; environment()["VRENDER_RENDERER"]=VR; environment()["VIRGL_SERVER_PORT"]=VPORT
                environment()["HOME"]="/root"; environment()["PATH"]="/usr/bin:/usr/sbin:/bin:/sbin"; redirectErrorStream(false)
            }.start()
            procs["proot"] = p; pump("p", p.inputStream); pump("pe", p.errorStream); delay(2000); p.isAlive
        } catch (e: IOException) { false }
    }

    private fun pump(t: String, s: InputStream) { scope.launch(Dispatchers.IO) { try { val r = BufferedReader(InputStreamReader(s)); var l: String?; while (r.readLine().also { l = it } != null) Log.d("LO/$t", l ?: "") } catch (_: IOException) {} } }

    private fun checkPPK() { if (procs.count { !try { it.value.isAlive } catch (_: Exception) { true } } > 0) scope.launch(Dispatchers.Main) { Toast.makeText(this@LinuxOrchestrationService, "Processes killed. Set Developer Options -> Background limit -> No limit.", Toast.LENGTH_LONG).show() } }

    private fun shutdown() { for (n in listOf("proot","xwl","virgl")) { val p = procs.remove(n) ?: continue; try { if (p.isAlive) { p.destroy(); p.waitFor(2, TimeUnit.SECONDS); if (p.isAlive) p.destroyForcibly() } } catch (_: Exception) {} }; procs.clear() }
}
