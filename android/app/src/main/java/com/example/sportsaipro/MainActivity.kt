package com.example.sportsaipro

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
  page.addView(label("Versión 3.2 · análisis automático de marcadores en directo.",13f,Color.YELLOW))
  heading("EN DIRECTO · BOT DE SEGUIMIENTO")
  page.addView(label("Partidos reales de fútbol mediante SportScore. Escaneo manual y actualización automática cada 60 segundos.",12f,Color.LTGRAY))
  page.addView(label("El análisis automático usa el marcador recibido: detecta mercados ya cumplidos y ventaja actual. No inventa estadísticas ni probabilidades que la fuente no facilite.",12f,Color.YELLOW))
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
  page.addView(label("Introduce tu estimación de goles por equipo (0,1 a 5). El modelo Poisson calcula probabilidades orientativas.",12f,Color.LTGRAY))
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
  page.addView(label("Las probabilidades son estimaciones matemáticas basadas únicamente en los xG introducidos; no son predicciones verificadas. El marcador en directo no basta para calcular probabilidades fiables de 1X2, córners o tarjetas. No se ejecutan apuestas automáticamente. No garantiza resultados ni constituye asesoramiento financiero. Solo mayores de 18 años.",12f,Color.YELLOW))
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
     setRequestProperty("User-Agent","SportsAIPro-Android/3.2")
    }
    val code=conn.responseCode
    val stream=if(code in 200..299) conn.inputStream else conn.errorStream
    val body=stream?.bufferedReader()?.use { it.readText() } ?: ""
    if(code !in 200..299) throw Exception("SportScore respondió HTTP $code.")
    val root=JSONObject(body)
    val arr=root.optJSONArray("matches") ?: org.json.JSONArray()
    val out=StringBuilder("PARTIDOS EN DIRECTO Y RECIENTES: "+arr.length()+"\n")
    var alerts=0
    for(i in 0 until arr.length()) {
     val item=arr.optJSONObject(i) ?: continue
     val home=item.optString("home","Local").takeUnless { it=="null" || it.isBlank() } ?: "Local"
     val away=item.optString("away","Visitante").takeUnless { it=="null" || it.isBlank() } ?: "Visitante"
     val hs=scoreText(item,"home_score")
     val ascore=scoreText(item,"away_score")
     val homeGoals=hs.toIntOrNull()
     val awayGoals=ascore.toIntOrNull()
     val competition=item.optString("competition","Fútbol").takeUnless { it=="null" || it.isBlank() } ?: "Fútbol"
     val status=readStatus(item)
     out.append("\n"+competition+"\n")
     out.append(home+" "+hs+" - "+ascore+" "+away+"\n")
     out.append("Estado: "+status+"\n")
     if(homeGoals!=null && awayGoals!=null) {
      val total=homeGoals+awayGoals
      val insights=ArrayList<String>()
      if(total>=3) insights.add("✓ Más de 2,5 goles: mercado ya cumplido")
      if(homeGoals>0 && awayGoals>0) insights.add("✓ Ambos marcan: mercado ya cumplido")
      if(homeGoals>awayGoals) insights.add("Marcador actual: ventaja de "+home)
      else if(awayGoals>homeGoals) insights.add("Marcador actual: ventaja de "+away)
      else insights.add("Marcador actual: empate")
      if(total>=3 || (homeGoals>0 && awayGoals>0)) alerts++
      out.append("ANÁLISIS AUTOMÁTICO\n")
      for(insight in insights) out.append(insight+"\n")
      out.append("1X2 futuro: no calculable solo con el marcador.\n")
     } else {
      out.append("ANÁLISIS: marcador no disponible; esperando datos válidos.\n")
     }
     out.append("Córners/tarjetas: sin estadísticas verificadas en este feed.\n")
     out.append("Riesgo de apuesta: no evaluable con los datos recibidos.\n")
     out.append("--------------------\n")
    }
    // Enriquecer solo los primeros cinco encuentros en directo para respetar el límite gratuito.
    val liveItems=(0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
     .filter { readStatus(it).lowercase().let { s -> s.contains("live") || s.contains("in progress") || s.contains("in_progress") || s.contains("1st half") || s.contains("2nd half") || s.contains("en juego") } }
     .take(5)
    if(liveItems.isNotEmpty()) {
     out.append("\n========== FICHAS DETALLADAS (máximo 5 partidos en directo) ==========\n")
     for(match in liveItems) {
      val id=match.optString("id","").takeUnless { it=="null" } ?: ""
      val home=match.optString("home","Local")
      val away=match.optString("away","Visitante")
      out.append("\n--- "+home+" vs "+away+" ---\n")
      if(id.isBlank()) {
       out.append("El proveedor no ha facilitado el ID necesario para ampliar esta ficha.\n")
      } else {
       try {
        out.append(fetchMatchDetail(id))
       } catch(e:Exception) {
        out.append("No se pudo cargar la ficha detallada: "+(e.message ?: "error")+".\n")
       }
      }
     }
    } else {
     out.append("\nNo se han identificado partidos en directo para solicitar fichas individuales.\n")
    }
    out.append("\nALERTAS DE MERCADOS YA CUMPLIDOS: "+alerts)
    if(arr.length()==0) out.append("\nLa API no devuelve partidos ahora mismo. Prueba de nuevo en un minuto.")
    runOnUiThread { if(::liveResult.isInitialized) liveResult.text=out.toString() }
   } catch(e:Exception) {
    runOnUiThread { if(::liveResult.isInitialized) liveResult.text="No se pudo consultar SportScore: "+(e.message ?: "error de conexión") }
   } finally { conn?.disconnect() }
  }
 }


 private fun fetchMatchDetail(matchId:String):String {
  var conn:HttpURLConnection?=null
  try {
   val encoded=java.net.URLEncoder.encode(matchId,"UTF-8")
   val url=URL("https://sportscore.com/api/widget/match/?sport=football&id="+encoded+"&src=sportsaipro")
   conn=(url.openConnection() as HttpURLConnection).apply {
    requestMethod="GET"; connectTimeout=12000; readTimeout=12000
    setRequestProperty("Accept","application/json")
    setRequestProperty("User-Agent","SportsAIPro-Android/3.2")
   }
   val code=conn.responseCode
   val stream=if(code in 200..299) conn.inputStream else conn.errorStream
   val body=stream?.bufferedReader()?.use { it.readText() } ?: ""
   if(code !in 200..299) return "Ficha individual no disponible (HTTP "+code+").\n"
   val json=JSONObject(body)
   val out=StringBuilder()
   appendJsonFields(json,out,0)
   if(out.isEmpty()) out.append("El proveedor no ha devuelto campos adicionales.\n")
   return out.toString()
  } finally { conn?.disconnect() }
 }

 private fun appendJsonFields(value:JSONObject,out:StringBuilder,depth:Int) {
  if(depth>5) return
  val keys=value.keys()
  while(keys.hasNext()) {
   val key=keys.next()
   val item=value.opt(key)
   when(item) {
    is JSONObject -> {
     out.append(key.replace('_',' ').uppercase()+"\n")
     appendJsonFields(item,out,depth+1)
    }
    is org.json.JSONArray -> {
     out.append(key.replace('_',' ').uppercase()+": ")
     val pieces=ArrayList<String>()
     for(i in 0 until minOf(item.length(),30)) {
      val v=item.opt(i)
      pieces.add(if(v is JSONObject) v.toString() else v.toString())
     }
     out.append(pieces.joinToString(" | ")+"\n")
    }
    null, JSONObject.NULL -> { }
    else -> out.append(key.replace('_',' ')+": "+item.toString()+"\n")
   }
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
  val h=xgLocal.text.toString().replace(',','.').toDoubleOrNull(); val a=xgAway.text.toString().replace(',','.').toDoubleOrNull()
  val o=odds.text.toString().replace(',','.').toDoubleOrNull(); val b=bankroll.text.toString().replace(',','.').toDoubleOrNull()
  if(h==null||a==null||o==null||b==null||h !in 0.1..5.0||a !in 0.1..5.0||o<=1.0||b<=0) { result.text="Datos no válidos. xG 0,1–5; cuota >1; banca >0."; return }
  var win=0.0; var draw=0.0; var lose=0.0; var over=0.0; var both=0.0
  for(i in 0..10) for(j in 0..10) { val p=poisson(h,i)*poisson(a,j); if(i>j) win+=p else if(i==j) draw+=p else lose+=p; if(i+j>=3) over+=p; if(i>0&&j>0) both+=p }
  val p=maxOf(win,draw,lose)
  val pick=if(p==win) "Victoria "+local.text else if(p==draw) "Empate" else "Victoria "+away.text
  val fair=1.0/p; val implied=100.0/o
  val edge=p*100-implied
  val risk=when { edge>=8 -> "Medio (ventaja matemática orientativa)"; edge>=0 -> "Alto (ventaja pequeña)"; else -> "Alto (sin ventaja frente a la cuota)" }
  val report=local.text.toString()+" vs "+away.text.toString()+"\n\n"+
   "Probabilidades 1X2 (Poisson):\nLocal: "+fmt(win*100)+"%\nEmpate: "+fmt(draw*100)+"%\nVisitante: "+fmt(lose*100)+"%\n\n"+
   "Más de 2,5 goles: "+fmt(over*100)+"%\nAmbos marcan: "+fmt(both*100)+"%\n\n"+
   "Selección más probable: "+pick+"\nCuota justa estimada: "+fmt(fair)+"\nProbabilidad implícita de cuota: "+fmt(implied)+"%\n"+
   "Diferencia modelo-cuota: "+fmt(edge)+" puntos\nNivel de riesgo orientativo: "+risk+"\n"+
   "Control de banca: 1% = "+fmt(b*0.01)+" €. No es una recomendación de apuesta."
  result.text=report
  log=(report+"\n--------------------\n"+log).take(4500); save(); history.text=log
 }
 private fun fmt(v:Double)=String.format(java.util.Locale.US,"%.1f",v)
 private fun save() { getPreferences(0).edit().putString("history",log).apply() }
}
