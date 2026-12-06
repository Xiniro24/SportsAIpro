package com.example.sportsaipro

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.widget.*

class FeatureScreenActivity : Activity() {
    private val ink = Color.rgb(7,13,24)
    private val surface = Color.rgb(17,27,43)
    private val lime = Color.rgb(173,255,36)
    private val mint = Color.rgb(61,220,151)
    private val muted = Color.rgb(157,174,193)

    private val markets = listOf(
        "MKT_1X2" to ("1X2 · Resultado final" to "Victoria local, empate o victoria visitante."),
        "MKT_DOUBLE" to ("Doble oportunidad" to "1X, X2 o 12."),
        "MKT_GOALS_05" to ("Más / menos de 0,5 goles" to "Línea total de goles del partido."),
        "MKT_GOALS_15" to ("Más / menos de 1,5 goles" to "Línea total de goles del partido."),
        "MKT_GOALS_25" to ("Más / menos de 2,5 goles" to "Línea total de goles del partido."),
        "MKT_GOALS_35" to ("Más / menos de 3,5 goles" to "Línea total de goles del partido."),
        "MKT_BTTS" to ("Ambos equipos marcan" to "Sí / No."),
        "MKT_SCORE" to ("Resultado exacto" to "Marcadores finales posibles; mercado de alta variabilidad."),
        "MKT_CORNERS" to ("Córners" to "Totales y líneas de córners, solo si hay datos verificables."),
        "MKT_CARDS" to ("Tarjetas" to "Totales y líneas de tarjetas, solo si hay datos verificables.")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render(intent.getStringExtra("screen") ?: "ANÁLISIS")
    }

    private fun render(screen: String) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ink)
        }
        val scroll = ScrollView(this)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 22, 20, 24)
        }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        fun text(value: String, size: Float, color: Int, bold: Boolean = false): TextView =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                if (bold) typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 5, 0, 5)
            }

        fun card(title: String, description: String, action: (() -> Unit)? = null) {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(16, 15, 16, 15)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(surface); cornerRadius = 22f
                    setStroke(1, Color.rgb(43,62,84))
                }
                if (action != null) {
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { action() }
                }
            }
            box.addView(text(title, 15f, lime, true))
            box.addView(text(description, 13f, muted))
            if (action != null) box.addView(text("ABRIR PANTALLA  →", 11f, mint, true))
            val p = LinearLayout.LayoutParams(-1, -2)
            p.setMargins(0, 8, 0, 8)
            body.addView(box, p)
        }

        body.addView(text("SPORTS", 12f, muted, true))
        val isMarketDetail = screen.startsWith("MKT_")
        val market = markets.firstOrNull { it.first == screen }
        val heading = market?.second?.first ?: if (screen == "MERCADOS") "MERCADOS" else screen
        body.addView(text("AI PRO  ·  $heading", 23f, Color.WHITE, true))
        body.addView(text("Centro de análisis futbolístico", 13f, mint))

        when (screen) {
            "ANÁLISIS" -> {
                card("INFORME DE PARTIDO", "Abre un encuentro desde Partidos para consultar su ficha y los datos históricos disponibles.")
                card("FORMA RECIENTE", "Comparativa de los últimos partidos como local y visitante, cuando el CSV de la competición contiene resultados suficientes.")
                card("TRANSPARENCIA", "Si faltan datos de un equipo o competición, se indicará como dato no disponible. No se generan estadísticas ficticias.")
            }
            "MERCADOS" -> {
                body.addView(text("SELECCIONA UN MERCADO", 12f, muted, true))
                markets.forEach { item ->
                    card(item.second.first, item.second.second) {
                        val next=Intent(this, FeatureScreenActivity::class.java).putExtra("screen", item.first)
                        next.putExtra("league_id", intent.getIntExtra("league_id",0))
                        next.putExtra("home_team", intent.getStringExtra("home_team") ?: "")
                        next.putExtra("away_team", intent.getStringExtra("away_team") ?: "")
                        startActivity(next)
                    }
                }
            }
            else -> if (isMarketDetail && market != null) {
                card("MERCADO", market.second.first + "\n" + market.second.second)
                val leagueId=intent.getIntExtra("league_id",0)
                val home=intent.getStringExtra("home_team") ?: ""
                val away=intent.getStringExtra("away_team") ?: ""
                val reportView=text("ESTADÍSTICAS HISTÓRICAS\nConsultando resultados públicos…",13f,Color.WHITE)
                reportView.setPadding(16,16,16,16)
                reportView.background=android.graphics.drawable.GradientDrawable().apply {
                    setColor(surface); cornerRadius=18f
                    setStroke(1,Color.rgb(43,62,84))
                }
                body.addView(reportView)
                if(leagueId>0 && home.isNotBlank() && away.isNotBlank()) {
                    Thread {
                        val report=try {
                            OpenMatchdayRepository.marketReport(leagueId,home,away,screen)
                        } catch(e:Exception) {
                            "No se pudo consultar el histórico: ${e.message ?: "error de conexión"}."
                        }
                        runOnUiThread { reportView.text=report }
                    }.start()
                } else {
                    reportView.text="Primero selecciona un partido desde PARTIDOS. Después abre MERCADOS desde la ficha del encuentro para ver sus estadísticas históricas."
                }
                card("VOLVER A MERCADOS", "Regresar al catálogo de mercados.") {
                    val back=Intent(this, FeatureScreenActivity::class.java).putExtra("screen", "MERCADOS")
                    back.putExtra("league_id",leagueId); back.putExtra("home_team",home); back.putExtra("away_team",away)
                    startActivity(back)
                    finish()
                }
                card("AVISO", "Las frecuencias históricas no son garantías ni predicciones seguras.")
            } else when (screen) {
                "ESTADÍSTICAS" -> {
                    card("TENDENCIAS POR EQUIPO", "Consulta victorias, empates, derrotas y medias de goles a partir de resultados históricos.")
                    card("COBERTURA DE DATOS", "La disponibilidad depende de cada liga y temporada. Las competiciones sin datos suficientes aparecerán identificadas.")
                    card("COMPETICIONES", "España, Inglaterra, Alemania, Italia, Francia, Argentina, Brasil, MLS, Portugal y Países Bajos.")
                }
                "PRONÓSTICOS" -> {
                    card("REGISTRO DE PRONÓSTICOS", "Los pronósticos deben quedar guardados con fecha, partido y mercado para poder medir después su rendimiento.")
                    card("SEGUIMIENTO", "Un pronóstico solo se marcará como acertado o fallido cuando exista un resultado verificable.")
                    card("SIN GARANTÍAS", "No hay apuestas seguras ni porcentajes de acierto garantizados. La app es una herramienta informativa.")
                }
                "DIRECTO" -> {
                    card("SEGUIMIENTO MANUAL", "Esta pantalla permite anotar el estado de un partido. No es una conexión de marcador en vivo.")
                    val minute = EditText(this).apply { hint = "Minuto"; inputType = 2; setTextColor(Color.WHITE); setHintTextColor(muted) }
                    val score = EditText(this).apply { hint = "Marcador (ej. 1-0)"; setTextColor(Color.WHITE); setHintTextColor(muted) }
                    val notes = EditText(this).apply { hint = "Notas / estadísticas disponibles"; setTextColor(Color.WHITE); setHintTextColor(muted) }
                    listOf(minute, score, notes).forEach { body.addView(it) }
                    val save = Button(this).apply {
                        text = "MOSTRAR REGISTRO"; isAllCaps = false
                        setOnClickListener {
                            Toast.makeText(this@FeatureScreenActivity, "Registro: minuto ${minute.text}, marcador ${score.text}.", Toast.LENGTH_LONG).show()
                        }
                    }
                    body.addView(save)
                }
                else -> card("PANTALLA", "Sección de SportsAIPro.")
            }
        }

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(surface)
            gravity = Gravity.CENTER
        }
        val destinations = listOf("PARTIDOS", "ANÁLISIS", "MERCADOS", "ESTADÍSTICAS", "PRONÓSTICOS")
        destinations.forEach { destination ->
            val button = TextView(this).apply {
                text = destination
                textSize = 9f
                gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (destination == screen || (destination == "MERCADOS" && isMarketDetail)) lime else Color.WHITE)
                setPadding(5, 17, 5, 17)
                setOnClickListener {
                    if (destination == "PARTIDOS") {
                        startActivity(Intent(this@FeatureScreenActivity, MainActivity::class.java))
                    } else {
                        startActivity(Intent(this@FeatureScreenActivity, FeatureScreenActivity::class.java).putExtra("screen", destination))
                    }
                    finish()
                }
            }
            nav.addView(button, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(nav, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
    }
}
