
package ro.pontaj.app

import android.app.Activity
import android.app.DatePickerDialog
import android.app.AlertDialog
import android.os.Bundle
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.*
import android.text.InputType
import android.content.Context
import java.util.Calendar
import java.text.SimpleDateFormat
import java.util.Locale
import android.util.Base64

class MainActivity : Activity() {

    private val prefs by lazy {
        getSharedPreferences("pontaj_data", Context.MODE_PRIVATE)
    }

    private val dateFormat = SimpleDateFormat("dd.MM.yyyy", Locale("ro", "RO"))

    private var contracts = mutableListOf<String>()
    private var activeContract = "General"

    private var startDate = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
    }

    private var endDate = Calendar.getInstance()

    private var hourlyRate = 0.0
    private var currency = "RON"

    private lateinit var content: LinearLayout
    private lateinit var contractText: TextView
    private lateinit var periodText: TextView
    private lateinit var totalHours: TextView
    private lateinit var totalPay: TextView
    private lateinit var startButton: Button
    private lateinit var endButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        contracts = prefs.getStringSet("contracts", setOf("General"))
            ?.toMutableList() ?: mutableListOf("General")

        if (contracts.isEmpty()) contracts.add("General")

        activeContract = prefs.getString("active_contract", contracts.first())
            ?: contracts.first()

        if (activeContract !in contracts) activeContract = contracts.first()

        loadContractSettings()
        loadContractPeriod()
        buildScreen()
        showPeriod()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()


    private fun rounded(color: Int, radius: Int = 16): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

    private fun modernButton(
        label: String,
        backgroundColor: Int,
        textColor: Int = Color.WHITE
    ): Button = Button(this).apply {
        text = label
        textSize = 14f
        isAllCaps = false
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(textColor)
        background = rounded(backgroundColor, 14)
        stateListAnimator = null
        minHeight = dp(46)
        minimumHeight = dp(46)
        setPadding(dp(10), dp(4), dp(10), dp(4))
    }

    private fun contractId(): String =
        Base64.encodeToString(
            activeContract.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )

    private fun dateKey(date: Calendar): String =
        "%04d-%02d-%02d".format(
            date.get(Calendar.YEAR),
            date.get(Calendar.MONTH) + 1,
            date.get(Calendar.DAY_OF_MONTH)
        )

    private fun dataKey(date: Calendar, type: String): String =
        "${contractId()}_${dateKey(date)}_$type"

    private fun settingKey(type: String): String =
        "${contractId()}_$type"

    private fun loadContractSettings() {
        hourlyRate = prefs.getString(settingKey("rate"), "0")
            ?.toDoubleOrNull() ?: 0.0

        currency = prefs.getString(settingKey("currency"), "RON") ?: "RON"
    }

    private fun loadContractPeriod() {
        val defaultStart = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val defaultEnd = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val savedStart = prefs.getLong(settingKey("period_start"), defaultStart.timeInMillis)
        val savedEnd = prefs.getLong(settingKey("period_end"), defaultEnd.timeInMillis)

        startDate = Calendar.getInstance().apply { timeInMillis = savedStart }
        endDate = Calendar.getInstance().apply { timeInMillis = savedEnd }
    }

    private fun saveContractPeriod(): Boolean =
        prefs.edit()
            .putLong(settingKey("period_start"), startDate.timeInMillis)
            .putLong(settingKey("period_end"), endDate.timeInMillis)
            .commit()

    private fun buildScreen() {
        val navy = Color.rgb(19, 35, 59)
        val green = Color.rgb(30, 160, 105)
        val backgroundColor = Color.rgb(242, 245, 249)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(backgroundColor)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }

        val title = TextView(this).apply {
            text = "PONTAJ"
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(navy)
            gravity = Gravity.CENTER
        }
        root.addView(title)

        val subtitle = TextView(this).apply {
            text = "by Misculae"
            textSize = 15f
            typeface = Typeface.create("serif", Typeface.ITALIC)
            setTextColor(Color.rgb(185, 140, 45))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(12))
        }
        root.addView(subtitle)

        val contractButton = modernButton("Contract: $activeContract", navy)
        contractButton.setOnClickListener { manageContracts() }
        root.addView(contractButton)
        contractText = contractButton

        periodText = TextView(this).apply {
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(navy)
            setPadding(0, dp(12), 0, dp(6))
        }
        root.addView(periodText)

        val dateButtons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        startButton = modernButton("", Color.rgb(225, 232, 241), navy).apply {
            textSize = 12f
            setOnClickListener { chooseDate(true) }
        }
        endButton = modernButton("", Color.rgb(225, 232, 241), navy).apply {
            textSize = 12f
            setOnClickListener { chooseDate(false) }
        }

        dateButtons.addView(startButton, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
            marginEnd = dp(5)
        })
        dateButtons.addView(endButton, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
            marginStart = dp(5)
        })
        root.addView(dateButtons)

        val rateButton = modernButton("⚙  Setare tarif orar", navy)
        rateButton.setOnClickListener { editRate() }
        val rateParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
        ).apply {
            topMargin = dp(8)
            bottomMargin = dp(10)
        }
        root.addView(rateButton, rateParams)

        val summary = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(navy, 18)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }

        totalHours = TextView(this).apply {
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dp(5))
        }
        totalPay = TextView(this).apply {
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(120, 230, 170))
        }
        summary.addView(totalHours)
        summary.addView(totalPay)
        root.addView(summary, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(10)
        })

        val saveButton = modernButton("✓  SALVEAZĂ PONTAJUL", green)
        saveButton.textSize = 15f
        saveButton.setOnClickListener {
            val saved = saveContractPeriod() && prefs.edit().commit()
            Toast.makeText(
                this@MainActivity,
                if (saved) "Pontajul a fost salvat." else "Eroare la salvare. Încearcă din nou.",
                Toast.LENGTH_LONG
            ).show()
        }
        root.addView(saveButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(50)
        ).apply {
            bottomMargin = dp(8)
        })

        val scroll = ScrollView(this).apply {
            isFillViewport = true
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(2), 0, dp(8))
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        setContentView(root)
    }

    private fun manageContracts() {
        val options = mutableListOf(
            "Adaugă contract nou",
            "Șterge contract"
        )

        options.addAll(contracts.map { "Selectează: $it" })

        AlertDialog.Builder(this)
            .setTitle("Contracte salvate")
            .setItems(options.toTypedArray()) { _, which ->
                when (which) {
                    0 -> addContract()
                    1 -> deleteContract()
                    else -> {
                        activeContract = contracts[which - 2]
                        prefs.edit()
                            .putString("active_contract", activeContract)
                            .apply()
                        loadContractSettings()
                        loadContractPeriod()
                        updateContractTitle()
                        showPeriod()
                    }
                }
            }
            .show()
    }

    private fun addContract() {
        val input = EditText(this).apply {
            hint = "Exemplu: Singapore"
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }

        AlertDialog.Builder(this)
            .setTitle("Contract nou")
            .setView(input)
            .setPositiveButton("Salvează") { _, _ ->
                val name = input.text.toString().trim()

                if (name.isNotEmpty() && name !in contracts) {
                    contracts.add(name)
                    prefs.edit()
                        .putStringSet("contracts", contracts.toSet())
                        .apply()

                    activeContract = name
                    prefs.edit()
                        .putString("active_contract", activeContract)
                        .apply()

                    loadContractSettings()
                    updateContractTitle()
                    showPeriod()
                } else {
                    Toast.makeText(
                        this,
                        "Numele este gol sau există deja.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            .setNegativeButton("Anulează", null)
            .show()
    }

    private fun deleteContract() {
        if (contracts.size <= 1) {
            Toast.makeText(
                this,
                "Trebuie să păstrezi cel puțin un contract.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Șterge contract")
            .setItems(contracts.toTypedArray()) { _, which ->
                val removed = contracts[which]

                AlertDialog.Builder(this)
                    .setMessage("Ștergi contractul $removed?")
                    .setPositiveButton("Șterge") { _, _ ->
                        contracts.remove(removed)

                        if (activeContract == removed) {
                            activeContract = contracts.first()
                            prefs.edit()
                                .putString("active_contract", activeContract)
                                .apply()
                        }

                        prefs.edit()
                            .putStringSet("contracts", contracts.toSet())
                            .apply()

                        loadContractSettings()
                        updateContractTitle()
                        showPeriod()
                    }
                    .setNegativeButton("Anulează", null)
                    .show()
            }
            .setNegativeButton("Anulează", null)
            .show()
    }

    private fun updateContractTitle() {
        contractText.text = "Contract: $activeContract"
    }

    private fun chooseDate(isStart: Boolean) {
        val selected = if (isStart) startDate else endDate

        DatePickerDialog(
            this,
            { _, y, m, d ->
                val chosen = Calendar.getInstance().apply {
                    set(y, m, d, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }

                if (isStart) {
                    startDate = chosen
                    if (startDate.after(endDate)) {
                        endDate = chosen.clone() as Calendar
                    }
                } else {
                    endDate = chosen
                    if (endDate.before(startDate)) {
                        startDate = chosen.clone() as Calendar
                    }
                }

                saveContractPeriod()
                showPeriod()
            },
            selected.get(Calendar.YEAR),
            selected.get(Calendar.MONTH),
            selected.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun editRate() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or
                InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(hourlyRate.toString())
            hint = "Tarif pe oră"
        }

        val spinner = Spinner(this)
        val currencies = arrayOf("RON", "EUR", "USD")
        spinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            currencies
        )
        spinner.setSelection(currencies.indexOf(currency).coerceAtLeast(0))

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(input)
            addView(spinner)
        }

        AlertDialog.Builder(this)
            .setTitle("Tarif pentru $activeContract")
            .setView(box)
            .setPositiveButton("Salvează") { _, _ ->
                hourlyRate = input.text.toString()
                    .replace(",", ".").toDoubleOrNull() ?: 0.0

                currency = spinner.selectedItem.toString()

                prefs.edit()
                    .putString(settingKey("rate"), hourlyRate.toString())
                    .putString(settingKey("currency"), currency)
                    .apply()

                showPeriod()
            }
            .setNegativeButton("Anulează", null)
            .show()
    }

    private fun getTime(date: Calendar, type: String): String =
        prefs.getString(dataKey(date, type), "") ?: ""

    private fun saveTime(date: Calendar, type: String, value: String) {
        prefs.edit().putString(dataKey(date, type), value).commit()
    }

    private fun enterHour(date: Calendar, type: String) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            textSize = 22f
            gravity = Gravity.CENTER
            hint = "Exemplu: 8 sau 16"
            setText(getTime(date, type))
            selectAll()
        }

        val isEntry = type == "in"
        val title = if (isEntry) "Ora de intrare" else "Ora de ieșire"
        val positiveLabel = if (isEntry) "Continuă" else "Gata"

        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage("Introdu ora între 0 și 23, fără minute.")
            .setView(input)
            .setPositiveButton(positiveLabel) { _, _ ->
                val value = input.text.toString().trim()
                val hour = value.toIntOrNull()

                if (hour != null && hour in 0..23) {
                    // Salvare automată imediat după confirmarea orei.
                    saveTime(date, type, hour.toString())

                    if (isEntry) {
                        // După intrare, se deschide automat introducerea ieșirii.
                        showPeriod()
                        enterHour(date, "out")
                    } else {
                        showPeriod()
                        Toast.makeText(
                            this,
                            "Pontaj salvat automat.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } else {
                    Toast.makeText(
                        this,
                        "Introdu o oră între 0 și 23.",
                        Toast.LENGTH_SHORT
                    ).show()
                    enterHour(date, type)
                }
            }
            .setNeutralButton("Șterge") { _, _ ->
                saveTime(date, type, "")
                showPeriod()
            }
            .setNegativeButton("Anulează", null)
            .show()
    }

    private fun workedHours(date: Calendar): Int {
        val start = getTime(date, "in").toIntOrNull() ?: return 0
        val end = getTime(date, "out").toIntOrNull() ?: return 0

        var result = end - start
        if (result < 0) result += 24
        return result
    }

    private fun showPeriod() {
        updateContractTitle()

        startButton.text = "De la: ${dateFormat.format(startDate.time)}"
        endButton.text = "Până la: ${dateFormat.format(endDate.time)}"
        periodText.text =
            "${dateFormat.format(startDate.time)} – ${dateFormat.format(endDate.time)}"

        content.removeAllViews()

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(Color.rgb(19, 35, 59), 12)
            setPadding(dp(4), dp(7), dp(4), dp(7))
        }

        listOf("Data", "Intrare", "Ieșire", "Ore").forEach { label ->
            val text = TextView(this).apply {
                this.text = label
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
            }
            header.addView(text, LinearLayout.LayoutParams(0, dp(32), 1f))
        }
        content.addView(header, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(6) })

        var sum = 0
        val current = startDate.clone() as Calendar

        while (!current.after(endDate)) {
            val date = current.clone() as Calendar
            val hours = workedHours(date)
            sum += hours

            val rowColor = when {
                hours == 0 -> Color.rgb(235, 238, 242)
                hours < 10 -> Color.WHITE
                hours < 12 -> Color.rgb(225, 245, 228)
                hours < 14 -> Color.rgb(185, 230, 190)
                else -> Color.rgb(245, 218, 218)
            }

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = rounded(rowColor, 12)
                setPadding(dp(3), dp(4), dp(3), dp(4))
            }

            val dayText = TextView(this).apply {
                text = dateFormat.format(date.time)
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.rgb(35, 45, 58))
            }
            row.addView(dayText, LinearLayout.LayoutParams(0, dp(48), 1.1f))

            val entry = modernButton(getTime(date, "in").ifBlank { "＋" },
                Color.rgb(225, 232, 241), Color.rgb(19, 35, 59)).apply {
                textSize = 16f
                setOnClickListener { enterHour(date, "in") }
            }
            row.addView(entry, LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                marginEnd = dp(2)
            })

            val exit = modernButton(getTime(date, "out").ifBlank { "＋" },
                Color.rgb(225, 232, 241), Color.rgb(19, 35, 59)).apply {
                textSize = 16f
                setOnClickListener { enterHour(date, "out") }
            }
            row.addView(exit, LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                marginEnd = dp(2)
            })

            val hoursText = TextView(this).apply {
                text = hours.toString()
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.rgb(19, 35, 59))
            }
            row.addView(hoursText, LinearLayout.LayoutParams(0, dp(48), 0.8f))

            content.addView(row, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(5)
            })

            current.add(Calendar.DAY_OF_MONTH, 1)
        }

        totalHours.text = "Total ore: $sum"
        totalPay.text = "Total de plată: %.2f %s".format(sum * hourlyRate, currency)
    }

}
