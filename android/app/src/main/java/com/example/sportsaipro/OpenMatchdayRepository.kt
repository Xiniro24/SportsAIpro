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
        val h2h=rows.filter { it.optString("home_team").equals(home,true) && it.optString("away_team").equals(away,true) }
        val h2hReport=if(h2h.isEmpty()) {
            "\\nENFRENTAMIENTOS DIRECTOS · $home como local vs $away\\nSin resultados publicados para este orden de localía en la temporada disponible.\\n"
        } else {
            var hw=0; var hd=0; var aw=0; var over15=0; var over25=0; var over35=0; var btts=0
            h2h.forEach { r ->
                val hs=r.optInt("home_score"); val ascore=r.optInt("away_score")
                if(hs>ascore) hw++ else if(hs==ascore) hd++ else aw++
                if(hs+ascore>=2) over15++
                if(hs+ascore>=3) over25++
                if(hs+ascore>=4) over35++
                if(hs>0 && ascore>0) btts++
            }
            "\\nENFRENTAMIENTOS DIRECTOS · $home como local vs $away\\n"+
                "Todos los partidos publicados: ${h2h.size}\\n"+
                "Victoria $home: ${percent(hw,h2h.size)} · Empate: ${percent(hd,h2h.size)} · Victoria $away: ${percent(aw,h2h.size)}\\n"+
                "Más de 1,5 goles: ${percent(over15,h2h.size)} · Más de 2,5: ${percent(over25,h2h.size)} · Más de 3,5: ${percent(over35,h2h.size)}\\n"+
                "Ambos marcan: ${percent(btts,h2h.size)}\\n"+
                "Resultados: "+h2h.joinToString(" | ") { "${it.optString("datetime").take(10)} ${it.optInt("home_score")}-${it.optInt("away_score")}" }+"\\n"+
                "Se mantiene el orden local/visitante seleccionado; no se mezclan los partidos con la localía invertida.\\n"+
                "Cobertura: temporada 2026/27 publicada; el proveedor no ofrece temporadas anteriores en este conjunto de datos.\\n"
        }
        return "FRECUENCIAS HISTÓRICAS · ${league.name}\\nFuente: Open-Matchday · temporada 2026/27\\nNo son probabilidades futuras ni garantía.\\n\\n"+
            team(home,true)+"\\n"+team(away,false)+h2hReport
    }

    private fun standingsReport(league:League, home:String, away:String):String {
        val played=parse(download("${BASE}/${league.folder}/results_2627.csv"))
            .filter { !it.isNull("home_score") && !it.isNull("away_score") }
        if(played.isEmpty()) return "CLASIFICACIÓN ACTUAL\nSin datos de clasificación publicados.\n"
        data class TeamRow(var played:Int=0,var won:Int=0,var drawn:Int=0,var lost:Int=0,var gf:Int=0,var ga:Int=0,var points:Int=0)
        val table=linkedMapOf<String,TeamRow>()
        played.forEach { match ->
            val h=match.optString("home_team"); val a=match.optString("away_team")
            val hs=match.optInt("home_score"); val ascore=match.optInt("away_score")
            val ht=table.getOrPut(h){TeamRow()}; val at=table.getOrPut(a){TeamRow()}
            ht.played++; at.played++; ht.gf+=hs; ht.ga+=ascore; at.gf+=ascore; at.ga+=hs
            when { hs>ascore -> {ht.won++;ht.points+=3;at.lost++}
                hs<ascore -> {at.won++;at.points+=3;ht.lost++}
                else -> {ht.drawn++;at.drawn++;ht.points++;at.points++} }
        }
        val ordered=table.entries.sortedWith(compareByDescending<Map.Entry<String,TeamRow>>{it.value.points}
            .thenByDescending{it.value.gf-it.value.ga}.thenByDescending{it.value.gf})
        fun line(team:String):String {
            val pos=ordered.indexOfFirst { it.key.equals(team,true) }
            if(pos<0) return "$team: sin posición publicada"
            val row=ordered[pos].value
            return "${pos+1}º · $team · ${row.points} pts · ${row.played} PJ · DG ${row.gf-row.ga}"
        }
        return "CLASIFICACIÓN ACTUAL · ${league.name}\n${line(home)}\n${line(away)}\n" +
            "Tabla calculada con resultados publicados; desempate por diferencia de goles y goles a favor.\n\n"
    }

    /**
     * Historial direccional: solo partidos en los que el equipo seleccionado como
     * local recibió al equipo seleccionado como visitante. Nunca mezcla el orden inverso.
     */
    fun marketReport(leagueId:Int, home:String, away:String, marketId:String):String {
        val league=leagues.firstOrNull { it.id==leagueId } ?: return "Competición no identificada."
        val rows=parse(download("${BASE}/${league.folder}/results_2627.csv"))
            .filter { !it.isNull("home_score") && !it.isNull("away_score") }
            .filter {
                val h=it.optString("home_team")
                val a=it.optString("away_team")
                h.equals(home,true) && a.equals(away,true)
            }
            .sortedBy { it.optString("datetime") }
        fun pct(n:Int,total:Int)=if(total==0) "Sin datos" else String.format(Locale.US,"%.1f%%",100.0*n/total)
        if(rows.isEmpty()) return "ENFRENTAMIENTOS DIRECTOS · ${league.name}\nNo hay resultados publicados de enfrentamientos entre ${home} y ${away} en los datos disponibles de la temporada.\nNo se muestran porcentajes inventados."
        fun scoreLine():String {
            val counts=linkedMapOf<String,Int>()
            rows.forEach { r ->
                val score="${r.optInt("home_score")}-${r.optInt("away_score")}"
                counts[score]=(counts[score] ?: 0)+1
            }
            return counts.entries.sortedByDescending { it.value }.take(5)
                .joinToString("\n") { "${it.key}: ${pct(it.value,rows.size)} (${it.value}/${rows.size})" }
        }
        fun outcomes():String {
            var wins=0; var draws=0; var losses=0
            rows.forEach { r ->
                val h=r.optString("home_team")
                val homeScore=r.optInt("home_score"); val awayScore=r.optInt("away_score")
                val userTeamScore=if(h.equals(home,true)) homeScore else awayScore
                val opponentScore=if(h.equals(home,true)) awayScore else homeScore
                if(userTeamScore>opponentScore) wins++ else if(userTeamScore==opponentScore) draws++ else losses++
            }
            return "Victorias de ${home}: ${pct(wins,rows.size)} · Empates: ${pct(draws,rows.size)} · Victorias de ${away}: ${pct(losses,rows.size)} (n=${rows.size})"
        }
        fun totalLine(threshold:Int, over:Boolean):String {
            val n=rows.count { r ->
                val total=r.optInt("home_score")+r.optInt("away_score")
                if(over) total>threshold else total<=threshold
            }
            return "${pct(n,rows.size)} ($n/${rows.size})"
        }
        fun btts(yes:Boolean):String {
            val n=rows.count { r -> (r.optInt("home_score")>0 && r.optInt("away_score")>0)==yes }
            return "${pct(n,rows.size)} ($n/${rows.size})"
        }
        fun statTotal(homeField:String, awayField:String, threshold:Int):String {
            val valid=rows.filter { !it.isNull(homeField) && !it.isNull(awayField) }
            if(valid.isEmpty()) return "Sin datos publicados."
            val n=valid.count { it.optInt(homeField)+it.optInt(awayField)>threshold }
            return "${pct(n,valid.size)} ($n/${valid.size}; partidos con dato)"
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
        out.append("$title\n${league.name} · enfrentamientos directos\n")
        out.append("Partidos analizados: ${rows.size} · todos los cara a cara publicados disponibles\n")
        out.append(standingsReport(league,home,away))
        out.append("Equipos: $home vs $away\n\n")
        when(marketId) {
            "MKT_1X2" -> out.append(outcomes()).append("\n")
            "MKT_DOUBLE" -> {
                var oneX=0; var xTwo=0; var twelve=0
                rows.forEach { r ->
                    val h=r.optString("home_team")
                    val hs=r.optInt("home_score"); val ascore=r.optInt("away_score")
                    val hsUser=if(h.equals(home,true)) hs else ascore
                    val asUser=if(h.equals(home,true)) ascore else hs
                    if(hsUser>=asUser) oneX++
                    if(hsUser<=asUser) xTwo++
                    if(hsUser!=asUser) twelve++
                }
                out.append("1X (no pierde ${home}): ${pct(oneX,rows.size)}\n")
                out.append("X2 (no pierde ${away}): ${pct(xTwo,rows.size)}\n")
                out.append("12 (sin empate): ${pct(twelve,rows.size)}\n")
            }
            "MKT_GOALS_05","MKT_GOALS_15","MKT_GOALS_25","MKT_GOALS_35" -> {
                val t=when(marketId) { "MKT_GOALS_05"->0; "MKT_GOALS_15"->1; "MKT_GOALS_25"->2; else->3 }
                out.append("Más de ${t},5 goles: ${totalLine(t,true)}\nMenos de ${t},5 goles: ${totalLine(t,false)}\n")
            }
            "MKT_BTTS" -> out.append("Sí: ${btts(true)}\nNo: ${btts(false)}\n")
            "MKT_SCORE" -> out.append("Marcadores más repetidos:\n${scoreLine()}\n")
            "MKT_CORNERS" -> out.append("Más de 8,5 córners totales: ${statTotal("home_corners","away_corners",8)}\n")
            "MKT_CARDS" -> out.append("Más de 3,5 tarjetas amarillas: ${statTotal("home_yellow","away_yellow",3)}\n")
        }
        // La fuente CSV no publica el nombre del estadio. La orientación del partido
        // sí queda garantizada: todos los registros son home vs away, nunca al revés.
        val homeVenueRows=rows
        fun venueSummary(sample:List<JSONObject>, venue:String):String {
            if(sample.isEmpty()) return "$venue: sin enfrentamientos registrados.\\n"
            val n=sample.size
            fun countPct(count:Int) = "${pct(count,n)} ($count/$n)"
            val line=when(marketId) {
                "MKT_1X2" -> {
                    var w=0; var d=0; var l=0
                    sample.forEach { r ->
                        val isHome=r.optString("home_team").equals(home,true)
                        val hs=r.optInt("home_score"); val ascore=r.optInt("away_score")
                        val us=if(isHome) hs else ascore; val them=if(isHome) ascore else hs
                        if(us>them) w++ else if(us==them) d++ else l++
                    }
                    "Victoria $home ${countPct(w)} · Empate ${countPct(d)} · Victoria $away ${countPct(l)}"
                }
                "MKT_DOUBLE" -> {
                    var oneX=0; var xTwo=0; var twelve=0
                    sample.forEach { r ->
                        val isHome=r.optString("home_team").equals(home,true)
                        val hs=r.optInt("home_score"); val ascore=r.optInt("away_score")
                        val us=if(isHome) hs else ascore; val them=if(isHome) ascore else hs
                        if(us>=them) oneX++
                        if(us<=them) xTwo++
                        if(us!=them) twelve++
                    }
                    "1X ${countPct(oneX)} · X2 ${countPct(xTwo)} · 12 ${countPct(twelve)}"
                }
                "MKT_GOALS_05","MKT_GOALS_15","MKT_GOALS_25","MKT_GOALS_35" -> {
                    val t=when(marketId) { "MKT_GOALS_05"->0; "MKT_GOALS_15"->1; "MKT_GOALS_25"->2; else->3 }
                    val over=sample.count { it.optInt("home_score")+it.optInt("away_score")>t }
                    "Más de ${t},5: ${countPct(over)} · Menos de ${t},5: ${countPct(n-over)}"
                }
                "MKT_BTTS" -> {
                    val yes=sample.count { it.optInt("home_score")>0 && it.optInt("away_score")>0 }
                    "Sí ${countPct(yes)} · No ${countPct(n-yes)}"
                }
                "MKT_SCORE" -> {
                    val top=sample.groupingBy { "${it.optInt("home_score")}-${it.optInt("away_score")}" }.eachCount()
                        .entries.sortedByDescending { it.value }.take(3)
                    "Marcadores: "+top.joinToString(" · ") { "${it.key} ${countPct(it.value)}" }
                }
                "MKT_CORNERS" -> {
                    val valid=sample.filter { !it.isNull("home_corners") && !it.isNull("away_corners") }
                    if(valid.isEmpty()) "Córners: sin datos publicados"
                    else "Más de 8,5: ${pct(valid.count { it.optInt("home_corners")+it.optInt("away_corners")>8 },valid.size)} (n=${valid.size})"
                }
                "MKT_CARDS" -> {
                    val valid=sample.filter { !it.isNull("home_yellow") && !it.isNull("away_yellow") }
                    if(valid.isEmpty()) "Tarjetas: sin datos publicados"
                    else "Más de 3,5: ${pct(valid.count { it.optInt("home_yellow")+it.optInt("away_yellow")>3 },valid.size)} (n=${valid.size})"
                }
                else -> "Sin desglose disponible"
            }
            return "$venue (n=$n): $line\\n"
        }
        out.append("\\nHISTORIAL EN EL ORDEN SELECCIONADO\\n")
        out.append(venueSummary(homeVenueRows,"$home como LOCAL frente a $away"))
        out.append("El CSV no facilita el nombre exacto del estadio; se identifica el campo por el equipo que figura como local.\\n")
        out.append("Partidos incluidos:\\n")
        rows.forEach { r ->
            out.append("${r.optString("datetime").take(10)} · ${r.optString("home_team")} ${r.optInt("home_score")}-${r.optInt("away_score")} ${r.optString("away_team")}\\n")
        }
        out.append("\\nMétodo: solo partidos $home (local) contra $away (visitante). Se excluyen expresamente los $away–$home. Frecuencias de todos los enfrentamientos publicados en la temporada 2026/27 disponibles en Open-Matchday; el archivo no incluye temporadas anteriores. No son predicciones ni garantías.")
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
