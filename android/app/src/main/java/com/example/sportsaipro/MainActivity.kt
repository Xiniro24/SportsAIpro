package com.example.sportsaipro

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.widget.*
import kotlin.math.exp
import kotlin.math.pow
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : Activity() {
 private val bg=Color.rgb(10,17,31)
 private val panel=Color.rgb(24,35,54)
 private val green=Color.rgb(61,220,151)
 private lateinit var local:EditText
 private lateinit var away:EditText
 private lateinit var xgLocal:EditText
 private lateinit var xgAway:EditText
 private lateinit var odds:EditText
 private lateinit var bankroll:EditText
 private lateinit var result:TextView
 private lateinit var history:TextView
 private lateinit var apiKey:EditText
 private lateinit var liveResult:TextView
 private val network=Executors.newSingleThreadExecutor()
 private var log=""
 override fun onCreate(savedInstanceState:Bundle?) { super.onCreate(savedInstanceState); log=getPreferences(0).getString("history","")?: ""; screen() }
 private fun screen() {
  val scroll=ScrollView(this)
  val page=LinearLayout(this).apply { orientation=1; setPadding(22,24,22,28); setBackgroundColor(bg) }
  scroll.addView(page)
  fun label(s:String,size:Float=15f,color:Int=Color.WHITE):TextView=TextView(this).apply { text=s; textSize=size; setTextColor(color); setPadding(0,9,0,9) }
  fun field(h:String,v:String):EditText=EditText(this).apply { hint=h; setText(v); textSize=16f; setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY); setSingleLine(true); setPadding(14,8,14,8); setBackgroundColor(panel) }
  fun heading(s:String) { page.addView(label(s,19f,green)) }
  page.addView(label("SPORTS AI PRO",28f,green))
  page.addView(label("ANALIZADOR ESTADÍSTICO · CONTROL DE RIESGO",12f,Color.LTGRAY))
  page.addView(label("Versión 2.0 · análisis manual. No conecta con datos en directo ni realiza apuestas.",13f,Color.YELLOW))
  heading("EN DIRECTO · BOT DE SEGUIMIENTO")
  page.addView(label("Introduce una clave de API-Football para consultar partidos reales. La clave solo se mantiene en memoria mientras la app está abierta.",12f,Color.LTGRAY))
  apiKey=field("API key de API-Football","")
  apiKey.inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
  page.addView(apiKey)
  page.addView(Button(this).apply { text="ESCANEAR PARTIDOS EN DIRECTO"; setOnClickListener { loadLive() } })
  liveResult=label("Sin conexión. Introduce tu API key y pulsa ESCANEAR.",13f,Color.WHITE)
  liveResult.setPadding(16,16,16,16); liveResult.setBackgroundColor(panel); page.addView(liveResult)
  heading("1. Partido")
  local=field("Equipo local","Equipo local"); away=field("Equipo visitante","Equipo visitante")
  page.addView(local); page.addView(away)
  heading("2. Goles esperados (xG estimado)")
  page.addView(label("Introduce tu estimación de goles por equipo (0,1 a 5).",12f,Color.LTGRAY))
  xgLocal=field("xG local","1.45"); xgAway=field("xG visitante","1.10")
  page.addView(xgLocal); page.addView(xgAway)
  heading("3. Cuota y banca")
  odds=field("Cuota decimal","1.85"); bankroll=field("Banca (€)","100")
  page.addView(odds); page.addView(bankroll)
  page.addView(Button(this).apply { text="CALCULAR ANÁLISIS"; setOnClickListener { analyze() } })
  heading("4. Resultado del modelo")
  result=label("Introduce los datos y pulsa CALCULAR ANÁLISIS.")
  result.setPadding(16,16,16,16); result.setBackgroundColor(panel); page.addView(result)
  heading("5. Historial")
  page.addView(Button(this).apply { text="BORRAR HISTORIAL"; setOnClickListener { log=""; save(); history.text="Sin análisis guardados." } })
  history=label(log.ifBlank { "Sin análisis guardados." },13f,Color.LTGRAY); page.addView(history)
  page.addView(label("Las probabilidades son estimaciones matemáticas basadas únicamente en los xG introducidos. No están verificadas y no garantizan resultados. No es asesoramiento ni recomendación de apuesta. Solo mayores de 18 años.",12f,Color.YELLOW))
  setContentView(scroll)
 }
 private fun loadLive() {
  val key=apiKey.text.toString().trim()
  if(key.isBlank()) { liveResult.text="Falta la API key. Regístrate en dashboard.api-football.com y copia tu clave."; return }
  liveResult.text="Consultando partidos en directo..."
  network.execute {
   try {
    val url=URL("https://v3.football.api-sports.io/fixtures?live=all&timezone=Europe%2FMadrid")
    val conn=(url.openConnection() as HttpURLConnection).apply { requestMethod="GET"; connectTimeout=15000; readTimeout=15000; setRequestProperty("x-apisports-key",key) }
    val code=conn.responseCode
    val stream=if(code in 200..299) conn.inputStream else conn.errorStream
    val body=stream.bufferedReader().use { it.readText() }; conn.disconnect()
    if(code !in 200..299) throw Exception("Error HTTP $code. Comprueba la clave y el límite de tu plan.")
    val root=JSONObject(body)
    val arr=root.optJSONArray("response") ?: org.json.JSONArray()
    val out=StringBuilder("PARTIDOS EN DIRECTO: "+arr.length()+"\n\n")
    for(i in 0 until arr.length()) {
     val item=arr.getJSONObject(i); val fixture=item.optJSONObject("fixture") ?: JSONObject()
     val teams=item.optJSONObject("teams") ?: JSONObject(); val goals=item.optJSONObject("goals") ?: JSONObject()
     val league=item.optJSONObject("league") ?: JSONObject(); val status=fixture.optJSONObject("status") ?: JSONObject()
     val home=teams.optJSONObject("home")?.optString("name","Local") ?: "Local"
     val away=teams.optJSONObject("away")?.optString("name","Visitante") ?: "Visitante"
     val gh=if(goals.isNull("home")) "-" else goals.optString("home")
     val ga=if(goals.isNull("away")) "-" else goals.optString("away")
     out.append(league.optString("name","Competición")+"\n")
     out.append(home+" "+gh+" - "+ga+" "+away+"\n")
     out.append("Minuto: "+(status.optString("elapsed","?"))+" · "+status.optString("short","")+"\n")
     out.append("--------------------\n")
    }
    if(arr.length()==0) out.append("No hay partidos en directo en este momento.")
    runOnUiThread { liveResult.text=out.toString() }
   } catch(e:Exception) { runOnUiThread { liveResult.text="No se pudo consultar: "+(e.message ?: "error de conexión") } }
  }
 }
 private fun poisson(l:Double,k:Int):Double { var f=1.0; for(i in 2..k) f*=i; return exp(-l)*l.pow(k)/f }
 private fun analyze() {
  val h=xgLocal.text.toString().toDoubleOrNull(); val a=xgAway.text.toString().toDoubleOrNull()
  val o=odds.text.toString().toDoubleOrNull(); val b=bankroll.text.toString().toDoubleOrNull()
  if(h==null||a==null||o==null||b==null||h !in 0.1..5.0||a !in 0.1..5.0||o<=1.0||b<=0) { result.text="Datos no válidos. xG 0,1–5; cuota >1; banca >0."; return }
  var win=0.0; var draw=0.0; var lose=0.0; var over=0.0; var both=0.0
  for(i in 0..10) for(j in 0..10) { val p=poisson(h,i)*poisson(a,j); if(i>j) win+=p else if(i==j) draw+=p else lose+=p; if(i+j>=3) over+=p; if(i>0&&j>0) both+=p }
  val p=maxOf(win,draw,lose)
  val pick=if(p==win) "Victoria "+local.text else if(p==draw) "Empate" else "Victoria "+away.text
  val fair=1.0/p; val implied=100.0/o
  val report=local.text.toString()+" vs "+away.text.toString()+"\n\n"+
   "Probabilidades 1X2 (Poisson):\nLocal: "+fmt(win*100)+"%\nEmpate: "+fmt(draw*100)+"%\nVisitante: "+fmt(lose*100)+"%\n\n"+
   "Más de 2,5 goles: "+fmt(over*100)+"%\nAmbos marcan: "+fmt(both*100)+"%\n\n"+
   "Selección más probable: "+pick+"\nCuota justa estimada: "+fmt(fair)+"\nProbabilidad implícita de cuota: "+fmt(implied)+"%\n"+
   "Diferencia modelo-cuota: "+fmt(p*100-implied)+" puntos\n\nControl orientativo: 1% de banca = "+fmt(b*0.01)+" €."
  result.text=report
  log=(report+"\n--------------------\n"+log).take(4500); save(); history.text=log
 }
 private fun fmt(v:Double)=String.format(java.util.Locale.US,"%.1f",v)
 private fun save() { getPreferences(0).edit().putString("history",log).apply() }
}
