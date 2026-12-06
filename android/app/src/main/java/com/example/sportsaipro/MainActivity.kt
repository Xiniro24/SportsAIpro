package com.example.sportsaipro

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val bg = Color.rgb(9, 15, 27)
    private val panel = Color.rgb(20, 31, 49)
    private val panel2 = Color.rgb(29, 43, 64)
    private val green = Color.rgb(54, 211, 153)
    private val muted = Color.rgb(161, 174, 195)
    private val network = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var apiKey: EditText
    private lateinit var matchDate: EditText
    private lateinit var countrySpinner: Spinner
    private lateinit var leagueSpinner: Spinner
    private lateinit var output: LinearLayout
    private lateinit var status: TextView
    private lateinit var loadButton: Button
    private var autoRefresh = false
    private var leagues = listOf<League>()
    private var countries = listOf<String>()
    private var fixtures = listOf<JSONObject>()
    private var selectedLeagueId = 0
    private var catalogLoaded = false

    private data class League(val id: Int, val name: String, val country: String, val fixtures: Int)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
    }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply { setBackgroundColor(bg) }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 22, 20, 28)
            setBackgroundColor(bg)
        }
        scroll.addView(page)
        page.addView(TextView(this).apply {
            text = "SPORTSAIPRO 4.5"
            textSize = 27f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(green)
        })
        page.addView(TextView(this).apply {
            text = "CENTRO DE ANÁLISIS DE FÚTBOL"
            textSize = 12f
            letterSpacing = .12f
            setTextColor(muted)
            setPadding(0, 3, 0, 18)
        })
        section(page, "CONEXIÓN DE DATOS")
        apiKey = EditText(this).apply {
            hint = "Clave API SportAPI (sk_live_...)"
            setText(getPreferences(0).getString("sportapi_key", "") ?: "")
            textSize = 15f
            setTextColor(Color.WHITE)
            setHintTextColor(muted)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
            setPadding(14, 12, 14, 12)
            setBackgroundColor(panel2)
        }
        page.addView(apiKey, match())
        page.addView(actionButton("GUARDAR Y VALIDAR CONEXIÓN") {
            val key = apiKey.text.toString().trim()
            if (!key.startsWith("sk_live_")) showStatus("Introduce una clave SportAPI válida.")
            else {
                getPreferences(0).edit().putString("sportapi_key", key).apply()
                loadCatalog(key, true)
            }
        })
        section(page, "FILTROS DE COMPETICIÓN")
        page.addView(fieldLabel("PAÍS"))
        countrySpinner = spinner()
        page.addView(countrySpinner, match())
        page.addView(fieldLabel("LIGA / COMPETICIÓN"))
        leagueSpinner = spinner()
        page.addView(leagueSpinner, match())
        countrySpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (countries.isNotEmpty()) populateLeagues(position)
            }
        }
        leagueSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val country = countrySpinner.selectedItem?.toString() ?: "Todos los países"
                val list = leagues.filter { country == "Todos los países" || it.country == country }
                selectedLeagueId = if (position == 0) 0 else list.getOrNull(position - 1)?.id ?: 0
                if (fixtures.isNotEmpty()) renderFixtures()
            }
        }
        section(page, "CALENDARIO DE PARTIDOS")
        matchDate = EditText(this).apply {
            setText(today())
            textSize = 16f
            setTextColor(Color.WHITE)
            setHintTextColor(muted)
            setSingleLine(true)
            setPadding(14, 12, 14, 12)
            setBackgroundColor(panel2)
        }
        page.addView(matchDate, match())
        loadButton = actionButton("CARGAR PARTIDOS DE LA FECHA") { loadMatches(false) }
        page.addView(loadButton)
        page.addView(actionButton("PARTIDOS EN DIRECTO") { loadMatches(true) })
        page.addView(actionButton("ACTUALIZAR LIGAS") {
            val key = apiKey.text.toString().trim()
            if (key.startsWith("sk_live_")) loadCatalog(key, true) else showStatus("Introduce primero tu clave API.")
        })
        status = TextView(this).apply {
            text = "Conecta SportAPI para descargar el catálogo real de ligas y partidos."
            textSize = 13f
            setTextColor(Color.rgb(255, 207, 100))
            setPadding(14, 14, 14, 14)
            setBackgroundColor(panel)
        }
        val statusParams = match()
        statusParams.topMargin = dp(12)
        page.addView(status, statusParams)
        section(page, "ENCUENTROS")
        output = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(output)
        page.addView(TextView(this).apply {
            text = "Datos proporcionados por SportAPI. Las estadísticas no disponibles se identificarán como tales; no se inventan porcentajes ni resultados garantizados."
            textSize = 11f
            setTextColor(muted)
            setPadding(0, 18, 0, 0)
        })
        setContentView(scroll)
    }

    private fun section(parent: LinearLayout, title: String) {
        parent.addView(TextView(this).apply {
            text = title
            textSize = 15f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = .06f
            setTextColor(green)
            setPadding(0, 18, 0, 8)
        })
    }

    private fun fieldLabel(value: String) = TextView(this).apply {
        text = value
        textSize = 12f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(muted)
        setPadding(0, 8, 0, 4)
    }

    private fun spinner() = Spinner(this).apply {
        setPadding(dp(8), dp(4), dp(8), dp(4))
        setBackgroundColor(panel2)
    }

    private fun match() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
        bottomMargin = dp(8)
    }

    private fun actionButton(title: String, action: () -> Unit) = Button(this).apply {
        text = title
        textSize = 13f
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        setTextColor(Color.WHITE)
        isAllCaps = false
        setBackgroundColor(Color.rgb(45, 70, 91))
        setPadding(dp(10), dp(10), dp(10), dp(10))
        setOnClickListener { action() }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun showStatus(value: String) {
        if (::status.isInitialized) status.text = value
    }

    private fun loadCatalog(key: String, thenLoadMatches: Boolean) {
        showStatus("Descargando catálogo oficial de ligas y países...")
        network.execute {
            try {
                val json = request("/leagues", key)
                val data = json.optJSONArray("data") ?: JSONArray()
                val found = ArrayList<League>()
                for (i in 0 until data.length()) {
                    val countryObj = data.optJSONObject(i) ?: continue
                    val country = countryObj.optString("country", "Otros")
                    val items = countryObj.optJSONArray("leagues") ?: JSONArray()
                    for (j in 0 until items.length()) {
                        val item = items.optJSONObject(j) ?: continue
                        if (!item.isNull("id")) found.add(
                            League(item.optInt("id"), item.optString("name", "Competición"), country, item.optInt("fixtures_count", 0))
                        )
                    }
                }
                runOnUiThread {
                    leagues = found.sortedWith(compareBy<League> { it.country }.thenBy { it.name })
                    countries = listOf("Todos los países") + leagues.map { it.country }.distinct().sorted()
                    catalogLoaded = true
                    countrySpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, countries)
                    populateLeagues(0)
                    showStatus("Catálogo cargado: ${leagues.size} competiciones en ${countries.size - 1} países.")
                    if (thenLoadMatches) loadMatches(false)
                }
            } catch (e: Exception) {
                runOnUiThread { showStatus("No se pudo cargar el catálogo de ligas: " + errorMessage(e)) }
            }
        }
    }

    private fun populateLeagues(countryPosition: Int) {
        if (!::leagueSpinner.isInitialized || countries.isEmpty()) return
        val country = countries.getOrNull(countryPosition) ?: "Todos los países"
        val filtered = leagues.filter { country == "Todos los países" || it.country == country }
        val labels = listOf("Todas las ligas") + filtered.map { it.name }
        leagueSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        selectedLeagueId = 0
    }

    private fun loadMatches(liveOnly: Boolean) {
        val key = apiKey.text.toString().trim()
        val date = matchDate.text.toString().trim()
        if (!key.startsWith("sk_live_")) {
            showStatus("Falta una clave SportAPI válida. Introdúcela y pulsa GUARDAR Y VALIDAR.")
            return
        }
        if (!date.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
            showStatus("Fecha no válida. Usa YYYY-MM-DD.")
            return
        }
        getPreferences(0).edit().putString("sportapi_key", key).apply()
        if (!catalogLoaded) {
            loadCatalog(key, false)
            showStatus("Primero se está descargando el catálogo de ligas. Vuelve a cargar los partidos en unos segundos.")
            return
        }
        showStatus("Consultando partidos reales de SportAPI...")
        loadButton.isEnabled = false
        output.removeAllViews()
        network.execute {
            try {
                val json = request("/fixtures/date/" + date, key)
                val data = json.optJSONArray("data") ?: JSONArray()
                val found = ArrayList<JSONObject>()
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val live = item.optString("status").equals("LIVE", true)
                    val leagueId = item.optInt("league_id", -1)
                    if ((!liveOnly || live) && (selectedLeagueId == 0 || leagueId == selectedLeagueId)) found.add(item)
                }
                runOnUiThread {
                    fixtures = found
                    loadButton.isEnabled = true
                    showStatus("SportAPI conectada · ${found.size} partidos · ${date}" + if (liveOnly) " · EN DIRECTO" else "")
                    renderFixtures()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    loadButton.isEnabled = true
                    showStatus(errorMessage(e))
                }
            }
        }
    }

    private fun renderFixtures() {
        if (!::output.isInitialized) return
        output.removeAllViews()
        if (fixtures.isEmpty()) {
            output.addView(TextView(this).apply {
                text = "No hay encuentros para los filtros seleccionados en esta fecha."
                textSize = 14f
                setTextColor(muted)
                setPadding(4, 14, 4, 14)
            })
            return
        }
        val grouped = fixtures.groupBy { it.optString("league_name", "Competición") }.toSortedMap()
        grouped.forEach { (leagueName, games) ->
            output.addView(TextView(this).apply {
                text = leagueName.uppercase(Locale.getDefault()) + "  ·  ${games.size} PARTIDOS"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(green)
                setPadding(2, 14, 2, 7)
            })
            games.forEach { addMatchCard(it) }
        }
    }

    private fun addMatchCard(match: JSONObject) {
        val home = match.optString("home_team", "Local")
        val away = match.optString("away_team", "Visitante")
        val hs = if (match.isNull("home_score")) "-" else match.optString("home_score")
        val ascore = if (match.isNull("away_score")) "-" else match.optString("away_score")
        val state = match.optString("status", "No disponible")
        val minute = match.optString("minute", "")
        val id = match.optLong("id", -1L)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(panel)
        }
        val params = match()
        params.bottomMargin = dp(9)
        card.layoutParams = params
        card.addView(TextView(this).apply {
            text = home + "     " + hs + "  -  " + ascore + "     " + away
            textSize = 16f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(5), 0, dp(8))
        })
        card.addView(TextView(this).apply {
            text = state + if (minute.isNotBlank() && minute != "null") " · ${minute}" else ""
            textSize = 12f
            setTextColor(muted)
            gravity = Gravity.CENTER
        })
        if (id > 0) card.addView(actionButton("ABRIR ANÁLISIS DEL PARTIDO") { loadMatchDetail(id, home, away) })
        output.addView(card)
    }

    private fun request(path: String, key: String): JSONObject {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL("https://sportapi.ai/api" + path).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("X-Api-Key", key)
                setRequestProperty("User-Agent", "SportsAIPro-Android/4.5")
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val message = try { JSONObject(body).optString("error", "HTTP " + code) } catch (_: Exception) { "HTTP " + code }
                throw Exception("SportAPI HTTP " + code + ": " + message)
            }
            val json = JSONObject(body)
            if (!json.optBoolean("success", true)) throw Exception(json.optString("error", "La API indicó un error."))
            return json
        } finally { connection?.disconnect() }
    }

    private fun loadMatchDetail(id: Long, home: String, away: String) {
        val key = apiKey.text.toString().trim()
        showStatus("Cargando ficha de ${home} - ${away}...")
        network.execute {
            try {
                val fixtureJson = request("/fixtures/" + id, key)
                val fixture = fixtureJson.optJSONObject("fixture") ?: JSONObject()
                val statsJson = try { request("/fixtures/" + id + "/stats", key) } catch (_: Exception) { JSONObject() }
                val eventsJson = try { request("/fixtures/" + id + "/events", key) } catch (_: Exception) { JSONObject() }
                val stats = statsJson.optJSONObject("data")
                val events = eventsJson.optJSONArray("data") ?: fixture.optJSONArray("events") ?: JSONArray()
                val report = StringBuilder()
                report.append(home + " - " + away + "\n")
                report.append("Competición: " + fixture.optString("league_name", "No disponible") + "\n")
                report.append("Estado: " + fixture.optString("status", "No disponible") + "\n\n")
                if (stats != null) {
                    appendStats(report, "LOCAL", stats.optJSONObject("home"))
                    appendStats(report, "VISITANTE", stats.optJSONObject("away"))
                } else report.append("Estadísticas detalladas no disponibles.\n")
                report.append("\nEVENTOS\n")
                if (events.length() == 0) report.append("El proveedor no ha devuelto eventos.\n")
                for (i in 0 until events.length()) {
                    val event = events.optJSONObject(i) ?: continue
                    report.append(event.optString("minute", "") + " · " + event.optString("event_type", "Evento") + " · " + event.optString("player_name", "") + "\n")
                }
                runOnUiThread {
                    android.app.AlertDialog.Builder(this).setTitle("ANÁLISIS DEL PARTIDO")
                        .setMessage(report.toString()).setPositiveButton("CERRAR", null).show()
                    showStatus("Ficha consultada. Los datos no disponibles se indican expresamente.")
                }
            } catch (e: Exception) {
                runOnUiThread { showStatus("No se pudo cargar la ficha: " + errorMessage(e)) }
            }
        }
    }

    private fun appendStats(out: StringBuilder, title: String, data: JSONObject?) {
        out.append(title + "\n")
        if (data == null) { out.append("Sin datos disponibles.\n"); return }
        val fields = listOf(
            "shots" to "Tiros", "shots_on_target" to "Tiros a puerta",
            "shots_off_target" to "Tiros fuera", "fouls" to "Faltas",
            "total_passes" to "Pases", "pass_accuracy" to "Precisión de pase %",
            "tackles" to "Entradas", "saves" to "Paradas", "yellow_cards" to "Tarjetas amarillas"
        )
        fields.forEach { if (!data.isNull(it.first)) out.append(it.second + ": " + data.opt(it.first) + "\n") }
        out.append("\n")
    }

    private fun errorMessage(e: Exception): String {
        val message = e.message ?: "Error de conexión"
        return when {
            message.contains("HTTP 401") -> "Clave API incorrecta o revocada (401)."
            message.contains("HTTP 429") -> "Límite de peticiones SportAPI alcanzado (429)."
            message.contains("HTTP 404") -> "Endpoint o recurso no encontrado (404). Revisa la versión de API."
            message.contains("Unable to resolve host", true) -> "Sin acceso a sportapi.ai. Comprueba Internet o DNS."
            message.contains("failed to connect", true) || message.contains("timeout", true) -> "No se pudo conectar con SportAPI. Comprueba la red."
            else -> message
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        network.shutdownNow()
        super.onDestroy()
    }
}
