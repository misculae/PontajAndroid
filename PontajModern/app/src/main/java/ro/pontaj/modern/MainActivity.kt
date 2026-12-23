package ro.pontaj.modern

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import android.util.Base64

class MainActivity : Activity() {
    private val bg = Color.rgb(16, 24, 39)
    private val panel = Color.rgb(27, 39, 58)
    private val panel2 = Color.rgb(35, 50, 72)
    private val blue = Color.rgb(77, 153, 255)
    private val green = Color.rgb(60, 205, 151)
    private val muted = Color.rgb(157, 174, 197)
    private val white = Color.WHITE
    private val prefs by lazy { getSharedPreferences("pontaj_modern_data", Context.MODE_PRIVATE) }
    private val dateFormat = SimpleDateFormat("dd.MM.yyyy", Locale("ro", "RO"))
    private var contracts = mutableListOf<String>()
    private var activeContract = "General"
    private var startDate = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }
    private var endDate = Calendar.getInstance()
    private var hourlyRate = 0.0
    private var currency = "RON"
    private lateinit var content: LinearLayout
    private lateinit var contractButton: Button
    private lateinit var periodLabel: TextView
    private lateinit var startButton: Button
    private lateinit var endButton: Button
    private lateinit var hoursValue: TextView
    private lateinit var payValue: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        contracts = prefs.getStringSet("contracts", setOf("General"))?.toMutableList() ?: mutableListOf("General")
        if (contracts.isEmpty()) contracts.add("General")
        activeContract = prefs.getString("active_contract", contracts.first()) ?: contracts.first()
        if (activeContract !in contracts) activeContract = contracts.first()
        loadSettings(); loadPeriod(); buildScreen(); showPeriod()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun rounded(color: Int, radius: Int = 18): GradientDrawable = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun contractId() = Base64.encodeToString(activeContract.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    private fun dateKey(c: Calendar) = "%04d-%02d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    private fun dataKey(c: Calendar, type: String) = "${contractId()}_${dateKey(c)}_$type"
    private fun settingKey(type: String) = "${contractId()}_$type"
    private fun loadSettings() {
        hourlyRate = prefs.getString(settingKey("rate"), "0")?.toDoubleOrNull() ?: 0.0
        currency = prefs.getString(settingKey("currency"), "RON") ?: "RON"
    }
    private fun loadPeriod() {
        val a = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        val b = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        startDate = Calendar.getInstance().apply { timeInMillis = prefs.getLong(settingKey("period_start"), a.timeInMillis) }
        endDate = Calendar.getInstance().apply { timeInMillis = prefs.getLong(settingKey("period_end"), b.timeInMillis) }
    }
    private fun savePeriod() = prefs.edit().putLong(settingKey("period_start"), startDate.timeInMillis).putLong(settingKey("period_end"), endDate.timeInMillis).commit()

    private fun label(text: String, size: Float, color: Int = white, bold: Boolean = false): TextView = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color); if (bold) typeface = Typeface.DEFAULT_BOLD
    }
    private fun button(text: String, color: Int = panel2, textColor: Int = white, action: () -> Unit): Button = Button(this).apply {
        this.text = text; setTextColor(textColor); textSize = 13f; isAllCaps = false
        background = rounded(color, 14); setPadding(dp(8), 0, dp(8), 0); setOnClickListener { action() }
    }
    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14)); background = rounded(panel)
    }
    private fun addGap(parent: LinearLayout, height: Int = 10) { parent.addView(View(this), LinearLayout.LayoutParams(1, dp(height))) }

    private fun buildScreen() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bg); setPadding(dp(16), dp(12), dp(16), dp(10)) }
        val scroll = ScrollView(this)
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val heading = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heading.addView(label("PONTAJ", 27f, white, true))
        heading.addView(label("Evidența orelor tale", 13f, muted))
        top.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
        contractButton = button("General", blue) { manageContracts() }
        top.addView(contractButton, LinearLayout.LayoutParams(-2, dp(44)))
        page.addView(top)
        addGap(page, 18)

        val periodCard = card()
        periodCard.addView(label("PERIOADA SELECTATĂ", 11f, muted, true))
        periodLabel = label("", 17f, white, true).apply { setPadding(0, dp(5), 0, dp(12)) }
        periodCard.addView(periodLabel)
        val dates = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        startButton = button("De la", panel2) { chooseDate(true) }
        endButton = button("Până la", panel2) { chooseDate(false) }
        dates.addView(startButton, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(6) })
        dates.addView(endButton, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginStart = dp(6) })
        periodCard.addView(dates)
        page.addView(periodCard)
        addGap(page)

        val totals = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val hoursCard = card().apply { addView(label("TOTAL ORE", 11f, muted, true)); hoursValue = label("0 h", 25f, blue, true); addView(hoursValue) }
        val payCard = card().apply { addView(label("TOTAL DE PLATĂ", 11f, muted, true)); payValue = label("0,00 RON", 23f, green, true); addView(payValue) }
        totals.addView(hoursCard, LinearLayout.LayoutParams(0, dp(94), 1f).apply { marginEnd = dp(6) })
        totals.addView(payCard, LinearLayout.LayoutParams(0, dp(94), 1f).apply { marginStart = dp(6) })
        page.addView(totals)
        addGap(page)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(button("⚙  Tarif orar", panel2) { editRate() }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(5) })
        actions.addView(button("✓  Salvează", green, bg) {
            val ok = savePeriod()
            Toast.makeText(this@MainActivity, if (ok) "Pontaj salvat." else "Eroare la salvare.", Toast.LENGTH_SHORT).show()
        }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginStart = dp(5) })
        page.addView(actions)
        addGap(page, 18)
        page.addView(label("ZILE LUCRATE", 13f, muted, true))
        addGap(page, 8)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(content)
        scroll.addView(page)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun manageContracts() {
        val options = mutableListOf("＋  Adaugă contract nou", "−  Șterge contract")
        options.addAll(contracts.map { if (it == activeContract) "✓  $it" else it })
        AlertDialog.Builder(this).setTitle("Contracte").setItems(options.toTypedArray()) { _, which ->
            when (which) { 0 -> addContract(); 1 -> deleteContract(); else -> {
                activeContract = contracts[which - 2]; prefs.edit().putString("active_contract", activeContract).apply()
                loadSettings(); loadPeriod(); showPeriod()
            } }
        }.show()
    }
    private fun addContract() {
        val input = EditText(this).apply { hint = "Numele contractului"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }
        AlertDialog.Builder(this).setTitle("Contract nou").setView(input).setPositiveButton("Adaugă") { _, _ ->
            val name = input.text.toString().trim()
            if (name.isNotEmpty() && name !in contracts) {
                contracts.add(name); activeContract = name
                prefs.edit().putStringSet("contracts", contracts.toSet()).putString("active_contract", name).apply()
                loadSettings(); loadPeriod(); showPeriod()
            } else Toast.makeText(this, "Nume invalid sau deja existent.", Toast.LENGTH_SHORT).show()
        }.setNegativeButton("Anulează", null).show()
    }
    private fun deleteContract() {
        if (contracts.size <= 1) { Toast.makeText(this, "Păstrează cel puțin un contract.", Toast.LENGTH_SHORT).show(); return }
        AlertDialog.Builder(this).setTitle("Alege contractul").setItems(contracts.toTypedArray()) { _, i ->
            val removed = contracts[i]
            AlertDialog.Builder(this).setMessage("Ștergi contractul $removed?").setPositiveButton("Șterge") { _, _ ->
                contracts.remove(removed); if (activeContract == removed) activeContract = contracts.first()
                prefs.edit().putStringSet("contracts", contracts.toSet()).putString("active_contract", activeContract).apply()
                loadSettings(); loadPeriod(); showPeriod()
            }.setNegativeButton("Anulează", null).show()
        }.setNegativeButton("Anulează", null).show()
    }
    private fun chooseDate(isStart: Boolean) {
        val selected = if (isStart) startDate else endDate
        DatePickerDialog(this, { _, y, m, d ->
            val c = Calendar.getInstance().apply { set(y, m, d, 0, 0, 0); set(Calendar.MILLISECOND, 0) }
            if (isStart) { startDate = c; if (startDate.after(endDate)) endDate = c.clone() as Calendar }
            else { endDate = c; if (endDate.before(startDate)) startDate = c.clone() as Calendar }
            savePeriod(); showPeriod()
        }, selected.get(Calendar.YEAR), selected.get(Calendar.MONTH), selected.get(Calendar.DAY_OF_MONTH)).show()
    }
    private fun editRate() {
        val input = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL; setText(hourlyRate.toString()); hint = "Tarif pentru o oră" }
        val spinner = Spinner(this); val currencies = arrayOf("RON", "EUR", "USD")
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, currencies)
        spinner.setSelection(currencies.indexOf(currency).coerceAtLeast(0))
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0); addView(input); addView(spinner) }
        AlertDialog.Builder(this).setTitle("Tarif – $activeContract").setView(box).setPositiveButton("Salvează") { _, _ ->
            hourlyRate = input.text.toString().replace(',', '.').toDoubleOrNull() ?: 0.0; currency = spinner.selectedItem.toString()
            prefs.edit().putString(settingKey("rate"), hourlyRate.toString()).putString(settingKey("currency"), currency).apply(); showPeriod()
        }.setNegativeButton("Anulează", null).show()
    }
    private fun getTime(date: Calendar, type: String) = prefs.getString(dataKey(date, type), "") ?: ""
    private fun saveTime(date: Calendar, type: String, value: String) { prefs.edit().putString(dataKey(date, type), value).commit() }
    private fun enterHour(date: Calendar, type: String) {
        val entry = type == "in"
        val input = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER; textSize = 22f; gravity = Gravity.CENTER; hint = "0 – 23"; setText(getTime(date, type)); selectAll() }
        AlertDialog.Builder(this).setTitle(if (entry) "Ora de intrare" else "Ora de ieșire").setMessage("Introdu ora fără minute.").setView(input)
            .setPositiveButton(if (entry) "Continuă" else "Gata") { _, _ ->
                val value = input.text.toString().trim(); val hour = value.toIntOrNull()
                if (hour != null && hour in 0..23) { saveTime(date, type, hour.toString()); showPeriod(); if (entry) enterHour(date, "out") else Toast.makeText(this, "Pontaj salvat automat.", Toast.LENGTH_SHORT).show() }
                else { Toast.makeText(this, "Introdu o oră între 0 și 23.", Toast.LENGTH_SHORT).show(); enterHour(date, type) }
            }.setNeutralButton("Șterge") { _, _ -> saveTime(date, type, ""); showPeriod() }.setNegativeButton("Anulează", null).show()
    }
    private fun workedHours(date: Calendar): Int {
        val a = getTime(date, "in").toIntOrNull() ?: return 0; val b = getTime(date, "out").toIntOrNull() ?: return 0
        var h = b - a; if (h < 0) h += 24; return h
    }
    private fun showPeriod() {
        contractButton.text = "▤  $activeContract"
        startButton.text = "De la: ${dateFormat.format(startDate.time)}"; endButton.text = "Până la: ${dateFormat.format(endDate.time)}"
        periodLabel.text = "${dateFormat.format(startDate.time)}  —  ${dateFormat.format(endDate.time)}"
        content.removeAllViews(); var sum = 0; val day = startDate.clone() as Calendar
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(10), dp(9), dp(10), dp(9)); background = rounded(panel2, 12) }
        listOf("DATA", "INTRARE", "IEȘIRE", "ORE").forEach { t -> header.addView(label(t, 10f, muted, true).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, dp(25), 1f)) }
        content.addView(header); addGap(content, 6)
        while (!day.after(endDate)) {
            val date = day.clone() as Calendar; val h = workedHours(date); sum += h
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(7), dp(7), dp(7), dp(7)); background = rounded(if (h == 0) panel else Color.rgb(30, 55, 66), 13) }
            val dateText = label(dateFormat.format(date.time).substring(0, 5), 11f, muted, true).apply { gravity = Gravity.CENTER }
            row.addView(dateText, LinearLayout.LayoutParams(0, dp(42), 1f))
            val inBtn = button(getTime(date, "in").ifBlank { "＋" }, panel2, if (getTime(date, "in").isBlank()) muted else white) { enterHour(date, "in") }
            val outBtn = button(getTime(date, "out").ifBlank { "＋" }, panel2, if (getTime(date, "out").isBlank()) muted else white) { enterHour(date, "out") }
            row.addView(inBtn, LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(3) })
            row.addView(outBtn, LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
            row.addView(label("${h}h", 14f, if (h > 0) green else muted, true).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, dp(42), 0.8f))
            content.addView(row); addGap(content, 5); day.add(Calendar.DAY_OF_MONTH, 1)
        }
        hoursValue.text = "$sum h"
        payValue.text = "%.2f %s".format(sum * hourlyRate, currency)
    }
}