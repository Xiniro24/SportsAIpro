package com.example.sportsaipro

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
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
    private val bg = Color.rgb(10,17,31)
    private val panel = Color.rgb(24,35,54)
    private val green = Color.rgb(61,220,151)
    private val network = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var apiKey: EditText
    private lateinit var matchDate: EditText
    private lateinit var output: LinearLayout
    private lateinit var status: TextView
    private var autoRefresh = true
    private val refreshTask = object : Runnable {
        override fun run() {
            if (autoRefresh && ::apiKey.isInitialized && apiKey.text.isNotBlank()) {
                loadMatches(true)
                handler.postDelayed(this, 60_000L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen()
        handler.postDelayed(refreshTask, 60_000L)
    }

    private fun screen() {
        val scroll = ScrollView(this)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22,24,22,28)
            setBackgroundColor(bg)
        }
        scroll.addView(page)
        fun label(value: String, size: Float = 15f, color: Int = Color.WHITE) =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                setPadding(0,8,0,8)
            }
        fun field(hintText: String, value: String = "") = EditText(this).apply {
            hint = hintText
            setText(value)
            textSize = 16f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setSingleLine(true)
            setPadding(14,8,14,8)
            setBackgroundColor(panel)
        }
        fun heading(value: String) { page.addView(label(value,19f,green)) }

        page.addView(label("SPORTSAIPRO 5.0.6",28f,green))
        page.addView(label("Análisis de fútbol con datos reales de SportAPI",14f,Color.LTGRAY))
        heading("CLAVE API SPORTAPI")
        apiKey = field("Pega aquí tu clave sk_live_")
        apiKey.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        apiKey.setText(getPreferences(0).getString("sportapi_key","") ?: "")
        page.addView(apiKey)
        page.addView(Button(this).apply {
            text = "GUARDAR CLAVE"
            setOnClickListener {
                val key = apiKey.text.toString().trim()
                if (!key.startsWith("sk_live_")) showStatus("La clave debe comenzar por sk_live_.")
                else {
                    getPreferences(0).edit().putString("sportapi_key",key).apply()
                    showStatus("Clave guardada en el almacenamiento privado de la aplicación.")
                }
            }
        })
        heading("PARTIDOS")
        matchDate = field("Fecha YYYY-MM-DD",today())
        matchDate.isFocusable = false
        matchDate.isClickable = true
        val dateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        dateRow.addView(matchDate, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        dateRow.addView(Button(this).apply {
            text = "CALENDARIO"
            setOnClickListener { showDatePicker() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        matchDate.setOnClickListener { showDatePicker() }
        page.addView(dateRow)
        page.addView(Button(this).apply {
            text = "CARGAR PARTIDOS DE LA FECHA"
            setOnClickListener { loadMatches(false) }
        })
        page.addView(Button(this).apply {
            text = "PARTIDOS EN DIRECTO"
            setOnClickListener { loadMatches(true) }
        })
        status = label("Introduce tu clave API y carga los partidos.",13f,Color.YELLOW)
        status.setPadding(12,12,12,12)
        status.setBackgroundColor(panel)
        page.addView(status)
        heading("RESULTADOS Y ANÁLISIS")
        output = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(output)
        page.addView(label("Fuente: SportAPI. Las estadísticas solo se muestran cuando el proveedor las devuelve. La API no ofrece cuotas de apuestas ni xG. No se presentan estimaciones como aciertos verificados. La aplicación no realiza apuestas.",12f,Color.YELLOW))
        setContentView(scroll)
    }

    private fun showDatePicker() {
        val current = matchDate.text.toString().trim()
        val parsed = try {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(current)
        } catch (_: Exception) { null }
        val calendar = java.util.Calendar.getInstance()
        if (parsed != null) calendar.time = parsed
        android.app.DatePickerDialog(
            this,
            { _, year, month, day ->
                matchDate.setText(String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day))
                showStatus("Fecha seleccionada. Pulsa CARGAR PARTIDOS DE LA FECHA.")
            },
            calendar.get(java.util.Calendar.YEAR),
            calendar.get(java.util.Calendar.MONTH),
            calendar.get(java.util.Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun today(): String = SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date())

    private fun showStatus(value: String) {
        if (::status.isInitialized) status.text = value
    }

    private fun loadMatches(liveOnly: Boolean) {
        val key = apiKey.text.toString().trim()
        val date = matchDate.text.toString().trim()
        if (!key.startsWith("sk_live_")) {
            showStatus("Falta una clave SportAPI válida. Pégala y pulsa GUARDAR CLAVE.")
            return
        }
        if (!date.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
            showStatus("Fecha no válida. Usa el formato YYYY-MM-DD.")
            return
        }
        getPreferences(0).edit().putString("sportapi_key",key).apply()
        showStatus("Conectando con SportAPI...")
        output.removeAllViews()
        network.execute {
            try {
                val json = request("/fixtures/date/" + date,key)
                val data = json.optJSONArray("data") ?: JSONArray()
                val matches = ArrayList<JSONObject>()
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val live = item.optString("status").equals("LIVE",true)
                    if (!liveOnly || live) matches.add(item)
                }
                runOnUiThread {
                    showStatus("Conexión correcta · " + matches.size + " partidos" + (if (liveOnly) " en directo" else "") + " · " + date)
                    output.removeAllViews()
                    if (matches.isEmpty()) {
                        output.addView(TextView(this).apply {
                            text = if (liveOnly) "No hay partidos marcados como LIVE en esta fecha." else "La API no devuelve partidos para esta fecha."
                            setTextColor(Color.WHITE)
                            setPadding(0,12,0,12)
                        })
                    }
                    matches.forEach { addMatchCard(it,key) }
                }
            } catch (e: Exception) {
                runOnUiThread { showStatus(errorMessage(e)) }
            }
        }
    }

    private fun request(path: String,key: String): JSONObject {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL("https://sportapi.ai/api" + path).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("Accept","application/json")
                setRequestProperty("X-Api-Key",key)
                setRequestProperty("User-Agent","SportsAIPro-Android/5.0.6")
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val message = try { JSONObject(body).optString("error","HTTP " + code) } catch (_: Exception) { "HTTP " + code }
                throw Exception("SportAPI HTTP " + code + ": " + message)
            }
            val json = JSONObject(body)
            if (!json.optBoolean("success",true)) throw Exception(json.optString("error","La API indicó un error."))
            return json
        } finally { connection?.disconnect() }
    }

    private fun requestHeadToHead(homeId: Long, awayId: Long, key: String): JSONObject {
        var connection: HttpURLConnection? = null
        try {
            val url = URL("https://api.sportsapipro.com/v1/football/games/h2h?competitor1=" + homeId + "&competitor2=" + awayId + "&numOfGames=10")
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("x-api-key", key)
                setRequestProperty("User-Agent", "SportsAIPro-Android/5.0.6")
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val message = try { JSONObject(body).optString("message", JSONObject(body).optString("error", "HTTP " + code)) } catch (_: Exception) { "HTTP " + code }
                throw Exception("SportsAPI Pro H2H HTTP " + code + ": " + message)
            }
            val json = JSONObject(body)
            if (!json.optBoolean("success", true)) throw Exception(json.optString("message", json.optString("error", "La API indicó un error.")))
            return json
        } finally { connection?.disconnect() }
    }

    private fun addMatchCard(match: JSONObject,key: String) {
        val home = match.optString("home_team","Local")
        val away = match.optString("away_team","Visitante")
        val homeScore = if (match.isNull("home_score")) "-" else match.optString("home_score")
        val awayScore = if (match.isNull("away_score")) "-" else match.optString("away_score")
        val league = match.optString("league_name","Competición")
        val state = match.optString("status","Estado no disponible")
        val minute = match.optString("minute","")
        val id = match.optLong("id",-1L)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14,12,14,12)
            setBackgroundColor(panel)
            val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT)
            params.setMargins(0,0,0,14)
            layoutParams = params
        }
        card.addView(TextView(this).apply { text = league; textSize = 13f; setTextColor(green) })
        card.addView(TextView(this).apply {
            text = home + "  " + homeScore + " - " + awayScore + "  " + away
            textSize = 17f
            setTextColor(Color.WHITE)
            setPadding(0,6,0,6)
        })
        card.addView(TextView(this).apply {
            text = "Estado: " + state + (if (minute.isNotBlank() && minute != "null") " · " + minute else "")
            textSize = 13f
            setTextColor(Color.LTGRAY)
        })
        if (id > 0) card.addView(Button(this).apply {
            text = "VER ESTADÍSTICAS Y EVENTOS"
            setOnClickListener { loadMatchDetail(id,home,away,key,match.optLong("home_id",-1L),match.optLong("away_id",-1L),match.optLong("league_id",-1L)) }
        })
        output.addView(card)
    }

    private fun loadMatchDetail(id: Long,home: String,away: String,key: String,selectedHomeId: Long,selectedAwayId: Long,selectedLeagueId: Long) {
        showStatus("Cargando estadísticas de " + home + " - " + away + "...")
        network.execute {
            try {
                val fixtureJson = request("/fixtures/" + id,key)
                val fixture = fixtureJson.optJSONObject("fixture") ?: JSONObject()
                val statsJson = try { request("/fixtures/" + id + "/stats",key) } catch (_: Exception) { JSONObject() }
                val eventsJson = try { request("/fixtures/" + id + "/events",key) } catch (_: Exception) { JSONObject() }
                val stats = statsJson.optJSONObject("data")
                val events = eventsJson.optJSONArray("data") ?: fixture.optJSONArray("events") ?: JSONArray()
                val homeId = fixture.optLong("home_id", selectedHomeId).let { if (it > 0) it else selectedHomeId }
                val awayId = fixture.optLong("away_id", selectedAwayId).let { if (it > 0) it else selectedAwayId }
                val leagueId = fixture.optLong("league_id", selectedLeagueId).let { if (it > 0) it else selectedLeagueId }
                val h2hJson = if (homeId > 0 && awayId > 0) {
                    try { requestHeadToHead(homeId, awayId, key) } catch (e: Exception) { JSONObject().put("h2h_error", errorMessage(e)) }
                } else JSONObject()
                val standingsJson = if (leagueId > 0) {
                    try { request("/standings/" + leagueId, key) } catch (_: Exception) { JSONObject() }
                } else JSONObject()
                val homeTeamJson = if (homeId > 0) try { request("/teams/" + homeId, key) } catch (_: Exception) { JSONObject() } else JSONObject()
                val awayTeamJson = if (awayId > 0) try { request("/teams/" + awayId, key) } catch (_: Exception) { JSONObject() } else JSONObject()
                val report = StringBuilder()
                report.append(home + " - " + away + "\n")
                report.append("Competición: " + fixture.optString("league_name", "No disponible") + "\n")
                report.append("Estado: " + fixture.optString("status","No disponible") + " · Minuto: " + fixture.optString("minute","-") + "\n\n")
                if (stats != null && statsJson.optBoolean("available",true)) {
                    appendStats(report,"LOCAL",stats.optJSONObject("home"))
                    appendStats(report,"VISITANTE",stats.optJSONObject("away"))
                } else report.append("Estadísticas detalladas no disponibles para este partido.\n")
                appendHeadToHead(report, h2hJson, homeId, awayId, home, away)
                appendRecentForm(report, homeTeamJson, homeId, home)
                appendRecentForm(report, awayTeamJson, awayId, away)
                appendStandings(report, standingsJson, homeId, awayId, home, away)
                report.append("\nEVENTOS DEL PARTIDO\n")
                if (events.length() == 0) report.append("El proveedor no ha devuelto eventos.\n")
                for (i in 0 until events.length()) {
                    val event = events.optJSONObject(i) ?: continue
                    report.append(event.optString("minute","") + " " + event.optString("event_type","Evento") + " · " + event.optString("team_side","") + " · " + event.optString("player_name","") + "\n")
                }
                runOnUiThread {
                    android.app.AlertDialog.Builder(this)
                        .setTitle("Ficha detallada")
                        .setMessage(report.toString())
                        .setPositiveButton("CERRAR",null)
                        .show()
                    showStatus("Ficha consultada. Los campos ausentes se indican como no disponibles.")
                }
            } catch (e: Exception) {
                runOnUiThread { showStatus("No se pudo cargar la ficha: " + errorMessage(e)) }
            }
        }
    }

    private fun appendHeadToHead(out: StringBuilder, json: JSONObject, homeId: Long, awayId: Long, home: String, away: String) {
        out.append("\nHISTORIAL DIRECTO · ÚLTIMOS 10 ENFRENTAMIENTOS\n")
        val games = json.optJSONArray("data")
        if (games == null || games.length() == 0) {
            out.append(json.optString("h2h_error", "SportAPI no ha devuelto enfrentamientos directos para estos equipos.") + "\n")
            return
        }
        val directGames = ArrayList<JSONObject>()
        for (i in 0 until games.length()) {
            val game = games.optJSONObject(i) ?: continue
            val hId = game.optLong("home_id", -1L)
            val aId = game.optLong("away_id", -1L)
            val hs = game.optInt("home_score", -1)
            val ascore = game.optInt("away_score", -1)
            val status = game.optString("status", "")
            val finished = hs >= 0 && ascore >= 0 &&
                (status.equals("FT", true) || status.equals("AET", true) || status.equals("PENS", true))
            val isDirect = (hId == homeId && aId == awayId) || (hId == awayId && aId == homeId)
            if (finished && isDirect) directGames.add(game)
        }
        directGames.sortByDescending { it.optString("date", "") }
        val selected = directGames.take(10)
        if (selected.isEmpty()) {
            out.append("No hay resultados finalizados verificables en el historial devuelto por SportAPI.\n")
            return
        }
        var homeTeamWins = 0
        var draws = 0
        var awayTeamWins = 0
        var totalGoals = 0
        var over15 = 0
        var over25 = 0
        var over35 = 0
        var bothScored = 0
        var homeAtHome = 0
        var homeAtHomeWins = 0
        var homeAtHomeDraws = 0
        var homeAtHomeLosses = 0
        var awayAtHome = 0
        var awayAtHomeWins = 0
        var awayAtHomeDraws = 0
        var awayAtHomeLosses = 0
        out.append("Partidos reales recuperados: " + selected.size + "\n")
        for (game in selected) {
            val hId = game.optLong("home_id", -1L)
            val aId = game.optLong("away_id", -1L)
            val hs = game.optInt("home_score", -1)
            val ascore = game.optInt("away_score", -1)
            val date = game.optString("date", "Fecha no disponible")
            val homeName = game.optString("home_team", if (hId == homeId) home else away)
            val awayName = game.optString("away_team", if (aId == awayId) away else home)
            out.append(date + " · " + homeName + " " + hs + "-" + ascore + " " + awayName + "\n")
            val selectedHomeScore = if (hId == homeId) hs else ascore
            val selectedAwayScore = if (hId == homeId) ascore else hs
            totalGoals += hs + ascore
            if (selectedHomeScore > selectedAwayScore) homeTeamWins++ else if (selectedHomeScore == selectedAwayScore) draws++ else awayTeamWins++
            if (hs + ascore >= 2) over15++
            if (hs + ascore >= 3) over25++
            if (hs + ascore >= 4) over35++
            if (hs > 0 && ascore > 0) bothScored++
            if (hId == homeId) {
                homeAtHome++
                if (hs > ascore) homeAtHomeWins++ else if (hs == ascore) homeAtHomeDraws++ else homeAtHomeLosses++
            } else {
                awayAtHome++
                if (hs > ascore) awayAtHomeWins++ else if (hs == ascore) awayAtHomeDraws++ else awayAtHomeLosses++
            }
        }
        val played = selected.size
        fun pct(value: Int): String = String.format(Locale.US, "%.1f%%", value * 100.0 / played)
        out.append("\nBALANCE GLOBAL · " + played + " PARTIDOS DIRECTOS\n")
        out.append(home + " gana: " + homeTeamWins + " (" + pct(homeTeamWins) + ") · Empates: " + draws + " (" + pct(draws) + ") · " + away + " gana: " + awayTeamWins + " (" + pct(awayTeamWins) + ")\n")
        out.append("Media de goles totales: " + String.format(Locale.US, "%.2f", totalGoals.toDouble() / played) + "\n")
        out.append("Más de 1.5 goles: " + pct(over15) + " · Más de 2.5: " + pct(over25) + " · Más de 3.5: " + pct(over35) + "\n")
        out.append("Ambos equipos marcaron: " + pct(bothScored) + "\n")
        out.append("\nEN EL CAMPO DE " + home.uppercase(Locale.getDefault()) + ": " + homeAtHome + " partidos · Victorias " + homeAtHomeWins + " · Empates " + homeAtHomeDraws + " · Derrotas " + homeAtHomeLosses + "\n")
        out.append("EN EL CAMPO DE " + away.uppercase(Locale.getDefault()) + ": " + awayAtHome + " partidos · Victorias " + awayAtHomeWins + " · Empates " + awayAtHomeDraws + " · Derrotas " + awayAtHomeLosses + "\n")
    }

    private fun appendRecentForm(out: StringBuilder, teamJson: JSONObject, teamId: Long, teamName: String) {
        out.append("\nÚLTIMOS PARTIDOS · " + teamName + "\n")
        val games = teamJson.optJSONArray("matches") ?: teamJson.optJSONArray("results")
        if (games == null || games.length() == 0) {
            out.append("Forma reciente no disponible en SportAPI para este equipo.\n")
            return
        }
        var played = 0
        var wins = 0
        var draws = 0
        var losses = 0
        var goalsFor = 0
        var goalsAgainst = 0
        val form = StringBuilder()
        for (i in 0 until games.length()) {
            val game = games.optJSONObject(i) ?: continue
            val status = game.optString("status", "")
            val hs = game.optInt("home_score", -1)
            val ascore = game.optInt("away_score", -1)
            if (hs < 0 || ascore < 0 || !(status.equals("FT", true) || status.equals("AET", true) || status.equals("PENS", true))) continue
            val hId = game.optLong("home_id", -1L)
            val aId = game.optLong("away_id", -1L)
            val homeName = game.optString("home_team", "")
            val awayName = game.optString("away_team", "")
            val isHome = if (hId > 0) hId == teamId else homeName.equals(teamName, true)
            val isAway = if (aId > 0) aId == teamId else awayName.equals(teamName, true)
            if (!isHome && !isAway) continue
            played++
            val gf = if (isHome) hs else ascore
            val ga = if (isHome) ascore else hs
            goalsFor += gf
            goalsAgainst += ga
            val outcome = if (gf > ga) { wins++; "V" } else if (gf == ga) { draws++; "E" } else { losses++; "D" }
            form.append(outcome)
            if (played >= 5) break
        }
        if (played == 0) {
            out.append("No hay resultados finalizados suficientes para calcular la forma.\n")
            return
        }
        out.append("Muestra: " + played + " partidos · Forma: " + form.toString() + "\n")
        out.append("Victorias: " + wins + " · Empates: " + draws + " · Derrotas: " + losses + "\n")
        out.append("Goles a favor: " + goalsFor + " · En contra: " + goalsAgainst + " · Media a favor: " + String.format(Locale.US, "%.2f", goalsFor.toDouble() / played) + "\n")
    }

    private fun appendStandings(out: StringBuilder, json: JSONObject, homeId: Long, awayId: Long, home: String, away: String) {
        out.append("\nCLASIFICACIÓN ACTUAL\n")
        val rows = json.optJSONArray("data")
        if (rows == null || rows.length() == 0) {
            out.append("Clasificación no disponible para esta competición o temporada.\n")
            return
        }
        var foundHome = false
        var foundAway = false
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val team = row.optJSONObject("team") ?: continue
            val id = team.optLong("id", -1L)
            if (id == homeId) {
                out.append(home + ": puesto " + row.optString("position", "-") + " · " + row.optString("points", "-") + " puntos · " + row.optString("played", "-") + " partidos\n")
                foundHome = true
            }
            if (id == awayId) {
                out.append(away + ": puesto " + row.optString("position", "-") + " · " + row.optString("points", "-") + " puntos · " + row.optString("played", "-") + " partidos\n")
                foundAway = true
            }
        }
        if (!foundHome) out.append(home + ": sin posición disponible en esta tabla.\n")
        if (!foundAway) out.append(away + ": sin posición disponible en esta tabla.\n")
    }

    private fun appendStats(out: StringBuilder,title: String,data: JSONObject?) {
        out.append(title + "\n")
        if (data == null) {
            out.append("Sin datos disponibles.\n")
            return
        }
        val fields = listOf(
            "shots" to "Tiros","shots_on_target" to "Tiros a puerta",
            "shots_off_target" to "Tiros fuera","fouls" to "Faltas",
            "total_passes" to "Pases","pass_accuracy" to "Precisión de pase %",
            "tackles" to "Entradas","tackle_success" to "Entradas ganadas %",
            "saves" to "Paradas","yellow_cards" to "Tarjetas amarillas"
        )
        fields.forEach { pair ->
            if (!data.isNull(pair.first)) out.append(pair.second + ": " + data.opt(pair.first) + "\n")
        }
        out.append("\n")
    }

    private fun errorMessage(e: Exception): String {
        val message = e.message ?: "Error de conexión"
        return when {
            message.contains("HTTP 401") -> "Clave API incorrecta o revocada (401). Genera una nueva en SportAPI."
            message.contains("HTTP 429") -> "Límite de peticiones SportAPI alcanzado (429). Espera al reinicio."
            message.contains("Unable to resolve host",true) -> "No se puede resolver sportapi.ai. Comprueba Internet o DNS."
            message.contains("failed to connect",true) || message.contains("timeout",true) -> "No se pudo conectar con sportapi.ai. Comprueba la red e inténtalo de nuevo."
            else -> message
        }
    }

    override fun onDestroy() {
        autoRefresh = false
        handler.removeCallbacks(refreshTask)
        network.shutdownNow()
        super.onDestroy()
    }
}
