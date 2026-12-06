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
        val selection: EditText,
        val odds: EditText,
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
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(17), dp(18), dp(17), dp(24))
            setBackgroundColor(ink)
        }
        val scroll = ScrollView(this).apply { setBackgroundColor(ink); addView(root) }
        root.addView(text("SPORTS AI PRO  /  BET BUILDER", 12f, mint, true))
        root.addView(text("Constructor de combinadas", 25f, Color.WHITE, true).apply {
            setPadding(0, dp(8), 0, dp(4))
        })
        root.addView(text("Introduce tus pronósticos y cuotas. No necesitas introducir probabilidades.", 13f, Color.LTGRAY))
        root.addView(text("TUS SELECCIONES", 12f, mint, true).apply { setPadding(0, dp(20), 0, dp(8)) })
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(list)
        val add = Button(this).apply {
            text = "+ AÑADIR SELECCIÓN"; isAllCaps = false
            setTextColor(ink); setBackgroundColor(lime)
            setOnClickListener { addLeg() }
        }
        root.addView(add, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(10) })
        val analyze = Button(this).apply {
            text = "ANALIZAR COMBINADA CON IA"; isAllCaps = false
            setTextColor(ink); setBackgroundColor(mint)
            setOnClickListener { analyze() }
        }
        root.addView(analyze, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(9) })
        result = text("Añade tus selecciones. Aquí aparecerá el informe de análisis.", 14f, Color.WHITE)
        result.setPadding(dp(14), dp(14), dp(14), dp(14))
        result.background = rounded(panel)
        root.addView(result, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        root.addView(text(
            "El constructor es independiente del análisis de partidos. La conexión con un motor de IA real es necesaria para emitir probabilidades propias; esta versión no inventará un porcentaje ni presentará una regla matemática como inteligencia artificial.",
            11f, Color.YELLOW
        ).apply { setPadding(dp(3), dp(12), dp(3), 0) })
        addLeg()
        setContentView(scroll)
    }

    private fun addLeg() {
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        fun field(hint: String, numeric: Boolean = false) = EditText(this).apply {
            this.hint = hint; textSize = 14f
            setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY)
            inputType = if (numeric) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL else InputType.TYPE_CLASS_TEXT
            setSingleLine(true); setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply { setColor(panel); cornerRadius = dp(12).toFloat(); setStroke(dp(1), Color.rgb(48,68,91)) }
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply { setColor(Color.rgb(17,27,43)); cornerRadius = dp(16).toFloat() }
        }
        val match = field("Partido (ej. Equipo A - Equipo B)")
        val market = field("Mercado (ej. Total de goles)")
        val selection = field("Pronóstico (ej. Más de 2,5 goles)")
        val odds = field("Cuota decimal (ej. 1,65)", true)
        card.addView(match)
        card.addView(market, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(7) })
        card.addView(selection, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(7) })
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        bottom.addView(odds, LinearLayout.LayoutParams(0, dp(46), 1f))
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
        rows.add(LegRow(match, market, selection, odds, card))
    }

    private fun analyze() {
        try {
            require(rows.isNotEmpty()) { "Añade al menos una selección." }
            val legs = rows.map { row ->
                val match = row.match.text.toString().trim()
                val market = row.market.text.toString().trim()
                val selection = row.selection.text.toString().trim()
                val odds = row.odds.text.toString().trim().replace(",", ".").toDouble()
                require(match.isNotEmpty() && market.isNotEmpty() && selection.isNotEmpty()) {
                    "Completa partido, mercado y pronóstico en cada selección."
                }
                require(odds > 1.0 && odds.isFinite()) { "Introduce cuotas decimales superiores a 1,00." }
                Triple(match, "$market: $selection", odds)
            }
            val combinedOdds = legs.fold(1.0) { acc, leg -> acc * leg.third }
            val implied = 1.0 / combinedOdds * 100.0
            val duplicateMatches = legs.groupBy { it.first.lowercase(Locale.ROOT) }.filterValues { it.size > 1 }
            val sameMatchCount = duplicateMatches.values.sumOf { it.size * (it.size - 1) / 2 }
            val report = StringBuilder()
            report.append("RESUMEN DE TU COMBINADA\n\n")
            report.append("Selecciones: ${legs.size}\n")
            report.append("Cuota combinada orientativa: ${String.format(Locale.getDefault(), "%.2f", combinedOdds)}\n")
            report.append("Probabilidad implícita de la cuota: ${String.format(Locale.getDefault(), "%.2f", implied)}%\n\n")
            report.append("REVISIÓN PREVIA\n")
            report.append("• Partidos con varias selecciones: ${duplicateMatches.size}\n")
            if (sameMatchCount > 0) report.append("• Atención: hay ${sameMatchCount} pares de selecciones del mismo partido; pueden depender unas de otras.\n")
            if (legs.size >= 6) report.append("• Combinada larga: cada selección adicional aumenta la dificultad de acertar todas.\n")
            report.append("\nINFORME DE IA\n")
            report.append("El análisis predictivo de IA todavía no está conectado a este constructor. No sería honesto inventar una probabilidad de acierto ni llamar IA a un cálculo de cuotas. El constructor ya admite selecciones independientes del módulo de partidos; el siguiente paso es conectar el motor de análisis para evaluar los mercados, correlaciones y riesgos de toda la combinada.")
            result.text = report.toString()
        } catch (e: Exception) {
            result.text = e.message ?: "Revisa las selecciones introducidas."
        }
    }
}
