package com.example.sportsaipro

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.util.Locale
import java.util.zip.ZipInputStream

object HistoricalRepository {
    private const val RELEASE = "11footy-2026-11-10"
    private const val BASE = "https://github.com/fm-devlab/11footy-dataset/releases/download/" + RELEASE + "/"
    private val archives = mapOf(
        "ESP_1_la-liga" to "spain.la-liga.csv.zip",
        "ESP_2_segunda-division" to "spain.segunda.csv.zip",
        "ENG_1_premier-league" to "england.premier-league.csv.zip",
        "ENG_2_championship" to "england.championship.csv.zip",
        "GER_1_bundesliga" to "germany.bundesliga.csv.zip",
        "GER_2_2-bundesliga" to "germany.2-bundesliga.csv.zip",
        "ITA_1_serie-a" to "italy.serie-a.csv.zip",
        "FRA_1_ligue-1" to "france.ligue-1.csv.zip",
        "UEFA_1_champions-league" to "european-cups.champions-league.csv.zip",
        "UEFA_1_europa-league" to "european-cups.europa-league.csv.zip",
        "UEFA_1_conference-league" to "european-cups.conference-league.csv.zip"
    )

    private fun download(context: Context, name: String): File {
        val dir = File(context.filesDir, "historical").apply { mkdirs() }
        val target = File(dir, name)
        if (target.exists() && target.length() > 100_000) return target
        val partial = File(dir, name + ".part")
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(BASE + name).openConnection() as HttpURLConnection).apply {
                connectTimeout = 30000
                readTimeout = 120000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "SportsAIPro-Android/5.2.0")
            }
            if (connection.responseCode !in 200..299) error("HTTP " + connection.responseCode)
            connection.inputStream.use { input -> partial.outputStream().use { output -> input.copyTo(output) } }
            if (partial.length() < 100_000) error("Descarga histórica incompleta")
            if (target.exists()) target.delete()
            check(partial.renameTo(target)) { "No se pudo guardar el histórico" }
            return target
        } finally {
            connection?.disconnect()
            if (partial.exists()) partial.delete()
        }
    }

    private fun splitCsv(line: String): List<String> {
        val result = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (ch == '"') {
                if (quoted && i + 1 < line.length && line[i + 1] == '"') {
                    cell.append('"')
                    i++
                } else quoted = !quoted
            } else if (ch == ',' && !quoted) {
                result.add(cell.toString())
                cell.setLength(0)
            } else cell.append(ch)
            i++
        }
        result.add(cell.toString())
        return result
    }

    private fun readTable(file: File, tableName: String): List<Map<String, String>> {
        ZipInputStream(file.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name.substringAfterLast('/') == tableName + ".csv") {
                    val reader = BufferedReader(InputStreamReader(zip, Charsets.UTF_8))
                    val header = reader.readLine() ?: return emptyList()
                    val keys = splitCsv(header.removePrefix("\uFEFF"))
                    val rows = mutableListOf<Map<String, String>>()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isBlank()) continue
                        val values = splitCsv(line)
                        if (values.size == keys.size) {
                            rows.add(keys.indices.associate { keys[it] to values[it] })
                        }
                    }
                    return rows
                }
                zip.closeEntry()
            }
        }
        error("No se encontró " + tableName + ".csv")
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9]"), "")

    private fun get(row: Map<String, String>, key: String) = row[key].orEmpty().trim()

    fun analyze(context: Context, folder: String, homeName: String, awayName: String): String {
        val archiveName = archives[folder]
            ?: return "Histórico no disponible para esta competición. No se mostrarán datos inventados."
        val file = download(context, archiveName)
        val teams = readTable(file, "teams")
        fun locate(name: String) = teams.firstOrNull {
            normalize(get(it, "name")) == normalize(name) ||
                normalize(get(it, "short_name")) == normalize(name)
        }
        val homeTeam = locate(homeName)
        val awayTeam = locate(awayName)
        if (homeTeam == null || awayTeam == null) {
            return "No se han identificado con seguridad los dos equipos en el archivo histórico. No se mostrarán estadísticas dudosas."
        }
        val homeId = get(homeTeam, "team_id")
        val awayId = get(awayTeam, "team_id")
        val matches = readTable(file, "matches").filter {
            val h = get(it, "home_team_id")
            val a = get(it, "away_team_id")
            ((h == homeId && a == awayId) || (h == awayId && a == homeId)) &&
                get(it, "home_goals").isNotBlank() && get(it, "away_goals").isNotBlank()
        }.sortedByDescending { get(it, "local_date") }.take(5)
        if (matches.isEmpty()) return "No hay enfrentamientos directos históricos registrados para " + homeName + " y " + awayName + " en esta competición."

        val ids = matches.map { get(it, "match_id") }.toSet()
        val statRows = readTable(file, "match_team_statistics").filter { get(it, "match_id") in ids }
        val stats = statRows.groupBy { Pair(get(it, "match_id"), get(it, "team_id")) }
        val metrics = listOf(
            Pair("Córners", "corners"),
            Pair("Amarillas", "yellow_cards"),
            Pair("Rojas", "red_cards"),
            Pair("Tiros", "shots"),
            Pair("Tiros a puerta", "shots_on_target"),
            Pair("Faltas", "fouls")
        )
        // Totales por partido: solo se contabilizan cuando existen los datos de ambos equipos.
        val totals = metrics.associate { it.second to mutableListOf<Int>() }
        val marketLines = mapOf(
            "corners" to 8.5,
            "yellow_cards" to 3.5,
            "red_cards" to 0.5,
            "shots" to 21.5,
            "shots_on_target" to 7.5,
            "fouls" to 22.5
        )
        val output = StringBuilder()
        output.append("HISTORIAL DIRECTO · ÚLTIMOS " + matches.size + " PARTIDOS\n")
        output.append(homeName + " vs " + awayName + "\nFuente: 11footy\n\n")
        matches.forEach { match ->
            val matchId = get(match, "match_id")
            val matchHomeId = get(match, "home_team_id")
            val matchAwayId = get(match, "away_team_id")
            fun teamStats(teamId: String): Map<String, String>? {
                val rows = stats[Pair(matchId, teamId)].orEmpty()
                return rows.firstOrNull { get(it, "layer") == "report" }
                    ?: rows.firstOrNull { get(it, "layer") == "feed" }
            }
            val hs = teamStats(matchHomeId)
            val as_ = teamStats(matchAwayId)
            val displayedHome = if (matchHomeId == homeId) homeName else awayName
            val displayedAway = if (matchAwayId == awayId) awayName else homeName
            output.append(get(match, "local_date") + " · " + displayedHome + " " +
                get(match, "home_goals") + "-" + get(match, "away_goals") + " " + displayedAway +
                " · Campo: " + displayedHome + " (local)\n")
            metrics.forEach { metric ->
                val key = metric.second
                val rawHome = hs?.get(key).orEmpty()
                val rawAway = as_?.get(key).orEmpty()
                val ours = if (matchHomeId == homeId) rawHome else rawAway
                val theirs = if (matchHomeId == homeId) rawAway else rawHome
                output.append("  " + metric.first + ": " + ours.ifBlank { "ND" } + " - " + theirs.ifBlank { "ND" } + "\n")
                val first = ours.toIntOrNull()
                val second = theirs.toIntOrNull()
                if (first != null && second != null && first >= 0 && second >= 0) {
                    totals[key]?.add(first + second)
                }
            }
        }
        // Mercados de goles calculados con marcadores H2H completos.
        val goalRows = matches.mapNotNull { match ->
            val h = get(match, "home_goals").toIntOrNull()
            val a = get(match, "away_goals").toIntOrNull()
            if (h == null || a == null || h < 0 || a < 0) null
            else {
                val matchHomeId = get(match, "home_team_id")
                val selectedHomeGoals = if (matchHomeId == homeId) h else a
                val selectedAwayGoals = if (matchHomeId == homeId) a else h
                Triple(h + a, selectedHomeGoals, selectedAwayGoals)
            }
        }
        fun percent(hits: Int, sample: Int): String =
            if (sample == 0) "ND" else "$hits/$sample (${hits * 100 / sample}%)"
        output.append("\n1X2 · últimos enfrentamientos directos\n")
        if (goalRows.isEmpty()) {
            output.append("1X2: sin marcadores completos\n")
        } else {
            val sample1x2 = goalRows.size
            val wins1 = goalRows.count { it.second > it.third }
            val draws = goalRows.count { it.second == it.third }
            val wins2 = goalRows.count { it.second < it.third }
            output.append("1 · Gana $homeName: " + percent(wins1, sample1x2) + "\n")
            output.append("X · Empate: " + percent(draws, sample1x2) + "\n")
            output.append("2 · Gana $awayName: " + percent(wins2, sample1x2) + "\n")
        }
        output.append("\nGOLES · últimos enfrentamientos directos\n")
        if (goalRows.isEmpty()) {
            output.append("Goles: sin marcadores completos\n")
        } else {
            val totalsGoals = goalRows.map { it.first }
            val sample = totalsGoals.size
            output.append("Media de goles totales: " +
                String.format(Locale.US, "%.2f", totalsGoals.average()) +
                " · muestra $sample/${matches.size}\n")
            listOf(0.5, 1.5, 2.5, 3.5).forEach { line ->
                val hits = totalsGoals.count { it > line }
                output.append("Más de $line goles: " + percent(hits, sample) + "\n")
            }
            val under25 = totalsGoals.count { it < 2.5 }
            val btts = goalRows.count { it.second > 0 && it.third > 0 }
            output.append("Menos de 2,5 goles: " + percent(under25, sample) + "\n")
            output.append("Ambos equipos marcan: " + percent(btts, sample) + "\n")
            val homeScored = goalRows.map { it.second }
            val awayScored = goalRows.map { it.third }
            output.append("Goles de $homeName: media " +
                String.format(Locale.US, "%.2f", homeScored.average()) +
                " · total " + homeScored.sum() + " · muestra $sample/$sample\n")
            output.append("Goles de $awayName: media " +
                String.format(Locale.US, "%.2f", awayScored.average()) +
                " · total " + awayScored.sum() + " · muestra $sample/$sample\n")
        }
        output.append("\nRESUMEN DE MERCADOS · total de ambos equipos\n")
        output.append("Frecuencias observadas en los H2H disponibles; no son predicciones.\n")
        metrics.forEach { metric ->
            val values = totals[metric.second].orEmpty()
            val line = marketLines[metric.second]
            if (values.isEmpty() || line == null) {
                output.append(metric.first + ": ND (sin datos completos)\n")
            } else {
                val average = values.average()
                val hits = values.count { it > line }
                output.append(metric.first + " totales: media " +
                    String.format(Locale.US, "%.2f", average) +
                    " · más de $line: " + percent(hits, values.size) +
                    " · muestra " + values.size + "/" + matches.size + "\n")
            }
        }
        output.append("\nND = no disponible. Se priorizan datos 'report'; si faltan, se usa 'feed'. Licencia 11footy: CC BY-NC 4.0, uso no comercial.")
        return output.toString()
    }
}