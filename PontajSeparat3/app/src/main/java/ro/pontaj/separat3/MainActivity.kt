package ro.pontaj.separat3

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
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
    private val prefs by lazy { getSharedPreferences("pontaj_separat3_data", Context.MODE_PRIVATE) }
    private val dateFormat = SimpleDateFormat("dd.MM.yyyy", Locale("ro", "RO"))
    private val dayFormat = SimpleDateFormat("EEEE", Locale("ro", "RO"))
    private val navy = Color.rgb(19, 39, 68)
    private val blue = Color.rgb(45, 105, 190)
    private val pale = Color.rgb(243, 246, 250)
    private val ink = Color.rgb(34, 45, 61)
    private val muted = Color.rgb(112, 124, 140)
    private val green = Color.rgb(35, 145, 100)

    private var contracts = mutableListOf<String>()
    private var activeContract = "General"
    private var startDate = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }
    private var endDate = Calendar.getInstance()
    private var hourlyRate = 0.0
    private var currency = "RON"
    private var selectedTab = 0

    private lateinit var root: LinearLayout
    private lateinit var page: LinearLayout
    private lateinit var tabs: LinearLayout
    private lateinit var footerHours: TextView
    private lateinit var footerPay: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        contracts = prefs.getStringSet("contracts", setOf("General"))?.toMutableList() ?: mutableListOf("General")
        if (contracts.isEmpty()) contracts.add("General")
        activeContract = prefs.getString("active_contract", contracts.first()) ?: contracts.first()
        if (activeContract !in contracts) activeContract = contracts.first()
        loadContractSettings()
        loadContractPeriod()
        buildShell()
        render()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun cardBg(color: Int = Color.WHITE, radius: Float = 18f) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius.toInt()).toFloat()
    }
    private fun contractId() = Base64.encodeToString(activeContract.toByteArray(Charsets.UTF_8),
        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    private fun dateKey(date: Calendar) = "%04d-%02d-%02d".format(date.get(Calendar.YEAR),
        date.get(Calendar.MONTH) + 1, date.get(Calendar.DAY_OF_MONTH))
    private fun dataKey(date: Calendar, type: String) = "${contractId()}_${dateKey(date)}_$type"
    private fun settingKey(type: String) = "${contractId()}_$type"

    private fun loadContractSettings() {
        hourlyRate = prefs.getString(settingKey("rate"), "0")?.toDoubleOrNull() ?: 0.0
        currency = prefs.getString(settingKey("currency"), "RON") ?: "RON"
    }
    private fun loadContractPeriod() {
        val ds = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); clearTime() }
        val de = Calendar.getInstance().apply { clearTime() }
        startDate = Calendar.getInstance().apply { timeInMillis = prefs.getLong(settingKey("period_start"), ds.timeInMillis) }
        endDate = Calendar.getInstance().apply { timeInMillis = prefs.getLong(settingKey("period_end"), de.timeInMillis) }
    }
    private fun Calendar.clearTime() {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    private fun savePeriod() {
        prefs.edit().putLong(settingKey("period_start"), startDate.timeInMillis)
            .putLong(settingKey("period_end"), endDate.timeInMillis).apply()
    }
    private fun time(date: Calendar, type: String) = prefs.getString(dataKey(date, type), "") ?: ""
    private fun saveTime(date: Calendar, type: String, value: String) {
        prefs.edit().putString(dataKey(date, type), value).apply()
    }
    private fun workedHours(date: Calendar): Int {
        val a = time(date, "in").toIntOrNull() ?: return 0
        val b = time(date, "out").toIntOrNull() ?: return 0
        var n = b - a
        if (n < 0) n += 24
        return n
    }
    private fun totals(): Pair<Int, Double> {
        var sum = 0
        val d = startDate.clone() as Calendar
        while (!d.after(endDate)) { sum += workedHours(d); d.add(Calendar.DAY_OF_MONTH, 1) }
        return sum to (sum * hourlyRate)
    }

    private fun buildShell() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pale)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
            setBackgroundColor(navy)
        }
        val brand = TextView(this).apply {
            text = "PONTAJ"; textSize = 25f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE); letterSpacing = .12f
        }
        header.addView(brand)
        header.addView(TextView(this).apply {
            text = "Organizează-ți orele de lucru"; textSize = 13f
            setTextColor(Color.rgb(190, 204, 222)); setPadding(0, dp(3), 0, 0)
        })
        root.addView(header)

        tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setBackgroundColor(Color.WHITE)
        }
        root.addView(tabs)

        val scroll = ScrollView(this).apply { isFillViewport = true }
        page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(16))
        }
        scroll.addView(page)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(12))
            setBackgroundColor(Color.WHITE)
            elevation = dp(8).toFloat()
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        footerHours = TextView(this).apply { textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(ink) }
        footerPay = TextView(this).apply { textSize = 17f; typeface = Typeface.DEFAULT_BOLD; setTextColor(green); gravity = Gravity.END }
        row.addView(footerHours, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(footerPay, LinearLayout.LayoutParams(0, -2, 1f))
        footer.addView(row)
        root.addView(footer)
        setContentView(root)
    }

    private fun render() {
        tabs.removeAllViews()
        val labels = listOf("Pontaj", "Contracte", "Rezumat")
        labels.forEachIndexed { index, label ->
            val selected = selectedTab == index
            val b = TextView(this).apply {
                text = label; textSize = 14f; gravity = Gravity.CENTER
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (selected) blue else muted)
                setPadding(dp(8), dp(10), dp(8), dp(10))
                background = if (selected) cardBg(Color.rgb(232, 240, 252), 12f) else null
                setOnClickListener { selectedTab = index; render() }
            }
            tabs.addView(b, LinearLayout.LayoutParams(0, -2, 1f))
        }
        page.removeAllViews()
        when (selectedTab) {
            0 -> renderTimesheet()
            1 -> renderContracts()
            else -> renderSummary()
        }
        val (hours, pay) = totals()
        footerHours.text = "$hours ore în perioadă"
        footerPay.text = "%.2f %s".format(pay, currency)
    }

    private fun text(value: String, size: Float = 14f, color: Int = ink, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value; textSize = size; setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun sectionTitle(value: String) {
        page.addView(text(value, 19f, navy, true).apply { setPadding(0, dp(6), 0, dp(10)) })
    }

    private fun panel(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(15), dp(14), dp(15), dp(14))
        background = cardBg()
        elevation = dp(2).toFloat()
    }

    private fun actionButton(label: String, color: Int = blue, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label; textSize = 13f; gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
            setPadding(dp(12), dp(11), dp(12), dp(11))
            background = cardBg(color, 12f)
            setOnClickListener { onClick() }
        }

    private fun renderTimesheet() {
        val contract = panel()
        contract.addView(text("CONTRACT ACTIV", 11f, muted, true))
        contract.addView(text(activeContract, 20f, navy, true).apply { setPadding(0, dp(4), 0, dp(10)) })
        contract.addView(actionButton("Schimbă contractul", navy) { manageContracts() })
        page.addView(contract)

        val period = panel()
        period.setPadding(dp(15), dp(12), dp(15), dp(12))
        period.addView(text("PERIOADA PONTAJULUI", 11f, muted, true))
        val dates = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, dp(8)) }
        dates.addView(actionButton("De la\n${dateFormat.format(startDate.time)}", blue) { chooseDate(true) },
            LinearLayout.LayoutParams(0, -2, 1f))
        dates.addView(Space(this), LinearLayout.LayoutParams(dp(8), 1))
        dates.addView(actionButton("Până la\n${dateFormat.format(endDate.time)}", blue) { chooseDate(false) },
            LinearLayout.LayoutParams(0, -2, 1f))
        period.addView(dates)
        period.addView(text("Tarif: %.2f %s / oră".format(hourlyRate, currency), 14f, ink, true))
        page.addView(period)

        val (sum, pay) = totals()
        val summary = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, dp(12))
        }
        summary.addView(metric("TOTAL ORE", "$sum", "ore", blue), LinearLayout.LayoutParams(0, -2, 1f))
        summary.addView(Space(this), LinearLayout.LayoutParams(dp(10), 1))
        summary.addView(metric("TOTAL DE PLATĂ", "%.2f".format(pay), currency, green), LinearLayout.LayoutParams(0, -2, 1f))
        page.addView(summary)

        sectionTitle("Zile lucrate")
        val d = startDate.clone() as Calendar
        while (!d.after(endDate)) {
            val date = d.clone() as Calendar
            page.addView(dayCard(date))
            d.add(Calendar.DAY_OF_MONTH, 1)
        }
        page.addView(actionButton("SALVEAZĂ PERIOADA", navy) {
            savePeriod()
            Toast.makeText(this, "Pontajul a fost salvat.", Toast.LENGTH_SHORT).show()
        }.apply { setPadding(dp(12), dp(15), dp(12), dp(15)) })
    }

    private fun metric(label: String, value: String, suffix: String, color: Int): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12))
            background = cardBg(Color.WHITE)
            addView(text(label, 10f, muted, true))
            addView(text(value, 24f, color, true).apply { setPadding(0, dp(5), 0, 0) })
            addView(text(suffix, 11f, muted))
        }

    private fun dayCard(date: Calendar): LinearLayout {
        val hours = workedHours(date)
        val card = panel().apply { setPadding(dp(13), dp(12), dp(13), dp(12)) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val dayName = dayFormat.format(date.time).replaceFirstChar { it.uppercase(Locale("ro", "RO")) }
        val dateLabel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        dateLabel.addView(text(dateFormat.format(date.time), 15f, navy, true))
        dateLabel.addView(text(dayName, 11f, muted))
        top.addView(dateLabel, LinearLayout.LayoutParams(0, -2, 1f))
        val badge = text("$hours h", 14f, if (hours >= 12) green else blue, true).apply {
            gravity = Gravity.CENTER; setPadding(dp(12), dp(7), dp(12), dp(7))
            background = cardBg(if (hours >= 12) Color.rgb(230, 246, 237) else Color.rgb(235, 242, 252), 20f)
        }
        top.addView(badge)
        card.addView(top)

        val times = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, dp(8))
        }
        times.addView(timeChip("INTRARE", time(date, "in").ifBlank { "--:--" }) { enterHour(date, "in") },
            LinearLayout.LayoutParams(0, -2, 1f))
        times.addView(Space(this), LinearLayout.LayoutParams(dp(8), 1))
        times.addView(timeChip("IEȘIRE", time(date, "out").ifBlank { "--:--" }) { enterHour(date, "out") },
            LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(times)

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(actionButton("+8h", blue) {
            saveTime(date, "in", "8"); saveTime(date, "out", "16"); render()
        }, LinearLayout.LayoutParams(0, -2, 1f))
        actions.addView(Space(this), LinearLayout.LayoutParams(dp(8), 1))
        actions.addView(actionButton("Șterge ziua", Color.rgb(220, 82, 82)) {
            saveTime(date, "in", ""); saveTime(date, "out", ""); render()
        }, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(actions)
        page.addView(Space(this).apply { minimumHeight = dp(10) })
        return card
    }

    private fun timeChip(label: String, value: String, click: () -> Unit): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(dp(8), dp(9), dp(8), dp(9))
            background = cardBg(Color.rgb(245, 247, 250), 12f)
            addView(text(label, 10f, muted, true))
            addView(text(value, 20f, navy, true).apply { setPadding(0, dp(3), 0, 0) })
            setOnClickListener { click() }
        }

    private fun renderContracts() {
        sectionTitle("Contracte & tarif")
        page.addView(text("Fiecare contract are propriul tarif, propria perioadă și propriul pontaj.", 13f, muted)
            .apply { setPadding(0, 0, 0, dp(14)) })
        contracts.forEach { name ->
            val p = panel()
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(text(name, 16f, navy, true), LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(actionButton(if (name == activeContract) "ACTIV" else "Selectează",
                if (name == activeContract) green else blue) {
                activeContract = name
                prefs.edit().putString("active_contract", name).apply()
                loadContractSettings(); loadContractPeriod(); render()
            })
            p.addView(row)
            page.addView(p)
            page.addView(Space(this).apply { minimumHeight = dp(9) })
        }
        page.addView(actionButton("+ Adaugă contract", navy) { addContract() })
        page.addView(Space(this).apply { minimumHeight = dp(10) })
        page.addView(actionButton("Șterge un contract", Color.rgb(220, 82, 82)) { deleteContract() })
        page.addView(Space(this).apply { minimumHeight = dp(18) })
        val rate = panel()
        rate.addView(text("TARIF ORAR", 11f, muted, true))
        rate.addView(text("%.2f %s / oră".format(hourlyRate, currency), 24f, green, true)
            .apply { setPadding(0, dp(5), 0, dp(12)) })
        rate.addView(actionButton("Modifică tariful", blue) { editRate() })
        page.addView(rate)
    }

    private fun renderSummary() {
        sectionTitle("Rezumatul perioadei")
        val (hours, pay) = totals()
        val p = panel()
        p.addView(text(activeContract, 20f, navy, true))
        p.addView(text("${dateFormat.format(startDate.time)} – ${dateFormat.format(endDate.time)}", 13f, muted)
            .apply { setPadding(0, dp(5), 0, dp(16)) })
        p.addView(text("ORE LUCRATE", 11f, muted, true))
        p.addView(text("$hours ore", 30f, blue, true).apply { setPadding(0, dp(3), 0, dp(14)) })
        p.addView(text("VALOARE ESTIMATĂ", 11f, muted, true))
        p.addView(text("%.2f %s".format(pay, currency), 28f, green, true).apply { setPadding(0, dp(3), 0, dp(14)) })
        p.addView(text("Tarif: %.2f %s / oră".format(hourlyRate, currency), 13f, muted))
        page.addView(p)
        page.addView(Space(this).apply { minimumHeight = dp(14) })
        page.addView(actionButton("Distribuie rezumatul", navy) {
            val share = "Pontaj: $activeContract\nPerioada: ${dateFormat.format(startDate.time)} – ${dateFormat.format(endDate.time)}\nTotal ore: $hours\nTarif: %.2f %s/oră\nTotal de plată: %.2f %s".format(hourlyRate, currency, pay, currency)
            val intent = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, share) }
            startActivity(Intent.createChooser(intent, "Distribuie pontajul"))
        })
    }

    private fun manageContracts() {
        val options = mutableListOf("Adaugă contract nou", "Șterge contract")
        options.addAll(contracts.map { "Selectează: $it" })
        AlertDialog.Builder(this).setTitle("Contracte salvate").setItems(options.toTypedArray()) { _, which ->
            when (which) {
                0 -> addContract()
                1 -> deleteContract()
                else -> {
                    activeContract = contracts[which - 2]
                    prefs.edit().putString("active_contract", activeContract).apply()
                    loadContractSettings(); loadContractPeriod(); render()
                }
            }
        }.show()
    }

    private fun addContract() {
        val input = EditText(this).apply { hint = "Numele contractului"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }
        AlertDialog.Builder(this).setTitle("Contract nou").setView(input)
            .setPositiveButton("Salvează") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty() && name !in contracts) {
                    contracts.add(name); prefs.edit().putStringSet("contracts", contracts.toSet()).putString("active_contract", name).apply()
                    activeContract = name; loadContractSettings(); loadContractPeriod(); render()
                } else Toast.makeText(this, "Nume gol sau deja existent.", Toast.LENGTH_SHORT).show()
            }.setNegativeButton("Anulează", null).show()
    }

    private fun deleteContract() {
        if (contracts.size <= 1) {
            Toast.makeText(this, "Trebuie să păstrezi cel puțin un contract.", Toast.LENGTH_SHORT).show(); return
        }
        AlertDialog.Builder(this).setTitle("Șterge contract").setItems(contracts.toTypedArray()) { _, which ->
            val name = contracts[which]
            AlertDialog.Builder(this).setMessage("Ștergi contractul $name?")
                .setPositiveButton("Șterge") { _, _ ->
                    contracts.remove(name)
                    if (activeContract == name) activeContract = contracts.first()
                    prefs.edit().putStringSet("contracts", contracts.toSet()).putString("active_contract", activeContract).apply()
                    loadContractSettings(); loadContractPeriod(); render()
                }.setNegativeButton("Anulează", null).show()
        }.setNegativeButton("Anulează", null).show()
    }

    private fun chooseDate(isStart: Boolean) {
        val chosen = if (isStart) startDate else endDate
        DatePickerDialog(this, { _, y, m, d ->
            val c = Calendar.getInstance().apply { set(y, m, d); clearTime() }
            if (isStart) { startDate = c; if (startDate.after(endDate)) endDate = c.clone() as Calendar }
            else { endDate = c; if (endDate.before(startDate)) startDate = c.clone() as Calendar }
            savePeriod(); render()
        }, chosen.get(Calendar.YEAR), chosen.get(Calendar.MONTH), chosen.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun editRate() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(if (hourlyRate == 0.0) "" else hourlyRate.toString()); hint = "Tarif pe oră"
        }
        val spinner = Spinner(this)
        val currencies = arrayOf("RON", "EUR", "USD")
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, currencies)
        spinner.setSelection(currencies.indexOf(currency).coerceAtLeast(0))
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0); addView(input); addView(spinner) }
        AlertDialog.Builder(this).setTitle("Tarif pentru $activeContract").setView(box)
            .setPositiveButton("Salvează") { _, _ ->
                hourlyRate = input.text.toString().replace(",", ".").toDoubleOrNull() ?: 0.0
                currency = spinner.selectedItem.toString()
                prefs.edit().putString(settingKey("rate"), hourlyRate.toString()).putString(settingKey("currency"), currency).apply()
                render()
            }.setNegativeButton("Anulează", null).show()
    }

    private fun enterHour(date: Calendar, type: String) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER; textSize = 24f; gravity = Gravity.CENTER
            hint = "Exemplu: 8 sau 16"; setText(time(date, type)); selectAll()
        }
        val isIn = type == "in"
        AlertDialog.Builder(this).setTitle(if (isIn) "Ora de intrare" else "Ora de ieșire")
            .setMessage("Introdu ora între 0 și 23, fără minute.")
            .setView(input).setPositiveButton(if (isIn) "Continuă" else "Salvează") { _, _ ->
                val value = input.text.toString().trim()
                val hour = value.toIntOrNull()
                if (hour != null && hour in 0..23) {
                    saveTime(date, type, hour.toString())
                    render()
                    if (isIn) enterHour(date, "out")
                    else Toast.makeText(this, "Pontaj salvat automat.", Toast.LENGTH_SHORT).show()
                } else Toast.makeText(this, "Introdu o oră între 0 și 23.", Toast.LENGTH_SHORT).show()
            }.setNeutralButton("Șterge") { _, _ -> saveTime(date, type, ""); render() }
            .setNegativeButton("Anulează", null).show()
    }
}
