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
        League(5,"Francia · Ligue 1","FRA_1_ligue-1"),
        League(6,"Argentina · Liga Profesional","ARG_1_liga-profesional"),
        League(7,"Brasil · Brasileirão Série A","BRA_1_serie-a"),
        League(8,"Estados Unidos · MLS","USA_1_mls"),
        League(9,"Portugal · Primeira Liga","POR_1_primeira-liga"),
        League(10,"Países Bajos · Eredivisie","NED_1_eredivisie")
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


    fun historicalReport(leagueId:Int, home:String, away:String):String {
        val league=leagues.firstOrNull { it.id==leagueId } ?: return "Histórico no disponible."
        val rows=parse(download("${BASE}/${league.folder}/results_2627.csv"))
            .filter { !it.isNull("home_score") && !it.isNull("away_score") }
            .sortedBy { it.optString("datetime") }
        if(rows.isEmpty()) return "No hay resultados históricos publicados para esta competición."
        fun percent(value:Int,total:Int)=if(total==0) "—" else String.format(Locale.US,"%.1f%%",100.0*value/total)
        fun team(name:String,homeOnly:Boolean):String {
            val sample=rows.filter { if(homeOnly) it.optString("home_team").equals(name,true) else it.optString("away_team").equals(name,true) }.takeLast(10)
            if(sample.isEmpty()) return "$name: sin muestra histórica en esta condición.\\n"
            var win=0; var draw=0; var loss=0; var o15=0; var o25=0; var o35=0; var btts=0; var cornersN=0; var corners9=0
            sample.forEach { r ->
                val h=r.optInt("home_score"); val a=r.optInt("away_score")
                val gf=if(homeOnly) h else a; val ga=if(homeOnly) a else h
                if(gf>ga) win++ else if(gf==ga) draw++ else loss++
                if(h+a>=2) o15++; if(h+a>=3) o25++; if(h+a>=4) o35++; if(h>0&&a>0) btts++
                val hasHc=!r.isNull("home_corners"); val hasAc=!r.isNull("away_corners")
                if(hasHc&&hasAc) { val hc=r.optInt("home_corners"); val ac=r.optInt("away_corners"); cornersN++; if(hc+ac>=9) corners9++ }
            }
            val n=sample.size
            return "$name · ${if(homeOnly) "en casa" else "fuera"} (n=$n)\\n"+
                "V/E/D: ${percent(win,n)} / ${percent(draw,n)} / ${percent(loss,n)}\\n"+
                "Más 1,5 goles: ${percent(o15,n)} · Más 2,5: ${percent(o25,n)} · Más 3,5: ${percent(o35,n)}\\n"+
                "Ambos marcan: ${percent(btts,n)}\\n"+
                (if(cornersN>0) "Más 8,5 córners: ${percent(corners9,cornersN)} (n=$cornersN)\\n" else "Córners: sin datos suficientes.\\n")
        }
        return "FRECUENCIAS HISTÓRICAS · ${league.name}\\nFuente: Open-Matchday · temporada 2026/27\\nNo son probabilidades futuras ni garantía.\\n\\n"+
            team(home,true)+"\\n"+team(away,false)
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
