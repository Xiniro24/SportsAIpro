package com.example.sportsaipro

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.View
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val bg = Color.rgb(9,15,28)
    private val panel = Color.rgb(22,32,49)
    private val lime = Color.rgb(111,235,117)
    private val muted = Color.rgb(166,181,199)
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var picker: Spinner
    private lateinit var date: EditText
    private lateinit var status: TextView
    private lateinit var resultsView: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen()
        loadCompetition()
    }

    private fun screen() {
        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18,22,18,30)
            setBackgroundColor(bg)
        }
        scroll.addView(root)
        root.addView(label("SPORTSAIPRO",28f,lime,true))
        root.addView(label("CENTRO DE ANÁLISIS · FÚTBOL",11f,muted,true))
        root.addView(label("COMPETICIÓN",13f,lime,true))
        picker = Spinner(this)
        picker.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, PublicFootballData.competitions.keys.toList())
        root.addView(picker)
        root.addView(label("FECHA DE PARTIDOS · AAAA-MM-DD",13f,lime,true))
        date = EditText(this).apply {
            setText(SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date()))
            setTextColor(Color.WHITE); setHintTextColor(muted); textSize = 15f
            setPadding(14,8,14,8); setBackgroundColor(panel); setSingleLine(true)
        }
        root.addView(date)
        root.addView(button("CARGAR PARTIDOS") { loadCompetition() })
        status = label("Cargando datos públicos…",13f,lime)
        status.setPadding(12,12,12,12); status.setBackgroundColor(panel)
        root.addView(status)
        root.addView(label("PARTIDOS DISPONIBLES",13f,lime,true))
        resultsView = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(resultsView)
        root.addView(label("Fuente pública sin clave ni registro. Datos actualizados diariamente; no ofrece marcadores en directo.",11f,muted))
        setContentView(scroll)
    }

    private fun loadCompetition() {
        val competition = picker.selectedItem?.toString() ?: return
        val folder = PublicFootballData.competitions[competition] ?: return
        status.text = "Descargando " + competition + "…"
        resultsView.removeAllViews()
        worker.execute {
            try {
                val results = PublicFootballData.loadResults(folder)
                val fixtures = PublicFootballData.loadFixtures(folder)
                runOnUiThread {
                    val day = date.text.toString().trim()
                    val matches = fixtures.filter { it.date == day }.sortedBy { it.time }
                    status.text = competition + " · " + results.size + " resultados · " + matches.size + " partidos para " + day
                    resultsView.removeAllViews()
                    if (matches.isEmpty()) resultsView.addView(label("No hay partidos publicados para esta fecha.",14f,muted))
                    matches.forEach { fixture ->
                        val card = card()
                        card.addView(label(fixture.time.ifBlank { "HORA NO DISPONIBLE" },11f,lime,true))
                        card.addView(label(fixture.home,18f,Color.WHITE,true))
                        card.addView(label("VS",11f,muted,true))
                        card.addView(label(fixture.away,18f,Color.WHITE,true))
                        card.addView(button("ANALIZAR PARTIDO") { loadAnalysis(fixture,results,competition) })
                        resultsView.addView(card)
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Error al cargar los datos: " + (e.message ?: "conexión no disponible") }
            }
        }
    }

    private fun loadAnalysis(fixture: PublicTeamFixture, matches: List<PublicFootballMatch>, competition: String) {
        status.text = "Consultando los últimos partidos reales de ambos equipos…"
        worker.execute {
            try {
                val shortcut = PublicFootballData.openLigaShortcuts[competition]
                    ?: throw IllegalStateException("El historial histórico aún no está disponible para esta competición.")
                val recent = PublicFootballData.loadRecentTeamMatches(shortcut, fixture.home, fixture.away)
                runOnUiThread { showAnalysis(fixture, matches, recent.first, recent.second) }
            } catch (e: Exception) {
                runOnUiThread { status.text = "No se pudo recuperar el historial real: " + (e.message ?: "error de conexión") }
            }
        }
    }

    private fun showAnalysis(fixture: PublicTeamFixture, matches: List<PublicFootballMatch>,
                             homeRecent: List<PublicFootballMatch>, awayRecent: List<PublicFootballMatch>) {
        val h2h = PublicFootballData.headToHead(matches,fixture.home,fixture.away)
        val metrics = PublicFootballData.markets(h2h,fixture.home,fixture.away)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(15,10,15,18)
            setBackgroundColor(bg)
        }
        content.addView(label(fixture.home + " VS " + fixture.away,20f,lime,true))
        content.addView(label("PARTIDO · " + fixture.date,11f,muted,true))
        content.addView(label("ÚLTIMOS 10 PARTIDOS · " + fixture.home,13f,lime,true))
        if (homeRecent.isEmpty()) content.addView(label("No hay partidos históricos disponibles para este equipo.",12f,Color.YELLOW))
        homeRecent.forEach { game ->
            val teamIsHome = game.home.equals(fixture.home,true)
            val teamGoals = if (teamIsHome) game.ftHome else game.ftAway
            val rivalGoals = if (teamIsHome) game.ftAway else game.ftHome
            val rival = if (teamIsHome) game.away else game.home
            content.addView(label(game.date + " · " + (if(teamIsHome) "LOCAL" else "VISITANTE") +
                " · " + fixture.home + " " + teamGoals + "-" + rivalGoals + " " + rival,12f,Color.WHITE))
        }
        content.addView(label("ÚLTIMOS 10 PARTIDOS · " + fixture.away,13f,lime,true))
        if (awayRecent.isEmpty()) content.addView(label("No hay partidos históricos disponibles para este equipo.",12f,Color.YELLOW))
        awayRecent.forEach { game ->
            val teamIsHome = game.home.equals(fixture.away,true)
            val teamGoals = if (teamIsHome) game.ftHome else game.ftAway
            val rivalGoals = if (teamIsHome) game.ftAway else game.ftHome
            val rival = if (teamIsHome) game.away else game.home
            content.addView(label(game.date + " · " + (if(teamIsHome) "LOCAL" else "VISITANTE") +
                " · " + fixture.away + " " + teamGoals + "-" + rivalGoals + " " + rival,12f,Color.WHITE))
        }
        content.addView(label("HISTORIAL DIRECTO · " + h2h.size + " EN ESTA TEMPORADA",13f,lime,true))
        if (h2h.isEmpty()) content.addView(label("No hay enfrentamientos directos disponibles en esta temporada.",12f,Color.YELLOW))
        h2h.forEach { game ->
            content.addView(label(game.date + " · " + game.home + " " + game.ftHome + "-" + game.ftAway + " " + game.away,12f,Color.WHITE))
        }
        content.addView(label("ANÁLISIS POR MERCADOS",13f,lime,true))
        metrics.forEach { metric ->
            val item = card()
            item.addView(label(metric.title,14f,Color.WHITE,true))
            val pct = metric.percentage?.let { String.format(Locale.US,"%.1f%%",it) } ?: "Datos insuficientes"
            item.addView(label(pct,22f,if (metric.percentage != null) lime else Color.YELLOW,true))
            item.addView(label("Aciertos: " + (metric.hits?.toString() ?: "-") + " · Muestra: " + metric.sample,11f,muted))
            content.addView(item)
        }
        content.addView(label("CLASIFICACIÓN CALCULADA",13f,lime,true))
        val table = standings(matches)
        val h = table.indexOfFirst { it.name.equals(fixture.home,true) }
        val a = table.indexOfFirst { it.name.equals(fixture.away,true) }
        content.addView(label(fixture.home + ": " + if (h >= 0) "puesto " + (h+1) + " · " + table[h].points + " puntos" else "sin posición",12f,Color.WHITE))
        content.addView(label(fixture.away + ": " + if (a >= 0) "puesto " + (a+1) + " · " + table[a].points + " puntos" else "sin posición",12f,Color.WHITE))
        content.addView(label("Tabla calculada con los resultados publicados de esta temporada; no sustituye la clasificación oficial.",10f,muted))
        val scroll = ScrollView(this).apply { addView(content) }
        val dialog = android.app.AlertDialog.Builder(this).setView(scroll).setPositiveButton("CERRAR",null).create()
        dialog.show()
        dialog.window?.setLayout(resources.displayMetrics.widthPixels-36,(resources.displayMetrics.heightPixels*0.8).toInt())
    }

    private data class Standing(val name:String,var points:Int=0,var gf:Int=0,var ga:Int=0)
    private fun standings(matches:List<PublicFootballMatch>):List<Standing> {
        val map=linkedMapOf<String,Standing>()
        matches.filter { it.finished }.forEach { m ->
            val h=map.getOrPut(m.home){Standing(m.home)}
            val a=map.getOrPut(m.away){Standing(m.away)}
            h.gf+=m.ftHome!!; h.ga+=m.ftAway!!
            a.gf+=m.ftAway; a.ga+=m.ftHome
            when { m.ftHome>m.ftAway -> h.points+=3; m.ftHome==m.ftAway -> {h.points++;a.points++}; else -> a.points+=3 }
        }
        return map.values.sortedWith(compareByDescending<Standing>{it.points}.thenByDescending{it.gf-it.ga}.thenByDescending{it.gf})
    }

    private fun card()=LinearLayout(this).apply {
        orientation=LinearLayout.VERTICAL; setPadding(14,12,14,12); setBackgroundColor(panel)
        layoutParams=LinearLayout.LayoutParams(-1,-2).apply{setMargins(0,0,0,10)}
    }
    private fun label(value:String,size:Float,color:Int,bold:Boolean=false)=TextView(this).apply {
        text=value; textSize=size; setTextColor(color); if(bold)setTypeface(null,android.graphics.Typeface.BOLD)
        setPadding(0,4,0,4)
    }
    private fun button(value:String,action:()->Unit)=Button(this).apply {
        text=value; setTextColor(bg); setBackgroundColor(lime); setOnClickListener{action()}
    }
    override fun onDestroy(){worker.shutdownNow();super.onDestroy()}
}
