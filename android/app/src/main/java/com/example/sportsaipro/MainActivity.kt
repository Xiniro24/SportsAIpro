package com.example.sportsaipro

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.text.method.LinkMovementMethod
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
 private lateinit var liveResult:TextView
 private val network=Executors.newSingleThreadExecutor()
 private val handler=Handler(Looper.getMainLooper())
 private var log=""
 private var autoRefresh=true
 private val refreshTask=object:Runnable {
  override fun run() {
   if(autoRefresh && ::liveResult.isInitialized) {
    loadLive()
    handler.postDelayed(this,60_000L)
   }
  }
 }

 override fun onCreate(savedInstanceState:Bundle?) {
  super.onCreate(savedInstanceState)
  log=getPreferences(0).getString("history","")?: ""
  screen()
  loadLive()
  handler.postDelayed(refreshTask,60_000L)
 }

 private fun screen() {
  val scroll=ScrollView(this)
  val page=LinearLayout(this).apply { orientation=1; setPadding(22,24,22,28); setBackgroundColor(bg) }
  scroll.addView(page)
  fun label(s:String,size:Float=15f,color:Int=Color.WHITE):TextView=TextView(this).apply { text=s; textSize=size; setTextColor(color); setPadding(0,9,0,9) }
  fun field(h:String,v:String):EditText=EditText(this).apply { hint=h; setText(v); textSize=16f; setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY); setSingleLine(true); setPadding(14,8,14,8); setBackgroundColor(panel) }
  fun heading(s:String) { page.addView(label(s,19f,green)) }
  page.addView(label("SPORTS AI PRO",28f,green))
  page.addView(label("ANALIZADOR ESTADÍSTICO · CONTROL DE RIESGO",12f,Color.LTGRAY))
  page.addView(label("Versión 3.1 · datos deportivos en directo sin clave API.",13f,Color.YELLOW))
  heading("EN DIRECTO · BOT DE SEGUIMIENTO")
  page.addView(label("Partidos reales de fútbol mediante SportScore. Escaneo manual y actualización automática cada 60 segundos.",12f,Color.LTGRAY))
  page.addView(Button(this).apply { text="ESCANEAR PARTIDOS EN DIRECTO"; setOnClickListener { loadLive() } })
  liveResult=label("Conectando con SportScore...",13f,Color.WHITE)
  liveResult.setPadding(16,16,16,16); liveResult.setBackgroundColor(panel); page.addView(liveResult)
  val attribution=label("Powered by SportScore · https://sportscore.com/",12f,green)
  attribution.setOnClickListener { startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://sportscore.com/"))) }
  page.addView(attribution)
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
  if(!::liveResult.isInitialized) return
  liveResult.text="Consultando partidos en directo..."
  network.execute {
   var conn:HttpURLConnection?=null
   try {
    val url=URL("https://sportscore.com/api/widget/matches/?sport=football&limit=50&src=sportsaipro")
    conn=(url.openConnection() as HttpURLConnection).apply {
     requestMethod="GET"; connectTimeout=15000; readTimeout=15000
     setRequestProperty("Accept","application/json")
     setRequestProperty("User-Agent","SportsAIPro-Android/3.1")
    }
    val code=conn.responseCode
    val stream=if(code in 200..299) conn.inputStream else conn.errorStream
    val body=stream?.bufferedReader()?.use { it.readText() } ?: ""
    if(code !in 200..299) throw Exception("SportScore respondió HTTP $code.")
    val root=JSONObject(body)
    val arr=root.optJSONArray("matches") ?: org.json.JSONArray()
    val out=StringBuilder("PARTIDOS EN DIRECTO Y RECIENTES: "+arr.length()+"\n\n")
    for(i in 0 until arr.length()) {
     val item=arr.optJSONObject(i) ?: continue
     val home=item.optString("home","Local").takeUnless { it=="null" || it.isBlank() } ?: "Local"
     val away=item.optString("away","Visitante").takeUnless { it=="null" || it.isBlank() } ?: "Visitante"
     val homeScore=scoreText(item,"home_score")
     val awayScore=scoreText(item,"away_score")
     val competition=item.optString("competition","Fútbol").takeUnless { it=="null" || it.isBlank() } ?: "Fútbol"
     val status=readStatus(item)
     out.append(competition+"\n")
     out.append(home+" "+homeScore+" - "+awayScore+" "+away+"\n")
     out.append("Estado: "+status+"\n")
     out.append("--------------------\n")
    }
    if(arr.length()==0) out.append("La API no devuelve partidos ahora mismo. Prueba de nuevo en un minuto.")
    runOnUiThread { if(::liveResult.isInitialized) liveResult.text=out.toString() }
   } catch(e:Exception) {
    runOnUiThread { if(::liveResult.isInitialized) liveResult.text="No se pudo consultar SportScore: "+(e.message ?: "error de conexión") }
   } finally { conn?.disconnect() }
  }
 }

 private fun scoreText(item:JSONObject,key:String):String {
  if(item.isNull(key)) return "-"
  val value=item.optString(key,"-")
  return if(value=="null" || value.isBlank()) "-" else value
 }

 private fun readStatus(item:JSONObject):String {
  val raw=item.opt("status")
  return when(raw) {
   is JSONObject -> raw.optString("description",raw.optString("short","En juego"))
   null, JSONObject.NULL -> "Estado no disponible"
   else -> raw.toString()
  }
 }

 override fun onDestroy() {
  autoRefresh=false
  handler.removeCallbacks(refreshTask)
  network.shutdownNow()
  super.onDestroy()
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
