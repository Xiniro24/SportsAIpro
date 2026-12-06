package com.example.sportsaipro

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.text.InputType
import android.view.Gravity
import android.widget.*
import android.graphics.drawable.GradientDrawable
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

class BetBuilderActivity : Activity() {
    private val ink = Color.rgb(7, 13, 24)
    private val panel = Color.rgb(24, 37, 57)
    private val lime = Color.rgb(173, 255, 36)
    private val mint = Color.rgb(61, 220, 151)

    // Se configurará con la URL real cuando el Worker esté desplegado.
    private val analysisEndpoint = "https://CONFIGURAR-AL-DESPLEGAR.workers.dev"
    // No introducir aquí la clave privada del proveedor de IA.
    private val appAccessToken = "CONFIGURAR_TOKEN_DE_ACCESO"

    private lateinit var list: LinearLayout
    private lateinit var result: TextView
    private lateinit var analyzeButton: Button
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
        root.addView(text("Añade partidos, mercados, pronósticos y cuotas. No introduzcas probabilidades.", 13f, Color.LTGRAY))
        root.addView(text("TUS SELECCIONES", 12f, mint, true).apply { setPadding(0, dp(20), 0, dp(8)) })
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(list)
        val add = Button(this).apply {
            text = "+ AÑADIR SELECCIÓN"; isAllCaps = false
            setTextColor(ink); setBackgroundColor(lime)
            setOnClickListener { addLeg() }
        }
        root.addView(add, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(10) })
        analyzeButton = Button(this).apply {
            text = "ANALIZAR COMBINADA CON IA"; isAllCaps = false
            setTextColor(ink); setBackgroundColor(mint)
            setOnClickListener { analyze() }
        }
        root.addView(analyzeButton, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(9) })
        result = text("Añade tus selecciones. La aplicación enviará la combinada completa al motor de análisis cuando el servidor esté configurado.", 14f, Color.WHITE)
        result.setPadding(dp(14), dp(14), dp(14), dp(14))
        result.background = rounded(panel)
        root.addView(result, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        root.addView(text(
            "El constructor funciona de forma independiente de las probabilidades de cada partido. La IA evalúa la combinada completa y advierte cuando faltan datos; no inventa estadísticas ni porcentajes.",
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
        val selections = try {
            require(rows.isNotEmpty()) { "Añade al menos una selección." }
            JSONArray().apply {
                rows.forEachIndexed { index, row ->
                    val match = row.match.text.toString().trim()
                    val market = row.market.text.toString().trim()
                    val selection = row.selection.text.toString().trim()
                    val odds = row.odds.text.toString().trim().replace(",", ".").toDouble()
                    require(match.isNotEmpty() && market.isNotEmpty() && selection.isNotEmpty()) {
                        "Completa partido, mercado y pronóstico en la selección ${index + 1}."
                    }
                    require(odds > 1.0 && odds <= 1000.0 && odds.isFinite()) {
                        "La cuota de la selección ${index + 1} debe ser superior a 1,00."
                    }
                    put(JSONObject().apply {
                        put("match", match); put("market", market)
                        put("selection", selection); put("odds", odds)
                    })
                }
            }
        } catch (e: Exception) {
            result.text = e.message ?: "Revisa las selecciones introducidas."
            return
        }

        if (analysisEndpoint.contains("CONFIGURAR-AL-DESPLEGAR") ||
            appAccessToken == "CONFIGURAR_TOKEN_DE_ACCESO") {
            result.text = "CONSTRUCTOR LISTO\n\nHas añadido ${selections.length()} selecciones. La conexión real con IA está preparada en el código, pero falta desplegar el servidor y configurar su dirección y acceso. No se ha generado un porcentaje ficticio."
            return
        }

        analyzeButton.isEnabled = false
        analyzeButton.text = "ANALIZANDO..."
        result.text = "Enviando la combinada completa al motor de IA..."
        Thread {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(analysisEndpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 30000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("X-App-Token", appAccessToken)
                }
                val payload = JSONObject().put("selections", selections).toString()
                connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val response = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
                val json = JSONObject(response)
                if (code !in 200..299) throw IllegalStateException(json.optString("error", "Error del servidor ($code)."))
                val report = json.optJSONObject("report") ?: throw IllegalStateException("El servidor no devolvió el informe esperado.")
                val formatted = formatReport(report)
                runOnUiThread { result.text = formatted }
            } catch (e: Exception) {
                runOnUiThread { result.text = "NO SE PUDO COMPLETAR EL ANÁLISIS\n\n${e.message ?: "Error de conexión"}.\n\nComprueba que el servidor esté desplegado y configurado." }
            } finally {
                connection?.disconnect()
                runOnUiThread {
                    analyzeButton.isEnabled = true
                    analyzeButton.text = "ANALIZAR COMBINADA CON IA"
                }
            }
        }.start()
    }

    private fun formatReport(report: JSONObject): String {
        val out = StringBuilder("INFORME DE ANÁLISIS DE LA COMBINADA\n\n")
        out.append(report.optString("summary", "Análisis recibido.")).append("\n\n")
        out.append("Cuota conjunta: ").append(String.format(Locale.getDefault(), "%.2f", report.optDouble("combined_odds"))).append("\n")
        out.append("Probabilidad implícita de cuota: ").append(String.format(Locale.getDefault(), "%.2f", report.optDouble("market_implied_percent"))).append("%\n")
        val estimate = report.opt("estimated_success_percent")
        out.append("Estimación del modelo: ").append(if (estimate == null || estimate == JSONObject.NULL) "No disponible con los datos actuales" else "$estimate%").append("\n")
        out.append("Nivel de riesgo: ").append(report.optString("risk_level", "No determinado")).append("\n")
        appendArray(out, "MOTIVOS DE RIESGO", report.optJSONArray("risk_reasons"))
        appendArray(out, "SELECCIONES MÁS DÉBILES", report.optJSONArray("weakest_selections"))
        appendArray(out, "DATOS QUE FALTAN", report.optJSONArray("missing_data"))
        appendArray(out, "SUGERENCIAS", report.optJSONArray("suggestions"))
        out.append("\nLa probabilidad implícita de la cuota no equivale a una predicción de acierto.")
        return out.toString()
    }

    private fun appendArray(out: StringBuilder, title: String, values: JSONArray?) {
        if (values == null || values.length() == 0) return
        out.append("\n\n").append(title).append("\n")
        for (i in 0 until values.length()) {
            val item = values.opt(i)
            out.append("• ")
            if (item is JSONObject) out.append(item.toString()) else out.append(item.toString())
            out.append("\n")
        }
    }
}
