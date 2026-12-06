package com.example.sportsaipro

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.text.InputType
import android.view.Gravity
import android.widget.*
import android.graphics.drawable.GradientDrawable
import java.util.Locale

class BetBuilderActivity : Activity() {
    private val ink = Color.rgb(7, 13, 24)
    private val panel = Color.rgb(24, 37, 57)
    private val lime = Color.rgb(173, 255, 36)
    private val mint = Color.rgb(61, 220, 151)
    private lateinit var list: LinearLayout
    private lateinit var result: TextView
    private val rows = mutableListOf<LegRow>()

    private data class LegRow(
        val match: EditText,
        val market: EditText,
        val probability: EditText,
        val container: LinearLayout
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        fun rounded(color: Int) = GradientDrawable().apply {
            setColor(color); cornerRadius = dp(15).toFloat()
            setStroke(dp(1), Color.rgb(48, 68, 91))
        }
        fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(this).apply {
                text = value; textSize = size; setTextColor(color)
                if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
            }
        fun field(hint: String, value: String, numeric: Boolean = false) = EditText(this).apply {
            this.hint = hint; setText(value); textSize = 14f
            setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY)
            inputType = if (numeric) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                else InputType.TYPE_CLASS_TEXT
            setSingleLine(true); setPadding(dp(12), dp(9), dp(12), dp(9)); background = rounded(panel)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(17), dp(18), dp(17), dp(24))
            setBackgroundColor(ink)
        }
        val scroll = ScrollView(this).apply { setBackgroundColor(ink); addView(root) }
        root.addView(text("SPORTS AI PRO  /  BET BUILDER", 12f, mint, true))
        root.addView(text("Constructor de apuestas", 25f, Color.WHITE, true).apply {
            setPadding(0, dp(8), 0, dp(4))
        })
        root.addView(text("Añade tantas selecciones como quieras, incluso de varios partidos.", 13f, Color.LTGRAY))
        root.addView(text("SELECCIONES", 12f, mint, true).apply { setPadding(0, dp(20), 0, dp(8)) })
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(list)
        val add = Button(this).apply {
            text = "+ AÑADIR SELECCIÓN"; isAllCaps = false
            setTextColor(ink); setBackgroundColor(lime)
            setOnClickListener { addLeg() }
        }
        root.addView(add, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(10) })
        val analyze = Button(this).apply {
            text = "ANALIZAR COMBINADA"; isAllCaps = false
            setTextColor(ink); setBackgroundColor(mint)
            setOnClickListener { analyze() }
        }
        root.addView(analyze, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(9) })
        result = text("Añade selecciones y pulsa ANALIZAR COMBINADA.", 14f, Color.WHITE)
        result.setPadding(dp(14), dp(14), dp(14), dp(14))
        result.background = rounded(panel)
        root.addView(result, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        root.addView(text(
            "Nota: las probabilidades individuales solo permiten calcular un intervalo matemático y una referencia bajo independencia. Para una probabilidad conjunta precisa hacen falta datos históricos conjuntos y calibrados; no se inventa una cifra exacta.",
            11f, Color.YELLOW
        ).apply { setPadding(dp(3), dp(12), dp(3), 0) })
        addLeg()
        setContentView(scroll)
    }

    private fun addLeg() {
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        fun field(hint: String, value: String, numeric: Boolean = false) = EditText(this).apply {
            this.hint = hint; setText(value); textSize = 14f
            setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY)
            inputType = if (numeric) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL else InputType.TYPE_CLASS_TEXT
            setSingleLine(true); setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply { setColor(panel); cornerRadius = dp(12).toFloat(); setStroke(dp(1), Color.rgb(48,68,91)) }
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply { setColor(Color.rgb(17,27,43)); cornerRadius = dp(16).toFloat() }
        }
        val match = field("Partido (ej. Equipo A - Equipo B)", "", false)
        val market = field("Mercado y selección (ej. Más de 1,5 goles)", "", false)
        val probability = field("Probabilidad estimada (%)", "70", true)
        card.addView(match)
        card.addView(market, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(7) })
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        bottom.addView(probability, LinearLayout.LayoutParams(0, dp(46), 1f))
        val remove = Button(this).apply {
            text = "Quitar"; isAllCaps = false
            setOnClickListener {
                val row = rows.firstOrNull { it.container === card } ?: return@setOnClickListener
                rows.remove(row); list.removeView(card)
            }
        }
        bottom.addView(remove, LinearLayout.LayoutParams(dp(95), dp(46)).apply { leftMargin = dp(7) })
        card.addView(bottom, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) })
        list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })
        rows.add(LegRow(match, market, probability, card))
    }

    private fun analyze() {
        try {
            val legs = rows.map { row ->
                val match = row.match.text.toString().trim()
                val market = row.market.text.toString().trim()
                require(match.isNotEmpty() && market.isNotEmpty()) { "Completa partido y mercado en cada selección." }
                val percentage = row.probability.text.toString().trim().replace(",", ".").toDouble()
                require(percentage in 0.0..100.0) { "Las probabilidades deben estar entre 0 y 100." }
                BetLeg(matchId = match.lowercase(Locale.ROOT), market = market, selection = market, probability = percentage / 100.0)
            }
            val estimate = BetBuilderEngine.estimate(legs)
            fun pct(value: Double) = String.format(Locale.getDefault(), "%.1f%%", value * 100.0)
            result.text = "ANÁLISIS DE LA COMBINADA\n\n" +
                "Selecciones: ${estimate.legs}\n" +
                "Referencia si fueran independientes: ${pct(estimate.independenceReference)}\n" +
                "Límite inferior matemático: ${pct(estimate.minimumPossible)}\n" +
                "Límite superior matemático: ${pct(estimate.maximumPossible)}\n" +
                "Pares del mismo partido: ${estimate.sameMatchPairs}\n\n" + estimate.warning
        } catch (e: Exception) {
            result.text = e.message ?: "Revisa las selecciones introducidas."
        }
    }
}
