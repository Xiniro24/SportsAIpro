package com.example.sportsaipro

import android.app.Activity
import android.app.DatePickerDialog
import android.os.Bundle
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
    private lateinit var apiKey: EditText
    private lateinit var matchDate: EditText
    private lateinit var sportSpinner: Spinner
    private lateinit var leagueSpinner: Spinner
    private var loadedMatches: List<JSONObject> = emptyList()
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
    private lateinit var liveMinute: EditText
    private lateinit var liveHomeScore: EditText
    private lateinit var liveAwayScore: EditText
    private lateinit var liveCorners: EditText
    private lateinit var liveCards: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        learning = LearningEngine(this)
        screen()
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

        page.addView(label("SPORTSAIPRO 4.0",29f,green))
        page.addView(label("Análisis híbrido de fútbol · API opcional · modo manual",14f,Color.LTGRAY))

        heading("CALENDARIO DE PARTIDOS")
        page.addView(label("Elige el día que quieres consultar. Después podrás cargar los encuentros de esa fecha.",13f,Color.LTGRAY))
        page.addView(label("DEPORTE",14f,Color.WHITE))
        sportSpinner=Spinner(this)
        sportSpinner.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,listOf("Fútbol","Baloncesto","Hockey"))
        page.addView(sportSpinner)
        page.addView(label("LIGA / COMPETICIÓN",14f,Color.WHITE))
        leagueSpinner=Spinner(this)
        leagueSpinner.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,listOf("Todas las ligas"))
        leagueSpinner.onItemSelectedListener=object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) { }
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                if(loadedMatches.isNotEmpty()) {
                    val sport=when(sportSpinner.selectedItemPosition) { 1 -> "basketball"; 2 -> "hockey"; else -> "football" }
                    renderMatches(sport)
                }
            }
        }
        page.addView(leagueSpinner)
        matchDate=field("Fecha YYYY-MM-DD",today())
        page.addView(matchDate)
        button("ABRIR CALENDARIO Y ELEGIR FECHA") { chooseMatchDate() }
        button("CARGAR PARTIDOS DE LA FECHA") { loadMatches(false) }
        button("PARTIDOS EN DIRECTO") { loadMatches(true) }

        heading("ANÁLISIS MANUAL")
        page.addView(label("Introduce los promedios esperados. Este modo funciona sin API ni conexión a Internet.",13f,Color.LTGRAY))
        homeName=field("Equipo local","Equipo local")
        awayName=field("Equipo visitante","Equipo visitante")
        homeGoals=field("Goles esperados local (0–5)","1.5",true)
        awayGoals=field("Goles esperados visitante (0–5)","1.1",true)
        corners=field("Córners totales esperados (0–20)","9.5",true)
        cards=field("Tarjetas totales esperadas (0–12)","4.2",true)
        page.addView(homeName); page.addView(awayName); page.addView(homeGoals); page.addView(awayGoals)
        page.addView(corners); page.addView(cards)
        button("ANALIZAR PARTIDO") { analyzeManual() }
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

        heading("CONECTOR SPORTAPI (OPCIONAL)")
        page.addView(label("Sin clave, la aplicación sigue funcionando en modo manual. SportAPI solo se usa cuando guardas una clave y solicitas partidos.",13f,Color.LTGRAY))
        apiKey=field("Clave SportAPI (opcional)")
        apiKey.inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        apiKey.setText(getPreferences(0).getString("sportapi_key","") ?: "")
        page.addView(apiKey)
        button("GUARDAR CLAVE API") {
            val key=apiKey.text.toString().trim()
            if(key.isEmpty()) { getPreferences(0).edit().remove("sportapi_key").apply(); status.text="Modo manual activado. No se necesita API." }
            else if(!key.startsWith("sk_live_")) status.text="Formato de clave no reconocido. Revisa tu clave SportAPI."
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
        ).show()
    }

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
                    expectedCards = cardMean
                )
            )
            output.removeAllViews()
            output.addView(TextView(this).apply {
                text = "$home vs $away\\nMedias introducidas: xG local $homeXg · xG visitante $awayXg · córners $cornerMean · tarjetas $cardMean"
                textSize = 16f; setTextColor(green); setPadding(12, 12, 12, 12)
            })

            val matchId = today() + "|" + home.lowercase(Locale.ROOT) + "|" + away.lowercase(Locale.ROOT)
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
                        source = "Poisson manual"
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
                text = "IMPORTANTE: estimaciones Poisson calculadas exclusivamente con las medias introducidas. No proceden de estadísticas verificadas de estos equipos, no están calibradas con resultados históricos y no garantizan aciertos. Los mercados de tiros no se muestran si faltan sus medias."
                textSize = 12f; setTextColor(Color.YELLOW); setPadding(8, 14, 8, 8)
            })
            status.text = "Análisis completado · ${markets.size} mercados calculados con datos manuales."
        } catch (_: Exception) {
            status.text = "Revisa los valores: goles 0–5, córners 0–20 y tarjetas 0–12."
        }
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
                    " · Prob. media pronosticada: " + pct(item.averagePredictedProbability)
                textSize = 12f; setTextColor(Color.LTGRAY); setPadding(8, 8, 8, 8)
            })
        }
    }

    private fun loadMatches(liveOnly:Boolean) {
        val key=apiKey.text.toString().trim()
        val date=matchDate.text.toString().trim()
        if(!key.startsWith("sk_live_")) { status.text="Guarda primero tu clave SportAPI para cargar calendarios."; return }
        if(!date.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) { status.text="Fecha no válida. Usa YYYY-MM-DD."; return }
        getPreferences(0).edit().putString("sportapi_key",key).apply()
        val sport = when(sportSpinner.selectedItemPosition) { 1 -> "basketball"; 2 -> "hockey"; else -> "football" }
        val path = when(sport) {
            "basketball" -> if(liveOnly) "/basketball/games/live" else "/basketball/games/date/$date"
            "hockey" -> if(liveOnly) "/hockey/games/live" else "/hockey/games/date/$date"
            else -> if(liveOnly) "/fixtures/date/$date" else "/fixtures/date/$date"
        }
        status.text="Consultando calendario de "+sportSpinner.selectedItem.toString()+"..."
        network.execute {
            try {
                val json=request(path,key)
                val data=json.optJSONArray("data") ?: JSONArray()
                val matches=ArrayList<JSONObject>()
                for(i in 0 until data.length()) {
                    val item=data.optJSONObject(i) ?: continue
                    val live = item.optBoolean("live", false) ||
                        item.optString("status").equals("LIVE",true) ||
                        item.optString("status").matches(Regex("Q[1-4]|P[1-3]|OT|H[1-2]"))
                    if(!liveOnly || live) matches.add(item)
                }
                runOnUiThread {
                    loadedMatches=matches
                    val leagues= listOf("Todas las ligas") + matches.map { matchLeague(it,sport) }.distinct().sorted()
                    leagueSpinner.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,leagues)
                    renderMatches(sport)
                    status.text="Calendario cargado · "+matches.size+" partidos · "+sportSpinner.selectedItem
                }
            } catch(e:Exception) {
                runOnUiThread { status.text="Error SportAPI: "+(e.message ?: "conexión fallida") }
            }
        }
    }

    private fun matchLeague(item:JSONObject,sport:String):String {
        return when(sport) {
            "basketball","hockey" -> item.optJSONObject("league")?.optString("name","Competición") ?: "Competición"
            else -> item.optString("league_name","Competición")
        }
    }

    private fun renderMatches(sport:String) {
        output.removeAllViews()
        val selectedLeague=leagueSpinner.selectedItem?.toString() ?: "Todas las ligas"
        val filtered=loadedMatches.filter { selectedLeague=="Todas las ligas" || matchLeague(it,sport)==selectedLeague }
        if(filtered.isEmpty()) {
            output.addView(TextView(this).apply { text="No hay partidos para esta fecha, deporte y competición."; setTextColor(Color.WHITE); setPadding(12,12,12,12) })
            return
        }
        filtered.groupBy { matchLeague(it,sport) }.toSortedMap().forEach { (league,items) ->
            output.addView(TextView(this).apply { text=league.uppercase(Locale.getDefault())+" · "+items.size+" partidos"; textSize=17f; setTextColor(green); setPadding(8,14,8,8) })
            items.forEach { item ->
                val home: String
                val away: String
                val homeScore: String
                val awayScore: String
                val state: String
                if(sport=="football") {
                    home=item.optString("home_team","Local"); away=item.optString("away_team","Visitante")
                    homeScore=item.optString("home_score","-"); awayScore=item.optString("away_score","-")
                    state=item.optString("status","No disponible")
                } else {
                    val h=item.optJSONObject("home") ?: JSONObject()
                    val a=item.optJSONObject("away") ?: JSONObject()
                    home=h.optString("name","Local"); away=a.optString("name","Visitante")
                    homeScore=h.optString("score","-"); awayScore=a.optString("score","-")
                    state=item.optString("status","No disponible")+(if(item.optBoolean("live")) " · EN DIRECTO" else "")
                }
                val card=TextView(this).apply {
                    text="$home $homeScore - $awayScore $away\\nEstado: $state"
                    textSize=15f; setTextColor(Color.WHITE); setPadding(14,14,14,14); setBackgroundColor(panel)
                }
                val p=LinearLayout.LayoutParams(-1,-2); p.setMargins(0,0,0,8); card.layoutParams=p
                card.isClickable=true
                card.setOnClickListener {
                    if(sport=="football") {
                        homeName.setText(home); awayName.setText(away)
                        status.text="Partido seleccionado. El análisis actual de mercados es específico de fútbol y requiere estadísticas verificadas."
                        analyzeManual()
                    } else {
                        status.text="Partido seleccionado: $home vs $away. El calendario muestra el evento; el motor de mercados de esta versión todavía es de fútbol."
                    }
                }
                output.addView(card)
            }
        }
    }

    private fun request(path:String,key:String):JSONObject {
        var connection:HttpURLConnection?=null
        try {
            connection=(URL("https://sportapi.ai/api"+path).openConnection() as HttpURLConnection).apply {
                requestMethod="GET"; connectTimeout=15000; readTimeout=20000
                setRequestProperty("Accept","application/json"); setRequestProperty("X-Api-Key",key)
                setRequestProperty("User-Agent","SportsAIPro-Android/4.0")
            }
            val code=connection.responseCode
            val stream=if(code in 200..299) connection.inputStream else connection.errorStream
            val body=stream?.bufferedReader()?.use{it.readText()} ?: ""
            if(code !in 200..299) throw Exception("HTTP "+code+" "+body.take(180))
            val json=JSONObject(body)
            if(!json.optBoolean("success",true)) throw Exception(json.optString("error","Error del proveedor"))
            return json
        } finally { connection?.disconnect() }
    }

    override fun onDestroy() { network.shutdownNow(); super.onDestroy() }
}
