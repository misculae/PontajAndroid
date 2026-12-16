package ro.misculae.smarthome

import android.app.Activity
import android.content.Context
import android.net.wifi.WifiManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
            setPadding(20, 24, 20, 28)
            setBackgroundColor(navy)
        }
        val scroll = ScrollView(this).apply {
            setFillViewport(true)
            addView(page)
        }

        page.addView(label("BUN VENIT", 13, cyan, true))
        page.addView(label("MISCULAE", 32, Color.WHITE, true))
        page.addView(label("SMART HOME", 20, cyan, true))
        page.addView(label("Controlează-ți casa și terenul, de oriunde.", 14, Color.LTGRAY, false))
        page.addView(space(20))

        val homeTag = label("⌂   ACASĂ", 14, Color.WHITE, true)
        homeTag.background = rounded(Color.rgb(25, 55, 88), 24)
        homeTag.setPadding(18, 10, 18, 10)
        page.addView(homeTag, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        page.addView(space(14))

        val connectionCard = card()
        connection = label("●  Se verifică legătura cu ESP32...", 14, Color.LTGRAY, true)
        connectionCard.addView(connection)
        page.addView(label("DISPOZITIV", 12, cyan, true))
        ipInput = EditText(this).apply {
            hint = "Adresa IP a ESP32"
            setHintTextColor(Color.rgb(145, 163, 190))
            setTextColor(Color.WHITE)
            textSize = 15f
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT
            background = rounded(Color.rgb(29, 48, 77), 14)
            setPadding(16, 12, 16, 12)
        }
        ipInput.setText(getPreferences(Context.MODE_PRIVATE).getString("esp32_ip", "192.168.0.129"))
        connectionCard.addView(ipInput, matchWrap())
        connectionCard.addView(actionButton("⌕  CAUTĂ ESP32 ÎN REȚEA", green) { discoverEsp32() })
        connectionCard.addView(actionButton("CONECTARE", cyan) { readState() })
        page.addView(connectionCard)
        page.addView(space(20))

        page.addView(label("MONITORIZARE", 12, cyan, true))
        page.addView(label("Ventilator baie", 22, Color.WHITE, true))
        page.addView(space(8))
        val metrics = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val humidityCard = card()
        humidity = label("--%", 30, Color.WHITE, true)
        humidityCard.addView(label("UMIDITATE", 11, Color.LTGRAY, true))
        humidityCard.addView(humidity)
        val temperatureCard = card()
        temperature = label("--°C", 30, Color.WHITE, true)
        temperatureCard.addView(label("TEMPERATURĂ", 11, Color.LTGRAY, true))
        temperatureCard.addView(temperature)
        val half = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        half.marginEnd = 8
        metrics.addView(humidityCard, half)
        val half2 = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        half2.marginStart = 8
        metrics.addView(temperatureCard, half2)
        page.addView(metrics)
        page.addView(space(12))

        val fanCard = card()
        fanCard.addView(label("STAREA SISTEMULUI", 11, Color.LTGRAY, true))
        fanState = label("VENTILATOR OPRIT", 20, Color.WHITE, true)
        modeState = label("Mod: --", 14, cyan, true)
        fanCard.addView(fanState)
        fanCard.addView(modeState)
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val onButton = actionButton("PORNIT", green) { command("/on") }
        val offButton = actionButton("OPRIT", Color.rgb(190, 62, 76)) { command("/off") }
        val autoButton = actionButton("AUTO", cyan) { command("/auto") }
        val third = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        third.marginEnd = 4
        controls.addView(onButton, third)
        val third2 = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        third2.marginStart = 4
        third2.marginEnd = 4
        controls.addView(offButton, third2)
        val third3 = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        third3.marginStart = 4
        controls.addView(autoButton, third3)
        fanCard.addView(controls)
        page.addView(fanCard)
        page.addView(space(16))

        val thresholdCard = card()
        thresholdCard.addView(label("AUTOMATIZARE", 12, cyan, true))
        thresholdCard.addView(label("Praguri de umiditate", 19, Color.WHITE, true))
        thresholdCard.addView(label("Pornește ventilatorul la (%)", 13, Color.LTGRAY, true))
        startThreshold = numberInput("78")
        thresholdCard.addView(startThreshold, matchWrap())
        thresholdCard.addView(label("Oprește ventilatorul la (%)", 13, Color.LTGRAY, true))
        stopThreshold = numberInput("70")
        thresholdCard.addView(stopThreshold, matchWrap())
        thresholdCard.addView(actionButton("SALVEAZĂ SETĂRILE", cyan) { saveThresholds() })
        page.addView(thresholdCard)
        page.addView(space(20))

        page.addView(label("TEREN", 12, cyan, true))
        val landCard = card()
        landCard.addView(label("Sistem fotovoltaic", 18, Color.WHITE, true))
        landCard.addView(label("Monitorizare invertor și baterie", 14, Color.LTGRAY, false))
        landCard.addView(label("Irigare și senzori", 14, Color.LTGRAY, false))
        landCard.addView(label("Aceste module vor fi adăugate în etapele următoare.", 12, Color.rgb(150, 170, 195), false))
        page.addView(landCard)
        page.addView(space(18))
        page.addView(label("MISCULAE SMART HOME  •  versiune în dezvoltare", 11, Color.rgb(130, 150, 180), false))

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

    private fun rounded(color: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radiusDp * resources.displayMetrics.density
        }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(panel, 20)
        setPadding(18, 16, 18, 16)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.bottomMargin = 0
        layoutParams = lp
    }

    private fun numberInput(value: String): EditText = EditText(this).apply {
        setText(value)
        setTextColor(Color.WHITE)
        setHintTextColor(Color.LTGRAY)
        textSize = 18f
        inputType = InputType.TYPE_CLASS_NUMBER
        setSingleLine(true)
        background = rounded(Color.rgb(29, 48, 77), 14)
        setPadding(14, 10, 14, 10)
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) setTypeface(null, Typeface.BOLD)
            setPadding(2, 5, 2, 5)
        }

    private fun section(text: String): TextView =
        TextView(this).apply {
            this.text = text
            textSize = 18f
            setTextColor(cyan)
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(14, 14, 14, 14)
            background = rounded(panel, 16)
        }

    private fun actionButton(text: String, color: Int, action: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            background = rounded(color, 14)
            setPadding(10, 8, 10, 8)
            isAllCaps = false
            textSize = 13f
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