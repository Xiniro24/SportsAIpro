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
import java.util.*
import kotlin.concurrent.thread

class MainActivity : Activity() {
 private val prefs by lazy { getSharedPreferences("sportsai", MODE_PRIVATE) }
 private lateinit var page: LinearLayout
 private lateinit var keyInput: EditText
 private lateinit var dateInput: EditText
 private lateinit var status: TextView
 private val dark=Color.rgb(11,18,32)
 private val green=Color.rgb(52,211,153)
 data class Fixture(val id:Int,val homeId:Int,val awayId:Int,val league:String,val home:String,val away:String,val date:String,val state:String,val minute:String,val hs:String,val ascore:String)

 override fun onCreate(savedInstanceState:Bundle?) { super.onCreate(savedInstanceState); home() }
 private fun setup(sub:String) {
  val scroll=ScrollView(this)
  page=LinearLayout(this).apply { orientation=1; setPadding(22,18,22,28); setBackgroundColor(dark) }
  scroll.addView(page); setContentView(scroll)
  addText("SPORTSAIPRO 3.3",27f,green); addText(sub,14f,Color.LTGRAY)
 }
 private fun addText(s:String,size:Float=15f,color:Int=Color.WHITE):TextView {
  val v=TextView(this).apply { text=s; textSize=size; setTextColor(color); setPadding(0,9,0,9) }
  page.addView(v); return v
 }
 private fun field(h:String,v:String=""):EditText=EditText(this).apply { hint=h; setText(v); inputType=InputType.TYPE_CLASS_TEXT; setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY) }
 private fun button(s:String,run:()->Unit) { page.addView(Button(this).apply { text=s; setOnClickListener { run() } }) }
 private fun apiKey()=prefs.getString("api_key","") ?: ""
 private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_LONG).show()

 private fun home() {
  setup("Análisis de fútbol con datos reales")
  addText("CLAVE API SPORTAPI",18f,green)
  keyInput=field("Clave sk_live_",apiKey()); page.addView(keyInput)
  button("GUARDAR CLAVE") { prefs.edit().putString("api_key",keyInput.text.toString().trim()).apply(); toast("Clave guardada en este móvil") }
  button("OBTENER CLAVE GRATUITA") { startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://sportapi.ai/"))) }
  addText("PARTIDOS",18f,green)
  val today=SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date())
  dateInput=field("Fecha AAAA-MM-DD",today); page.addView(dateInput)
  button("CARGAR PARTIDOS DE LA FECHA") { load(dateInput.text.toString().trim(),false) }
  button("PARTIDOS EN DIRECTO") { load(today,true) }
  status=addText("La app solo muestra datos recibidos de SportAPI. No inventa equipos, resultados ni estadísticas.",14f,Color.LTGRAY)
  addText("La versión 3.3 no realiza apuestas ni presenta probabilidades como predicciones verificadas.",12f,Color.YELLOW)
 }

 private fun request(path:String):JSONObject {
  val c=URL("https://sportapi.ai/api"+path).openConnection() as HttpURLConnection
  c.requestMethod="GET"; c.connectTimeout=15000; c.readTimeout=20000
  c.setRequestProperty("X-Api-Key",apiKey()); c.setRequestProperty("Accept","application/json")
  try {
   val code=c.responseCode
   val body=(if(code in 200..299)c.inputStream else c.errorStream).bufferedReader().use { it.readText() }
   if(code !in 200..299) {
    val msg=try { JSONObject(body).optString("error","HTTP "+code) } catch(e:Exception) { "HTTP "+code }
    throw Exception(msg)
   }
   val obj=JSONObject(body)
   if(!obj.optBoolean("success",true)) throw Exception(obj.optString("error","Error de SportAPI"))
   return obj
  } finally { c.disconnect() }
 }

 private fun load(date:String,live:Boolean) {
  if(apiKey().isBlank()) { toast("Guarda primero tu clave API."); return }
  if(!date.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) { toast("Fecha no válida."); return }
  status.text="Consultando partidos reales…"
  thread {
   try {
    val arr=request("/fixtures/date/"+date).optJSONArray("data") ?: JSONArray()
    val list=ArrayList<Fixture>()
    for(i in 0 until arr.length()) {
     val o=arr.optJSONObject(i) ?: continue
     val state=o.optString("status","")
     if(live && !state.equals("LIVE",true)) continue
     list.add(Fixture(o.optInt("id"),o.optInt("home_id"),o.optInt("away_id"),o.optString("league_name","Competición"),o.optString("home_team","Local"),o.optString("away_team","Visitante"),o.optString("datetime",date),state,o.optString("minute",""),if(o.isNull("home_score")) "-" else o.optString("home_score"),if(o.isNull("away_score")) "-" else o.optString("away_score")))
    }
    runOnUiThread {
     status.text=list.size.toString()+" partidos encontrados."
     list.forEach { f -> button(f.league+"\n"+f.home+" "+f.hs+"-"+f.ascore+" "+f.away+"\n"+f.state+" "+f.minute) { match(f) } }
    }
   } catch(e:Exception) { runOnUiThread { status.text="Error consultando SportAPI: "+e.message } }
  }
 }

 private fun match(f:Fixture) {
  setup(f.home+" vs "+f.away)
  addText(f.league+" · "+f.date+"\n"+f.state+" "+f.minute+" · Marcador "+f.hs+"-"+f.ascore,16f,green)
  val result=addText("Consultando estadísticas reales…",14f,Color.LTGRAY)
  button("VOLVER A PARTIDOS") { home() }
  thread {
   try {
    val stats=request("/fixtures/"+f.id+"/stats")
    val b=StringBuilder("ESTADÍSTICAS DEL PARTIDO\n")
    val d=stats.optJSONObject("data"); val h=d?.optJSONObject("home"); val a=d?.optJSONObject("away")
    if(stats.optBoolean("available") && h!=null && a!=null) {
     val fields=listOf("shots" to "Tiros","shots_on_target" to "Tiros a puerta","shots_off_target" to "Tiros fuera","fouls" to "Faltas","total_passes" to "Pases","pass_accuracy" to "Precisión de pase (%)","tackles" to "Entradas","saves" to "Paradas","yellow_cards" to "Tarjetas amarillas")
     fields.forEach { b.append(it.second+": "+h.optString(it.first,"—")+" - "+a.optString(it.first,"—")+"\n") }
    } else b.append("Las estadísticas detalladas aún no están disponibles.\n")

    val homeTeam=request("/teams/"+f.homeId)
    val awayTeam=request("/teams/"+f.awayId)
    val homeMatches=homeTeam.optJSONArray("matches") ?: JSONArray()
    val awayMatches=awayTeam.optJSONArray("matches") ?: JSONArray()
    b.append("\nFORMA RECIENTE (hasta 10 partidos finalizados)\n")
    b.append(f.home+": "+form(homeMatches,f.homeId)+"\n")
    b.append(f.away+": "+form(awayMatches,f.awayId)+"\n")

    val h2h=request("/fixtures/h2h/"+f.homeId+"/"+f.awayId).optJSONArray("data") ?: JSONArray()
    b.append("\nENFRENTAMIENTOS DIRECTOS\n")
    if(h2h.length()==0) b.append("Sin historial disponible.\n")
    for(i in 0 until minOf(5,h2h.length())) {
     val m=h2h.optJSONObject(i) ?: continue
     b.append(m.optString("date")+" "+m.optString("home_team")+" "+m.optString("home_score")+"-"+m.optString("away_score")+" "+m.optString("away_team")+"\n")
    }

    val events=request("/fixtures/"+f.id+"/events").optJSONArray("data") ?: JSONArray()
    b.append("\nEVENTOS REGISTRADOS: "+events.length()+"\n")
    for(i in 0 until minOf(12,events.length())) {
     val e=events.optJSONObject(i) ?: continue
     b.append(e.optString("minute")+" "+e.optString("event_type")+" "+e.optString("player_name")+"\n")
    }

    val lineups=request("/fixtures/"+f.id+"/lineups")
    b.append("\nALINEACIONES: ")
    b.append(if(lineups.optBoolean("available")) "disponibles en la API." else "todavía no publicadas.")
    b.append("\n\nNo se calcula una probabilidad 1X2 ni una cuota justa sin un modelo validado y datos suficientes.")
    runOnUiThread { result.text=b.toString() }
   } catch(e:Exception) { runOnUiThread { result.text="Análisis incompleto: "+e.message+". Comprueba la clave y la disponibilidad de datos." } }
  }
 }

 private fun form(matches:JSONArray,teamId:Int):String {
  var wins=0; var draws=0; var losses=0; var n=0
  for(i in 0 until matches.length()) {
   val m=matches.optJSONObject(i) ?: continue
   if(m.optString("status") !in listOf("FT","AET","PENS")) continue
   val r=m.optInt("result",99); if(r !in -1..1) continue
   val isHome=m.optInt("home_id")==teamId
   if((r==1 && isHome)||(r==-1 && !isHome)) wins++
   else if(r==0) draws++ else losses++
   n++; if(n>=10) break
  }
  if(n==0) return "sin resultados recientes disponibles"
  return "V"+wins+" E"+draws+" D"+losses+" · "+String.format(Locale.US,"%.2f",(wins*3+draws).toDouble()/n)+" puntos/partido · "+n+" partidos"
 }
}
