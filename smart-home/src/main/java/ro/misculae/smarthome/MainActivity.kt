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
        window.statusBarColor = navy
        window.navigationBarColor = navy

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 22, 20, 30)
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.rgb(8, 20, 42), navy, Color.rgb(4, 10, 23)))
        }
        val scroll = ScrollView(this).apply {
            setFillViewport(true)
            addView(page)
        }

        val brandHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val brandIcon = ImageView(this).apply {
            setImageResource(ro.misculae.smarthome.R.drawable.ic_smart_home)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        brandHeader.addView(brandIcon, LinearLayout.LayoutParams(
            (82 * resources.displayMetrics.density).toInt(),
            (82 * resources.displayMetrics.density).toInt()
        ))
        val brandText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brandText.addView(label("MISCULAE", 29, Color.WHITE, true))
        brandText.addView(label("SMART HOME  •  CONTROL INTELIGENT", 11, cyan, true))
        brandHeader.addView(brandText)
        page.addView(brandHeader)
        page.addView(label("Casa ta, sub control. Oriunde te-ai afla.", 14, muted, false))
        page.addView(space(22))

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
        connectionCard.addView(actionButton("CONECTARE LOCALĂ", cyan) { readState() })
        connectionCard.addView(label("ACCES DE LA DISTANȚĂ • MQTT SECURIZAT", 12, cyan, true))
        mqttUserInput = EditText(this).apply {
            hint = "Utilizator MQTT"
            setHintTextColor(Color.rgb(145, 163, 190))
            setTextColor(Color.WHITE)
            textSize = 15f
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT
            background = rounded(Color.rgb(29, 48, 77), 14)
            setPadding(16, 12, 16, 12)
        }
        mqttUserInput.setText(getPreferences(Context.MODE_PRIVATE).getString("mqtt_user", "misculae_esp32"))
        connectionCard.addView(mqttUserInput, matchWrap())
        mqttPasswordInput = EditText(this).apply {
            hint = "Parola MQTT (nu se salvează)"
            setHintTextColor(Color.rgb(145, 163, 190))
            setTextColor(Color.WHITE)
            textSize = 15f
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            background = rounded(Color.rgb(29, 48, 77), 14)
            setPadding(16, 12, 16, 12)
        }
        connectionCard.addView(mqttPasswordInput, matchWrap())
        connectionCard.addView(actionButton("CONECTARE PRIN INTERNET", green) { connectMqtt() })
        page.addView(connectionCard)
        page.addView(space(20))

        page.addView(label("01  /  MONITORIZARE", 11, cyan, true))
        page.addView(label("Climat baie", 24, Color.WHITE, true))
        page.addView(space(8))
        val metrics = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val humidityCard = card()
        humidity = label("--%", 30, Color.WHITE, true)
        humidityCard.addView(label("◉  UMIDITATE", 11, muted, true))
        humidityCard.addView(humidity)
        val temperatureCard = card()
        temperature = label("--°C", 30, Color.WHITE, true)
        temperatureCard.addView(label("♨  TEMPERATURĂ", 11, muted, true))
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
        fanCard.addView(label("02  /  CONTROL VENTILATOR", 11, cyan, true))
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
        thresholdCard.addView(label("03  /  AUTOMATIZARE", 11, cyan, true))
        thresholdCard.addView(label("Reglaje umiditate", 21, Color.WHITE, true))
        thresholdCard.addView(label("Pornește ventilatorul la (%)", 13, Color.LTGRAY, true))
        startThreshold = numberInput("78")
        thresholdCard.addView(startThreshold, matchWrap())
        thresholdCard.addView(label("Oprește ventilatorul la (%)", 13, Color.LTGRAY, true))
        stopThreshold = numberInput("70")
        thresholdCard.addView(stopThreshold, matchWrap())
        thresholdCard.addView(actionButton("SALVEAZĂ SETĂRILE", cyan) { saveThresholds() })
        page.addView(thresholdCard)
        page.addView(space(20))

        page.addView(label("04  /  EXTINDERE", 11, cyan, true))
        val landCard = card()
        landCard.addView(label("Sistem fotovoltaic", 18, Color.WHITE, true))
        landCard.addView(label("Monitorizare invertor și baterie", 14, Color.LTGRAY, false))
        landCard.addView(label("Irigare și senzori", 14, Color.LTGRAY, false))
        landCard.addView(label("Aceste module vor fi adăugate în etapele următoare.", 12, Color.rgb(150, 170, 195), false))
        page.addView(landCard)
        page.addView(space(18))
        page.addView(label("MISCULAE SMART HOME   •   CONTROL SIMPLU, CASĂ INTELIGENTĂ", 10, Color.rgb(112, 137, 171), true))

        setContentView(scroll)

        // Reconectare automată la EMQX folosind parola salvată criptat pe telefon.
        val savedMqttPassword = loadMqttPassword()
        if (!savedMqttPassword.isNullOrBlank()) {
            mqttPasswordInput.setText(savedMqttPassword)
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