package com.example.sportsaipro

import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** Public, no-credential football dataset models. Empty CSV fields remain null (never zero). */
data class PublicMatch(
    val date: String, val home: String, val away: String,
    val ftHome: Int?, val ftAway: Int?, val htHome: Int?, val htAway: Int?,
    val homeCorners: Int?, val awayCorners: Int?,
    val homeYellow: Int?, val awayYellow: Int?, val homeRed: Int?, val awayRed: Int?,
    val venue: String? = null
) { val finished: Boolean get() = ftHome != null && ftAway != null }

data class MarketLine(val label: String, val hits: Int, val sample: Int) {
    val percentage: Double? get() = if (sample == 0) null else hits * 100.0 / sample
}
data class MarketCard(val title: String, val sourceNote: String, val lines: List<MarketLine>)
data class H2HReport(val matches: List<PublicMatch>, val cards: List<MarketCard>)

/** Reads open-matchday CSV files without API keys or user setup. */
object OpenMatchdayRepository {
    private const val BASE = "https://raw.githubusercontent.com/oladeeayo/open-matchday/master/data/"

    fun loadResults(competitionFolder: String, season: String = "2627"): List<PublicMatch> {
        require(competitionFolder.matches(Regex("[A-Z0-9_-]+"))) { "Competición no válida" }
        require(season.matches(Regex("\\d{4}"))) { "Temporada no válida" }
        return parseResults(download(BASE + competitionFolder + "/results_" + season + ".csv"))
    }

    private fun download(address: String): String {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(address).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"; connectTimeout = 15000; readTimeout = 25000
                setRequestProperty("Accept", "text/csv")
                setRequestProperty("User-Agent", "SportsAIPro-Android/5.1.0")
            }
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("Fuente pública no disponible (HTTP " + code + ")")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally { connection?.disconnect() }
    }

    private fun parseResults(csv: String): List<PublicMatch> {
        val rows = parseCsv(csv)
        if (rows.isEmpty()) return emptyList()
        val header = rows.first().mapIndexed { index, value -> value.trim() to index }.toMap()
        fun value(row: List<String>, key: String): String? =
            header[key]?.let { row.getOrNull(it)?.trim()?.takeIf(String::isNotEmpty) }
        fun int(row: List<String>, key: String): Int? = value(row, key)?.toIntOrNull()
        return rows.drop(1).mapNotNull { row ->
            val home = value(row, "home") ?: return@mapNotNull null
            val away = value(row, "away") ?: return@mapNotNull null
            PublicMatch(
                date = value(row, "date") ?: "", home = home, away = away,
                ftHome = int(row, "ft_home"), ftAway = int(row, "ft_away"),
                htHome = int(row, "ht_home"), htAway = int(row, "ht_away"),
                homeCorners = int(row, "home_corners"), awayCorners = int(row, "away_corners"),
                homeYellow = int(row, "home_yellow"), awayYellow = int(row, "away_yellow"),
                homeRed = int(row, "home_red"), awayRed = int(row, "away_red")
            )
        }
    }

    /** RFC-4180-style parser; commas inside quoted team names are preserved. */
    private fun parseCsv(source: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < source.length) {
            val ch = source[i]
            when {
                ch == '"' && quoted && i + 1 < source.length && source[i + 1] == '"' -> { cell.append('"'); i++ }
                ch == '"' -> quoted = !quoted
                ch == ',' && !quoted -> { row.add(cell.toString()); cell.setLength(0) }
                (ch == '\\n' || ch == '\\r') && !quoted -> {
                    if (ch == '\\r' && i + 1 < source.length && source[i + 1] == '\\n') i++
                    row.add(cell.toString()); cell.setLength(0)
                    if (row.any { it.isNotBlank() }) rows.add(row)
                    row = mutableListOf()
                }
                else -> cell.append(ch)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) {
            row.add(cell.toString())
            if (row.any { it.isNotBlank() }) rows.add(row)
        }
        return rows
    }
}

/** Computes independent market cards from the selected fixture's H2H sample only. */
object MarketAnalysisEngine {
    fun build(homeTeam: String, awayTeam: String, allMatches: List<PublicMatch>, limit: Int = 10): H2HReport {
        val selected = allMatches.asSequence().filter { it.finished }.filter {
            (sameTeam(it.home, homeTeam) && sameTeam(it.away, awayTeam)) ||
                (sameTeam(it.home, awayTeam) && sameTeam(it.away, homeTeam))
        }.sortedByDescending { it.date }.take(limit.coerceIn(1, 10)).toList()
        if (selected.isEmpty()) return H2HReport(emptyList(), emptyList())

        val valid = selected.filter { it.finished }
        val homeWins = valid.count { resultFor(it, homeTeam) == "1" }
        val draws = valid.count { resultFor(it, homeTeam) == "X" }
        val awayWins = valid.count { resultFor(it, homeTeam) == "2" }
        val goals = valid.map { it.ftHome!! + it.ftAway!! }
        val btts = valid.count { it.ftHome!! > 0 && it.ftAway!! > 0 }
        val cards = mutableListOf<MarketCard>()

        cards += MarketCard("Resultado final", "Historial directo; " + valid.size + " partidos", listOf(
            MarketLine("Victoria de " + homeTeam, homeWins, valid.size),
            MarketLine("Empate", draws, valid.size), MarketLine("Victoria de " + awayTeam, awayWins, valid.size)
        ))
        cards += MarketCard("Doble oportunidad", "Misma muestra de resultados", listOf(
            MarketLine("1X", homeWins + draws, valid.size),
            MarketLine("X2", awayWins + draws, valid.size),
            MarketLine("12", homeWins + awayWins, valid.size)
        ))
        cards += MarketCard("Goles totales", "Solo resultados finalizados", listOf(
            overUnder(goals, 0.5), overUnder(goals, 1.5), overUnder(goals, 2.5), overUnder(goals, 3.5)
        ))
        cards += MarketCard("Ambos equipos marcan", "Solo marcadores finales", listOf(
            MarketLine("Sí", btts, valid.size), MarketLine("No", valid.size - btts, valid.size)
        ))
        cards += teamGoalsCard(homeTeam, valid)
        cards += teamGoalsCard(awayTeam, valid)

        val halfTime = selected.filter { it.htHome != null && it.htAway != null }
        val htHome = halfTime.count {
            if (sameTeam(it.home, homeTeam)) it.htHome!! > it.htAway!! else it.htAway!! > it.htHome!!
        }
        val htDraw = halfTime.count { it.htHome == it.htAway }
        val htAway = halfTime.size - htHome - htDraw
        cards += MarketCard("Resultado al descanso", "Solo " + halfTime.size + " partidos con marcador HT", listOf(
            MarketLine("1", htHome, halfTime.size), MarketLine("X", htDraw, halfTime.size),
            MarketLine("2", htAway, halfTime.size)
        ))

        val cornerRows = selected.filter { it.homeCorners != null && it.awayCorners != null }
        val cornerTotals = cornerRows.map { it.homeCorners!! + it.awayCorners!! }
        cards += MarketCard("Córners totales", "Solo " + cornerRows.size + " partidos con datos", listOf(
            overUnder(cornerTotals, 7.5), overUnder(cornerTotals, 8.5),
            overUnder(cornerTotals, 9.5), overUnder(cornerTotals, 10.5)
        ))
        val homeCornerValues = cornerRows.map { if (sameTeam(it.home, homeTeam)) it.homeCorners!! else it.awayCorners!! }
        val awayCornerValues = cornerRows.map { if (sameTeam(it.home, awayTeam)) it.homeCorners!! else it.awayCorners!! }
        cards += MarketCard("Córners por equipo", "Solo partidos con córners disponibles", listOf(
            overUnder(homeCornerValues, 2.5, homeTeam + " más de"),
            overUnder(homeCornerValues, 3.5, homeTeam + " más de"),
            overUnder(awayCornerValues, 2.5, awayTeam + " más de"),
            overUnder(awayCornerValues, 3.5, awayTeam + " más de")
        ))

        val yellowRows = selected.filter { it.homeYellow != null && it.awayYellow != null }
        val yellowTotals = yellowRows.map { it.homeYellow!! + it.awayYellow!! }
        cards += MarketCard("Tarjetas amarillas", "Solo " + yellowRows.size + " partidos con datos", listOf(
            overUnder(yellowTotals, 1.5), overUnder(yellowTotals, 2.5),
            overUnder(yellowTotals, 3.5), overUnder(yellowTotals, 4.5)
        ))
        val redRows = selected.filter { it.homeRed != null && it.awayRed != null }
        val redTotals = redRows.map { it.homeRed!! + it.awayRed!! }
        cards += MarketCard("Tarjetas rojas", "Solo " + redRows.size + " partidos con datos", listOf(
            MarketLine("Al menos una roja", redTotals.count { it > 0 }, redTotals.size),
            MarketLine("Ninguna roja", redTotals.count { it == 0 }, redTotals.size)
        ))
        return H2HReport(selected, cards)
    }

    private fun teamGoalsCard(team: String, games: List<PublicMatch>): MarketCard {
        val values = games.map { if (sameTeam(it.home, team)) it.ftHome!! else it.ftAway!! }
        return MarketCard("Goles de " + team, "Enfrentamientos directos; " + values.size + " partidos", listOf(
            overUnder(values, 0.5), overUnder(values, 1.5), overUnder(values, 2.5)
        ))
    }

    private fun overUnder(values: List<Int>, line: Double, prefix: String = "Más de"): MarketLine =
        MarketLine(prefix + " " + line, values.count { it > line }, values.size)

    private fun resultFor(game: PublicMatch, selectedHome: String): String {
        val selectedIsHome = sameTeam(game.home, selectedHome)
        val selectedGoals = if (selectedIsHome) game.ftHome!! else game.ftAway!!
        val opponentGoals = if (selectedIsHome) game.ftAway!! else game.ftHome!!
        return when { selectedGoals > opponentGoals -> "1"; selectedGoals == opponentGoals -> "X"; else -> "2" }
    }

    private fun sameTeam(a: String, b: String): Boolean = normalize(a) == normalize(b)
    private fun normalize(value: String): String =
        value.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]"), "")
}
