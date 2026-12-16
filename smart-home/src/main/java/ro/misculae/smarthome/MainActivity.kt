package ro.misculae.smarthome

import android.app.Activity
import android.content.Context
import android.net.wifi.WifiManager
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicReference

class MainActivity : Activity() {
    private val navy = Color.rgb(8, 18, 38)
    private val panel = Color.rgb(19, 39, 72)
    private val cyan = Color.rgb(0, 190, 255)
    private val green = Color.rgb(45, 220, 100)
    private val worker = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var ipInput: EditText
    private lateinit var connection: TextView
    private lateinit var humidity: TextView
    private lateinit var temperature: TextView
    private lateinit var fanState: TextView
    private lateinit var modeState: TextView
    private lateinit var startThreshold: EditText
    private lateinit var stopThreshold: EditText

    private val poll = object : Runnable {
        override fun run() {
            readState()
            handler.postDelayed(this, 5000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = navy
        window.navigationBarColor = navy

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 24, 22, 24)
            setBackgroundColor(navy)
        }
        val scroll = ScrollView(this).apply { addView(page) }

        page.addView(label("MISCULAE", 30, Color.WHITE, true))
        page.addView(label("SMART HOME", 25, cyan, true))
        page.addView(label("by MISCULAE", 14, Color.LTGRAY, false))
        page.addView(space(22))

        ipInput = EditText(this).apply {
            hint = "IP ESP32 (ex. 192.168.0.129)"
            setHintTextColor(Color.LTGRAY)
            setTextColor(Color.WHITE)
            textSize = 16f
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT
            setBackgroundColor(panel)
            setPadding(14, 8, 14, 8)
        }
        ipInput.setText(getPreferences(Context.MODE_PRIVATE).getString("esp32_ip", "192.168.0.129"))
        page.addView(ipInput, matchWrap())
        page.addView(actionButton("CAUTĂ ESP32 ÎN REȚEA", green) { discoverEsp32() })
        page.addView(actionButton("CONECTARE", cyan) { readState() })
        connection = label("Deconectat", 15, Color.LTGRAY, true)
        page.addView(connection)
        page.addView(space(16))

        page.addView(section("VENTILATOR BAIE"))
        humidity = label("Umiditate: -- %", 22, Color.WHITE, true)
        temperature = label("Temperatură: -- °C", 22, Color.WHITE, true)
        fanState = label("Ventilator: --", 18, Color.WHITE, true)
        modeState = label("Mod: --", 18, Color.WHITE, true)
        page.addView(humidity)
        page.addView(temperature)
        page.addView(fanState)
        page.addView(modeState)
        page.addView(space(12))

        page.addView(section("PRAGURI UMIDITATE"))
        page.addView(label("Pornește ventilatorul la (%)", 15, Color.WHITE, true))
        startThreshold = numberInput("78")
        page.addView(startThreshold, matchWrap())
        page.addView(label("Oprește ventilatorul la (%)", 15, Color.WHITE, true))
        stopThreshold = numberInput("70")
        page.addView(stopThreshold, matchWrap())
        page.addView(actionButton("SALVEAZĂ PRAGURILE", cyan) { saveThresholds() })
        page.addView(space(10))

        page.addView(actionButton("PORNIT MANUAL", green) { command("/on") })
        page.addView(actionButton("OPRIT", Color.rgb(220, 65, 75)) { command("/off") })
        page.addView(actionButton("AUTOMAT", cyan) { command("/auto") })
        page.addView(space(18))
        page.addView(section("ÎN CURÂND"))
        page.addView(label("Termostat centrală • Irigare grădină • Iluminat • Sistem fotovoltaic", 16, Color.LTGRAY, false))

        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        handler.post(poll)
    }

    override fun onPause() {
        handler.removeCallbacks(poll)
        super.onPause()
    }

    private fun baseUrl(): String {
        val host = ipInput.text.toString().trim().removePrefix("http://").removeSuffix("/")
        return "http://$host"
    }

    private fun request(path: String): String? {
        val host = ipInput.text.toString().trim()
        if (host.isBlank()) return null
        val connection = (URL(baseUrl() + path).openConnection() as HttpURLConnection).apply {
            connectTimeout = 2500
            readTimeout = 2500
            requestMethod = "GET"
        }
        return try {
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun readState() {
        worker.execute {
            try {
                val json = JSONObject(request("/state") ?: throw IllegalStateException("Introdu IP-ul ESP32"))
                val h = json.optString("umiditate", "--")
                val t = json.optString("temperatura", "--")
                val fanValue = json.opt("ventilator")
                val fan = when (fanValue) {
                    is Boolean -> if (fanValue) "PORNIT" else "OPRIT"
                    else -> fanValue?.toString()?.uppercase()?.let {
                        if (it == "PORNIT" || it == "ON" || it == "TRUE") "PORNIT" else "OPRIT"
                    } ?: "OPRIT"
                }
                val mode = json.optString("mod", "--")
                val start = json.optString("pornire", "78").substringBefore(".")
                val stop = json.optString("oprire", "70").substringBefore(".")
                handler.post {
                    getPreferences(Context.MODE_PRIVATE).edit().putString("esp32_ip", ipInput.text.toString().trim()).apply()
                    connection.text = "● Conectat la ESP32"
                    connection.setTextColor(green)
                    humidity.text = "Umiditate: $h %"
                    temperature.text = "Temperatură: $t °C"
                    fanState.text = "Ventilator: $fan"
                    modeState.text = "Mod: $mode"
                    if (!startThreshold.hasFocus()) startThreshold.setText(start)
                    if (!stopThreshold.hasFocus()) stopThreshold.setText(stop)
                }
            } catch (e: Exception) {
                handler.post {
                    connection.text = "● Nu se poate conecta. Verifică IP-ul și Wi-Fi-ul."
                    connection.setTextColor(Color.rgb(255, 170, 70))
                }
            }
        }
    }


    private fun discoverEsp32() {
        connection.text = "Caut ESP32 în rețeaua Wi-Fi..."
        connection.setTextColor(cyan)
        worker.execute {
            try {
                val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                val dhcp = wifi.dhcpInfo
                val deviceIp = dhcp.ipAddress
                if (deviceIp == 0) throw IllegalStateException("Telefonul nu este conectat la Wi-Fi.")
                val a = deviceIp and 0xff
                val b = (deviceIp shr 8) and 0xff
                val c = (deviceIp shr 16) and 0xff
                val d = (deviceIp shr 24) and 0xff
                val prefix = "$a.$b.$c."
                val found = AtomicReference<String?>(null)
                val latch = CountDownLatch(254)
                val scanner = Executors.newFixedThreadPool(32)
                for (host in 1..254) {
                    if (host == d) {
                        latch.countDown()
                        continue
                    }
                    scanner.execute {
                        try {
                            if (found.get() == null) {
                                val ip = prefix + host
                                val conn = (URL("http://$ip/state").openConnection() as HttpURLConnection).apply {
                                    connectTimeout = 650
                                    readTimeout = 650
                                    requestMethod = "GET"
                                }
                                try {
                                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                                    val json = JSONObject(body)
                                    if (json.has("umiditate") && json.has("temperatura")) {
                                        found.compareAndSet(null, ip)
                                    }
                                } finally {
                                    conn.disconnect()
                                }
                            }
                        } catch (_: Exception) {
                        } finally {
                            latch.countDown()
                        }
                    }
                }
                latch.await()
                scanner.shutdownNow()
                val ip = found.get()
                handler.post {
                    if (ip != null) {
                        ipInput.setText(ip)
                        getPreferences(Context.MODE_PRIVATE).edit().putString("esp32_ip", ip).apply()
                        connection.text = "ESP32 găsit la $ip"
                        connection.setTextColor(green)
                        readState()
                    } else {
                        connection.text = "Nu am găsit ESP32. Verifică dacă telefonul și ESP32 sunt pe aceeași rețea Wi-Fi."
                        connection.setTextColor(Color.rgb(255, 170, 70))
                    }
                }
            } catch (e: Exception) {
                handler.post {
                    connection.text = e.message ?: "Nu am putut căuta în rețea."
                    connection.setTextColor(Color.rgb(255, 170, 70))
                }
            }
        }
    }

    private fun saveThresholds() {
        val start = startThreshold.text.toString().toIntOrNull()
        val stop = stopThreshold.text.toString().toIntOrNull()
        if (start == null || stop == null || start !in 1..100 || stop !in 0..99 || start <= stop) {
            connection.text = "Praguri invalide: pornirea trebuie să fie mai mare decât oprirea."
            connection.setTextColor(Color.rgb(255, 170, 70))
            return
        }
        worker.execute {
            try {
                val response = request("/thresholds?start=$start&stop=$stop")
                    ?: throw IllegalStateException("Răspuns gol de la ESP32")
                if (response.trim() != "OK") throw IllegalStateException("ESP32 a refuzat pragurile: $response")
                handler.post {
                    connection.text = "Praguri trimise: pornire $start% / oprire $stop%."
                    connection.setTextColor(green)
                }
                readState()
            } catch (_: Exception) {
                handler.post {
                    connection.text = "Nu am putut salva pragurile. ESP32 trebuie actualizat pentru această comandă."
                    connection.setTextColor(Color.rgb(255, 170, 70))
                }
            }
        }
    }

    private fun command(path: String) {
        worker.execute {
            try {
                request(path)
                readState()
            } catch (_: Exception) {
                handler.post {
                    connection.text = "Comandă nereușită – verifică legătura cu ESP32."
                    connection.setTextColor(Color.rgb(255, 170, 70))
                }
            }
        }
    }

    private fun numberInput(value: String): EditText = EditText(this).apply {
        setText(value)
        setTextColor(Color.WHITE)
        setHintTextColor(Color.LTGRAY)
        textSize = 18f
        inputType = InputType.TYPE_CLASS_NUMBER
        setSingleLine(true)
        setBackgroundColor(panel)
        setPadding(14, 8, 14, 8)
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(2, 5, 2, 5)
        }

    private fun section(text: String): TextView =
        TextView(this).apply {
            this.text = text
            textSize = 18f
            setTextColor(cyan)
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(14, 14, 14, 14)
            setBackgroundColor(panel)
        }

    private fun actionButton(text: String, color: Int, action: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setBackgroundColor(color)
            setOnClickListener { action() }
        }

    private fun space(height: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, height)
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )
}