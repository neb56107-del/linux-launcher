package com.custom.linuxlauncher
import android.Manifest; import android.content.*; import android.content.pm.PackageManager; import android.os.*; import android.widget.*; import androidx.activity.result.contract.ActivityResultContracts; import androidx.appcompat.app.AppCompatActivity; import androidx.core.content.ContextCompat
class MainActivity : AppCompatActivity() {
    private lateinit var btnS: Button; private lateinit var btnX: Button; private lateinit var txt: TextView
    private val rcv = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { ui(i?.getStringExtra(LinuxOrchestrationService.E_STATUS) ?: "?") } }
    private val pl = registerForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) go() else Toast.makeText(this, "Notification permission needed.", Toast.LENGTH_LONG).show() }
    override fun onCreate(si: Bundle?) {
        super.onCreate(si); setContentView(R.layout.activity_main)
        btnS = findViewById(R.id.btn_start); btnX = findViewById(R.id.btn_stop); txt = findViewById(R.id.text_status)
        btnS.setOnClickListener { reqPerm() }; btnX.setOnClickListener { stop() }; ui("IDLE")
    }
    override fun onStart() { super.onStart(); val f = IntentFilter(LinuxOrchestrationService.B_STATUS); if (Build.VERSION.SDK_INT >= 33) registerReceiver(rcv, f, RECEIVER_NOT_EXPORTED) else registerReceiver(rcv, f) }
    override fun onStop() { super.onStop(); try { unregisterReceiver(rcv) } catch (_: Exception) {} }
    private fun reqPerm() { if (Build.VERSION.SDK_INT >= 33) { if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) go() else pl.launch(Manifest.permission.POST_NOTIFICATIONS) } else go() }
    private fun go() { val i = Intent(this, LinuxOrchestrationService::class.java).apply { action = LinuxOrchestrationService.A_START }; if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i); ui("STARTING"); btnS.isEnabled = false; btnX.isEnabled = true }
    private fun stop() { startService(Intent(this, LinuxOrchestrationService::class.java).apply { action = LinuxOrchestrationService.A_STOP }); ui("STOPPING"); btnS.isEnabled = true; btnX.isEnabled = false }
    private fun ui(s: String) { txt.text = "Status: $s"; val ok = s == "RUNNING"; val bad = s.startsWith("ERROR") || s == "STOPPED" || s == "IDLE"; btnS.isEnabled = bad; btnX.isEnabled = ok }
}
