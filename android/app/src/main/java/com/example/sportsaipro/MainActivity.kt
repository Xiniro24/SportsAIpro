package com.example.sportsaipro

import android.app.Activity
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
    private lateinit var output: LinearLayout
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
        matchDate=field("Fecha YYYY-MM-DD",today()); page.addView(matchDate)
        button("CARGAR PARTIDOS DE LA FECHA") { loadMatches(false) }
        button("PARTIDOS EN DIRECTO") { loadMatches(true) }
        page.addView(label("Los partidos en directo requieren API y conexión. El modo manual no inventa marcadores ni estadísticas oficiales. Las probabilidades no garantizan resultados.",12f,Color.YELLOW))
        setContentView(scroll)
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
            val h=homeName.text.toString().trim().ifEmpty{"Local"}
            val a=awayName.text.toString().trim().ifEmpty{"Visitante"}
            val lh=parse(homeGoals,0.0,5.0); val la=parse(awayGoals,0.0,5.0)
            val c=parse(corners,0.0,20.0); val t=parse(cards,0.0,12.0)
            val ph=poisson(lh); val pa=poisson(la)
            var win=0.0; var draw=0.0; var lose=0.0; var o15=0.0; var o25=0.0; var o35=0.0; var btts=0.0
            for(i in ph.indices) for(j in pa.indices) {
                val p=ph[i]*pa[j]
                if(i>j) win+=p else if(i==j) draw+=p else lose+=p
                if(i+j>=2) o15+=p
                if(i+j>=3) o25+=p
                if(i+j>=4) o35+=p
                if(i>0 && j>0) btts+=p
            }
            val report = h+" vs "+a+"\n\nRESULTADO 1X2\nVictoria local: "+pct(win)+"\nEmpate: "+pct(draw)+"\nVictoria visitante: "+pct(lose)+
                "\n\nGOLES\nMás de 1.5: "+pct(o15)+"\nMás de 2.5: "+pct(o25)+"\nMás de 3.5: "+pct(o35)+"\nAmbos marcan: "+pct(btts)+
                "\n\nCÓRNERS (media esperada "+String.format(Locale.US,"%.1f",c)+")\nMás de 7.5: "+pct(over(c,8))+"\nMás de 8.5: "+pct(over(c,9))+"\nMás de 9.5: "+pct(over(c,10))+"\nMás de 10.5: "+pct(over(c,11))+
                "\n\nTARJETAS (media esperada "+String.format(Locale.US,"%.1f",t)+")\nMás de 2.5: "+pct(over(t,3))+"\nMás de 3.5: "+pct(over(t,4))+"\nMás de 4.5: "+pct(over(t,5))+
                "\n\nModelo Poisson sobre valores introducidos manualmente. No son datos observados ni probabilidades calibradas con una base histórica."
            output.removeAllViews()
            output.addView(TextView(this).apply { text=report; textSize=15f; setTextColor(Color.WHITE); setPadding(14,14,14,14); setBackgroundColor(panel) })
            status.text="Análisis manual completado. Revisa las limitaciones del modelo."
        } catch (_:Exception) { status.text="Revisa los valores: goles 0–5, córners 0–20 y tarjetas 0–12." }
    }

    private fun loadMatches(liveOnly:Boolean) {
        val key=apiKey.text.toString().trim(); val date=matchDate.text.toString().trim()
        if(!key.startsWith("sk_live_")) { status.text="Modo manual disponible. Para cargar partidos externos necesitas una clave SportAPI."; return }
        if(!date.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) { status.text="Fecha no válida. Usa YYYY-MM-DD."; return }
        getPreferences(0).edit().putString("sportapi_key",key).apply()
        status.text="Conectando con SportAPI..."
        network.execute {
            try {
                val json=request("/fixtures/date/"+date,key); val data=json.optJSONArray("data") ?: JSONArray()
                val matches=ArrayList<JSONObject>()
                for(i in 0 until data.length()) { val item=data.optJSONObject(i) ?: continue; if(!liveOnly || item.optString("status").equals("LIVE",true)) matches.add(item) }
                runOnUiThread {
                    status.text="Conexión correcta · "+matches.size+" partidos"
                    output.removeAllViews()
                    if(matches.isEmpty()) output.addView(TextView(this).apply { text=if(liveOnly) "No hay partidos marcados como LIVE." else "No hay partidos para esta fecha."; setTextColor(Color.WHITE) })
                    matches.forEach { item ->
                        val card=TextView(this).apply {
                            text=item.optString("league_name","Competición")+"\n"+item.optString("home_team","Local")+" "+item.optString("home_score","-")+" - "+item.optString("away_score","-")+" "+item.optString("away_team","Visitante")+"\nEstado: "+item.optString("status","No disponible")
                            textSize=16f; setTextColor(Color.WHITE); setPadding(14,14,14,14); setBackgroundColor(panel)
                        }
                        val p=LinearLayout.LayoutParams(-1,-2); p.setMargins(0,0,0,10); card.layoutParams=p
                        card.isClickable = true
                        card.setOnClickListener {
                            homeName.setText(item.optString("home_team","Local"))
                            awayName.setText(item.optString("away_team","Visitante"))
                            // Expected-goal inputs remain editable: without team statistics the app must not pretend
                            // that generic defaults are match-specific data.
                            status.text = "Partido seleccionado. Ajusta las medias esperadas con datos del encuentro y consulta sus mercados."
                            analyzeManual()
                        }
                        output.addView(card)
                    }
                }
            } catch(e:Exception) { runOnUiThread { status.text="Error SportAPI: "+(e.message ?: "conexión fallida") } }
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
