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



    private val historicalCache = mutableMapOf<Int,List<JSONObject>>()
    private const val ENG_DATA="https://raw.githubusercontent.com/jalapic/engsoccerdata/master/data-raw"
    private const val OPENFOOTBALL_WORLD="https://raw.githubusercontent.com/openfootball/world/master"
    private const val OPENFOOTBALL_SA="https://raw.githubusercontent.com/openfootball/south-america/master"
    private const val ARGENTINA_DATA="https://raw.githubusercontent.com/rhinoah/futbol-argentino-data/main/data"
    private const val BRAZIL_DATA="https://raw.githubusercontent.com/BrazilianFootball/Data/main/results/processed"

    private fun historicalRows(league:League):List<JSONObject> {
        synchronized(historicalCache) { historicalCache[league.id]?.let { return it } }
        val rows=ArrayList<JSONObject>()
        try {
            when(league.id) {
                1 -> rows.addAll(parseEngSoccerCsv(download("$ENG_DATA/spain.csv")))
                2 -> rows.addAll(parseEngSoccerCsv(download("$ENG_DATA/england.csv")))
                3 -> rows.addAll(parseEngSoccerCsv(download("$ENG_DATA/germany.csv")))
                4 -> rows.addAll(parseEngSoccerCsv(download("$ENG_DATA/italy.csv")))
                5 -> rows.addAll(parseEngSoccerCsv(download("$ENG_DATA/france.csv")))
                6 -> for(year in 2016..2025) {
                    try { rows.addAll(parseArgentinaCsv(download("$ARGENTINA_DATA/partidos-$year.csv"))) } catch (_:Exception) { }
                }
                7 -> {
                    for(year in 2016..2017) {
                        try { rows.addAll(parseBrazilJson(download(BRAZIL_DATA+"/Serie_A_"+year+"_games.json"))) } catch (_:Exception) { }
                    }
                    for(year in 2018..2025) {
                        try { rows.addAll(parseFootballTxt(download(OPENFOOTBALL_SA+"/brazil/"+year+"_br1.txt"),year,"OpenFootball · Brasil")) } catch (_:Exception) { }
                    }
                }
                8 -> for(year in 2016..2025) {
                    try { rows.addAll(parseFootballTxt(download(OPENFOOTBALL_WORLD+"/north-america/major-league-soccer/"+year+"_mls.txt"),year,"OpenFootball · MLS")) } catch (_:Exception) { }
                }
                9 -> rows.addAll(parseEngSoccerCsv(download("$ENG_DATA/portugal.csv")))
                10 -> rows.addAll(parseEngSoccerCsv(download("$ENG_DATA/holland.csv")))
            }
        } catch (_:Exception) { }
        val current=try {
            parse(download(BASE+"/"+league.folder+"/results_2627.csv"))
                .filter { !it.isNull("home_score") && !it.isNull("away_score") }
        } catch (_:Exception) { emptyList() }
        rows.addAll(current)
        val unique=rows.filter { !it.isNull("home_score") && !it.isNull("away_score") }
            .distinctBy { it.optString("datetime").take(10)+"|"+canonicalTeam(it.optString("home_team"))+"|"+canonicalTeam(it.optString("away_team"))+"|"+it.optInt("home_score")+"|"+it.optInt("away_score") }
            .sortedBy { it.optString("datetime") }
        synchronized(historicalCache) { historicalCache[league.id]=unique }
        return unique
    }

    private fun canonicalTeam(value:String):String {
        var name=java.text.Normalizer.normalize(value,java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"),"").lowercase(Locale.ROOT)
            .replace(Regex("\\s*/\\s*[a-z]{2,3}$"),"")
            .replace("&"," and ").replace(Regex("[^a-z0-9 ]")," ")
            .replace(Regex("\\b(fc|cf|afc|sc|cd|ud|rcd|ac|as)\\b")," ")
            .replace(Regex("\\b(de|del|the)\\b")," ")
            .replace(Regex("\\s+")," ").trim()
        val aliases=mapOf(
            "sport lisboa e benfica" to "benfica",
            "sl benfica" to "benfica",
            "sporting clube portugal" to "sporting cp",
            "sporting lisbon" to "sporting cp",
            "sp lisbon" to "sporting cp",
            "manchester united" to "man utd",
            "manchester city" to "man city",
            "paris saint germain" to "paris sg",
            "athletic bilbao" to "athletic club",
            "athletic club bilbao" to "athletic club",
            "inter milan" to "internazionale",
            "internazionale milano" to "internazionale",
            "bayern munich" to "bayern munchen"
        )
        name=aliases[name] ?: name
        return name
    }

    private fun sameTeam(a:String,b:String):Boolean {
        val x=canonicalTeam(a); val y=canonicalTeam(b)
        return x==y || (x.length>5 && y.length>5 && (x.startsWith(y) || y.startsWith(x)))
    }

    private fun parseEngSoccerCsv(csv:String):List<JSONObject> {
        if(csv.isBlank()) return emptyList()
        val lines=csv.replace("\r","").split("\n").filter { it.isNotBlank() }
        if(lines.size<2) return emptyList()
        val headers=splitCsv(lines.first()).map { it.trim().trim('"').lowercase(Locale.ROOT) }
        return lines.drop(1).mapNotNull { line ->
            try {
                val v=splitCsv(line)
                fun cell(key:String)=v.getOrNull(headers.indexOf(key))?.trim()?.trim('"').orEmpty()
                val season=cell("season").toIntOrNull() ?: return@mapNotNull null
                if(season !in 2016..2025) return@mapNotNull null
                if(cell("tier")!="1") return@mapNotNull null
                val home=cell("home"); val away=cell("visitor")
                val hs=cell("hgoal").toIntOrNull() ?: return@mapNotNull null
                val ascore=cell("vgoal").toIntOrNull() ?: return@mapNotNull null
                val date=normalizeDate(cell("date"))
                if(home.isBlank() || away.isBlank() || date.isBlank()) return@mapNotNull null
                JSONObject().apply {
                    put("datetime",date+"T12:00:00"); put("home_team",home); put("away_team",away)
                    put("home_score",hs); put("away_score",ascore); put("source","engsoccerdata")
                    put("home_corners",JSONObject.NULL); put("away_corners",JSONObject.NULL)
                    put("home_yellow",JSONObject.NULL); put("away_yellow",JSONObject.NULL)
                }
            } catch (_:Exception) { null }
        }
    }

    private fun parseArgentinaCsv(csv:String):List<JSONObject> {
        if(csv.isBlank()) return emptyList()
        val lines=csv.replace("\r","").split("\n").filter { it.isNotBlank() }
        if(lines.size<2) return emptyList()
        val headers=splitCsv(lines.first()).map { it.trim().trim('"').lowercase(Locale.ROOT) }
        return lines.drop(1).mapNotNull { line ->
            try {
                val v=splitCsv(line)
                fun cell(key:String)=v.getOrNull(headers.indexOf(key))?.trim()?.trim('"').orEmpty()
                val season=cell("season").toIntOrNull() ?: return@mapNotNull null
                if(season !in 2016..2025) return@mapNotNull null
                if(!cell("tournament").startsWith("Primera Division",true)) return@mapNotNull null
                if(cell("status").equals("no disputado",true)) return@mapNotNull null
                val home=cell("home_team"); val away=cell("away_team")
                val hs=cell("home_score").toIntOrNull() ?: return@mapNotNull null
                val ascore=cell("away_score").toIntOrNull() ?: return@mapNotNull null
                val date=normalizeDate(cell("date"))
                if(home.isBlank() || away.isBlank() || date.isBlank()) return@mapNotNull null
                JSONObject().apply {
                    put("datetime",date+"T12:00:00"); put("home_team",home); put("away_team",away)
                    put("home_score",hs); put("away_score",ascore); put("source","futbol-argentino-data")
                    put("home_corners",JSONObject.NULL); put("away_corners",JSONObject.NULL)
                    put("home_yellow",JSONObject.NULL); put("away_yellow",JSONObject.NULL)
                }
            } catch (_:Exception) { null }
        }
    }

    private fun parseBrazilJson(raw:String):List<JSONObject> {
        if(raw.isBlank()) return emptyList()
        val root=JSONObject(raw); val out=ArrayList<JSONObject>()
        val keys=root.keys()
        while(keys.hasNext()) {
            val item=root.optJSONObject(keys.next()) ?: continue
            val score=Regex("(\\d+)\\s*X\\s*(\\d+)",RegexOption.IGNORE_CASE).find(item.optString("Result")) ?: continue
            val home=item.optString("Home").substringBefore(" / ").trim()
            val away=item.optString("Away").substringBefore(" / ").trim()
            val date=normalizeDate(item.optString("Date"))
            if(home.isBlank() || away.isBlank() || date.isBlank()) continue
            out.add(JSONObject().apply {
                put("datetime",date+"T12:00:00"); put("home_team",home); put("away_team",away)
                put("home_score",score.groupValues[1].toInt()); put("away_score",score.groupValues[2].toInt())
                put("source","BrazilianFootball/Data")
                put("home_corners",JSONObject.NULL); put("away_corners",JSONObject.NULL)
                put("home_yellow",JSONObject.NULL); put("away_yellow",JSONObject.NULL)
            })
        }
        return out
    }

    private fun parseFootballTxt(raw:String,seasonYear:Int,source:String):List<JSONObject> {
        if(raw.isBlank()) return emptyList()
        val out=ArrayList<JSONObject>()
        var year=seasonYear
        var lastMonth=0
        var currentDate=""
        val datePattern=Regex("^(?:Mon|Tue|Wed|Thu|Fri|Sat|Sun)\\s+([A-Z][a-z]{2})\\s+(\\d{1,2})(?:\\s+(\\d{4}))?$")
        val fixturePattern=Regex("^(.+?)\\s{2,}v\\s+(.+?)\\s{2,}(\\d+)-(\\d+)(?:\\s+\\([^)]*\\))?$")
        raw.replace("\r","").lines().forEach { original ->
            val line=original.trim()
            val dm=datePattern.matchEntire(line)
            if(dm!=null) {
                val month=SimpleDateFormat("MMM",Locale.US).parse(dm.groupValues[1])?.let {
                    java.util.Calendar.getInstance().apply { time=it }.get(java.util.Calendar.MONTH)+1
                } ?: 0
                val explicitYear=dm.groupValues.getOrNull(3)?.toIntOrNull()
                if(explicitYear!=null) year=explicitYear else if(lastMonth>=11 && month in 1..2) year++
                if(month>0) lastMonth=month
                currentDate=try {
                    val dateText=dm.groupValues[1]+" "+dm.groupValues[2]+" "+year
                    val d=SimpleDateFormat("MMM d yyyy",Locale.US).parse(dateText)
                    if(d!=null) SimpleDateFormat("yyyy-MM-dd",Locale.US).format(d) else ""
                } catch (_:Exception) { "" }
            } else if(currentDate.isNotBlank() && line.isNotBlank() && !line.startsWith("#") && !line.startsWith("=") && !line.startsWith("▪")) {
                val withoutTime=line.replace(Regex("^\\d{1,2}:\\d{2}\\s+"),"")
                val fm=fixturePattern.matchEntire(withoutTime)
                if(fm!=null) {
                    val home=fm.groupValues[1].trim(); val away=fm.groupValues[2].trim()
                    val hs=fm.groupValues[3].toIntOrNull(); val ascore=fm.groupValues[4].toIntOrNull()
                    if(home.isNotBlank() && away.isNotBlank() && hs!=null && ascore!=null) {
                        out.add(JSONObject().apply {
                            put("datetime",currentDate+"T12:00:00"); put("home_team",home); put("away_team",away)
                            put("home_score",hs); put("away_score",ascore); put("source",source)
                            put("home_corners",JSONObject.NULL); put("away_corners",JSONObject.NULL)
                            put("home_yellow",JSONObject.NULL); put("away_yellow",JSONObject.NULL)
                        })
                    }
                }
            }
        }
        return out
    }

    fun historicalReport(leagueId:Int, home:String, away:String):String {
        val league=leagues.firstOrNull { it.id==leagueId } ?: return "Histórico no disponible."
        val rows=historicalRows(league)
        if(rows.isEmpty()) return "No hay resultados históricos publicados para esta competición."
        fun percent(value:Int,total:Int)=if(total==0) "—" else String.format(Locale.US,"%.1f%%",100.0*value/total)
        fun team(name:String,homeOnly:Boolean):String {
            val sample=rows.filter { if(homeOnly) sameTeam(it.optString("home_team"),name) else sameTeam(it.optString("away_team"),name) }
            if(sample.isEmpty()) return "$name: sin muestra histórica en esta condición.\n"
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
            return "$name · ${if(homeOnly) "en casa" else "fuera"} (n=$n)\n"+
                "V/E/D: ${percent(win,n)} / ${percent(draw,n)} / ${percent(loss,n)}\n"+
                "Más 1,5 goles: ${percent(o15,n)} · Más 2,5: ${percent(o25,n)} · Más 3,5: ${percent(o35,n)}\n"+
                "Ambos marcan: ${percent(btts,n)}\n"+
                (if(cornersN>0) "Más 8,5 córners: ${percent(corners9,cornersN)} (n=$cornersN)\n" else "Córners: sin datos suficientes.\n")
        }
        val h2h=rows.filter { sameTeam(it.optString("home_team"),home) && sameTeam(it.optString("away_team"),away) }
        val h2hReport=if(h2h.isEmpty()) {
            "\nENFRENTAMIENTOS DIRECTOS · $home como local vs $away\nSin resultados publicados para este orden de localía en el histórico consultado.\n"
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
            "\nENFRENTAMIENTOS DIRECTOS · $home como local vs $away\n"+
                "Todos los partidos publicados: ${h2h.size}\n"+
                "Victoria $home: ${percent(hw,h2h.size)} · Empate: ${percent(hd,h2h.size)} · Victoria $away: ${percent(aw,h2h.size)}\n"+
                "Más de 1,5 goles: ${percent(over15,h2h.size)} · Más de 2,5: ${percent(over25,h2h.size)} · Más de 3,5: ${percent(over35,h2h.size)}\n"+
                "Ambos marcan: ${percent(btts,h2h.size)}\n"+
                "Resultados: "+h2h.joinToString(" | ") { "${it.optString("datetime").take(10)} ${it.optInt("home_score")}-${it.optInt("away_score")}" }+"\n"+
                "Se mantiene el orden local/visitante seleccionado; no se mezclan los partidos con la localía invertida.\n"+
                "Cobertura: diez temporadas anteriores (2016–2025) más resultados publicados de 2026/27. La cobertura real se muestra según los partidos que se hayan podido recuperar.\n"
        }
        return "FRECUENCIAS HISTÓRICAS · ${league.name}\nCobertura: temporadas 2016–2025 y resultados publicados de 2026/27.\nFuentes: James P. Curley / engsoccerdata (uso no comercial), futbol-argentino-data (CC BY-SA 4.0), BrazilianFootball/Data (MIT), OpenFootball (CC0) y Open-Matchday.\nNo son probabilidades futuras ni garantía.\n\n"+
            team(home,true)+"\n"+team(away,false)+h2hReport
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
        val rows=historicalRows(league)
            .filter {
                val h=it.optString("home_team")
                val a=it.optString("away_team")
                sameTeam(h,home) && a.equals(away,true)
            }
            .sortedBy { it.optString("datetime") }
        fun pct(n:Int,total:Int)=if(total==0) "Sin datos" else String.format(Locale.US,"%.1f%%",100.0*n/total)
        if(rows.isEmpty()) return "ENFRENTAMIENTOS DIRECTOS · ${league.name}\nNo hay enfrentamientos publicados en el histórico disponible para ${home} como local frente a ${away}.\nNo se muestran porcentajes inventados."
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
                        val isHome=sameTeam(r.optString("home_team"),home)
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
        out.append("\\nMétodo: solo partidos $home (local) contra $away (visitante). Se excluyen expresamente los $away–$home. Cobertura: temporadas 2016–2025 y resultados publicados de 2026/27. Fuentes: engsoccerdata, fútbol-argentino-data, BrazilianFootball/Data, OpenFootball y Open-Matchday. Córners y tarjetas solo se muestran cuando la fuente publica esos datos. No son predicciones ni garantías.")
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
