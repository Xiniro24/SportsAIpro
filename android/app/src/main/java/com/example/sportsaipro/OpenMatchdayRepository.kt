package com.example.sportsaipro

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Datos públicos Open-Matchday. No requiere cuenta, token ni API key.
 * Solo convierte filas reales de CSV a objetos para la interfaz.
 */
object OpenMatchdayRepository {
    data class League(val id:Int, val name:String, val folder:String)
    val leagues = listOf(
        League(1,"España · LaLiga","ESP_1_la-liga"),
        League(2,"Inglaterra · Premier League","ENG_1_premier-league"),
        League(3,"Alemania · Bundesliga","GER_1_bundesliga"),
        League(4,"Italia · Serie A","ITA_1_serie-a"),
        League(5,"Francia · Ligue 1","FRA_1_ligue-1")
    )
    private const val BASE="https://raw.githubusercontent.com/oladeeayo/open-matchday/master/data"

    fun load(date:String): Pair<List<JSONObject>,List<String>> {
        val matches=ArrayList<JSONObject>()
        val available=ArrayList<String>()
        leagues.forEach { league ->
            try {
                val fixtures=download("${BASE}/${league.folder}/fixtures_2627.csv")
                val results=download("${BASE}/${league.folder}/results_2627.csv")
                var count=0
                (parse(fixtures)+parse(results)).distinctBy { it.optString("datetime")+"|"+it.optString("home_team")+"|"+it.optString("away_team") }
                    .filter { it.optString("datetime").startsWith(date) }
                    .forEach { row -> row.put("league_id",league.id).put("league_name",league.name); matches.add(row); count++ }
                if(count>0 || fixtures.isNotBlank() || results.isNotBlank()) available.add(league.name)
            } catch (_:Exception) { }
        }
        return matches.sortedBy { it.optString("datetime") } to available
    }

    private fun download(address:String):String {
        val c=URL(address).openConnection() as HttpURLConnection
        try {
            c.connectTimeout=12000; c.readTimeout=20000
            c.setRequestProperty("User-Agent","SportsAIPro-Android/6.1")
            val code=c.responseCode
            if(code !in 200..299) return ""
            return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally { c.disconnect() }
    }

    private fun parse(csv:String):List<JSONObject> {
        if(csv.isBlank()) return emptyList()
        val lines=csv.replace("\r","").split("\n").filter { it.isNotBlank() }
        if(lines.size<2) return emptyList()
        val headers=splitCsv(lines.first()).map { it.trim().lowercase(Locale.ROOT) }
        return lines.drop(1).mapNotNull { line ->
            try {
                val values=splitCsv(line)
                fun v(name:String)=values.getOrNull(headers.indexOf(name))?.trim().orEmpty()
                val date=normalizeDate(v("date"))
                val home=v("home"); val away=v("away")
                if(date.isBlank() || home.isBlank() || away.isBlank()) return@mapNotNull null
                val hh=v("ft_home"); val aa=v("ft_away")
                val finished=hh.toIntOrNull()!=null && aa.toIntOrNull()!=null
                JSONObject().apply {
                    put("id",0); put("datetime",date+"T"+v("time").ifBlank { "12:00" }+":00")
                    put("home_team",home); put("away_team",away)
                    put("home_score",if(finished) hh.toInt() else JSONObject.NULL)
                    put("away_score",if(finished) aa.toInt() else JSONObject.NULL)
                    put("status",if(finished) "FT" else "NS")
                    put("source","Open-Matchday")
                    put("home_corners",v("home_corners").toIntOrNull() ?: JSONObject.NULL)
                    put("away_corners",v("away_corners").toIntOrNull() ?: JSONObject.NULL)
                    put("home_yellow",v("home_yellow").toIntOrNull() ?: JSONObject.NULL)
                    put("away_yellow",v("away_yellow").toIntOrNull() ?: JSONObject.NULL)
                }
            } catch (_:Exception) { null }
        }
    }

    private fun normalizeDate(value:String):String {
        val s=value.trim()
        if(s.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) return s
        val formats=listOf("dd/MM/yy","dd/MM/yyyy","d/M/yy","d/M/yyyy")
        formats.forEach { pattern ->
            try { val d=SimpleDateFormat(pattern,Locale.US).parse(s); if(d!=null) return SimpleDateFormat("yyyy-MM-dd",Locale.US).format(d) } catch (_:Exception) { }
        }
        return s
    }

    private fun splitCsv(line:String):List<String> {
        val out=ArrayList<String>(); val cell=StringBuilder(); var quoted=false; var i=0
        while(i<line.length) {
            val ch=line[i]
            if(ch=='"') {
                if(quoted && i+1<line.length && line[i+1]=='"') { cell.append('"'); i++ }
                else quoted=!quoted
            } else if(ch==',' && !quoted) { out.add(cell.toString()); cell.setLength(0) }
            else cell.append(ch)
            i++
        }
        out.add(cell.toString())
        return out
    }
}
