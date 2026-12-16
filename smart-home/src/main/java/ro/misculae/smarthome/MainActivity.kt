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
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.text.InputType
import android.view.View
import android.animation.ObjectAnimator
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.MqttCallback
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import java.util.UUID
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicReference
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class MainActivity : Activity() {
    private val navy = Color.rgb(6, 14, 30)
    private val panel = Color.rgb(17, 32, 57)
    private val cyan = Color.rgb(28, 196, 255)
    private val green = Color.rgb(39, 205, 132)
    private val muted = Color.rgb(157, 177, 205)
    private val panelLight = Color.rgb(24, 45, 76)
    private val worker = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var ipInput: EditText
    private lateinit var connection: TextView
    private lateinit var humidity: TextView
    private lateinit var temperature: TextView
    private lateinit var fanState: TextView
    private lateinit var fanIcon: ImageView
    private var fanRotation: ObjectAnimator? = null
    private lateinit var modeState: TextView
    private lateinit var startThreshold: EditText
    private lateinit var stopThreshold: EditText
    private lateinit var mqttUserInput: EditText
    private lateinit var mqttPasswordInput: EditText

    @Volatile private var mqttConnected = false
    @Volatile private var mqttClient: MqttClient? = null

    private val mqttHost = "sdd61a0a.aka.eu-central-1.emqxsl.com"
    private val mqttPort = 8883
    private val topicCommand = "misculae/acasa/baie/ventilator/cmd"
    private val topicState = "misculae/acasa/baie/ventilator/state"
    private val topicTelemetry = "misculae/acasa/baie/ventilator/telemetry"

    private val poll = object : Runnable {
        override fun run() {
            readState()
            handler.postDelayed(this, 5000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(5, 12, 25)
        window.navigationBarColor = Color.rgb(5, 12, 25)

        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        fun gap(v: Int) = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(1, dp(v))
        }
        fun heading(kicker: String, title: String): LinearLayout =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(label(kicker, 10, cyan, true))
                addView(label(title, 23, Color.WHITE, true))
            }
        fun metricTile(caption: String, valueView: TextView, accent: Int): LinearLayout =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(Color.rgb(17, 34, 59))
                    cornerRadius = dp(20).toFloat()
                    setStroke(dp(1), Color.rgb(39, 67, 101))
                }
                setPadding(dp(16), dp(14), dp(16), dp(14))
                addView(label(caption, 10, muted, true))
                valueView.textSize = 27f
                valueView.setTextColor(accent)
                valueView.setPadding(0, dp(7), 0, 0)
                addView(valueView)
            }

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(34))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(5, 15, 32), Color.rgb(8, 21, 42), Color.rgb(4, 10, 22))
            )
        }
        val scroll = ScrollView(this).apply {
            setFillViewport(true)
            clipToPadding = false
            addView(page)
        }

        // Antet nou: identitate vizuală și stare de conectare.
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val brandIcon = ImageView(this).apply {
            setImageResource(ro.misculae.smarthome.R.drawable.ic_smart_home)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        header.addView(brandIcon, LinearLayout.LayoutParams(dp(64), dp(64)))
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, 0, 0)
        }
        brand.addView(label("MISCULAE", 25, Color.WHITE, true))
        brand.addView(label("SMART HOME", 11, cyan, true))
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        val homePill = label("⌂  ACASĂ", 11, Color.WHITE, true).apply {
            background = rounded(Color.rgb(24, 66, 91), 30)
            setPadding(dp(13), dp(9), dp(13), dp(9))
        }
        header.addView(homePill)
        page.addView(header)
        page.addView(gap(18))

        // Climatul este acum primul element și ocupă vizual centrul ecranului.
        val climate = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(18, 68, 105), Color.rgb(15, 39, 72), Color.rgb(13, 29, 54))
            ).apply {
                cornerRadius = dp(26).toFloat()
                setStroke(dp(1), Color.rgb(46, 112, 153))
            }
            setPadding(dp(20), dp(19), dp(20), dp(20))
        }
        climate.addView(label("MONITORIZARE ÎN TIMP REAL", 10, Color.rgb(130, 222, 255), true))
        climate.addView(label("Climat interior", 25, Color.WHITE, true))
        climate.addView(label("BAIE  •  SENZOR ESP32", 10, Color.rgb(183, 208, 231), true))
        climate.addView(gap(16))
        val metrics = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        humidity = label("-- %", 28, Color.WHITE, true)
        temperature = label("-- °C", 28, Color.WHITE, true)
        val humTile = metricTile("◉  UMIDITATE", humidity, Color.rgb(83, 222, 224))
        val tempTile = metricTile("♨  TEMPERATURĂ", temperature, Color.rgb(255, 190, 104))
        val leftMetric = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) }
        val rightMetric = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) }
        metrics.addView(humTile, leftMetric)
        metrics.addView(tempTile, rightMetric)
        climate.addView(metrics)
        page.addView(climate)
        page.addView(gap(20))

        // Control ventilator, într-un panou distinct.
        page.addView(heading("CONTROL INTELIGENT", "Ventilator baie"))
        page.addView(gap(10))
        val fanCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.rgb(13, 30, 53))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.rgb(37, 75, 111))
            }
            setPadding(dp(19), dp(18), dp(19), dp(18))
        }
        val fanTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        fanIcon = ImageView(this).apply {
            setImageResource(ro.misculae.smarthome.R.drawable.ic_fan)
            scaleType = ImageView.ScaleType.FIT_CENTER
            imageTintList = android.content.res.ColorStateList.valueOf(muted)
            contentDescription = "Ventilator oprit"
        }
        fanTop.addView(fanIcon, LinearLayout.LayoutParams(dp(48), dp(48)))
        val fanLabels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fanState = label("VENTILATOR OPRIT", 18, Color.WHITE, true)
        modeState = label("Mod de funcționare: --", 12, muted, false)
        fanLabels.addView(fanState)
        fanLabels.addView(modeState)
        fanTop.addView(fanLabels)
        fanCard.addView(fanTop)
        fanCard.addView(gap(16))
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val onButton = actionButton("PORNIT", green) { command("/on") }
        val offButton = actionButton("OPRIT", Color.rgb(181, 62, 79)) { command("/off") }
        val autoButton = actionButton("AUTOMAT", Color.rgb(27, 145, 207)) { command("/auto") }
        listOf(onButton, offButton, autoButton).forEachIndexed { index, button ->
            val lp = LinearLayout.LayoutParams(0, dp(52), 1f)
            if (index > 0) lp.marginStart = dp(7)
            controls.addView(button, lp)
        }
        fanCard.addView(controls)
        page.addView(fanCard)
        page.addView(gap(20))

        // Automatizare: pragurile rămân editabile și salvabile.
        page.addView(heading("AUTOMATIZARE", "Reglaje umiditate"))
        page.addView(gap(10))
        val thresholdCard = card()
        thresholdCard.addView(label("Ventilatorul pornește și se oprește automat după pragurile stabilite.", 13, muted, false))
        thresholdCard.addView(gap(8))
        val thresholdRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val startColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val stopColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        startColumn.addView(label("PORNEȘTE LA (%)", 10, cyan, true))
        startThreshold = numberInput("78")
        startColumn.addView(startThreshold, matchWrap())
        stopColumn.addView(label("OPREȘTE LA (%)", 10, cyan, true))
        stopThreshold = numberInput("70")
        stopColumn.addView(stopThreshold, matchWrap())
        thresholdRow.addView(startColumn, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(7) })
        thresholdRow.addView(stopColumn, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(7) })
        thresholdCard.addView(thresholdRow)
        thresholdCard.addView(gap(10))
        thresholdCard.addView(actionButton("SALVEAZĂ PRAGURILE", cyan) { saveThresholds() })
        page.addView(thresholdCard)
        page.addView(gap(20))

        // Conexiunea este mutată mai jos, separat de comenzile uzuale.
        page.addView(heading("CONECTIVITATE", "Conexiune dispozitiv"))
        page.addView(gap(10))
        val connectionCard = card()
        connection = label("●  Se verifică legătura cu ESP32...", 13, Color.LTGRAY, true)
        connectionCard.addView(connection)
        connectionCard.addView(gap(8))
        ipInput = EditText(this).apply {
            hint = "Adresa IP a ESP32"
            setHintTextColor(Color.rgb(145, 163, 190))
            setTextColor(Color.WHITE)
            textSize = 15f
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT
            background = rounded(Color.rgb(29, 48, 77), 14)
            setPadding(dp(15), dp(12), dp(15), dp(12))
        }
        ipInput.setText(getPreferences(Context.MODE_PRIVATE).getString("esp32_ip", "192.168.0.129"))
        connectionCard.addView(ipInput, matchWrap())
        connectionCard.addView(actionButton("CAUTĂ ESP32 ÎN REȚEA", green) { discoverEsp32() })
        connectionCard.addView(actionButton("CONECTARE LOCALĂ", cyan) { readState() })
        connectionCard.addView(gap(8))
        connectionCard.addView(label("ACCES DE LA DISTANȚĂ  •  MQTT SECURIZAT", 10, cyan, true))
        mqttUserInput = EditText(this).apply {
            hint = "Utilizator MQTT"
            setHintTextColor(Color.rgb(145, 163, 190))
            setTextColor(Color.WHITE)
            textSize = 15f
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT
            background = rounded(Color.rgb(29, 48, 77), 14)
            setPadding(dp(15), dp(12), dp(15), dp(12))
        }
        mqttUserInput.setText(getPreferences(Context.MODE_PRIVATE).getString("mqtt_user", "misculae_esp32"))
        connectionCard.addView(mqttUserInput, matchWrap())
        mqttPasswordInput = EditText(this).apply {
            hint = "Parola MQTT (salvată securizat după conectare)"
            setHintTextColor(Color.rgb(145, 163, 190))
            setTextColor(Color.WHITE)
            textSize = 15f
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            background = rounded(Color.rgb(29, 48, 77), 14)
            setPadding(dp(15), dp(12), dp(15), dp(12))
        }
        mqttPasswordInput.setText(loadMqttPassword() ?: "")
        connectionCard.addView(mqttPasswordInput, matchWrap())
        connectionCard.addView(actionButton("CONECTARE PRIN INTERNET", green) { connectMqtt() })
        page.addView(connectionCard)
        page.addView(gap(20))

        page.addView(heading("URMĂTOARELE MODULE", "Extindere sistem"))
        page.addView(gap(10))
        val futureCard = card()
        futureCard.addView(label("⚡  Sistem fotovoltaic", 15, Color.WHITE, true))
        futureCard.addView(label("Invertor și baterie", 12, muted, false))
        futureCard.addView(gap(5))
        futureCard.addView(label("💧  Irigare inteligentă", 15, Color.WHITE, true))
        futureCard.addView(label("Electrovalve și senzori de sol", 12, muted, false))
        page.addView(futureCard)
        page.addView(gap(18))
        page.addView(label("MISCULAE SMART HOME   •   CASA TA, SUB CONTROL", 10, Color.rgb(112, 137, 171), true))

        setContentView(scroll)

        // Reconectare automată folosind parola criptată deja salvată pe telefon.
        val savedMqttPassword = loadMqttPassword()
        if (!savedMqttPassword.isNullOrBlank()) {
            handler.postDelayed({ connectMqtt() }, 500)
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(poll)
    }

    override fun onPause() {
        handler.removeCallbacks(poll)
        super.onPause()
    }

    private fun connectMqtt() {
        val username = mqttUserInput.text.toString().trim()
        val password = mqttPasswordInput.text.toString()
        if (username.isBlank() || password.isBlank()) {
            connection.text = "Introdu utilizatorul și parola MQTT."
            connection.setTextColor(Color.rgb(255, 170, 70))
            return
        }
        getPreferences(Context.MODE_PRIVATE).edit().putString("mqtt_user", username).apply()
        connection.text = "● Se conectează la EMQX prin TLS..."
        connection.setTextColor(cyan)

        worker.execute {
            try {
                val clientId = "smarthome-android-" + UUID.randomUUID().toString().replace("-", "").take(12)
                val client = MqttClient("ssl://$mqttHost:$mqttPort", clientId, MemoryPersistence())
                client.setCallback(object : MqttCallback {
                    override fun connectionLost(cause: Throwable?) {
                        mqttConnected = false
                        handler.post {
                            connection.text = "● MQTT deconectat. Se încearcă reconectarea..."
                            connection.setTextColor(Color.rgb(255, 170, 70))
                        }
                    }

                    override fun messageArrived(topic: String, message: MqttMessage) {
                        val payload = String(message.payload, Charsets.UTF_8)
                        handler.post { applyMqttMessage(topic, payload) }
                    }

                    override fun deliveryComplete(token: IMqttDeliveryToken?) {}
                })

                val options = MqttConnectOptions().apply {
                    userName = username
                    this.setPassword(password.toCharArray())
                    isCleanSession = true
                    isAutomaticReconnect = true
                    connectionTimeout = 15
                    keepAliveInterval = 30
                }
                client.connect(options)
                client.subscribe(arrayOf(topicState, topicTelemetry), intArrayOf(1, 1))

                mqttClient?.let { old ->
                    try { if (old.isConnected) old.disconnect() } catch (_: Exception) {}
                }
                mqttClient = client
                mqttConnected = true
                // Parola este păstrată criptat cu o cheie din Android Keystore.
                saveMqttPassword(password)
                handler.post {
                    mqttPasswordInput.setText("")
                    connection.text = "● Conectat la EMQX • acces prin internet activ"
                    connection.setTextColor(green)
                }
            } catch (e: Exception) {
                mqttConnected = false
                handler.post {
                    connection.text = "Conectare MQTT eșuată: ${e.message ?: "verifică datele"}"
                    connection.setTextColor(Color.rgb(255, 170, 70))
                }
            }
        }
    }

    private fun saveMqttPassword(password: String) {
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMqttKey())
            val encrypted = cipher.doFinal(password.toByteArray(Charsets.UTF_8))
            val combined = cipher.iv + encrypted
            getPreferences(Context.MODE_PRIVATE).edit()
                .putString("mqtt_password_enc", Base64.encodeToString(combined, Base64.NO_WRAP))
                .apply()
        } catch (_: Exception) {
            // Dacă stocarea securizată nu este disponibilă, parola nu se salvează.
        }
    }

    private fun loadMqttPassword(): String? {
        return try {
            val encoded = getPreferences(Context.MODE_PRIVATE)
                .getString("mqtt_password_enc", null) ?: return null
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= 12) return null
            val iv = combined.copyOfRange(0, 12)
            val encrypted = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMqttKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun getOrCreateMqttKey(): SecretKey {
        val alias = "misculae_smarthome_mqtt_key"
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(alias, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun applyMqttMessage(topic: String, payload: String) {
        try {
            val json = JSONObject(payload)
            if (topic == topicTelemetry) {
                val h = json.optString("umiditate", json.optString("humidity", "--"))
                val t = json.optString("temperatura", json.optString("temperature", "--"))
                if (h != "--") humidity.text = "Umiditate: $h %"
                if (t != "--") temperature.text = "Temperatură: $t °C"
            } else if (topic == topicState) {
                val fanValue = json.opt("ventilator") ?: json.opt("fan")
                if (fanValue != null && fanValue != JSONObject.NULL) {
                    val raw = fanValue.toString().uppercase()
                    val fan = if (raw == "PORNIT" || raw == "ON" || raw == "TRUE" || raw == "1") "PORNIT" else "OPRIT"
                    fanState.text = "Ventilator: $fan"
                    setFanVisual(fan == "PORNIT")
                }
                val mode = json.optString("mod", json.optString("mode", ""))
                if (mode.isNotBlank()) modeState.text = "Mod: $mode"
                val start = json.optString("pornire", json.optString("start", ""))
                val stop = json.optString("oprire", json.optString("stop", ""))
                if (start.isNotBlank() && !startThreshold.hasFocus()) startThreshold.setText(start.substringBefore("."))
                if (stop.isNotBlank() && !stopThreshold.hasFocus()) stopThreshold.setText(stop.substringBefore("."))
            }
            connection.text = if (mqttConnected) "● Conectat la EMQX • date primite prin internet" else "Date MQTT primite"
            connection.setTextColor(green)
        } catch (_: Exception) {
            // Ignorăm mesajele care nu sunt JSON; conexiunea MQTT rămâne activă.
        }
    }

    private fun publishMqtt(command: String): Boolean {
        return try {
            val client = mqttClient
            if (client == null || !client.isConnected) {
                mqttConnected = false
                false
            } else {
                val message = MqttMessage(command.toByteArray(Charsets.UTF_8)).apply { qos = 1 }
                client.publish(topicCommand, message)
                true
            }
        } catch (_: Exception) {
            false
        }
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
                    setFanVisual(fan == "PORNIT")
                    modeState.text = "Mod: $mode"
                    if (!startThreshold.hasFocus()) startThreshold.setText(start)
                    if (!stopThreshold.hasFocus()) stopThreshold.setText(stop)
                }
            } catch (e: Exception) {
                if (!mqttConnected) {
                    handler.post {
                        connection.text = "● Nu se poate conecta local. Pentru acces de la distanță conectează MQTT."
                        connection.setTextColor(Color.rgb(255, 170, 70))
                    }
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
                if (mqttConnected && publishMqtt("THRESHOLDS:$start,$stop")) {
                    handler.post {
                        connection.text = "Praguri trimise prin internet: pornire $start% / oprire $stop%."
                        connection.setTextColor(green)
                    }
                    return@execute
                }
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
        val mqttCommand = when (path) {
            "/on" -> "ON"
            "/off" -> "OFF"
            "/auto" -> "AUTO"
            "/stop" -> "STOP"
            else -> null
        }
        worker.execute {
            try {
                if (mqttCommand != null && mqttConnected && publishMqtt(mqttCommand)) {
                    handler.post {
                        connection.text = "Comandă $mqttCommand trimisă prin internet."
                        connection.setTextColor(green)
                    }
                    return@execute
                }
                request(path)
                readState()
            } catch (_: Exception) {
                handler.post {
                    connection.text = "Comandă nereușită – verifică legătura locală sau MQTT."
                    connection.setTextColor(Color.rgb(255, 170, 70))
                }
            }
        }
    }

    private fun setFanVisual(isOn: Boolean) {
        if (!::fanIcon.isInitialized) return
        fanRotation?.cancel()
        fanRotation = null
        if (isOn) {
            fanIcon.imageTintList = android.content.res.ColorStateList.valueOf(green)
            fanIcon.contentDescription = "Ventilator pornit"
            fanRotation = ObjectAnimator.ofFloat(fanIcon, View.ROTATION, 0f, 360f).apply {
                duration = 900
                repeatCount = ObjectAnimator.INFINITE
                repeatMode = ObjectAnimator.RESTART
                interpolator = LinearInterpolator()
                start()
            }
        } else {
            fanIcon.rotation = 0f
            fanIcon.imageTintList = android.content.res.ColorStateList.valueOf(muted)
            fanIcon.contentDescription = "Ventilator oprit"
        }
    }

    private fun rounded(color: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radiusDp * resources.displayMetrics.density
        }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(panel)
            cornerRadius = 22 * resources.displayMetrics.density
            setStroke((1 * resources.displayMetrics.density).toInt(), Color.rgb(37, 67, 105))
        }
        elevation = 3 * resources.displayMetrics.density
        setPadding(18, 17, 18, 17)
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
            background = GradientDrawable().apply {
                setColor(color)
                cornerRadius = 15 * resources.displayMetrics.density
                setStroke((1 * resources.displayMetrics.density).toInt(), Color.argb(55, 255, 255, 255))
            }
            elevation = 2 * resources.displayMetrics.density
            setPadding(12, 10, 12, 10)
            isAllCaps = false
            setTypeface(null, Typeface.BOLD)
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