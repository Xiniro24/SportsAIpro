package com.example.sportsaipro

import android.app.Activity
import android.content.Intent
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
        val density = resources.displayMetrics.density
        fun dp(v:Int)=(v*density).toInt()
        fun rounded(color:Int, stroke:Int=0, radius:Float=20f)=android.graphics.drawable.GradientDrawable().apply {
            setColor(color); cornerRadius=dp(radius.toInt()).toFloat()
            if(stroke!=0) setStroke(dp(1).coerceAtLeast(1),stroke)
        }
        val ink=Color.rgb(7,13,24)
        val surface=Color.rgb(17,27,43)
        val card=Color.rgb(24,37,57)
        val muted=Color.rgb(157,174,193)
        val lime=Color.rgb(173,255,36)
        val mint=Color.rgb(61,220,151)
        val scroll=ScrollView(this).apply { setBackgroundColor(ink); clipToPadding=false }
        val page=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(18),dp(18),dp(18),dp(28))
            setBackgroundColor(ink)
        }
        scroll.addView(page)
        val anchors=linkedMapOf<String,TextView>()
        fun label(value:String,size:Float=14f,color:Int=Color.WHITE,bold:Boolean=false)=TextView(this).apply {
            text=value; textSize=size; setTextColor(color)
            if(bold) typeface=android.graphics.Typeface.DEFAULT_BOLD
        }
        fun section(name:String) {
            val t=label(name.uppercase(Locale.getDefault()),12f,mint,true)
            t.letterSpacing=.10f; t.setPadding(dp(2),dp(20),dp(2),dp(9))
            page.addView(t); anchors[name]=t
        }
        fun actionButton(value:String, action:()->Unit, secondary:Boolean=false) {
            val b=Button(this).apply {
                text=value; isAllCaps=false; textSize=13f
                typeface=android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(if(secondary) Color.WHITE else ink)
                background=rounded(if(secondary) card else lime,if(secondary) Color.rgb(48,68,91) else 0,16f)
                setPadding(dp(12),dp(8),dp(12),dp(8)); setOnClickListener { action() }
            }
            val p=LinearLayout.LayoutParams(-1,dp(52)); p.setMargins(0,dp(5),0,dp(5))
            page.addView(b,p)
        }
        fun field(hintText:String,value:String="",numeric:Boolean=false)=EditText(this).apply {
            hint=hintText; setText(value); textSize=15f; setTextColor(Color.WHITE)
            setHintTextColor(muted); setSingleLine(true)
            inputType=if(numeric) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL else InputType.TYPE_CLASS_TEXT
            setPadding(dp(14),dp(12),dp(14),dp(12)); background=rounded(card,Color.rgb(48,68,91),14f)
            val p=LinearLayout.LayoutParams(-1,dp(50)); p.setMargins(0,dp(4),0,dp(7)); layoutParams=p
        }
        fun panel(title:String,subtitle:String,icon:String) {
            val box=LinearLayout(this).apply {
                orientation=LinearLayout.VERTICAL; setPadding(dp(15),dp(14),dp(15),dp(14))
                background=rounded(surface,Color.rgb(43,62,84),18f)
            }
            box.addView(label(icon+"  "+title,15f,lime,true))
            box.addView(label(subtitle,11f,muted).apply { setPadding(0,dp(5),0,0) })
            val p=LinearLayout.LayoutParams(-1,-2); p.setMargins(0,dp(5),0,dp(5)); page.addView(box,p)
        }

        // Branded dashboard header
        val header=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL; setPadding(dp(18),dp(18),dp(18),dp(18))
            background=rounded(Color.rgb(15,35,39),mint,22f)
        }
        val brandRow=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=android.view.Gravity.CENTER_VERTICAL }
        brandRow.addView(label("SPORTS",25f,Color.WHITE,true))
        brandRow.addView(label("AI",25f,lime,true))
        brandRow.addView(label("PRO",25f,mint,true))
        brandRow.addView(Space(this),LinearLayout.LayoutParams(0,1,1f))
        brandRow.addView(label("6.0.0",15f,mint,true))
        header.addView(brandRow)
        header.addView(label("CENTRO DE INTELIGENCIA FUTBOLÍSTICA",10f,muted,true).apply {
            letterSpacing=.14f; setPadding(0,dp(5),0,0)
        })
        page.addView(header)
        page.addView(label("El fútbol, analizado con datos.",22f,Color.WHITE,true).apply {
            setPadding(dp(2),dp(19),0,dp(3))
        })
        page.addView(label("Calendario, análisis de partidos y constructor de combinadas.",13f,muted))
        actionButton("ABRIR CONSTRUCTOR DE APUESTAS", { startActivity(Intent(this, BetBuilderActivity::class.java)) })

        // Compact horizontal navigation, each destination scrolls to a real section.
        val navItems=listOf(
            "PARTIDOS" to "CALENDARIO DE PARTIDOS",
            "ANÁLISIS" to "ANÁLISIS MANUAL",
            "DIRECTO" to "PARTIDO EN DIRECTO · INTRODUCCIÓN MANUAL",
            "IA" to "APRENDIZAJE DE LA IA",
            "AJUSTES" to "CONECTOR SPORTSAPI"
        )
        val nav=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; setPadding(dp(5),dp(5),dp(5),dp(5)); background=rounded(surface,Color.rgb(43,62,84),18f) }
        navItems.forEach { (caption,target) ->
            val chip=TextView(this).apply {
                text=caption; gravity=android.view.Gravity.CENTER; textSize=10f
                typeface=android.graphics.Typeface.DEFAULT_BOLD; setTextColor(lime)
                setPadding(dp(12),dp(13),dp(12),dp(13)); background=rounded(card,0,14f)
                setOnClickListener { anchors[target]?.let { v -> scroll.post { scroll.smoothScrollTo(0,v.top) } } }
            }
            val p=LinearLayout.LayoutParams(0,-2,1f); p.setMargins(dp(2),0,dp(2),0); nav.addView(chip,p)
        }
        page.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled=false; addView(nav) },
            LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(16); bottomMargin=dp(4) })

        // Match centre
        section("CALENDARIO DE PARTIDOS")
        panel("CENTRO DE PARTIDOS","Selecciona deporte, competición y fecha para consultar encuentros reales.","⚽")
        page.addView(label("DEPORTE",11f,muted,true))
        sportSpinner=Spinner(this)
        sportSpinner.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,listOf("Fútbol","Baloncesto"))
        sportSpinner.background=rounded(card,Color.rgb(48,68,91),14f)
        sportSpinner.setPadding(dp(10),dp(5),dp(10),dp(5))
        sportSpinner.onItemSelectedListener=object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent:android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent:android.widget.AdapterView<*>?,view:android.view.View?,position:Int,id:Long) {
                if(loadedMatches.isNotEmpty()) {
                    loadedMatches=emptyList()
                    leagueSpinner.adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,listOf("Todas las ligas"))
                    output.removeAllViews(); status.text="Deporte cambiado. Carga de nuevo los partidos."
                }
            }
        }
        page.addView(sportSpinner,LinearLayout.LayoutParams(-1,dp(50)).apply { topMargin=dp(5); bottomMargin=dp(12) })
        page.addView(label("LIGA / COMPETICIÓN",11f,muted,true))
        leagueSpinner=Spinner(this)
        leagueSpinner.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,listOf("Todas las competiciones"))
        leagueSpinner.background=rounded(card,Color.rgb(48,68,91),14f)
        leagueSpinner.setPadding(dp(10),dp(5),dp(10),dp(5))
        leagueSpinner.onItemSelectedListener=object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent:android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent:android.widget.AdapterView<*>?,view:android.view.View?,position:Int,id:Long) {
                if(loadedMatches.isNotEmpty()) renderMatches(if(sportSpinner.selectedItemPosition==1) "basketball" else "football")
            }
        }
        page.addView(leagueSpinner,LinearLayout.LayoutParams(-1,dp(50)).apply { topMargin=dp(5); bottomMargin=dp(12) })
        actionButton("ENTRAR EN MODO DEMO · SIN API",{ loadDemoMatches() })
        matchDate=field("Fecha YYYY-MM-DD",today())
        page.addView(matchDate)
        actionButton("ELEGIR FECHA EN EL CALENDARIO",{ chooseMatchDate() },true)
        actionButton("BUSCAR PARTIDOS",{ loadMatches(false) })
        val liveRow=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=android.view.Gravity.CENTER_VERTICAL }
        val liveLabel=label("●  SEGUIMIENTO EN DIRECTO",11f,mint,true)
        liveRow.addView(liveLabel,LinearLayout.LayoutParams(0,-2,1f))
        page.addView(liveRow)
        actionButton("ACTIVAR ACTUALIZACIÓN EN DIRECTO",{ startLiveAutoRefresh() },true)
        actionButton("DETENER ACTUALIZACIÓN",{ stopLiveAutoRefresh() },true)

        section("RESULTADOS Y ANÁLISIS")
        status=label("Conecta SportsAPI para cargar el calendario. También puedes utilizar el análisis manual.",12f,Color.YELLOW)
        status.setPadding(dp(13),dp(12),dp(13),dp(12)); status.background=rounded(surface,Color.rgb(48,68,91),14f)
        page.addView(status)
        output=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        page.addView(output)

        // Manual analysis remains available, but is no longer the app's first impression.
        section("ANÁLISIS MANUAL")
        panel("MODELO DE PARTIDO","Introduce parámetros propios si no dispones de estadísticas de API.","◈")
        homeName=field("Equipo local","Equipo local"); awayName=field("Equipo visitante","Equipo visitante")
        homeGoals=field("Goles esperados local (0–5)","1.5",true)
        awayGoals=field("Goles esperados visitante (0–5)","1.1",true)
        corners=field("Córners totales esperados (0–20)","9.5",true)
        cards=field("Tarjetas totales esperadas (0–12)","4.2",true)
        listOf(homeName,awayName,homeGoals,awayGoals,corners,cards).forEach { page.addView(it) }
        actionButton("CALCULAR ANÁLISIS",{ analyzeManual() })

        section("ANÁLISIS DE BALONCESTO")
        page.addView(label("Módulo secundario en fase básica.",12f,muted))
        basketballHomePoints=field("Puntos esperados local","112",true)
        basketballAwayPoints=field("Puntos esperados visitante","108",true)
        basketballHomeSd=field("Variabilidad local","11.5",true)
        basketballAwaySd=field("Variabilidad visitante","11.5",true)
        listOf(basketballHomePoints,basketballAwayPoints,basketballHomeSd,basketballAwaySd).forEach { page.addView(it) }
        actionButton("ANALIZAR BALONCESTO",{ analyzeBasketball() },true)
        actionButton("LIMPIAR RESULTADOS",{ output.removeAllViews(); status.text="Resultados limpiados." },true)

        section("APRENDIZAJE DE LA IA")
        page.addView(label("Los pronósticos se registran y solo se consideran resueltos cuando confirmas el resultado.",12f,muted))
        learningPanel=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }; page.addView(learningPanel)
        actionButton("ACTUALIZAR ESTADÍSTICAS",{ refreshLearningPanel() },true)
        refreshLearningPanel()

        section("PARTIDO EN DIRECTO · INTRODUCCIÓN MANUAL")
        page.addView(label("Registro manual de marcador y estadísticas. No sustituye a un proveedor de datos en vivo.",12f,muted))
        liveMinute=field("Minuto de partido (0–120)","0",true)
        liveHomeScore=field("Goles actuales del local","0",true)
        liveAwayScore=field("Goles actuales del visitante","0",true)
        liveCorners=field("Córners acumulados","0",true)
        liveCards=field("Tarjetas acumuladas","0",true)
        listOf(liveMinute,liveHomeScore,liveAwayScore,liveCorners,liveCards).forEach { page.addView(it) }
        actionButton("REGISTRAR ESTADO DEL PARTIDO",{ registerLiveManual() },true)

        section("CONECTOR SPORTSAPI")
        page.addView(label("Guarda tu clave de API en el almacenamiento privado de la aplicación.",12f,muted))
        apiKey=field("Clave SportsAPI (sk_live_...)")
        apiKey.inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        apiKey.setText(getPreferences(0).getString("sportapi_key","") ?: "")
        page.addView(apiKey)
        actionButton("GUARDAR CLAVE API",{
            val key=apiKey.text.toString().trim()
            if(key.isEmpty()) { getPreferences(0).edit().remove("sportapi_key").apply(); status.text="Modo manual activado. No se necesita API." }
            else if(!key.startsWith("sk_live_")) status.text="Formato de clave no reconocido. Revisa tu clave SportsAPI."
            else { getPreferences(0).edit().putString("sportapi_key",key).apply(); status.text="Clave guardada en las preferencias privadas." }
        })
        page.addView(label("Las probabilidades son estimaciones, no garantías. Los datos oficiales dependen de la respuesta y cobertura de SportsAPI.",11f,Color.YELLOW).apply { setPadding(0,dp(12),0,0) })
        setContentView(scroll)
    }

    private fun loadDemoMatches() {
        // Datos ficticios y claramente etiquetados: el modo DEMO no consulta la API.
        sportSpinner.setSelection(0)
        loadedMatches = listOf(
            JSONObject().put("id",0).put("league_id",140).put("league_name","LaLiga · DEMO").put("home_team","Real Madrid").put("away_team","Sevilla").put("home_score",JSONObject.NULL).put("away_score",JSONObject.NULL).put("status","NS").put("datetime",today()+"T20:00:00+01:00"),
            JSONObject().put("id",0).put("league_id",140).put("league_name","LaLiga · DEMO").put("home_team","Barcelona").put("away_team","Villarreal").put("home_score",JSONObject.NULL).put("away_score",JSONObject.NULL).put("status","NS").put("datetime",today()+"T18:00:00+01:00"),
            JSONObject().put("id",0).put("league_id",39).put("league_name","Premier League · DEMO").put("home_team","Arsenal").put("away_team","Brighton").put("home_score",JSONObject.NULL).put("away_score",JSONObject.NULL).put("status","NS").put("datetime",today()+"T16:00:00+01:00"),
            JSONObject().put("id",0).put("league_id",2).put("league_name","Champions League · DEMO").put("home_team","Bayern").put("away_team","Inter").put("home_score",JSONObject.NULL).put("away_score",JSONObject.NULL).put("status","NS").put("datetime",today()+"T21:00:00+01:00")
        )
        availableLeagueIds = listOf(null,140,39,2)
        leagueSpinner.adapter = ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,
            listOf("Todas las competiciones","LaLiga · DEMO","Premier League · DEMO","Champions League · DEMO"))
        leagueSpinner.setSelection(0)
        homeGoals.setText("1.6")
        awayGoals.setText("1.1")
        corners.setText("9.0")
        cards.setText("4.0")
        status.text = "MODO DEMO ACTIVO · Datos ficticios para probar filtros, tarjetas y análisis. No son partidos reales ni pronósticos actuales."
        renderMatches("football")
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
                                status.text = "Acierto confirmado por el usuario."
                                refreshLearningPanel()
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
            status.text="Falta la clave SportsAPI. Introduce una clave válida y pulsa GUARDAR CLAVE API."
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
        val loadingMessage=if(liveOnly) "Consultando partidos en directo..." else "Cargando partidos del $date..."
        status.text=loadingMessage
        Toast.makeText(this,loadingMessage,Toast.LENGTH_SHORT).show()
        network.execute {
            try {
                val matches=ArrayList<JSONObject>()
                val leagueNames=ArrayList<Pair<Int,String>>()
                if(sport=="football") {
                    val leagueJson=request("/leagues",key)
                    val leagueData=leagueJson.optJSONArray("data") ?: JSONArray()
                    for(i in 0 until leagueData.length()) {
                        val country=leagueData.optJSONObject(i) ?: continue
                        val countryName=country.optString("country","").ifBlank { "Otras competiciones" }
                        val nested=country.optJSONArray("leagues") ?: JSONArray()
                        for(j in 0 until nested.length()) {
                            val league=nested.optJSONObject(j) ?: continue
                            val id=league.optInt("id",0)
                            val name=league.optString("name","").trim()
                            if(id>0 && name.isNotBlank()) leagueNames.add(id to (countryName+" · "+name))
                        }
                    }
                }
                if(liveOnly) {
                    val livePath=if(sport=="basketball") "/basketball/games/live" else "/fixtures/date/$date"
                    val json=request(livePath,key)
                    val data=json.optJSONArray("data") ?: JSONArray()
                    for(i in 0 until data.length()) {
                        val item=data.optJSONObject(i) ?: continue
                        val state=if(item.optJSONObject("status")!=null) item.optJSONObject("status")!!.optString("short") else item.optString("status","")
                        if(sport=="basketball" || state.equals("LIVE",true) || state.equals("1H",true) || state.equals("2H",true) || state.equals("HT",true) || state.equals("ET",true)) matches.add(item)
                    }
                } else {
                    val endpoint=if(sport=="basketball") "/basketball/games/date/$date?tz=Europe%2FMadrid" else "/fixtures/date/$date"
                    val json=request(endpoint,key)
                    val data=json.optJSONArray("data") ?: JSONArray()
                    for(i in 0 until data.length()) data.optJSONObject(i)?.let { matches.add(it) }
                }
                runOnUiThread {
                    loadedMatches=matches
                    if(sport=="football") {
                        val fixtureLeagues=matches.mapNotNull { item ->
                            val id=matchLeagueId(item)
                            val name=matchLeague(item)
                            if(id>0 && name.isNotBlank()) id to name else null
                        }
                        val all=(leagueNames+fixtureLeagues).distinctBy { it.first }.sortedBy { it.second }
                        availableLeagueIds=listOf(null)+all.map { it.first }
                        val labels=listOf("Todas las competiciones")+all.map { it.second }
                        leagueSpinner.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,labels)
                    } else {
                        availableLeagueIds=listOf(null)
                        leagueSpinner.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,listOf("Todas las ligas"))
                    }
                    renderMatches(sport)
                    val message=(if(liveOnly) "Consulta en directo completada" else "Calendario cargado")+" · "+matches.size+" partidos."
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
        val direct=item.optInt("league_id",0)
        if(direct>0) return direct
        val nested=item.optJSONObject("league")?.optInt("id",0) ?: 0
        if(nested>0) return nested
        val competition=item.optJSONObject("competition")?.optInt("id",0) ?: 0
        return competition
    }

    private fun matchLeague(item:JSONObject):String {
        val nested=item.optJSONObject("league")?.optString("name","")
        return nested?.takeIf { it.isNotBlank() }
            ?: item.optString("league_name","Competición").ifBlank { "Competición" }
    }

    private fun matchTeamName(item:JSONObject, side:String):String {
        val direct=item.optString(if(side=="home") "home_team" else "away_team","")
        if(direct.isNotBlank() && direct!="null") return direct
        val nested=item.optJSONObject(side)?.optString("name","")
        return nested?.takeIf { it.isNotBlank() } ?: if(side=="home") "Local" else "Visitante"
    }

    private fun matchScore(item:JSONObject, side:String):String {
        val key=if(side=="home") "home_score" else "away_score"
        val direct=item.opt(key)
        if(direct!=null && direct!=JSONObject.NULL) return scoreText(direct)
        val legacy=item.opt(if(side=="home") "homeScore" else "awayScore")
        return scoreText(legacy)
    }

    private fun scoreText(value:Any?):String {
        if(value==null || value==JSONObject.NULL) return "-"
        if(value is JSONObject) return value.optString("current","-")
        return value.toString()
    }

    private fun renderMatches(sport:String) {
        output.removeAllViews()
        val selectedIndex=leagueSpinner.selectedItemPosition.coerceAtLeast(0)
        val selectedLeagueId=availableLeagueIds.getOrNull(selectedIndex)
        val filtered=loadedMatches.filter { selectedLeagueId==null || matchLeagueId(it)==selectedLeagueId }
        fun rounded(color:Int, stroke:Int=0)=android.graphics.drawable.GradientDrawable().apply {
            setColor(color); cornerRadius=18f*resources.displayMetrics.density
            if(stroke!=0) setStroke((1*resources.displayMetrics.density).toInt().coerceAtLeast(1),stroke)
        }
        fun text(value:String,size:Float,color:Int,bold:Boolean=false)=TextView(this).apply {
            text=value; textSize=size; setTextColor(color)
            if(bold) typeface=android.graphics.Typeface.DEFAULT_BOLD
        }
        val summary=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL; gravity=android.view.Gravity.CENTER_VERTICAL
            setPadding(14,12,14,12); background=rounded(Color.rgb(18,39,48),green)
        }
        summary.addView(text(if(sport=="football") "FÚTBOL" else "BALONCESTO",12f,green,true))
        val spacer=Space(this); summary.addView(spacer,LinearLayout.LayoutParams(0,1,1f))
        summary.addView(text("${filtered.size} ENCUENTROS",12f,Color.WHITE,true))
        val summaryParams=LinearLayout.LayoutParams(-1,-2); summaryParams.setMargins(0,4,0,14)
        output.addView(summary,summaryParams)
        if(filtered.isEmpty()) {
            val empty=LinearLayout(this).apply {
                orientation=LinearLayout.VERTICAL; gravity=android.view.Gravity.CENTER
                setPadding(24,28,24,28); background=rounded(panel,Color.rgb(48,66,91))
            }
            empty.addView(text("SIN PARTIDOS PARA ESTE FILTRO",15f,Color.WHITE,true))
            empty.addView(text("Prueba otra fecha o selecciona «Todas las competiciones».",12f,Color.LTGRAY))
            output.addView(empty)
            return
        }
        filtered.groupBy { matchLeague(it) }.toSortedMap().forEach { (league,items) ->
            val leagueHeader=LinearLayout(this).apply {
                orientation=LinearLayout.HORIZONTAL; gravity=android.view.Gravity.CENTER_VERTICAL
                setPadding(4,16,4,9)
            }
            val leagueTitle=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
            leagueTitle.addView(text(league.uppercase(Locale.getDefault()),14f,green,true))
            leagueTitle.addView(text("${items.size} ${if(items.size==1) "PARTIDO" else "PARTIDOS"} · COMPETICIÓN",10f,Color.LTGRAY))
            leagueHeader.addView(leagueTitle,LinearLayout.LayoutParams(0,-2,1f))
            leagueHeader.addView(text("⌄",20f,Color.LTGRAY,true))
            output.addView(leagueHeader)
            items.forEach { item ->
                val home=matchTeamName(item,"home")
                val away=matchTeamName(item,"away")
                val homeScore=matchScore(item,"home")
                val awayScore=matchScore(item,"away")
                val rawState=item.optJSONObject("status")?.optString("description")
                    ?: item.optString("status","No disponible")
                val state=rawState.replace("_"," ").uppercase(Locale.getDefault())
                val live=rawState.contains("LIVE",true) || rawState.contains("1H",true) ||
                    rawState.contains("2H",true) || rawState.contains("HT",true)
                val finished=rawState.equals("FT",true) || rawState.contains("finished",true)
                val rawDate=item.optString("datetime",
                    item.optString("kickoff_utc",item.optString("start","")))
                val kickoff=try {
                    val parsed=SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX",Locale.US).parse(rawDate)
                        ?: SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US).parse(rawDate)
                    if(parsed!=null) SimpleDateFormat("HH:mm",Locale.getDefault()).format(parsed) else rawDate.take(16)
                } catch(_:Exception) { rawDate.replace("T"," ").take(16) }
                fun initials(name:String)=name.trim().split(Regex("\\s+")).take(2)
                    .mapNotNull { it.firstOrNull()?.toString() }.joinToString("").uppercase(Locale.getDefault())
                val card=LinearLayout(this).apply {
                    orientation=LinearLayout.VERTICAL; setPadding(15,14,15,13)
                    background=rounded(Color.rgb(21,32,49),Color.rgb(43,61,83))
                    isClickable=true; isFocusable=true
                }
                val top=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=android.view.Gravity.CENTER_VERTICAL }
                top.addView(text(if(live) "● EN DIRECTO" else if(finished) "FINALIZADO" else "PRÓXIMO",10f,if(live) green else Color.LTGRAY,true))
                top.addView(Space(this),LinearLayout.LayoutParams(0,1,1f))
                top.addView(text(kickoff,12f,Color.LTGRAY,true))
                card.addView(top)
                val teams=LinearLayout(this).apply {
                    orientation=LinearLayout.HORIZONTAL; gravity=android.view.Gravity.CENTER_VERTICAL
                    setPadding(0,14,0,12)
                }
                fun teamBlock(name:String,side:String,score:String,align:Int):LinearLayout {
                    val block=LinearLayout(this).apply {
                        orientation=LinearLayout.VERTICAL; gravity=align
                    }
                    val crest=TextView(this).apply {
                        text=initials(name); textSize=16f; typeface=android.graphics.Typeface.DEFAULT_BOLD
                        gravity=android.view.Gravity.CENTER; setTextColor(green)
                        background=rounded(Color.rgb(31,55,67),green)
                        val d=(48*resources.displayMetrics.density).toInt()
                        layoutParams=LinearLayout.LayoutParams(d,d)
                    }
                    block.addView(crest)
                    block.addView(text(name,12f,Color.WHITE,true).apply {
                        gravity=align; maxLines=2; setPadding(0,7,0,0)
                    })
                    return block
                }
                teams.addView(teamBlock(home,"home",homeScore,android.view.Gravity.CENTER),LinearLayout.LayoutParams(0,-2,1f))
                val middle=LinearLayout(this).apply {
                    orientation=LinearLayout.VERTICAL; gravity=android.view.Gravity.CENTER
                }
                middle.addView(text(if(homeScore!="-" || awayScore!="-") "$homeScore  :  $awayScore" else "VS",20f,Color.WHITE,true))
                middle.addView(text(if(live) state else if(finished) "RESULTADO" else "HORA LOCAL",9f,Color.LTGRAY,true))
                teams.addView(middle)
                teams.addView(teamBlock(away,"away",awayScore,android.view.Gravity.CENTER),LinearLayout.LayoutParams(0,-2,1f))
                card.addView(teams)
                val footer=LinearLayout(this).apply {
                    orientation=LinearLayout.HORIZONTAL; gravity=android.view.Gravity.CENTER_VERTICAL
                    setPadding(0,10,0,0)
                }
                footer.addView(text("ABRIR ANÁLISIS DEL PARTIDO",10f,green,true))
                footer.addView(Space(this),LinearLayout.LayoutParams(0,1,1f))
                footer.addView(text("→",18f,green,true))
                card.addView(footer)
                val p=LinearLayout.LayoutParams(-1,-2); p.setMargins(0,0,0,9)
                output.addView(card,p)
                card.setOnClickListener {
                    if(sport=="football") {
                        homeName.setText(home); awayName.setText(away)
                        val homeId=item.optInt("home_id",0)
                        val awayId=item.optInt("away_id",0)
                        val fixtureId=item.optLong("id",0L)
                        if(homeId>0 && awayId>0) loadFootballTeamForm(home,away,homeId,awayId,fixtureId)
                        else { homeGoals.setText("1.6"); awayGoals.setText("1.1"); corners.setText("9.0"); cards.setText("4.0"); status.text="PARTIDO DE DEMOSTRACIÓN · Se abrirá un análisis ilustrativo, sin conexión API."; analyzeManual() }
                    } else {
                        homeName.setText(home); awayName.setText(away)
                        status.text="Partido seleccionado: $home - $away. Ajusta los puntos esperados y pulsa ANALIZAR BALONCESTO."
                        analyzeBasketball()
                    }
                }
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
        val recent=ArrayList<JSONObject>()
        for(i in 0 until rows.length()) {
            val row=rows.optJSONObject(i) ?: continue
            if(!row.optString("status","").equals("FT",true)) continue
            if(row.optInt("home_id",-1)!=teamId && row.optInt("away_id",-1)!=teamId) continue
            if(row.optLong("id",0L)>0L) recent.add(row)
            if(recent.size>=5) break
        }
        if(recent.isEmpty()) return HistoricalTeamStats("Estadísticas históricas: sin partidos recientes identificables.\\n",null,null,null)
        val fields=listOf("shots" to "tiros","shots_on_target" to "tiros a puerta","fouls" to "faltas","yellow_cards" to "amarillas","corners" to "córners")
        val totals=fields.associate { it.first to 0.0 }.toMutableMap()
        val counts=fields.associate { it.first to 0 }.toMutableMap()
        var used=0
        recent.forEach { fixture ->
            try {
                val id=fixture.optLong("id",0L)
                val response=cachedHistoricalRequest("/fixtures/$id/stats",key)
                if(!response.optBoolean("available",false)) return@forEach
                val data=response.optJSONObject("data") ?: return@forEach
                val side=if(fixture.optInt("home_id",-1)==teamId) "home" else "away"
                val teamStats=data.optJSONObject(side) ?: return@forEach
                var any=false
                fields.forEach { (field,_) ->
                    val value=teamStats.optDouble(field,Double.NaN)
                    if(value.isFinite()) {
                        totals[field]=(totals[field] ?: 0.0)+value
                        counts[field]=(counts[field] ?: 0)+1
                        any=true
                    }
                }
                if(any) used++
            } catch(_:Exception) { }
        }
        if(used==0) return HistoricalTeamStats("Estadísticas históricas detalladas: no disponibles en los últimos partidos consultados.\\n",null,null,null)
        val summary=fields.mapNotNull { (field,label) ->
            val n=counts[field] ?: 0
            if(n==0) null else "$label ${"%.1f".format(Locale.US,(totals[field] ?: 0.0)/n)}"
        }.joinToString(" · ")
        val shots=if((counts["shots"] ?: 0)>0) (totals["shots"] ?: 0.0)/(counts["shots"] ?: 1) else null
        val shotsOnTarget=if((counts["shots_on_target"] ?: 0)>0) (totals["shots_on_target"] ?: 0.0)/(counts["shots_on_target"] ?: 1) else null
        val yellowCards=if((counts["yellow_cards"] ?: 0)>0) (totals["yellow_cards"] ?: 0.0)/(counts["yellow_cards"] ?: 1) else null
        val corners=if((counts["corners"] ?: 0)>0) (totals["corners"] ?: 0.0)/(counts["corners"] ?: 1) else null
        val fouls=if((counts["fouls"] ?: 0)>0) (totals["fouls"] ?: 0.0)/(counts["fouls"] ?: 1) else null
        return HistoricalTeamStats("Media por partido en $used de hasta 5 encuentros recientes (API): $summary\\n",shots,shotsOnTarget,yellowCards,corners,fouls)
    }

    private fun loadFootballTeamForm(home:String, away:String, homeId:Int, awayId:Int, fixtureId:Long) {
        historicalExpectedShots = null
        historicalExpectedShotsOnTarget = null
        historicalExpectedYellowCards = null
        historicalHomeShots = null
        historicalAwayShots = null
        historicalHomeShotsOnTarget = null
        historicalAwayShotsOnTarget = null
        historicalHomeCorners = null
        historicalAwayCorners = null
        historicalHomeFouls = null
        historicalAwayFouls = null
        historicalHomeYellowCards = null
        historicalAwayYellowCards = null
        val key=apiKey.text.toString().trim()
        status.text="Descargando últimos resultados y estadísticas de $home y $away..."
        network.execute {
            try {
                val homeJson=cachedHistoricalRequest("/teams/$homeId",key)
                val awayJson=cachedHistoricalRequest("/teams/$awayId",key)
                val homeRows=homeJson.optJSONArray("matches") ?: homeJson.optJSONArray("results") ?: JSONArray()
                val awayRows=awayJson.optJSONArray("matches") ?: awayJson.optJSONArray("results") ?: JSONArray()
                val homeForm=teamForm(homeRows,homeId)
                val awayForm=teamForm(awayRows,awayId)
                val homeHistoricalStats=historicalTeamStats(homeRows,homeId,key)
                val awayHistoricalStats=historicalTeamStats(awayRows,awayId,key)
                var h2hRows=JSONArray()
                try {
                    val h2hJson=cachedHistoricalRequest("/fixtures/h2h/$homeId/$awayId",key)
                    h2hRows=h2hJson.optJSONArray("data")
                        ?: h2hJson.optJSONObject("data")?.optJSONArray("matches")
                        ?: h2hJson.optJSONArray("matches") ?: JSONArray()
                } catch(_:Exception) { }
                val h2hForm=teamForm(h2hRows,homeId)
                var matchStats:JSONObject?=null
                var lineups:JSONObject?=null
                var matchEvents:JSONArray?=null
                if(fixtureId>0) {
                    try {
                        val statsJson=request("/fixtures/$fixtureId/stats",key)
                        if(statsJson.optBoolean("available",false)) matchStats=statsJson.optJSONObject("data")
                    } catch(_:Exception) { }
                    // Fetch fresh: pre-match lineups can change close to kickoff.
                    try {
                        val lineupJson=request("/fixtures/$fixtureId/lineups",key)
                        if(lineupJson.optBoolean("available",false)) lineups=lineupJson.optJSONObject("data")
                    } catch(_:Exception) { }
                    // Events are fetched fresh so goals, cards and substitutions are current.
                    try {
                        val eventsJson=request("/fixtures/$fixtureId/events",key)
                        if(eventsJson.optBoolean("available",false)) {
                            val eventData=eventsJson.optJSONObject("data")
                            matchEvents=eventsJson.optJSONArray("data")
                                ?: eventData?.optJSONArray("events")
                                ?: eventData?.optJSONArray("items")
                        }
                    } catch(_:Exception) { }
                }
                runOnUiThread {
                    if(homeForm.matches==0 || awayForm.matches==0) {
                        status.text="La API no devolvió suficientes resultados recientes. No se inventarán medias; puedes completar el análisis manual."
                        return@runOnUiThread
                    }
                    // Proyección prepartido: prioriza el rendimiento reciente en casa/fuera.
                    // Si no hay muestra específica, utiliza la media general disponible.
                    val homeAttack = if(homeForm.homeMatches >= 2) homeForm.homeGoalsFor else homeForm.goalsFor
                    val homeDefence = if(homeForm.homeMatches >= 2) homeForm.homeGoalsAgainst else homeForm.goalsAgainst
                    val awayAttack = if(awayForm.awayMatches >= 2) awayForm.awayGoalsFor else awayForm.goalsFor
                    val awayDefence = if(awayForm.awayMatches >= 2) awayForm.awayGoalsAgainst else awayForm.goalsAgainst
                    val projectedHomeGoals = ((homeAttack + awayDefence) / 2.0).coerceIn(0.1,5.0)
                    val projectedAwayGoals = ((awayAttack + homeDefence) / 2.0).coerceIn(0.1,5.0)
                    homeGoals.setText(String.format(Locale.US,"%.2f",projectedHomeGoals))
                    awayGoals.setText(String.format(Locale.US,"%.2f",projectedAwayGoals))
                    val detail=StringBuilder()
                    detail.append("FORMA RECIENTE · DATOS DE API\\n")
                    detail.append("$home: ${homeForm.matches} partidos · forma ${homeForm.recentForm} · ${"%.2f".format(homeForm.pointsPerMatch)} puntos/partido · ${"%.2f".format(homeForm.goalsFor)} goles a favor/partido · ${"%.2f".format(homeForm.goalsAgainst)} en contra · ${homeForm.wins}V ${homeForm.draws}E ${homeForm.losses}D\\n")
                    detail.append("En casa (muestra reciente): ${homeForm.homeMatches} partidos · ${"%.2f".format(homeForm.homeGoalsFor)} GF/partido · ${"%.2f".format(homeForm.homeGoalsAgainst)} GC/partido\\n")
                    detail.append("$away: ${awayForm.matches} partidos · forma ${awayForm.recentForm} · ${"%.2f".format(awayForm.pointsPerMatch)} puntos/partido · ${"%.2f".format(awayForm.goalsFor)} goles a favor/partido · ${"%.2f".format(awayForm.goalsAgainst)} en contra · ${awayForm.wins}V ${awayForm.draws}E ${awayForm.losses}D\\n")
                    detail.append("Fuera de casa (muestra reciente): ${awayForm.awayMatches} partidos · ${"%.2f".format(awayForm.awayGoalsFor)} GF/partido · ${"%.2f".format(awayForm.awayGoalsAgainst)} GC/partido\\n")
                    detail.append(homeHistoricalStats.summary)
                    detail.append(awayHistoricalStats.summary)
                    historicalHomeShots = homeHistoricalStats.shots
                    historicalAwayShots = awayHistoricalStats.shots
                    historicalHomeShotsOnTarget = homeHistoricalStats.shotsOnTarget
                    historicalAwayShotsOnTarget = awayHistoricalStats.shotsOnTarget
                    historicalExpectedShots = if(historicalHomeShots!=null && historicalAwayShots!=null) historicalHomeShots!! + historicalAwayShots!! else null
                    historicalExpectedShotsOnTarget = if(historicalHomeShotsOnTarget!=null && historicalAwayShotsOnTarget!=null) historicalHomeShotsOnTarget!! + historicalAwayShotsOnTarget!! else null
                    historicalExpectedYellowCards = if(homeHistoricalStats.yellowCards!=null && awayHistoricalStats.yellowCards!=null) homeHistoricalStats.yellowCards + awayHistoricalStats.yellowCards else null
                    historicalHomeCorners = homeHistoricalStats.corners
                    historicalAwayCorners = awayHistoricalStats.corners
                    historicalHomeFouls = homeHistoricalStats.fouls
                    historicalAwayFouls = awayHistoricalStats.fouls
                    historicalHomeYellowCards = homeHistoricalStats.yellowCards
                    historicalAwayYellowCards = awayHistoricalStats.yellowCards
                    if(h2hForm.matches>0) detail.append("Enfrentamientos directos (desde la perspectiva del equipo local seleccionado): ${h2hForm.matches} partidos · ${"%.2f".format(h2hForm.goalsFor)} goles a favor/partido · ${"%.2f".format(h2hForm.goalsAgainst)} en contra/partido\\n")
                    else detail.append("Enfrentamientos directos: sin datos disponibles en la API.\\n")
                    val hs=matchStats?.optJSONObject("home"); val as_=matchStats?.optJSONObject("away")
                    if(hs!=null && as_!=null) {
                        detail.append("ESTADÍSTICAS OFICIALES DEL ENCUENTRO (API)\\n")
                        fun statLine(title:String, field:String, decimals:Int=0) {
                            val h=hs.optDouble(field,Double.NaN)
                            val a=as_.optDouble(field,Double.NaN)
                            if(h.isFinite() && a.isFinite()) {
                                val pattern=if(decimals>0) "%."+decimals+"f" else "%.0f"
                                detail.append(title+": "+String.format(Locale.US,pattern,h)+" - "+String.format(Locale.US,pattern,a)+"\\n")
                            }
                        }
                        statLine("Tiros totales","shots")
                        statLine("Tiros a puerta","shots_on_target")
                        statLine("Tiros fuera","shots_off_target")
                        statLine("Faltas","fouls")
                        statLine("Pases intentados","total_passes")
                        statLine("Precisión de pase (%)","pass_accuracy",1)
                        statLine("Entradas","tackles")
                        statLine("Éxito en entradas (%)","tackle_success",1)
                        statLine("Paradas","saves")
                        statLine("Tarjetas amarillas","yellow_cards")
                        detail.append("Los valores se muestran por equipo: local - visitante.\\n")
                    } else detail.append("Estadísticas detalladas de este partido no disponibles en la API.\\n")
                    if(lineups!=null) {
                        detail.append("\nALINEACIONES OFICIALES (API)\n")
                        fun appendLineup(side:String,title:String) {
                            val team=lineups?.optJSONObject(side) ?: return
                            fun names(arrayName:String):String {
                                val arr=team.optJSONArray(arrayName) ?: JSONArray()
                                val list=(0 until arr.length()).mapNotNull { idx ->
                                    val player=arr.optJSONObject(idx) ?: return@mapNotNull null
                                    val name=player.optString("name","").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                                    val position=player.optString("position","")
                                    val shirt=player.optInt("shirt",0)
                                    (if(shirt>0) "$shirt. " else "")+name+(if(position.isNotBlank()) " ($position)" else "")
                                }
                                return if(list.isEmpty()) "No disponibles" else list.joinToString(", ")
                            }
                            detail.append("$title\nTitulares: "+names("starters")+"\nSuplentes: "+names("subs")+"\n")
                        }
                        appendLineup("home",home)
                        appendLineup("away",away)
                    } else detail.append("\nAlineaciones: todavía no publicadas o no disponibles para este encuentro.\n")
                    if(matchEvents!=null && matchEvents!!.length()>0) {
                        detail.append("\nEVENTOS DEL ENCUENTRO (API)\n")
                        for(i in 0 until matchEvents!!.length()) {
                            val event=matchEvents!!.optJSONObject(i) ?: continue
                            val type=event.optString("event_type",event.optString("type","evento")).replace("_"," ")
                            val team=event.optString("team_name",event.optString("team_side",""))
                            val player=event.optString("player_name",event.optString("player",""))
                            val minute=event.optString("minute","").takeIf { it.isNotBlank() && it!="null" }
                            val extra=event.optString("extra_info","").takeIf { it.isNotBlank() && it!="null" }
                            val parts=listOfNotNull(minute?.let { "$it'" },type,player.takeIf { it.isNotBlank() },team.takeIf { it.isNotBlank() },extra)
                            detail.append(parts.joinToString(" · ")+"\n")
                        }
                    } else detail.append("\nEventos: no disponibles o todavía no registrados por la API.\n")
                    detail.append("Goles esperados: proyección propia que prioriza medias recientes como local/visitante; NO son xG oficiales. Córners y tarjetas siguen siendo datos manuales.")
                    output.removeAllViews()
                    val detailCard=TextView(this).apply { text=detail.toString(); textSize=14f; setTextColor(Color.WHITE); setPadding(16,16,16,16); background=android.graphics.drawable.GradientDrawable().apply { setColor(panel); cornerRadius=18f*resources.displayMetrics.density; setStroke((1*resources.displayMetrics.density).toInt().coerceAtLeast(1),Color.rgb(43,61,83)) } }
                    output.addView(detailCard)
                    val analyzeButton=Button(this).apply {
                        text="GENERAR ANÁLISIS COMPLETO"; isAllCaps=false; textSize=14f
                        setTextColor(Color.rgb(8,22,25)); typeface=android.graphics.Typeface.DEFAULT_BOLD
                        background=android.graphics.drawable.GradientDrawable().apply { setColor(green); cornerRadius=16f*resources.displayMetrics.density }
                        setPadding(18,14,18,14)
                        setOnClickListener { analyzeManual() }
                    }
                    val analyzeParams=LinearLayout.LayoutParams(-1,-2); analyzeParams.setMargins(0,12,0,8)
                    output.addView(analyzeButton,analyzeParams)
                    status.text="Ficha del encuentro cargada. Ya puedes generar el análisis completo de sus mercados."
                }
            } catch(e:Exception) { runOnUiThread { status.text="No se pudo descargar la forma de los equipos: ${e.message}. Comprueba la clave API." } }
        }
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
        val recentResults=StringBuilder(); var points=0
        var homeCount=0; var homeGf=0.0; var homeGa=0.0
        var awayCount=0; var awayGf=0.0; var awayGa=0.0
        for(i in 0 until rows.length()) {
            val row=rows.optJSONObject(i) ?: continue
            if(!row.optString("status","").equals("FT",true)) continue
            val hs=row.optInt("home_score",-1); val ascore=row.optInt("away_score",-1)
            if(hs<0 || ascore<0) continue
            val isHome=row.optInt("home_id",-1)==teamId
            val isAway=row.optInt("away_id",-1)==teamId
            if(!isHome && !isAway) continue
            val scored=if(isHome) hs else ascore
            val conceded=if(isHome) ascore else hs
            count++; gf+=scored; ga+=conceded
            when {
                scored>conceded -> { wins++; points+=3; recentResults.append("V") }
                scored==conceded -> { draws++; points+=1; recentResults.append("E") }
                else -> { losses++; recentResults.append("D") }
            }
            if(isHome) { homeCount++; homeGf+=scored; homeGa+=conceded }
            if(isAway) { awayCount++; awayGf+=scored; awayGa+=conceded }
            if(count>=10) break
        }
        return TeamForm(
            count,if(count>0) gf/count else 0.0,if(count>0) ga/count else 0.0,wins,draws,losses,
            recentResults.toString(),if(count>0) points.toDouble()/count else 0.0,
            homeCount,if(homeCount>0) homeGf/homeCount else 0.0,if(homeCount>0) homeGa/homeCount else 0.0,
            awayCount,if(awayCount>0) awayGf/awayCount else 0.0,if(awayCount>0) awayGa/awayCount else 0.0
        )
    }
    // Cachea datos históricos durante seis horas para reducir consumo de la cuota API.
    private fun cachedHistoricalRequest(path:String,key:String):JSONObject {
        val prefs=getPreferences(0)
        val cacheKey="api_cache_"+key.hashCode()+"_"+path.hashCode()
        val cached=prefs.getString(cacheKey,null)
        if(cached!=null) {
            try {
                val wrapper=JSONObject(cached)
                val savedAt=wrapper.optLong("saved_at",0L)
                if(System.currentTimeMillis()-savedAt < 6*60*60*1000L) {
                    return JSONObject(wrapper.getString("body"))
                }
            } catch(_:Exception) { }
        }
        val fresh=request(path,key)
        try {
            prefs.edit().putString(cacheKey,JSONObject()
                .put("saved_at",System.currentTimeMillis())
                .put("body",fresh.toString()).toString()).apply()
        } catch(_:Exception) { }
        return fresh
    }

    private fun request(path:String,key:String):JSONObject {
        var connection:HttpURLConnection?=null
        try {
            connection=(URL("https://sportapi.ai/api"+path).openConnection() as HttpURLConnection).apply {                requestMethod="GET"; connectTimeout=20000; readTimeout=30000
                setRequestProperty("Accept","application/json")
                setRequestProperty("X-Api-Key",key)
                setRequestProperty("User-Agent","SportsAIPro-Android/5.0")
            }
            val code=connection.responseCode
            val stream=if(code in 200..299) connection.inputStream else connection.errorStream
            val body=stream?.bufferedReader()?.use{it.readText()} ?: ""
            if(code !in 200..299) {
                val detail=try { JSONObject(body).optJSONObject("error")?.optString("message") ?: body.take(180) } catch(_:Exception) { body.take(180) }
                throw Exception("HTTP "+code+" "+detail)
            }
            val json=JSONObject(body)
            if(json.has("error")) throw Exception(json.optJSONObject("error")?.optString("message","Error del proveedor"))
            return json
        } finally { connection?.disconnect() }
    }

    override fun onDestroy() { network.shutdownNow(); super.onDestroy() }
}