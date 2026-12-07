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

    fun markets(h2h: List<PublicFootballMatch>): List<MarketMetric> {
        val played = h2h.filter { it.finished }
        if (played.isEmpty()) return listOf(
            MarketMetric("Resultado 1X2", 0, null, null, "Datos insuficientes"),
            MarketMetric("Más/Menos goles", 0, null, null, "Datos insuficientes"),
            MarketMetric("Ambos marcan", 0, null, null, "Datos insuficientes"),
            MarketMetric("Córners", 0, null, null, "Datos insuficientes"),
            MarketMetric("Tarjetas", 0, null, null, "Datos insuficientes"),
            MarketMetric("Descanso", 0, null, null, "Datos insuficientes")
        )
        fun metric(title: String, values: List<Boolean>, note: String = ""): MarketMetric =
            if (values.isEmpty()) MarketMetric(title, 0, null, null, "Datos insuficientes")
            else {
                val hits = values.count { it }
                MarketMetric(title, values.size, hits, hits * 100.0 / values.size, note)
            }
        val goals = played.map { it.ftHome!! + it.ftAway!! }
        val corners = played.mapNotNull { m -> if (m.homeCorners != null && m.awayCorners != null) m.homeCorners + m.awayCorners else null }
        val cards = played.mapNotNull { m ->
            if (m.homeYellow != null && m.awayYellow != null && m.homeRed != null && m.awayRed != null)
                m.homeYellow + m.awayYellow + m.homeRed + m.awayRed else null
        }
        val ht = played.filter { it.htHome != null && it.htAway != null }
        return listOf(
            metric("Victoria equipo local (en cada H2H)", played.map { it.ftHome!! > it.ftAway!! }),
            metric("Empate (en cada H2H)", played.map { it.ftHome == it.ftAway }),
            metric("Victoria equipo visitante (en cada H2H)", played.map { it.ftHome!! < it.ftAway!! }),
            metric("Más de 1,5 goles", goals.map { it > 1 }),
            metric("Más de 2,5 goles", goals.map { it > 2 }),
            metric("Más de 3,5 goles", goals.map { it > 3 }),
            metric("Ambos equipos marcan", played.map { it.ftHome!! > 0 && it.ftAway!! > 0 }),
            metric("Más de 8,5 córners", corners.map { it > 8 }),
            metric("Más de 9,5 córners", corners.map { it > 9 }),
            metric("Más de 3,5 tarjetas", cards.map { it > 3 }),
            metric("Más de 4,5 tarjetas", cards.map { it > 4 }),
            metric("Descanso: empate", ht.map { it.htHome == it.htAway })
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
                    if (row.any { it.isNotNotBlank() }) result.add(row)
                    row = mutableListOf()
                }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) {
            row.add(cell.toString())
            if (row.any { it.isNotNotBlank() }) result.add(row)
        }
        return result
    }

    private fun String.isNotNotBlank(): Boolean = isNotBlank()
}
