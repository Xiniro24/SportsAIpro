package com.example.sportsaipro

import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.util.Locale

/**
 * Keyless public-data client. Empty CSV cells stay null: they are never converted to zero.
 * Source: open-matchday, current-season CSV files. Historical depth is not guaranteed.
 */
data class PublicFootballMatch(
    val date: String,
    val home: String,
    val away: String,
    val ftHome: Int?,
    val ftAway: Int?,
    val htHome: Int?,
    val htAway: Int?,
    val homeCorners: Int?,
    val awayCorners: Int?,
    val homeYellow: Int?,
    val awayYellow: Int?,
    val homeRed: Int?,
    val awayRed: Int?
) {
    val finished: Boolean get() = ftHome != null && ftAway != null
}

data class MarketMetric(
    val title: String,
    val sample: Int,
    val hits: Int?,
    val percentage: Double?,
    val note: String
)

data class PublicTeamFixture(val date: String, val time: String, val home: String, val away: String)

object PublicFootballData {
    private const val BASE = "https://raw.githubusercontent.com/oladeeayo/open-matchday/master/data"
    private const val SEASON = "2627"

    val openLigaShortcuts = mapOf(
        "La Liga" to "la1",
        "Premier League" to "pl",
        "Bundesliga" to "bl1",
        "Serie A" to "it1",
        "Ligue 1" to "fr1",
        "Champions League" to "ucl",
        "Eredivisie" to "nl1",
        "Primeira Liga" to "p",
        "Belgian Pro League" to "bl1",
        "Süper Lig" to "tr1",
        "Greek Super League" to "gr1"
    )

    // Stable folder IDs from the public dataset's league index.
    val competitions = linkedMapOf(
        "La Liga" to "ESP_1_la-liga",
        "Premier League" to "ENG_1_premier-league",
        "Bundesliga" to "GER_1_bundesliga",
        "Serie A" to "ITA_1_serie-a",
        "Ligue 1" to "FRA_1_ligue-1",
        "Champions League" to "UEFA_1_champions-league",
        "Eredivisie" to "NED_1_eredivisie",
        "Primeira Liga" to "POR_1_primeira-liga",
        "Belgian Pro League" to "BEL_1_pro-league",
        "Süper Lig" to "TUR_1_super-lig",
        "Greek Super League" to "GRE_1_super-league",
        "MLS" to "USA_1_mls",
        "Brasileirão" to "BRA_1_serie-a"
    )

    fun loadResults(folder: String): List<PublicFootballMatch> {
        val csv = download("$BASE/$folder/results_$SEASON.csv")
        val rows = parseCsv(csv)
        if (rows.isEmpty()) return emptyList()
        val header = rows.first().map { it.trim() }
        return rows.drop(1).mapNotNull { row ->
            if (row.size < header.size) return@mapNotNull null
            val v = header.indices.associate { header[it] to row[it].trim() }
            val home = v["home"].orEmpty()
            val away = v["away"].orEmpty()
            if (home.isBlank() || away.isBlank()) return@mapNotNull null
            PublicFootballMatch(
                date = v["date"].orEmpty(), home = home, away = away,
                ftHome = v.int("ft_home"), ftAway = v.int("ft_away"),
                htHome = v.int("ht_home"), htAway = v.int("ht_away"),
                homeCorners = v.int("home_corners"), awayCorners = v.int("away_corners"),
                homeYellow = v.int("home_yellow"), awayYellow = v.int("away_yellow"),
                homeRed = v.int("home_red"), awayRed = v.int("away_red")
            )
        }
    }


    /**
     * Retrieves direct head-to-head matches using OpenLigaDB team IDs.
     * Both club IDs are resolved in the selected competition/season; the API
     * returns their direct meetings rather than each club's unrelated fixtures.
     */
    fun loadHeadToHeadHistory(shortcut: String, season: Int, selectedHome: String,
                              selectedAway: String, limit: Int = 10): List<PublicFootballMatch> {
        val teams = org.json.JSONArray(download("https://api.openligadb.de/getavailableteams/$shortcut/$season"))
        fun findTeam(name: String): Int {
            var found = -1
            for (i in 0 until teams.length()) {
                val team = teams.optJSONObject(i) ?: continue
                if (normalize(team.optString("teamName")) == normalize(name)) {
                    found = team.optInt("teamId", -1)
                    break
                }
            }
            if (found < 0) throw IllegalStateException("No se encontró el identificador de $name en esta competición.")
            return found
        }
        val homeId = findTeam(selectedHome)
        val awayId = findTeam(selectedAway)
        val array = org.json.JSONArray(download("https://api.openligadb.de/getmatchdata/$homeId/$awayId"))
        val matches = mutableListOf<PublicFootballMatch>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            if (!item.optBoolean("matchIsFinished", false)) continue
            val t1 = item.optJSONObject("team1")?.optString("teamName").orEmpty()
            val t2 = item.optJSONObject("team2")?.optString("teamName").orEmpty()
            if (normalize(t1) != normalize(selectedHome) && normalize(t1) != normalize(selectedAway)) continue
            if (normalize(t2) != normalize(selectedHome) && normalize(t2) != normalize(selectedAway)) continue
            val resultArray = item.optJSONArray("matchResults") ?: org.json.JSONArray()
            var ft1: Int? = null; var ft2: Int? = null
            var ht1: Int? = null; var ht2: Int? = null
            for (j in 0 until resultArray.length()) {
                val result = resultArray.optJSONObject(j) ?: continue
                val x = result.optInt("pointsTeam1", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }
                val y = result.optInt("pointsTeam2", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }
                when (result.optInt("resultTypeID", -1)) {
                    1 -> { ht1 = x; ht2 = y }
                    2 -> { ft1 = x; ft2 = y }
                }
            }
            if (ft1 == null || ft2 == null) continue
            matches.add(PublicFootballMatch(
                date = item.optString("matchDateTime").take(10),
                home = t1, away = t2, ftHome = ft1, ftAway = ft2,
                htHome = ht1, htAway = ht2,
                homeCorners = null, awayCorners = null,
                homeYellow = null, awayYellow = null, homeRed = null, awayRed = null
            ))
        }
        val ordered = matches.sortedByDescending { it.date }
        // Prefer ten direct meetings; when fewer exist, use the five latest.
        // If fewer than five exist, show only the verified matches available.
        val selectedCount = if (ordered.size >= 10) 10 else minOf(5, ordered.size)
        return ordered.take(minOf(limit, selectedCount))
    }

    fun loadFixtures(folder: String): List<PublicTeamFixture> {
        val rows = parseCsv(download("$BASE/$folder/fixtures_$SEASON.csv"))
        if (rows.isEmpty()) return emptyList()
        val header = rows.first().map { it.trim() }
        return rows.drop(1).mapNotNull { row ->
            if (row.size < header.size) return@mapNotNull null
            val v = header.indices.associate { header[it] to row[it].trim() }
            val home = v["home"].orEmpty()
            val away = v["away"].orEmpty()
            if (home.isBlank() || away.isBlank()) null
            else PublicTeamFixture(v["date"].orEmpty(), v["time"].orEmpty(), home, away)
        }
    }

    /** Exact pair only; orientation is retained and both venues are labelled. */
    fun headToHead(rows: List<PublicFootballMatch>, selectedHome: String, selectedAway: String): List<PublicFootballMatch> {
        val h = normalize(selectedHome)
        val a = normalize(selectedAway)
        return rows.filter {
            val x = normalize(it.home); val y = normalize(it.away)
            (x == h && y == a) || (x == a && y == h)
        }.filter { it.finished }.sortedByDescending { it.date }.take(10)
    }

    fun markets(h2h: List<PublicFootballMatch>, selectedHome: String, selectedAway: String): List<MarketMetric> {
        val played = h2h.filter { it.finished }
        fun metric(title: String, values: List<Boolean>): MarketMetric {
            if (values.isEmpty()) return MarketMetric(title, 0, null, null, "Datos insuficientes")
            val hits = values.count { it }
            return MarketMetric(title, values.size, hits, hits * 100.0 / values.size, "")
        }
        fun goalsFor(team: String): List<Int> = played.mapNotNull { m ->
            when {
                normalize(m.home) == normalize(team) -> m.ftHome
                normalize(m.away) == normalize(team) -> m.ftAway
                else -> null
            }
        }
        val homeGoals = goalsFor(selectedHome)
        val awayGoals = goalsFor(selectedAway)
        val totals = played.map { it.ftHome!! + it.ftAway!! }
        val homeCorners = played.mapNotNull { m -> if (normalize(m.home) == normalize(selectedHome)) m.homeCorners else if (normalize(m.away) == normalize(selectedHome)) m.awayCorners else null }
        val awayCorners = played.mapNotNull { m -> if (normalize(m.home) == normalize(selectedAway)) m.homeCorners else if (normalize(m.away) == normalize(selectedAway)) m.awayCorners else null }
        val corners = played.mapNotNull { m -> if (m.homeCorners != null && m.awayCorners != null) m.homeCorners + m.awayCorners else null }
        val cards = played.mapNotNull { m -> if (m.homeYellow != null && m.awayYellow != null && m.homeRed != null && m.awayRed != null) m.homeYellow + m.awayYellow + m.homeRed + m.awayRed else null }
        val ht = played.filter { it.htHome != null && it.htAway != null }
        fun htWins(team: String) = ht.map { m ->
            val gf = if (normalize(m.home) == normalize(team)) m.htHome!! else m.htAway!!
            val ga = if (normalize(m.home) == normalize(team)) m.htAway!! else m.htHome!!
            gf > ga
        }
        val homeWins = played.map { m ->
            val gf = if (normalize(m.home) == normalize(selectedHome)) m.ftHome!! else m.ftAway!!
            val ga = if (normalize(m.home) == normalize(selectedHome)) m.ftAway!! else m.ftHome!!
            gf > ga
        }
        val draws = played.map { it.ftHome == it.ftAway }
        val awayWins = homeWins.indices.map { !homeWins[it] && !draws[it] }
        return listOf(
            metric("$selectedHome gana (1)", homeWins),
            metric("Empate (X)", draws),
            metric("$selectedAway gana (2)", awayWins),
            metric("Doble oportunidad 1X", homeWins.indices.map { homeWins[it] || draws[it] }),
            metric("Doble oportunidad X2", awayWins.indices.map { awayWins[it] || draws[it] }),
            metric("Doble oportunidad 12", homeWins.indices.map { homeWins[it] || awayWins[it] }),
            metric("Más de 0,5 goles", totals.map { it > 0 }),
            metric("Más de 1,5 goles", totals.map { it > 1 }),
            metric("Más de 2,5 goles", totals.map { it > 2 }),
            metric("Más de 3,5 goles", totals.map { it > 3 }),
            metric("Menos de 2,5 goles", totals.map { it < 3 }),
            metric("Menos de 3,5 goles", totals.map { it < 4 }),
            metric("Ambos marcan - Sí", played.map { it.ftHome!! > 0 && it.ftAway!! > 0 }),
            metric("Ambos marcan - No", played.map { it.ftHome!! == 0 || it.ftAway!! == 0 }),
            metric("$selectedHome más de 0,5 goles", homeGoals.map { it > 0 }),
            metric("$selectedHome más de 1,5 goles", homeGoals.map { it > 1 }),
            metric("$selectedAway más de 0,5 goles", awayGoals.map { it > 0 }),
            metric("$selectedAway más de 1,5 goles", awayGoals.map { it > 1 }),
            metric("Descanso: gana $selectedHome", htWins(selectedHome)),
            metric("Descanso: gana $selectedAway", htWins(selectedAway)),
            metric("Descanso: empate", ht.map { it.htHome == it.htAway }),
            metric("Más de 7,5 córners totales", corners.map { it > 7 }),
            metric("Más de 8,5 córners totales", corners.map { it > 8 }),
            metric("Más de 9,5 córners totales", corners.map { it > 9 }),
            metric("$selectedHome más de 3,5 córners", homeCorners.map { it > 3 }),
            metric("$selectedAway más de 3,5 córners", awayCorners.map { it > 3 }),
            metric("Más de 2,5 tarjetas", cards.map { it > 2 }),
            metric("Más de 3,5 tarjetas", cards.map { it > 3 }),
            metric("Más de 4,5 tarjetas", cards.map { it > 4 })
        )
    }

    private fun Map<String, String>.int(key: String): Int? = this[key]?.takeIf { it.isNotBlank() }?.toIntOrNull()

    private fun normalize(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9]"), "")

    private fun download(address: String): String {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 25000
            setRequestProperty("User-Agent", "SportsAIPro-Android/5.1.0")
            setRequestProperty("Accept", "text/csv")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("Fuente pública no disponible (HTTP $code)")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    /** RFC-4180 compatible CSV reader, including quoted commas and escaped quotes. */
    private fun parseCsv(source: String): List<List<String>> {
        val result = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < source.length) {
            val c = source[i]
            when {
                c == '"' && quoted && i + 1 < source.length && source[i + 1] == '"' -> { cell.append('"'); i++ }
                c == '"' -> quoted = !quoted
                c == ',' && !quoted -> { row.add(cell.toString()); cell.setLength(0) }
                (c == '\n' || c == '\r') && !quoted -> {
                    if (c == '\r' && i + 1 < source.length && source[i + 1] == '\n') i++
                    row.add(cell.toString()); cell.setLength(0)
                    if (row.any { it.isNotBlank() }) result.add(row)
                    row = mutableListOf()
                }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) {
            row.add(cell.toString())
            if (row.any { it.isNotBlank() }) result.add(row)
        }
        return result
    }
}
