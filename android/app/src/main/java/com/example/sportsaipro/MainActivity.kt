package com.example.sportsaipro

import android.app.Activity
import android.app.DatePickerDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.widget.*
import android.text.InputType
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.exp

class MainActivity : Activity() {
    private val bg = Color.rgb(10,17,31)
    private val panel = Color.rgb(24,35,54)
    private val green = Color.rgb(61,220,151)
    private val network = Executors.newSingleThreadExecutor()
    private val liveHandler = Handler(Looper.getMainLooper())
    @Volatile private var liveAutoRefresh = false
    @Volatile private var liveRequestRunning = false
    private val liveRefreshTask = object : Runnable {
        override fun run() {
            if (!liveAutoRefresh) return
            if (!liveRequestRunning) loadMatches(true)
            liveHandler.postDelayed(this, 60_000L)
        }
    }
    private lateinit var apiKey: EditText
    private lateinit var matchDate: EditText
    private lateinit var sportSpinner: Spinner
    private lateinit var leagueSpinner: Spinner
    private var loadedMatches: List<JSONObject> = emptyList()
    private var availableLeagueIds: List<Int?> = listOf(null)
    private lateinit var output: LinearLayout
    private lateinit var learningPanel: LinearLayout
    private lateinit var learning: LearningEngine
    private lateinit var status: TextView
    private lateinit var homeName: EditText
    private lateinit var awayName: EditText
    private lateinit var homeGoals: EditText
    private lateinit var awayGoals: EditText
    private lateinit var corners: EditText
    private lateinit var cards: EditText
    private lateinit var basketballHomePoints: EditText
    private lateinit var basketballAwayPoints: EditText
    private lateinit var basketballHomeSd: EditText
    private lateinit var basketballAwaySd: EditText
    private lateinit var liveMinute: EditText
    private lateinit var liveHomeScore: EditText
    private lateinit var liveAwayScore: EditText
    private lateinit var liveCorners: EditText
    private lateinit var liveCards: EditText
    private var historicalExpectedShots: Double? = null
    private var historicalExpectedShotsOnTarget: Double? = null
    private var historicalExpectedYellowCards: Double? = null
    private var historicalHomeShots: Double? = null
    private var historicalAwayShots: Double? = null
    private var historicalHomeShotsOnTarget: Double? = null
    private var historicalAwayShotsOnTarget: Double? = null
    private var historicalHomeCorners: Double? = null
    private var historicalAwayCorners: Double? = null
    private var historicalHomeFouls: Double? = null
    private var historicalAwayFouls: Double? = null
    private var historicalHomeYellowCards: Double? = null
    private var historicalAwayYellowCards: Double? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        learning = LearningEngine(this)
        screen()
    }

    override fun onPause() {
        liveHandler.removeCallbacks(liveRefreshTask)
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (liveAutoRefresh) liveHandler.postDelayed(liveRefreshTask, 60_000L)
    }

    private fun startLiveAutoRefresh() {
        liveAutoRefresh = true
        liveHandler.removeCallbacks(liveRefreshTask)
        liveHandler.postDelayed(liveRefreshTask, 60_000L)
        loadMatches(true)
    }

    private fun stopLiveAutoRefresh() {
        liveAutoRefresh = false
        liveHandler.removeCallbacks(liveRefreshTask)
        status.text = "Actualización automática en directo detenida."
    }

    private fun screen() {
        val scroll = ScrollView(this)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22,24,22,28)
            setBackgroundColor(bg)
        }
        scroll.addView(page)
        fun label(value: String, size: Float = 15f, color: Int = Color.WHITE) =
            TextView(this).apply { text=value; textSize=size; setTextColor(color); setPadding(0,8,0,8) }
        fun field(hintText: String, value: String = "", numeric: Boolean = false) = EditText(this).apply {
            hint=hintText; setText(value); textSize=16f; setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY)
            setSingleLine(true); inputType=if(numeric) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL else InputType.TYPE_CLASS_TEXT
            setPadding(14,8,14,8); setBackgroundColor(panel)
            val p=LinearLayout.LayoutParams(-1,-2); p.setMargins(0,4,0,8); layoutParams=p
        }
        fun heading(value: String) { page.addView(label(value,19f,green)) }        fun button(value: String, action: () -> Unit) { page.addView(Button(this).apply { text=value; setOnClickListener { action() } }) }

        page.addView(label("SPORTSAIPRO 4.3",29f,green))
        page.addView(label("Análisis de fútbol y baloncesto · API opcional",14f,Color.LTGRAY))

        heading("CALENDARIO DE PARTIDOS")
        page.addView(label("Elige el día que quieres consultar. Después podrás cargar los encuentros de esa fecha.",13f,Color.LTGRAY))
        page.addView(label("DEPORTE",14f,Color.WHITE))
        sportSpinner=Spinner(this)
        sportSpinner.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,listOf("Fútbol","Baloncesto"))
        sportSpinner.onItemSelectedListener=object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) { }
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                if(loadedMatches.isNotEmpty()) {
                    loadedMatches=emptyList()
                    leagueSpinner.adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,listOf("Todas las ligas"))
                    output.removeAllViews()
                    status.text="Deporte cambiado. Pulsa CARGAR PARTIDOS DE LA FECHA."
                }
            }
        }
        page.addView(sportSpinner)
        page.addView(label("LIGA / COMPETICIÓN",14f,Color.WHITE))
        leagueSpinner=Spinner(this)
        leagueSpinner.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,listOf("Todas las ligas"))
        leagueSpinner.onItemSelectedListener=object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) { }
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                if(loadedMatches.isNotEmpty()) {
                    val sport=if(sportSpinner.selectedItemPosition == 1) "basketball" else "football"
                    renderMatches(sport)
                }
            }
        }
        page.addView(leagueSpinner)
        matchDate=field("Fecha YYYY-MM-DD",today())
        page.addView(matchDate)
        button("ABRIR CALENDARIO Y ELEGIR FECHA") { chooseMatchDate() }
        button("CARGAR PARTIDOS DE LA FECHA") { loadMatches(false) }
        button("PARTIDOS EN DIRECTO · ACTIVAR ACTUALIZACIÓN AUTOMÁTICA") { startLiveAutoRefresh() }
        button("DETENER ACTUALIZACIÓN AUTOMÁTICA") { stopLiveAutoRefresh() }

        heading("ANÁLISIS MANUAL")
        page.addView(label("Elige un partido del calendario para descargar la forma reciente de ambos equipos y calcular mercados con datos reales disponibles. El modo manual sigue disponible.",13f,Color.LTGRAY))
        homeName=field("Equipo local","Equipo local")
        awayName=field("Equipo visitante","Equipo visitante")
        homeGoals=field("Goles esperados local (0–5)","1.5",true)
        awayGoals=field("Goles esperados visitante (0–5)","1.1",true)
        corners=field("Córners totales esperados (0–20)","9.5",true)
        cards=field("Tarjetas totales esperadas (0–12)","4.2",true)
        page.addView(homeName); page.addView(awayName); page.addView(homeGoals); page.addView(awayGoals)
        page.addView(corners); page.addView(cards)
        button("ANALIZAR PARTIDO") { analyzeManual() }

        heading("ANÁLISIS DE BALONCESTO")
        page.addView(label("Módulo secundario en fase básica. Lo ampliaremos cuando el análisis de fútbol esté validado.",13f,Color.LTGRAY))
        basketballHomePoints=field("Puntos esperados local","112",true)
        basketballAwayPoints=field("Puntos esperados visitante","108",true)
        basketballHomeSd=field("Variabilidad local (desviación)","11.5",true)
        basketballAwaySd=field("Variabilidad visitante (desviación)","11.5",true)
        page.addView(basketballHomePoints); page.addView(basketballAwayPoints)
        page.addView(basketballHomeSd); page.addView(basketballAwaySd)
        button("ANALIZAR BALONCESTO") { analyzeBasketball() }
        button("LIMPIAR RESULTADOS") { output.removeAllViews(); status.text="Introduce los datos y pulsa ANALIZAR PARTIDO." }
        heading("RESULTADOS Y ANÁLISIS")
        status=label("El modo manual está disponible sin API.",13f,Color.YELLOW)
        status.setPadding(12,12,12,12); status.setBackgroundColor(panel); page.addView(status)
        output=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }; page.addView(output)

        heading("APRENDIZAJE DE LA IA")
        page.addView(label("SportsAIPro guarda cada pronóstico y aprende de los resultados que confirmes. No se marcará ningún acierto automáticamente sin verificar el resultado real.",13f,Color.LTGRAY))
        learningPanel=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        page.addView(learningPanel)
        button("ACTUALIZAR ESTADÍSTICAS DE APRENDIZAJE") { refreshLearningPanel() }
        refreshLearningPanel()

        heading("PARTIDO EN DIRECTO · INTRODUCCIÓN MANUAL")
        page.addView(label("Registra el minuto, marcador y estadísticas actuales. No se consultan fuentes externas en este modo.",13f,Color.LTGRAY))
        liveMinute=field("Minuto de partido (0–120)","0",true)
        liveHomeScore=field("Goles actuales del local (0–20)","0",true)
        liveAwayScore=field("Goles actuales del visitante (0–20)","0",true)
        liveCorners=field("Córners acumulados (0–30)","0",true)
        liveCards=field("Tarjetas acumuladas (0–20)","0",true)
        page.addView(liveMinute); page.addView(liveHomeScore); page.addView(liveAwayScore)
        page.addView(liveCorners); page.addView(liveCards)
        button("REGISTRAR ESTADO DEL PARTIDO") { registerLiveManual() }

        heading("CONECTOR SPORTSAPI PRO (V2)")
        page.addView(label("Sin clave, la aplicación sigue funcionando en modo manual. SportsAPI Pro V2 proporciona calendario, partidos en directo, forma, estadísticas, alineaciones e incidencias. La cobertura depende de cada competición.",13f,Color.LTGRAY))
        apiKey=field("Clave SportsAPI Pro (sk_live_...)")
        apiKey.inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        apiKey.setText(getPreferences(0).getString("sportapi_key","") ?: "")
        page.addView(apiKey)
        button("GUARDAR CLAVE API") {
            val key=apiKey.text.toString().trim()
            if(key.isEmpty()) { getPreferences(0).edit().remove("sportapi_key").apply(); status.text="Modo manual activado. No se necesita API." }
            else if(!key.startsWith("sk_live_")) status.text="Formato de clave no reconocido. Revisa tu clave SportsAPI Pro."
            else { getPreferences(0).edit().putString("sportapi_key",key).apply(); status.text="Clave guardada en las preferencias privadas." }
        }
        page.addView(label("Los partidos en directo requieren API y conexión. El modo manual no inventa marcadores ni estadísticas oficiales. Las probabilidades no garantizan resultados.",12f,Color.YELLOW))
        setContentView(scroll)
    }

    private fun chooseMatchDate() {
        val calendar = Calendar.getInstance()
        try {
            val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(matchDate.text.toString())
            if (parsed != null) calendar.time = parsed
        } catch (_: Exception) { }
        DatePickerDialog(
            this,
            { _, year, month, day ->
                val selected = Calendar.getInstance().apply { set(year, month, day) }
                matchDate.setText(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(selected.time))
                status.text = "Fecha seleccionada: " + matchDate.text.toString() + ". Pulsa CARGAR PARTIDOS DE LA FECHA."
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).show()    }

    private fun today()=SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date())
    private fun parse(edit: EditText,min:Double,max:Double):Double { val v=edit.text.toString().trim().replace(",",".").toDouble(); require(v in min..max); return v }
    private fun poisson(lambda:Double):DoubleArray { val p=DoubleArray(11); p[0]=exp(-lambda); for(i in 1 until p.size) p[i]=p[i-1]*lambda/i; return p }
    private fun over(mean:Double,line:Int):Double { val p=poisson(mean); var under=0.0; for(i in 0 until line) under+=p[i]; return (1.0-under).coerceIn(0.0,1.0) }
    private fun pct(v:Double)=String.format(Locale.getDefault(),"%.1f%%",v*100.0)

    private fun registerLiveManual() {
        try {
            val minute=parse(liveMinute,0.0,120.0).toInt()
            val home=parse(liveHomeScore,0.0,20.0).toInt()
            val away=parse(liveAwayScore,0.0,20.0).toInt()
            val cornerCount=parse(liveCorners,0.0,30.0).toInt()
            val cardCount=parse(liveCards,0.0,20.0).toInt()
            val report="REGISTRO MANUAL · EN DIRECTO\\nMinuto: "+minute+"\\nMarcador: "+home+" - "+away+"\\nCórners acumulados: "+cornerCount+"\\nTarjetas acumuladas: "+cardCount+"\\n\\nEste registro refleja únicamente los datos introducidos. No genera probabilidades en vivo sin un modelo temporal y datos adicionales."
            output.removeAllViews()
            output.addView(TextView(this).apply { text=report; textSize=16f; setTextColor(Color.WHITE); setPadding(14,14,14,14); setBackgroundColor(panel) })
            status.text="Estado del partido registrado manualmente."
        } catch (_:Exception) {
            status.text="Revisa los límites: minuto 0–120, goles 0–20, córners 0–30 y tarjetas 0–20."
        }
    }

    private fun analyzeManual() {
        try {
            val home = homeName.text.toString().trim().ifEmpty { "Local" }
            val away = awayName.text.toString().trim().ifEmpty { "Visitante" }
            val homeXg = parse(homeGoals, 0.0, 5.0)
            val awayXg = parse(awayGoals, 0.0, 5.0)
            val cornerMean = parse(corners, 0.0, 20.0)
            val cardMean = parse(cards, 0.0, 12.0)

            val markets = MarketEngine.calculate(
                MatchModelInput(
                    homeExpectedGoals = homeXg,
                    awayExpectedGoals = awayXg,
                    expectedCorners = cornerMean,
                    expectedCards = cardMean,
                    expectedHomeShots = historicalHomeShots,
                    expectedAwayShots = historicalAwayShots,
                    expectedHomeShotsOnTarget = historicalHomeShotsOnTarget,
                    expectedAwayShotsOnTarget = historicalAwayShotsOnTarget,
                    expectedYellowCards = historicalExpectedYellowCards,
                    expectedHomeCorners = historicalHomeCorners,
                    expectedAwayCorners = historicalAwayCorners,
                    expectedHomeFouls = historicalHomeFouls,
                    expectedAwayFouls = historicalAwayFouls,
                    expectedHomeYellowCards = historicalHomeYellowCards,
                    expectedAwayYellowCards = historicalAwayYellowCards
                )
            )
            output.removeAllViews()
            output.addView(TextView(this).apply {
                text = "$home vs $away\\nGoles esperados: $homeXg - $awayXg · córners: $cornerMean · tarjetas: $cardMean" + (if(historicalExpectedShots!=null) "\\nTiros y tiros a puerta: medias históricas de API" else "\\nTiros: sin medias históricas disponibles")
                textSize = 16f; setTextColor(green); setPadding(12, 12, 12, 12)
            })

            val matchId = matchDate.text.toString() + "|" + home.lowercase(Locale.ROOT) + "|" + away.lowercase(Locale.ROOT)
            // Quick shortlist: rank all calculated markets by calibrated probability.
            // Keep this separate from the full market catalogue; probability is not value/odds.
            val rankedMarkets = markets.map { market ->
                val key = market.category + "|" + market.market
                market to learning.calibratedProbability(key, market.probability)
            }.sortedByDescending { it.second }.take(10)
            output.addView(TextView(this).apply {
                text = "SELECCIONES CON MAYOR PROBABILIDAD"
                textSize = 17f; setTextColor(green); setPadding(8, 16, 8, 6)
            })
            output.addView(TextView(this).apply {
                text = "Ordenadas por probabilidad estimada, no por rentabilidad. Una probabilidad alta no garantiza valor ni acierto."
                textSize = 11f; setTextColor(Color.LTGRAY); setPadding(8, 0, 8, 8)
            })
            rankedMarkets.forEachIndexed { index, pair ->
                val market = pair.first
                val calibrated = pair.second
                output.addView(TextView(this).apply {
                    text = "${index + 1}. ${market.category} · ${market.market} — ${pct(calibrated)}" +
                        (if (calibrated != market.probability) " (calibrada)" else "")
                    textSize = 13f; setTextColor(Color.WHITE); setPadding(12, 8, 12, 8)
                    setBackgroundColor(panel)
                })
            }
            markets.groupBy { it.category }.forEach { (category, entries) ->
                output.addView(TextView(this).apply {
                    text = category.uppercase(Locale.getDefault())
                    textSize = 17f; setTextColor(green); setPadding(8, 14, 8, 6)
                })
                entries.forEach { market ->
                    val marketKey = category + "|" + market.market
                    val calibrated = learning.calibratedProbability(marketKey, market.probability)
                    val predictionId = learning.recordPrediction(
                        matchId = matchId,
                        market = marketKey,
                        selection = market.market,
                        probability = calibrated,
                        source = if(historicalExpectedShots!=null) "Poisson · goles manuales/forma y tiros históricos API" else "Poisson · medias de equipo/entrada manual"
                    )
                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(12, 10, 12, 10)
                        setBackgroundColor(panel)
                    }
                    card.addView(TextView(this).apply {
                        text = market.market + "     " + pct(calibrated) +
                            (if (calibrated != market.probability) " (calibrada)" else "") +
                            "\\n" + market.sourceNote
                        textSize = 14f; setTextColor(Color.WHITE)
                    })
                    card.addView(TextView(this).apply {
                        text = "Cuando termine el partido, confirma el resultado de este pronóstico:"
                        textSize = 11f; setTextColor(Color.LTGRAY); setPadding(0, 6, 0, 4)
                    })
                    val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    actions.addView(Button(this@MainActivity).apply {
                        text = "ACIERTO"
                        setOnClickListener {
                            if (learning.recordOutcome(predictionId, true, true)) {
                                isEnabled = false
                                status.text = "Acierto confirmado por el usuario."                                refreshLearningPanel()
                            } else status.text = "Este pronóstico ya estaba resuelto."
                        }
                    }, LinearLayout.LayoutParams(0, -2, 1f))
                    actions.addView(Button(this@MainActivity).apply {
                        text = "FALLO"
                        setOnClickListener {
                            if (learning.recordOutcome(predictionId, false, true)) {
                                isEnabled = false
                                status.text = "Fallo confirmado por el usuario."
                                refreshLearningPanel()
                            } else status.text = "Este pronóstico ya estaba resuelto."
                        }
                    }, LinearLayout.LayoutParams(0, -2, 1f))
                    card.addView(actions)
                    val params = LinearLayout.LayoutParams(-1, -2)
                    params.setMargins(0, 0, 0, 8)
                    output.addView(card, params)
                }
            }
            refreshLearningPanel()
            output.addView(TextView(this).apply {
                text = "IMPORTANTE: estimaciones Poisson. Los tiros solo se incorporan cuando hay medias históricas disponibles de la API. Goles proyectados no son xG oficiales; córners y tarjetas siguen siendo medias introducidas manualmente. Las probabilidades no garantizan aciertos."
                textSize = 12f; setTextColor(Color.YELLOW); setPadding(8, 14, 8, 8)
            })
            status.text = "Análisis completado · ${markets.size} mercados calculados con datos manuales."
        } catch (_: Exception) {
            status.text = "Revisa los valores: goles 0–5, córners 0–20 y tarjetas 0–12."
        }
    }

    private fun analyzeBasketball() {
        try {
            val home = homeName.text.toString().trim().ifEmpty { "Local" }
            val away = awayName.text.toString().trim().ifEmpty { "Visitante" }
            val markets = BasketballEngine.calculate(BasketballInput(
                homeExpectedPoints = parse(basketballHomePoints, 40.0, 180.0),
                awayExpectedPoints = parse(basketballAwayPoints, 40.0, 180.0),
                homePointsStdDev = parse(basketballHomeSd, 5.0, 25.0),
                awayPointsStdDev = parse(basketballAwaySd, 5.0, 25.0)
            ))
            output.removeAllViews()
            output.addView(TextView(this).apply { text = "$home vs $away\\nProyección manual de puntos · no son estadísticas oficiales del partido."; textSize=16f; setTextColor(green); setPadding(12,12,12,12) })
            markets.groupBy { it.category }.forEach { (category, entries) ->
                output.addView(TextView(this).apply { text=category.uppercase(Locale.getDefault()); textSize=17f; setTextColor(green); setPadding(8,14,8,6) })
                entries.forEach { market -> output.addView(TextView(this).apply { text=market.market+"     "+pct(market.probability)+"\\n"+market.note; textSize=14f; setTextColor(Color.WHITE); setPadding(12,10,12,10); setBackgroundColor(panel) }) }
            }
            output.addView(TextView(this).apply { text="MODELO INICIAL: aproximación normal a partir de puntos y variabilidad introducidos manualmente. No incluye aún ritmo, eficiencia, lesiones, descanso, localía ni datos de jugadores. No garantiza resultados."; textSize=12f; setTextColor(Color.YELLOW); setPadding(8,14,8,8) })
            status.text="Análisis inicial de baloncesto completado · "+markets.size+" estimaciones."
        } catch (_: Exception) { status.text="Revisa los puntos (40–180) y la variabilidad (5–25) de ambos equipos." }
    }
    private fun refreshLearningPanel() {
        learningPanel.removeAllViews()
        val stats = learning.stats()
        val settled = stats.sumOf { it.settled }
        val hits = stats.sumOf { it.hits }
        val summary = if (settled == 0) {
            "Todavía no hay resultados confirmados. Los pronósticos pendientes no cuentan como aciertos ni fallos."
        } else {
            "Pronósticos resueltos: $settled · Aciertos: $hits · Precisión observada: " + pct(hits.toDouble() / settled)
        }
        learningPanel.addView(TextView(this).apply {
            text = summary
            textSize = 14f; setTextColor(Color.WHITE); setPadding(12, 12, 12, 12)
            setBackgroundColor(panel)
        })
        if (stats.isEmpty()) return
        stats.forEach { item ->
            learningPanel.addView(TextView(this).apply {
                text = item.market + "\\nMuestra: " + item.settled +
                    " · Aciertos: " + item.hits +
                    " · Precisión: " + pct(item.observedAccuracy) +
                    " · Prob. media pronosticada: " + pct(item.averagePredictedProbability) +
                    " · Brier: " + String.format(Locale.US, "%.3f", item.brierScore) +
                    " · Log-loss: " + String.format(Locale.US, "%.3f", item.logLoss) + " (ambos: menor es mejor)"
                textSize = 12f; setTextColor(Color.LTGRAY); setPadding(8, 8, 8, 8)
            })
        }
    }

    private fun loadMatches(liveOnly:Boolean) {
        val key=apiKey.text.toString().trim()
        val date=matchDate.text.toString().trim()
        if(!key.startsWith("sk_live_")) {
            status.text="Falta la clave SportsAPI Pro. Introduce la clave y pulsa GUARDAR CLAVE API."
            Toast.makeText(this,status.text,Toast.LENGTH_LONG).show()
            return
        }
        if(!date.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
            status.text="Fecha no válida. Usa YYYY-MM-DD."
            Toast.makeText(this,status.text,Toast.LENGTH_LONG).show()
            return
        }
        getPreferences(0).edit().putString("sportapi_key",key).apply()
        val sport=if(sportSpinner.selectedItemPosition==1) "basketball" else "football"
        val loadingMessage=if(liveOnly) "Consultando partidos en directo..." else "Cargando calendario SportsAPI Pro del $date..."
        status.text=loadingMessage
        Toast.makeText(this,loadingMessage,Toast.LENGTH_SHORT).show()
        network.execute {
            try {
                val matches=ArrayList<JSONObject>()
                var pagesLoaded=1
                var totalPages=1
                if(liveOnly) {
                    val json=request("/api/live/all",key,sport)
                    val data=json.optJSONObject("data")
                    val events=json.optJSONArray("events") ?: data?.optJSONArray("events") ?: JSONArray()
                    for(i in 0 until events.length()) events.optJSONObject(i)?.let { matches.add(it) }
                } else {
                    // Cada página contiene hasta 50 competiciones. Se limita a cinco páginas
                    // para respetar la cuota gratuita y evitar llamadas masivas accidentales.
                    var page=1
                    do {
                        val json=request("/api/schedule/$date?page=$page",key,sport)
                        val data=json.optJSONObject("data")
                        val events=json.optJSONArray("events") ?: data?.optJSONArray("events") ?: JSONArray()
                        for(i in 0 until events.length()) events.optJSONObject(i)?.let { matches.add(it) }
                        totalPages=maxOf(1,json.optInt("totalPages",json.optJSONObject("meta")?.optInt("totalPages",1) ?: 1))
                        pagesLoaded=page
                        page++
                    } while(page<=totalPages && page<=5)
                }
                runOnUiThread {
                    loadedMatches=matches
                    if(sport=="football") {
                        val all=matches.mapNotNull { item ->
                            val id=matchLeagueId(item)
                            if(id>0) id to matchLeague(item) else null
                        }.distinctBy { it.first }.sortedBy { it.second }
                        availableLeagueIds=listOf(null)+all.map { it.first }
                        val labels=listOf("Todas las competiciones")+all.map { it.second }
                        leagueSpinner.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,labels)
                    } else {
                        availableLeagueIds=listOf(null)
                        leagueSpinner.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,listOf("Todas las ligas"))
                    }
                    renderMatches(sport)
                    val pageNote=if(!liveOnly && totalPages>pagesLoaded) " · páginas $pagesLoaded/$totalPages (límite de seguridad)" else ""
                    val message=(if(liveOnly) "Consulta en directo completada" else "Calendario cargado")+" · "+matches.size+" partidos"+pageNote+"."
                    status.text=if(matches.isEmpty()) message+" La API respondió, pero no hay partidos para esa fecha." else message
                    Toast.makeText(this,status.text,Toast.LENGTH_LONG).show()
                }
            } catch(e:Exception) {
                val message="No se pudieron cargar los partidos: "+(e.message ?: "error desconocido")
                runOnUiThread { status.text=message; Toast.makeText(this,message,Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun matchLeagueId(item:JSONObject):Int {
        val tournament=item.optJSONObject("tournament")
        val unique=tournament?.optJSONObject("uniqueTournament")
        return tournament?.optInt("id",0)?.takeIf { it>0 } ?: unique?.optInt("id",0) ?: 0
    }

    private fun matchLeague(item:JSONObject):String {
        val tournament=item.optJSONObject("tournament")
        val unique=tournament?.optJSONObject("uniqueTournament")
        val name=tournament?.optString("name","")?.takeIf { it.isNotBlank() && it!="null" }
            ?: unique?.optString("name","")?.takeIf { it.isNotBlank() && it!="null" }
            ?: item.optString("tournament","Competición").ifBlank { "Competición" }
        val category=tournament?.optJSONObject("category") ?: unique?.optJSONObject("category")
        val country=category?.optString("name","")?.takeIf { it.isNotBlank() && it!="null" } ?: "Internacional"
        return "$country · $name"
    }

    private fun matchTeamName(item:JSONObject, side:String):String {
        val key=if(side=="home") "homeTeam" else "awayTeam"
        val nested=item.optJSONObject(key)?.optString("name","")
        if(!nested.isNullOrBlank() && nested!="null") return nested
        val direct=item.optString(key,"")
        if(direct.isNotBlank() && direct!="null") return direct
        return if(side=="home") "Local" else "Visitante"
    }

    private fun matchTeamId(item:JSONObject,side:String):Int {
        val key=if(side=="home") "homeTeam" else "awayTeam"
        return item.optJSONObject(key)?.optInt("id",0) ?: 0
    }

    private fun matchScore(item:JSONObject, side:String):String {
        val key=if(side=="home") "homeScore" else "awayScore"
        val value=item.opt(key)
        if(value!=null && value!=JSONObject.NULL) return scoreText(value)
        return "-"
    }

    private fun scoreText(value:Any?):String {
        if(value==null || value==JSONObject.NULL) return "-"
        if(value is JSONObject) return value.optString("current",value.optString("display","-"))
        return value.toString()
    }

    private fun matchStartTime(item:JSONObject):String {
        val timestamp=item.optLong("startTimestamp",0L)
        if(timestamp>0L) return SimpleDateFormat("dd/MM/yyyy HH:mm",Locale.getDefault()).format(Date(timestamp*1000L))
        return item.optString("startTime",item.optString("datetime","Hora no disponible"))
    }

    private fun matchStatus(item:JSONObject):String {
        return item.optJSONObject("status")?.optString("description","")?.takeIf { it.isNotBlank() }
            ?: item.optString("status","Estado no disponible")
    }

    private fun renderMatches(sport:String) {
        output.removeAllViews()
        val selectedIndex=leagueSpinner.selectedItemPosition.coerceAtLeast(0)
        val selectedLeagueId=availableLeagueIds.getOrNull(selectedIndex)
        val filtered=loadedMatches.filter { selectedLeagueId==null || matchLeagueId(it)==selectedLeagueId }
        if(filtered.isEmpty()) {
            output.addView(TextView(this).apply { text="No hay partidos para esta fecha, deporte y competición."; setTextColor(Color.WHITE); setPadding(12,12,12,12) })
            return
        }
        filtered.groupBy { matchLeague(it) }.toSortedMap().forEach { (league,items) ->
            output.addView(TextView(this).apply { text=league.uppercase(Locale.getDefault())+" · "+items.size+" partidos"; textSize=17f; setTextColor(green); setPadding(8,14,8,8) })
            items.forEach { item ->
                val home=matchTeamName(item,"home")
                val away=matchTeamName(item,"away")
                val homeScore=matchScore(item,"home")
                val awayScore=matchScore(item,"away")
                val state=matchStatus(item)
                val startTime=matchStartTime(item)
                val card=TextView(this).apply {
                    text="$home $homeScore - $awayScore $away\\n$startTime · $state"
                    textSize=15f; setTextColor(Color.WHITE); setPadding(14,14,14,14); setBackgroundColor(panel)
                }
                val p=LinearLayout.LayoutParams(-1,-2); p.setMargins(0,0,0,8); card.layoutParams=p
                card.isClickable=true
                card.setOnClickListener {
                    homeName.setText(home); awayName.setText(away)
                    if(sport=="football") {
                        val homeId=matchTeamId(item,"home")
                        val awayId=matchTeamId(item,"away")
                        val fixtureId=item.optLong("id",0L)
                        if(homeId>0 && awayId>0) loadFootballTeamForm(home,away,homeId,awayId,fixtureId)
                        else status.text="Partido seleccionado, pero faltan los identificadores de los equipos en la respuesta de la API."
                    } else {
                        status.text="Partido de baloncesto seleccionado. Revisa los puntos esperados y pulsa ANALIZAR BALONCESTO."
                    }
                }
                output.addView(card)
            }
        }
    }

    // Media de estadísticas oficiales de hasta cinco partidos finalizados recientes.
    // Las respuestas se cachean y nunca se usa el partido objetivo.
    private data class HistoricalTeamStats(
        val summary:String,
        val shots:Double?,
        val shotsOnTarget:Double?,
        val yellowCards:Double?,
        val corners:Double? = null,
        val fouls:Double? = null
    )

    private fun historicalTeamStats(rows:JSONArray,teamId:Int,key:String):HistoricalTeamStats {
        val fields=listOf("totalShotsOnGoal" to "tiros","shotsOnGoal" to "tiros a puerta","fouls" to "faltas","yellowCards" to "amarillas","corners" to "córners")
        val totals=fields.associate { it.first to 0.0 }.toMutableMap()
        val counts=fields.associate { it.first to 0 }.toMutableMap()
        var used=0
        var inspected=0
        for(i in 0 until rows.length()) {
            if(inspected>=5) break
            val fixture=rows.optJSONObject(i) ?: continue
            if(fixture.optJSONObject("status")?.optString("type","")!="finished") continue
            val id=fixture.optLong("id",0L)
            if(id<=0L) continue
            inspected++
            try {
                val response=cachedHistoricalRequest("/api/match/$id/statistics",key)
                val periods=response.optJSONObject("data")?.optJSONArray("statistics") ?: JSONArray()
                var all:JSONObject?=null
                for(p in 0 until periods.length()) {
                    val period=periods.optJSONObject(p) ?: continue
                    if(period.optString("period")=="ALL") { all=period; break }
                }
                val groups=all?.optJSONArray("groups") ?: JSONArray()
                val isHome=fixture.optJSONObject("homeTeam")?.optInt("id",-1)==teamId
                val isAway=fixture.optJSONObject("awayTeam")?.optInt("id",-1)==teamId
                if(!isHome && !isAway) continue
                var any=false
                for(g in 0 until groups.length()) {
                    val items=groups.optJSONObject(g)?.optJSONArray("statisticsItems") ?: JSONArray()
                    for(j in 0 until items.length()) {
                        val item=items.optJSONObject(j) ?: continue
                        val statKey=item.optString("key","")
                        if(!totals.containsKey(statKey)) continue
                        val value=item.optDouble(if(isHome) "homeValue" else "awayValue",Double.NaN)
                        if(value.isFinite()) {
                            totals[statKey]=(totals[statKey] ?: 0.0)+value
                            counts[statKey]=(counts[statKey] ?: 0)+1
                            any=true
                        }
                    }
                }
                if(any) used++
            } catch(_:Exception) { }
        }
        if(used==0) return HistoricalTeamStats("Medias históricas de tiros, faltas, tarjetas y córners: no disponibles en la muestra consultada.\\n",null,null,null)
        val summary=fields.mapNotNull { (field,label) ->
            val n=counts[field] ?: 0
            if(n==0) null else "$label ${"%.1f".format(Locale.US,(totals[field] ?: 0.0)/n)}"
        }.joinToString(" · ")
        fun avg(field:String):Double? { val n=counts[field] ?: 0; return if(n>0) (totals[field] ?: 0.0)/n else null }
        return HistoricalTeamStats("Media por partido en $used de hasta 5 encuentros finalizados (SportsAPI Pro): $summary\\n",
            avg("totalShotsOnGoal"),avg("shotsOnGoal"),avg("yellowCards"),avg("corners"),avg("fouls"))
    }

    private fun request(path:String,key:String,sport:String="football"):JSONObject {
        var connection:HttpURLConnection?=null
        try {
            val safeSport=if(sport=="basketball") "basketball" else "football"
            val normalizedPath=if(path.startsWith("/")) path else "/$path"
            connection=(URL("https://api.sportsapipro.com/v2/$safeSport"+normalizedPath).openConnection() as HttpURLConnection).apply {
                requestMethod="GET"; connectTimeout=20000; readTimeout=30000
                setRequestProperty("Accept","application/json")
                setRequestProperty("x-api-key",key)
                setRequestProperty("User-Agent","SportsAIPro-Android/4.3-SportsAPIPro")
            }
            val code=connection.responseCode
            val stream=if(code in 200..299) connection.inputStream else connection.errorStream
            val body=stream?.bufferedReader()?.use{it.readText()} ?: ""
            if(code !in 200..299) {
                val detail=try { JSONObject(body).optJSONObject("error")?.optString("message") ?: JSONObject(body).optString("message",body.take(180)) } catch(_:Exception) { body.take(180) }
                throw Exception("HTTP $code $detail")
            }
            val json=JSONObject(body)
            if(json.optBoolean("success",true)==false) throw Exception(json.optString("message",json.optString("error","Error de SportsAPI Pro")))
            if(json.has("error")) throw Exception(json.optJSONObject("error")?.optString("message","Error del proveedor") ?: "Error del proveedor")
            return json
        } finally { connection?.disconnect() }
    }

    override fun onDestroy() { network.shutdownNow(); super.onDestroy() }
}