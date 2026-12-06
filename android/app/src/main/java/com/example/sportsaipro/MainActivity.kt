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
            liveHandler.postDelayed(this, 30*60_000L)
        }
    }
    private lateinit var apiKey: EditText
    private lateinit var matchDate: EditText
    private lateinit var sportSpinner: Spinner
    private lateinit var leagueSpinner: Spinner
    private lateinit var countrySpinner: Spinner
    private var leagueCatalog: List<JSONObject> = emptyList()
    private var countryNames: Map<Int,String> = emptyMap()
    private var catalogReady = false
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
        if (liveAutoRefresh) liveHandler.postDelayed(liveRefreshTask, 30*60_000L)
    }

    private fun startLiveAutoRefresh() {
        liveAutoRefresh = true
        liveHandler.removeCallbacks(liveRefreshTask)
        liveHandler.postDelayed(liveRefreshTask, 30*60_000L)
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
        fun heading(value: String) { page.addView(label(value,19f,green)) }
        fun button(value: String, action: () -> Unit) { page.addView(Button(this).apply { text=value; setOnClickListener { action() } }) }

        page.addView(label("SPORTSAIPRO 4.4",29f,green))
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
        page.addView(label("PAÍS",14f,Color.WHITE))
        countrySpinner=Spinner(this)
        countrySpinner.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,listOf("Todos los países"))
        page.addView(countrySpinner)
        countrySpinner.onItemSelectedListener=object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) { }
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) { populateLeagueSpinner() }
        }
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
        apiKey=field("Pega tu clave API SportsAPI Pro")
        apiKey.inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        apiKey.setText(getPreferences(0).getString("sportapi_key","") ?: "")
        page.addView(apiKey)
        button("GUARDAR CLAVE API") {
            val key=apiKey.text.toString().trim()
            if(key.isEmpty()) { getPreferences(0).edit().remove("sportapi_key").apply(); status.text="Modo manual activado. No se necesita API." }

            else { getPreferences(0).edit().putString("sportapi_key",key).apply(); status.text="Clave guardada. Descargando países y competiciones..."; loadLeagueCatalog(key) }
        }
        page.addView(label("Los partidos en directo requieren API y conexión. El modo manual no inventa marcadores ni estadísticas oficiales. Las probabilidades no garantizan resultados.",12f,Color.YELLOW))
        setContentView(scroll)
        val savedKey=getPreferences(0).getString("sportapi_key","") ?: ""
        if(savedKey.isNotBlank()) loadLeagueCatalog(savedKey)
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
            val report="REGISTRO MANUAL · EN DIRECTO\nMinuto: "+minute+"\nMarcador: "+home+" - "+away+"\nCórners acumulados: "+cornerCount+"\nTarjetas acumuladas: "+cardCount+"\n\nEste registro refleja únicamente los datos introducidos. No genera probabilidades en vivo sin un modelo temporal y datos adicionales."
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
                text = "$home vs $away\nGoles esperados: $homeXg - $awayXg · córners: $cornerMean · tarjetas: $cardMean" + (if(historicalExpectedShots!=null) "\nTiros y tiros a puerta: medias históricas de API" else "\nTiros: sin medias históricas disponibles")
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
                            "\n" + market.sourceNote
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
                                status.text = "Acierto confirmado por el usuario."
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
            output.addView(TextView(this).apply { text = "$home vs $away\nProyección manual de puntos · no son estadísticas oficiales del partido."; textSize=16f; setTextColor(green); setPadding(12,12,12,12) })
            markets.groupBy { it.category }.forEach { (category, entries) ->
                output.addView(TextView(this).apply { text=category.uppercase(Locale.getDefault()); textSize=17f; setTextColor(green); setPadding(8,14,8,6) })
                entries.forEach { market -> output.addView(TextView(this).apply { text=market.market+"     "+pct(market.probability)+"\n"+market.note; textSize=14f; setTextColor(Color.WHITE); setPadding(12,10,12,10); setBackgroundColor(panel) }) }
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
                text = item.market + "\nMuestra: " + item.settled +
                    " · Aciertos: " + item.hits +
                    " · Precisión: " + pct(item.observedAccuracy) +
                    " · Prob. media pronosticada: " + pct(item.averagePredictedProbability) +
                    " · Brier: " + String.format(Locale.US, "%.3f", item.brierScore) +
                    " · Log-loss: " + String.format(Locale.US, "%.3f", item.logLoss) + " (ambos: menor es mejor)"
                textSize = 12f; setTextColor(Color.LTGRAY); setPadding(8, 8, 8, 8)
            })
        }
    }

    private fun firstText(obj:JSONObject?, vararg keys:String):String? {
        if(obj==null) return null
        for(key in keys) {
            val value=obj.opt(key) ?: continue
            if(value==JSONObject.NULL) continue
            val text=when(value) {
                is JSONObject -> firstText(value,"name","displayName","title","shortName","value")
                is JSONArray -> null
                else -> value.toString().trim()
            }
            if(!text.isNullOrBlank() && text!="null" && text!="undefined") return text
        }
        return null
    }

    private fun nestedObject(obj:JSONObject?, vararg keys:String):JSONObject? {
        if(obj==null) return null
        for(key in keys) obj.optJSONObject(key)?.let { return it }
        return null
    }

    private fun countryId(item:JSONObject):Int {
        val country=nestedObject(item,"country","category")
        return item.optInt("countryId",item.optInt("country_id",
            country?.optInt("id",country?.optInt("countryId",0) ?: 0) ?: 0))
    }

    private fun competitionId(item:JSONObject):Int {
        val tournament=nestedObject(item,"tournament","uniqueTournament","competition")
        return item.optInt("id",item.optInt("competitionId",
            item.optInt("competition_id",tournament?.optInt("id",0) ?: 0)))
    }

    private fun competitionName(item:JSONObject):String {
        val tournament=nestedObject(item,"uniqueTournament","tournament","competition")
        return firstText(item,"name","competitionName","competition_name","displayName","title","shortName")
            ?: firstText(tournament,"name","displayName","title","shortName")
            ?: "Competición #"+(competitionId(item).takeIf { it>0 } ?: "sin ID")
    }

    private fun competitionCountry(item:JSONObject):String? {
        val country=nestedObject(item,"country","category")
        return firstText(item,"countryName","country_name","country")
            ?: firstText(country,"name","displayName","title")
            ?: countryNames[countryId(item)]
    }

    private fun leagueSpinnerAdapter(labels:List<String>):ArrayAdapter<String> {
        return object: ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,labels) {
            private fun styled(position:Int, convert:android.view.View?):android.view.View {
                val view=(convert as? TextView) ?: TextView(this@MainActivity)
                view.text=getItem(position) ?: ""
                view.setTextColor(Color.WHITE)
                view.textSize=15f
                view.setPadding(18,14,18,14)
                view.setBackgroundColor(panel)
                view.maxLines=2
                return view
            }
            override fun getView(position:Int, convertView:android.view.View?, parent:android.view.ViewGroup):android.view.View =
                styled(position,convertView)
            override fun getDropDownView(position:Int, convertView:android.view.View?, parent:android.view.ViewGroup):android.view.View =
                styled(position,convertView)
        }.also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
    }

    private fun loadLeagueCatalog(key:String) {
        runOnUiThread { status.text="Descargando catálogo oficial de países y competiciones..." }
        network.execute {
            try {
                val countriesJson=request("/countries",key)
                val competitionsJson=request("/competitions",key)
                fun arrayFrom(json:JSONObject,vararg keys:String):JSONArray {
                    for(keyName in keys) json.optJSONArray(keyName)?.let { return it }
                    val data=json.optJSONObject("data")
                    if(data!=null) for(keyName in keys) data.optJSONArray(keyName)?.let { return it }
                    return json.optJSONArray("data") ?: JSONArray()
                }
                val countriesArray=arrayFrom(countriesJson,"countries","items","results")
                val competitionsArray=arrayFrom(competitionsJson,"competitions","leagues","items","results")
                val countries=LinkedHashMap<Int,String>()
                for(i in 0 until countriesArray.length()) {
                    val item=countriesArray.optJSONObject(i) ?: continue
                    val id=item.optInt("id",item.optInt("countryId",0))
                    val name=firstText(item,"name","countryName","displayName","title")
                    if(id>0 && !name.isNullOrBlank()) countries[id]=name
                }
                val competitions=ArrayList<JSONObject>()
                for(i in 0 until competitionsArray.length()) competitionsArray.optJSONObject(i)?.let { competitions.add(it) }
                runOnUiThread {
                    countryNames=countries
                    leagueCatalog=competitions.distinctBy { competitionId(it).toString()+"|"+competitionName(it) }
                        .sortedWith(compareBy<JSONObject>({ competitionCountry(it) ?: "ZZZ" },{ competitionName(it) }))
                    catalogReady=leagueCatalog.isNotEmpty()
                    val countryLabels=listOf("Todos los países")+countries.values.distinct().sorted()
                    countrySpinner.adapter=leagueSpinnerAdapter(countryLabels)
                    populateLeagueSpinner()
                    status.text=if(catalogReady) "Catálogo cargado: "+leagueCatalog.size+" competiciones · "+countries.size+" países. Selecciona país y liga." else "La API respondió, pero no devolvió competiciones reconocibles. Revisa el plan y la respuesta del proveedor."
                }
            } catch(e:Exception) {
                runOnUiThread { status.text="Error descargando ligas: "+(e.message ?: "error desconocido") }
            }
        }
    }

    private fun populateLeagueSpinner() {
        if(!::leagueSpinner.isInitialized || !::countrySpinner.isInitialized) return
        val selected=countrySpinner.selectedItem?.toString() ?: "Todos los países"
        val filtered=leagueCatalog.filter { item ->
            selected=="Todos los países" || competitionCountry(item)==selected
        }
        availableLeagueIds=listOf(null)+filtered.map { item -> competitionId(item).takeIf { it>0 } }
        val labels=listOf("Todas las competiciones ("+filtered.size+")")+filtered.map { item ->
            val country=competitionCountry(item) ?: "Internacional"
            country+"  |  "+competitionName(item)
        }
        leagueSpinner.adapter=leagueSpinnerAdapter(labels)
    }
    private fun loadMatches(liveOnly:Boolean) {
        val key=apiKey.text.toString().trim()
        val date=matchDate.text.toString().trim()
        if(key.isBlank()) { status.text="Falta la clave API. Pega tu clave y pulsa GUARDAR CLAVE API."; return }
        if(!date.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) { status.text="Fecha no válida. Usa YYYY-MM-DD."; return }
        if(sportSpinner.selectedItemPosition==1) { status.text="El calendario de baloncesto de este proveedor aún no está configurado. El análisis manual sigue disponible."; return }
        getPreferences(0).edit().putString("sportapi_key",key).apply()
        val parts=date.split("-")
        val apiDate=parts[2]+"/"+parts[1]+"/"+parts[0]
        status.text=if(liveOnly) "Consultando partidos en directo..." else "Cargando calendario oficial de fútbol..."
        network.execute {
            try {
                val json=if(liveOnly) request("/games/current",key) else request("/games/allscores?startDate="+apiDate+"&endDate="+apiDate+"&sports=1&showOdds=false&onlyMajorGames=false",key)
                val games=json.optJSONArray("games") ?: json.optJSONObject("data")?.optJSONArray("games") ?: json.optJSONArray("matches") ?: JSONArray()
                val matches=ArrayList<JSONObject>()
                for(i in 0 until games.length()) games.optJSONObject(i)?.let { matches.add(it) }
                runOnUiThread {
                    loadedMatches=matches
                    if(matches.isNotEmpty()) {
                        val all=matches.mapNotNull { item -> val id=matchLeagueId(item); if(id>0) id to matchLeague(item) else null }.distinctBy { it.first }.sortedBy { it.second }
                        availableLeagueIds=listOf(null)+all.map { it.first }
                        leagueSpinner.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,listOf("Todas las competiciones")+all.map { it.second })
                    }
                    renderMatches("football")
                    val msg=(if(liveOnly) "Consulta en directo" else "Calendario cargado")+" · "+matches.size+" partidos."
                    status.text=if(matches.isEmpty()) msg+" La API respondió, pero no hay partidos para esa fecha." else msg
                    Toast.makeText(this,status.text,Toast.LENGTH_LONG).show()
                }
            } catch(e:Exception) {
                runOnUiThread { val msg="No se pudieron cargar los partidos: "+(e.message ?: "error desconocido"); status.text=msg; Toast.makeText(this,msg,Toast.LENGTH_LONG).show() }
            }
        }
    }
    private fun matchLeagueId(item:JSONObject):Int {
        val competition=item.optJSONObject("competition")
        val tournament=item.optJSONObject("tournament")
        return competition?.optInt("id",0)?.takeIf { it>0 }
            ?: item.optInt("competitionId",0).takeIf { it>0 }
            ?: tournament?.optInt("id",0)?.takeIf { it>0 }
            ?: tournament?.optJSONObject("uniqueTournament")?.optInt("id",0) ?: 0
    }

    private fun matchLeague(item:JSONObject):String {
        val competition=item.optJSONObject("competition") ?: item.optJSONObject("tournament")
        val name=competition?.optString("name","")?.takeIf { it.isNotBlank() && it!="null" }
            ?: item.optString("competitionName",item.optString("tournament","Competición"))
        val countryId=competition?.optInt("countryId",0) ?: item.optInt("countryId",0)
        val country=countryNames[countryId] ?: competition?.optJSONObject("country")?.optString("name","")
            ?: item.optString("country","Internacional")
        return country+" · "+name
    }

    private fun matchTeamName(item:JSONObject,side:String):String {
        val key=if(side=="home") "homeTeam" else "awayTeam"
        val nested=item.optJSONObject(key)?.optString("name","")
        if(!nested.isNullOrBlank() && nested!="null") return nested
        val competitorKey=if(side=="home") "homeCompetitor" else "awayCompetitor"
        val competitor=item.optJSONObject(competitorKey)?.optString("name","")
        if(!competitor.isNullOrBlank() && competitor!="null") return competitor
        val direct=item.optString(key,"")
        if(direct.isNotBlank() && direct!="null") return direct
        val competitors=item.optJSONArray("competitors")
        if(competitors!=null) for(i in 0 until competitors.length()) {
            val c=competitors.optJSONObject(i) ?: continue
            val qualifier=c.optString("qualifier",c.optString("homeAway","")).lowercase(Locale.ROOT)
            if((side=="home" && qualifier in listOf("home","home team")) || (side=="away" && qualifier in listOf("away","away team"))) return c.optJSONObject("competitor")?.optString("name",c.optString("name","")) ?: c.optString("name","")
        }
        return if(side=="home") "Local" else "Visitante"
    }

    private fun matchTeamId(item:JSONObject,side:String):Int {
        val key=if(side=="home") "homeTeam" else "awayTeam"
        val competitorKey=if(side=="home") "homeCompetitor" else "awayCompetitor"
        return item.optJSONObject(key)?.optInt("id",0) ?: item.optJSONObject(competitorKey)?.optInt("id",0) ?: 0
    }

    private fun matchScore(item:JSONObject,side:String):String {
        val key=if(side=="home") "homeScore" else "awayScore"
        val value=item.opt(key)
        if(value!=null && value!=JSONObject.NULL) return scoreText(value)
        val scores=item.optJSONObject("scores")
        val score=scores?.opt(side)
        if(score!=null && score!=JSONObject.NULL) return scoreText(score)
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
                    text="$home $homeScore - $awayScore $away\n$startTime · $state"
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
        if(used==0) return HistoricalTeamStats("Medias históricas de tiros, faltas, tarjetas y córners: no disponibles en la muestra consultada.\n",null,null,null)
        val summary=fields.mapNotNull { (field,label) ->
            val n=counts[field] ?: 0
            if(n==0) null else "$label ${"%.1f".format(Locale.US,(totals[field] ?: 0.0)/n)}"
        }.joinToString(" · ")
        fun avg(field:String):Double? { val n=counts[field] ?: 0; return if(n>0) (totals[field] ?: 0.0)/n else null }
        return HistoricalTeamStats("Media por partido en $used de hasta 5 encuentros finalizados (SportsAPI Pro): $summary\n",
            avg("totalShotsOnGoal"),avg("shotsOnGoal"),avg("yellowCards"),avg("corners"),avg("fouls"))
    }

    private data class TeamForm(
        val matches:Int,val goalsFor:Double,val goalsAgainst:Double,
        val wins:Int,val draws:Int,val losses:Int,
        val recentForm:String,val pointsPerMatch:Double,
        val homeMatches:Int,val homeGoalsFor:Double,val homeGoalsAgainst:Double,
        val awayMatches:Int,val awayGoalsFor:Double,val awayGoalsAgainst:Double
    )

    private fun teamForm(rows:JSONArray,teamId:Int):TeamForm {
        var count=0; var gf=0.0; var ga=0.0; var wins=0; var draws=0; var losses=0
        val recent=StringBuilder(); var points=0
        var homeCount=0; var homeGf=0.0; var homeGa=0.0
        var awayCount=0; var awayGf=0.0; var awayGa=0.0
        for(i in 0 until rows.length()) {
            val row=rows.optJSONObject(i) ?: continue
            val statusType=row.optJSONObject("status")?.optString("type","") ?: row.optString("status","")
            val statusCode=row.optJSONObject("status")?.optInt("code",0) ?: 0
            if(statusType!="finished" && statusCode<100 && !statusType.equals("FT",true)) continue
            val hs=row.optJSONObject("homeScore")?.optInt("current",-1) ?: row.optInt("homeScore",-1)
            val ascore=row.optJSONObject("awayScore")?.optInt("current",-1) ?: row.optInt("awayScore",-1)
            if(hs<0 || ascore<0) continue
            val isHome=row.optJSONObject("homeTeam")?.optInt("id",-1)==teamId
            val isAway=row.optJSONObject("awayTeam")?.optInt("id",-1)==teamId
            if(!isHome && !isAway) continue
            val scored=if(isHome) hs else ascore
            val conceded=if(isHome) ascore else hs
            count++; gf+=scored; ga+=conceded
            when {
                scored>conceded -> { wins++; points+=3; recent.append("V") }
                scored==conceded -> { draws++; points++; recent.append("E") }
                else -> { losses++; recent.append("D") }
            }
            if(isHome) { homeCount++; homeGf+=scored; homeGa+=conceded }
            if(isAway) { awayCount++; awayGf+=scored; awayGa+=conceded }
            if(count>=10) break
        }
        return TeamForm(count,if(count>0) gf/count else 0.0,if(count>0) ga/count else 0.0,wins,draws,losses,
            recent.toString(),if(count>0) points.toDouble()/count else 0.0,
            homeCount,if(homeCount>0) homeGf/homeCount else 0.0,if(homeCount>0) homeGa/homeCount else 0.0,
            awayCount,if(awayCount>0) awayGf/awayCount else 0.0,if(awayCount>0) awayGa/awayCount else 0.0)
    }

    private fun loadFootballTeamForm(home:String,away:String,homeId:Int,awayId:Int,fixtureId:Long) {
        historicalExpectedShots=null
        historicalExpectedShotsOnTarget=null
        historicalExpectedYellowCards=null
        historicalHomeShots=null
        historicalAwayShots=null
        historicalHomeShotsOnTarget=null
        historicalAwayShotsOnTarget=null
        historicalHomeCorners=null
        historicalAwayCorners=null
        historicalHomeFouls=null
        historicalAwayFouls=null
        historicalHomeYellowCards=null
        historicalAwayYellowCards=null
        val key=apiKey.text.toString().trim()
        status.text="Descargando forma y estadísticas de SportsAPI Pro..."
        network.execute {
            try {
                val homeJson=cachedHistoricalRequest("/api/teams/$homeId/events/last/0",key)
                val awayJson=cachedHistoricalRequest("/api/teams/$awayId/events/last/0",key)
                val homeRows=homeJson.optJSONObject("data")?.optJSONArray("events") ?: JSONArray()
                val awayRows=awayJson.optJSONObject("data")?.optJSONArray("events") ?: JSONArray()
                val homeForm=teamForm(homeRows,homeId)
                val awayForm=teamForm(awayRows,awayId)
                val homeStats=historicalTeamStats(homeRows,homeId,key)
                val awayStats=historicalTeamStats(awayRows,awayId,key)
                var h2h:JSONObject?=null
                var stats:JSONObject?=null
                var lineups:JSONObject?=null
                var incidents:JSONArray?=null
                if(fixtureId>0) {
                    try { h2h=cachedHistoricalRequest("/api/match/$fixtureId/h2h",key).optJSONObject("data") } catch(_:Exception) { }
                    try { stats=request("/api/match/$fixtureId/statistics",key).optJSONObject("data") } catch(_:Exception) { }
                    try { lineups=request("/api/match/$fixtureId/lineups",key).optJSONObject("data") } catch(_:Exception) { }
                    try { incidents=request("/api/match/$fixtureId/incidents",key).optJSONObject("data")?.optJSONArray("incidents") } catch(_:Exception) { }
                }
                runOnUiThread {
                    if(homeForm.matches>0 && awayForm.matches>0) {
                        val ha=if(homeForm.homeMatches>=2) homeForm.homeGoalsFor else homeForm.goalsFor
                        val hd=if(homeForm.homeMatches>=2) homeForm.homeGoalsAgainst else homeForm.goalsAgainst
                        val aa=if(awayForm.awayMatches>=2) awayForm.awayGoalsFor else awayForm.goalsFor
                        val ad=if(awayForm.awayMatches>=2) awayForm.awayGoalsAgainst else awayForm.goalsAgainst
                        homeGoals.setText(String.format(Locale.US,"%.2f",((ha+ad)/2.0).coerceIn(0.1,5.0)))
                        awayGoals.setText(String.format(Locale.US,"%.2f",((aa+hd)/2.0).coerceIn(0.1,5.0)))
                    }
                    historicalHomeShots=homeStats.shots
                    historicalAwayShots=awayStats.shots
                    historicalHomeShotsOnTarget=homeStats.shotsOnTarget
                    historicalAwayShotsOnTarget=awayStats.shotsOnTarget
                    historicalExpectedShots=if(homeStats.shots!=null && awayStats.shots!=null) homeStats.shots+awayStats.shots else null
                    historicalExpectedShotsOnTarget=if(homeStats.shotsOnTarget!=null && awayStats.shotsOnTarget!=null) homeStats.shotsOnTarget+awayStats.shotsOnTarget else null
                    historicalExpectedYellowCards=if(homeStats.yellowCards!=null && awayStats.yellowCards!=null) homeStats.yellowCards+awayStats.yellowCards else null
                    historicalHomeCorners=homeStats.corners
                    historicalAwayCorners=awayStats.corners
                    historicalHomeFouls=homeStats.fouls
                    historicalAwayFouls=awayStats.fouls
                    historicalHomeYellowCards=homeStats.yellowCards
                    historicalAwayYellowCards=awayStats.yellowCards
                    val out=StringBuilder()
                    out.append("FORMA RECIENTE · SPORTSAPI PRO\n")
                    out.append("$home: ${homeForm.matches} partidos · ${homeForm.recentForm} · ${"%.2f".format(homeForm.pointsPerMatch)} puntos/partido · ${"%.2f".format(homeForm.goalsFor)} GF/partido · ${"%.2f".format(homeForm.goalsAgainst)} GC/partido · ${homeForm.wins}V ${homeForm.draws}E ${homeForm.losses}D\n")
                    out.append("$away: ${awayForm.matches} partidos · ${awayForm.recentForm} · ${"%.2f".format(awayForm.pointsPerMatch)} puntos/partido · ${"%.2f".format(awayForm.goalsFor)} GF/partido · ${"%.2f".format(awayForm.goalsAgainst)} GC/partido · ${awayForm.wins}V ${awayForm.draws}E ${awayForm.losses}D\n")
                    out.append(homeStats.summary).append(awayStats.summary)
                    val duel=h2h?.optJSONObject("teamDuel")
                    if(duel!=null) out.append("CARA A CARA: ${duel.optInt("homeWins",0)} victorias local · ${duel.optInt("draws",0)} empates · ${duel.optInt("awayWins",0)} victorias visitante\n")
                    if(stats!=null) {
                        out.append("\nESTADÍSTICAS OFICIALES\n")
                        val periods=stats?.optJSONArray("statistics") ?: JSONArray()
                        var all:JSONObject?=null
                        for(i in 0 until periods.length()) { val p=periods.optJSONObject(i) ?: continue; if(p.optString("period")=="ALL") { all=p; break } }
                        val groups=all?.optJSONArray("groups") ?: JSONArray()
                        for(i in 0 until groups.length()) {
                            val group=groups.optJSONObject(i) ?: continue
                            out.append("\n").append(group.optString("groupName","Estadísticas")).append("\n")
                            val items=group.optJSONArray("statisticsItems") ?: JSONArray()
                            for(j in 0 until items.length()) {
                                val item=items.optJSONObject(j) ?: continue
                                val name=item.optString("name","")
                                if(name.isNotBlank()) out.append(name).append(": ").append(item.optString("home","-")).append(" - ").append(item.optString("away","-")).append("\n")
                            }
                        }
                        if(groups.length()==0) out.append("Sin estadísticas detalladas para esta competición.\n")
                    } else out.append("\nEstadísticas del partido no disponibles.\n")
                    if(lineups!=null) {
                        out.append("\nALINEACIONES\n")
                        for(side in listOf("home","away")) {
                            val team=lineups?.optJSONObject(side) ?: continue
                            val players=team.optJSONArray("players") ?: JSONArray()
                            val names=ArrayList<String>()
                            for(i in 0 until players.length()) {
                                val entry=players.optJSONObject(i) ?: continue
                                val player=entry.optJSONObject("player") ?: entry
                                val name=player.optString("name","")
                                if(name.isBlank()) continue
                                val shirt=entry.optString("shirtNumber",player.optString("jerseyNumber",""))
                                names.add((if(shirt.isNotBlank()) "$shirt. " else "")+name)
                            }
                            val lineupNames=if(names.isEmpty()) "No disponible" else names.joinToString(", ")
                            out.append((if(side=="home") home else away)+" · "+team.optString("formation","formación no disponible")+": "+lineupNames+"\n")
                        }
                    } else out.append("\nAlineaciones todavía no publicadas.\n")
                    if(incidents!=null && incidents!!.length()>0) {
                        out.append("\nEVENTOS\n")
                        for(i in 0 until incidents!!.length()) {
                            val item=incidents!!.optJSONObject(i) ?: continue
                            val minute=item.optString("time","")
                            val type=item.optString("incidentType",item.optString("text","evento"))
                            out.append((if(minute.isNotBlank()) "$minute' · " else "")+type+"\n")
                        }
                    } else out.append("\nEventos todavía no disponibles.\n")
                    out.append("\nLas proyecciones son cálculos propios basados en la forma reciente; no son predicciones oficiales. No se inventan estadísticas ausentes.")
                    output.removeAllViews()
                    output.addView(TextView(this).apply { text=out.toString(); textSize=14f; setTextColor(Color.WHITE); setPadding(12,12,12,12); setBackgroundColor(panel) })
                    status.text="Datos SportsAPI Pro cargados. Pulsa ANALIZAR PARTIDO para calcular los mercados."
                }
            } catch(e:Exception) {
                runOnUiThread { status.text="No se pudo descargar la forma de los equipos: ${e.message ?: "error de conexión"}." }
            }
        }
    }

    private fun cachedHistoricalRequest(path:String,key:String):JSONObject {
        val prefs=getPreferences(0)
        val cacheKey="api_cache_"+key.hashCode()+"_"+path.hashCode()
        val cached=prefs.getString(cacheKey,null)
        if(cached!=null) {
            try {
                val wrapper=JSONObject(cached)
                val savedAt=wrapper.optLong("saved_at",0L)
                if(System.currentTimeMillis()-savedAt < 6*60*60*1000L) return JSONObject(wrapper.getString("body"))
            } catch(_:Exception) { }
        }
        val fresh=request(path,key)
        try {
            prefs.edit().putString(cacheKey,JSONObject().put("saved_at",System.currentTimeMillis()).put("body",fresh.toString()).toString()).apply()
        } catch(_:Exception) { }
        return fresh
    }

    private fun request(path:String,key:String,sport:String="football"):JSONObject {
        var connection:HttpURLConnection?=null
        try {
            val safeSport=if(sport=="basketball") "basketball" else "football"
            val normalizedPath=if(path.startsWith("/")) path else "/$path"
            connection=(URL("https://api.sportsapipro.com/v1/football"+normalizedPath).openConnection() as HttpURLConnection).apply {
                requestMethod="GET"; connectTimeout=20000; readTimeout=30000
                setRequestProperty("Accept","application/json")
                setRequestProperty("x-api-key",key)
                setRequestProperty("User-Agent","SportsAIPro-Android/4.5")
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