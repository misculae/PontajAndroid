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
            setPadding(0, 36, 0, 28)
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
        val info = TextView(this).apply {
            text = "Blochează domenii publicitare și de urmărire prin DNS.\n\nLimitare: reclamele video din YouTube și Spotify pot continua să apară. Filtrarea DNS nu le poate elimina în mod fiabil."
            textSize = 15f
            setPadding(0, 28, 0, 0)
        }
        root.addView(title); root.addView(status); root.addView(start); root.addView(stop); root.addView(info)
        setContentView(root)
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
