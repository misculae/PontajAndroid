package ro.misculae.stopreclame

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var stats: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 48, 36, 36)
        }
        val title = TextView(this).apply {
            text = "SOTP RECLAME\nby misculae"
            textSize = 28f
        }
        status = TextView(this).apply {
            text = "Filtrare DNS: oprit"
            textSize = 18f
            setPadding(0, 30, 0, 18)
        }
        stats = TextView(this).apply {
            textSize = 16f
            setPadding(0, 8, 0, 24)
        }
        val start = Button(this).apply {
            text = "PORNEȘTE PROTECȚIA"
            setOnClickListener {
                val intent = VpnService.prepare(this@MainActivity)
                if (intent != null) startActivityForResult(intent, 100)
                else startProtection()
            }
        }
        val stop = Button(this).apply {
            text = "OPREȘTE PROTECȚIA"
            setOnClickListener {
                stopService(Intent(this@MainActivity, AdBlockVpnService::class.java))
                status.text = "Filtrare DNS: oprit"
            }
        }
        val refresh = Button(this).apply {
            text = "ACTUALIZEAZĂ STATISTICILE"
            setOnClickListener { showStats() }
        }
        val info = TextView(this).apply {
            text = "Folosește o listă publică mare de domenii publicitare și de urmărire, descărcată la pornire.\n\nLimitări: reclamele video din YouTube și Spotify nu pot fi eliminate în mod fiabil prin DNS. Pentru test, setează DNS privat Android pe Automat sau Dezactivat; un DNS privat personalizat poate ocoli filtrarea."
            textSize = 14f
            setPadding(0, 24, 0, 0)
        }
        root.addView(title)
        root.addView(status)
        root.addView(stats)
        root.addView(start)
        root.addView(stop)
        root.addView(refresh)
        root.addView(info)
        setContentView(root)
        showStats()
    }

    private fun showStats() {
        val prefs = getSharedPreferences("sotp_stats", MODE_PRIVATE)
        val total = prefs.getInt("total", 0)
        val blocked = prefs.getInt("blocked", 0)
        val domains = prefs.getInt("domains", 0)
        stats.text = "Domenii în lista de blocare: $domains\nCereri DNS verificate: $total\nCereri blocate: $blocked"
    }

    override fun onResume() {
        super.onResume()
        if (::stats.isInitialized) showStats()
    }

    private fun startProtection() {
        startForegroundService(Intent(this, AdBlockVpnService::class.java))
        status.text = "Filtrare DNS: pornită"
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 100 && resultCode == RESULT_OK) startProtection()
    }
}
