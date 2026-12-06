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

    /**
     * Devuelve frecuencias observadas para un mercado concreto usando solo
     * los últimos 10 resultados en casa del local y fuera del visitante.
     * Nunca convierte ausencia de datos en un 0%.
     */
    fun marketReport(leagueId:Int, home:String, away:String, marketId:String):String {
        val league=leagues.firstOrNull { it.id==leagueId } ?: return "Competición no identificada."
        val rows=parse(download("${BASE}/${league.folder}/results_2627.csv"))
            .filter { !it.isNull("home_score") && !it.isNull("away_score") }
            .sortedBy { it.optString("datetime") }
        if(rows.isEmpty()) return "No hay resultados históricos publicados para esta competición."
        val homeRows=rows.filter { it.optString("home_team").equals(home,true) }.takeLast(10)
        val awayRows=rows.filter { it.optString("away_team").equals(away,true) }.takeLast(10)
        fun pct(n:Int,total:Int)=if(total==0) "Sin datos" else String.format(Locale.US,"%.1f%%",100.0*n/total)
        fun scoreLine(sample:List<JSONObject>, perspectiveHome:Boolean):String {
            if(sample.isEmpty()) return "Sin muestra histórica suficiente."
            val counts=linkedMapOf<String,Int>()
            sample.forEach { r ->
                val h=r.optInt("home_score"); val a=r.optInt("away_score")
                val score=if(perspectiveHome) "$h-$a" else "$a-$h"
                counts[score]=(counts[score] ?: 0)+1
            }
            return counts.entries.sortedByDescending { it.value }.take(5)
                .joinToString("\n") { "${it.key}: ${pct(it.value,sample.size)} ( ${it.value}/${sample.size} )" }
        }
        fun outcomes(sample:List<JSONObject>, perspectiveHome:Boolean):String {
            if(sample.isEmpty()) return "Sin muestra histórica suficiente."
            var wins=0; var draws=0; var losses=0
            sample.forEach { r ->
                val h=r.optInt("home_score"); val a=r.optInt("away_score")
                val gf=if(perspectiveHome) h else a; val ga=if(perspectiveHome) a else h
                if(gf>ga) wins++ else if(gf==ga) draws++ else losses++
            }
            return "Victoria ${pct(wins,sample.size)} · Empate ${pct(draws,sample.size)} · Derrota ${pct(losses,sample.size)} (n=${sample.size})"
        }
        fun goals(sample:List<JSONObject>, line:Int, over:Boolean):String {
            if(sample.isEmpty()) return "Sin muestra histórica suficiente."
            val count=sample.count { it.optInt("home_score")+it.optInt("away_score") >= line + if(over) 0 else 0 && false }
            return count.toString()
        }
        fun totalLine(sample:List<JSONObject>, threshold:Int, over:Boolean):String {
            if(sample.isEmpty()) return "Sin muestra histórica suficiente."
            val n=sample.count { r ->
                val total=r.optInt("home_score")+r.optInt("away_score")
                if(over) total>threshold else total<=threshold
            }
            return "${pct(n,sample.size)} ($n/${sample.size})"
        }
        fun btts(sample:List<JSONObject>, yes:Boolean):String {
            if(sample.isEmpty()) return "Sin muestra histórica suficiente."
            val n=sample.count { r -> (r.optInt("home_score")>0 && r.optInt("away_score")>0)==yes }
            return "${pct(n,sample.size)} ($n/${sample.size})"
        }
        fun statTotal(sample:List<JSONObject>, homeField:String, awayField:String, threshold:Int):String {
            val valid=sample.filter { !it.isNull(homeField) && !it.isNull(awayField) }
            if(valid.isEmpty()) return "Sin datos publicados."
            val n=valid.count { it.optInt(homeField)+it.optInt(awayField)>threshold }
            return "${pct(n,valid.size)} ($n/${valid.size}; solo partidos con dato)"
        }
        val title=when(marketId) {
            "MKT_1X2" -> "1X2 · Resultado final"
            "MKT_DOUBLE" -> "Doble oportunidad"
            "MKT_GOALS_05" -> "Más / menos de 0,5 goles"
            "MKT_GOALS_15" -> "Más / menos de 1,5 goles"
            "MKT_GOALS_25" -> "Más / menos de 2,5 goles"
            "MKT_GOALS_35" -> "Más / menos de 3,5 goles"
            "MKT_BTTS" -> "Ambos equipos marcan"
            "MKT_SCORE" -> "Resultado exacto"
            "MKT_CORNERS" -> "Córners"
            "MKT_CARDS" -> "Tarjetas amarillas"
            else -> "Mercado"
        }
        val out=StringBuilder()
        out.append("$title\n${league.name} · temporada 2026/27\n")
        out.append("Local: $home · últimos partidos en casa (n=${homeRows.size})\n")
        out.append("Visitante: $away · últimos partidos fuera (n=${awayRows.size})\n\n")
        when(marketId) {
            "MKT_1X2" -> {
                out.append("LOCAL · ${outcomes(homeRows,true)}\n")
                out.append("VISITANTE · ${outcomes(awayRows,false)}\n")
            }
            "MKT_DOUBLE" -> {
                fun double(sample:List<JSONObject>, perspectiveHome:Boolean, mode:String):String {
                    if(sample.isEmpty()) return "Sin datos"
                    val n=sample.count { r ->
                        val h=r.optInt("home_score"); val a=r.optInt("away_score")
                        val gf=if(perspectiveHome) h else a; val ga=if(perspectiveHome) a else h
                        when(mode) { "1X" -> gf>=ga; "X2" -> gf<=ga; else -> gf!=ga }
                    }
                    return "${pct(n,sample.size)} ($n/${sample.size})"
                }
                out.append("LOCAL · 1X: ${double(homeRows,true,"1X")} · 12: ${double(homeRows,true,"12")}\n")
                out.append("VISITANTE · X2: ${double(awayRows,false,"X2")} · 12: ${double(awayRows,false,"12")}\n")
            }
            "MKT_GOALS_05","MKT_GOALS_15","MKT_GOALS_25","MKT_GOALS_35" -> {
                val threshold=when(marketId) { "MKT_GOALS_05"->0; "MKT_GOALS_15"->1; "MKT_GOALS_25"->2; else->3 }
                listOf("LOCAL" to homeRows,"VISITANTE" to awayRows).forEach { (name,sample) ->
                    out.append("$name · Más de ${threshold},5: ${totalLine(sample,threshold,true)} · Menos de ${threshold},5: ${totalLine(sample,threshold,false)}\n")
                }
            }
            "MKT_BTTS" -> listOf("LOCAL" to homeRows,"VISITANTE" to awayRows).forEach { (name,sample) ->
                out.append("$name · Sí: ${btts(sample,true)} · No: ${btts(sample,false)}\n")
            }
            "MKT_SCORE" -> {
                out.append("Marcadores más repetidos del local (marcador del partido):\n${scoreLine(homeRows,true)}\n\n")
                out.append("Marcadores más repetidos del visitante (desde su perspectiva):\n${scoreLine(awayRows,false)}\n")
            }
            "MKT_CORNERS" -> {
                out.append("Más de 8,5 córners totales:\n")
                out.append("Local: ${statTotal(homeRows,"home_corners","away_corners",8)}\n")
                out.append("Visitante: ${statTotal(awayRows,"home_corners","away_corners",8)}\n")
            }
            "MKT_CARDS" -> {
                out.append("Más de 3,5 tarjetas amarillas totales:\n")
                out.append("Local: ${statTotal(homeRows,"home_yellow","away_yellow",3)}\n")
                out.append("Visitante: ${statTotal(awayRows,"home_yellow","away_yellow",3)}\n")
            }
        }
        out.append("\nMétodo: frecuencias observadas, no predicciones ni garantías. Muestras separadas: local en casa y visitante fuera. Fuente: Open-Matchday.")
        return out.toString()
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
