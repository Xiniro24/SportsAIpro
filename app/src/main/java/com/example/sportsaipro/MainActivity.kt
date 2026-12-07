package com.example.sportsaipro
import android.app.Activity
import android.app.DatePickerDialog
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors

class MainActivity : Activity() {
 private val bg=Color.rgb(10,17,31); private val panel=Color.rgb(24,35,54); private val green=Color.rgb(61,220,151)
 private val net=Executors.newSingleThreadExecutor()
 private lateinit var date:EditText; private lateinit var league:Spinner; private lateinit var status:TextView; private lateinit var output:LinearLayout
 private val leagues=mutableListOf<JSONObject>()
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);screen();loadLeagues()}
 private fun screen(){
  val scroll=ScrollView(this); val page=LinearLayout(this).apply{orientation=1;setPadding(22,24,22,28);setBackgroundColor(bg)};scroll.addView(page)
  fun label(s:String,z:Float=15f,c:Int=Color.WHITE)=TextView(this).apply{text=s;textSize=z;setTextColor(c);setPadding(0,8,0,8)}
  fun heading(s:String){page.addView(label(s,19f,green))}
  page.addView(label("SPORTSAIPRO 5.1.0",28f,green));page.addView(label("Fútbol con datos públicos · Sin clave API",14f,Color.LTGRAY))
  heading("COMPETICIÓN");league=Spinner(this);page.addView(league);heading("PARTIDOS")
  date=EditText(this).apply{setText(today());textSize=18f;setTextColor(Color.WHITE);setPadding(14,8,14,8);setBackgroundColor(panel);isFocusable=false;isClickable=true}
  val row=LinearLayout(this).apply{orientation=0;gravity=Gravity.CENTER_VERTICAL}
  row.addView(date,LinearLayout.LayoutParams(0,-2,1f));row.addView(Button(this).apply{text="CALENDARIO";setOnClickListener{pickDate()}});date.setOnClickListener{pickDate()};page.addView(row)
  page.addView(Button(this).apply{text="CARGAR PARTIDOS DE LA FECHA";setOnClickListener{loadMatches()}})
  status=label("Cargando competiciones...",13f,Color.YELLOW);status.setPadding(12,12,12,12);status.setBackgroundColor(panel);page.addView(status)
  heading("RESULTADOS Y ANÁLISIS");output=LinearLayout(this).apply{orientation=1};page.addView(output)
  page.addView(label("Fuente: OpenLigaDB. Acceso público sin registro ni clave. La cobertura depende de cada competición. Ofrece partidos, resultados, goles e historial directo cuando están disponibles; no ofrece estadísticas completas de córners, tarjetas ni cuotas. No se inventan datos.",12f,Color.YELLOW))
  setContentView(scroll)
 }
 private fun today()=SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date())
 private fun pickDate(){val d=try{SimpleDateFormat("yyyy-MM-dd",Locale.US).parse(date.text.toString())}catch(e:Exception){null};val c=Calendar.getInstance();if(d!=null)c.time=d
  DatePickerDialog(this,{_,y,m,day->date.setText(String.format(Locale.US,"%04d-%02d-%02d",y,m+1,day));status.text="Fecha seleccionada. Pulsa cargar partidos."},c.get(Calendar.YEAR),c.get(Calendar.MONTH),c.get(Calendar.DAY_OF_MONTH)).show()
 }
 private fun arr(path:String):JSONArray{var c:HttpURLConnection?=null;try{c=(URL("https://api.openligadb.de"+path).openConnection() as HttpURLConnection).apply{connectTimeout=15000;readTimeout=20000;setRequestProperty("Accept","application/json");setRequestProperty("User-Agent","SportsAIPro-Android/5.1.0")};val code=c.responseCode;val body=(if(code in 200..299)c.inputStream else c.errorStream)?.bufferedReader()?.use{it.readText()}?:"";if(code !in 200..299)throw Exception("OpenLigaDB HTTP "+code);return JSONArray(body)}finally{c?.disconnect()}}
 private fun loadLeagues(){val y=Calendar.getInstance().get(Calendar.YEAR);status.text="Buscando ligas públicas sin clave..."
  net.execute{try{var a=arr("/getavailableleagues/$y");if(a.length()==0)a=arr("/getavailableleagues/${y-1}");val list=mutableListOf<JSONObject>();for(i in 0 until a.length())a.optJSONObject(i)?.let{list.add(it)}
   runOnUiThread{leagues.clear();leagues.addAll(list);league.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,leagues.map{it.optString("leagueName","Liga")+" · "+it.optString("leagueSeason")});status.text=if(list.isEmpty())"La fuente no ha devuelto competiciones para esta temporada." else "Listo · ${list.size} competiciones sin clave API."}
  }catch(e:Exception){runOnUiThread{status.text="No se pudieron cargar las ligas: ${e.message}"}}}
 }
 private fun loadMatches(){val l=leagues.getOrNull(league.selectedItemPosition)?:run{status.text="No hay ligas disponibles.";return};val shortcut=l.optString("leagueShortcut");val season=l.optInt("leagueSeason");val day=date.text.toString()
  status.text="Consultando partidos reales...";output.removeAllViews()
  net.execute{try{val a=arr("/getmatchdata/$shortcut/$season");val found=mutableListOf<JSONObject>();for(i in 0 until a.length()){val m=a.optJSONObject(i)?:continue;if(m.optString("matchDateTime").startsWith(day))found.add(m)}
   runOnUiThread{status.text="${found.size} partidos · ${l.optString("leagueName")} · $day";if(found.isEmpty())addText("No hay partidos devueltos para esa fecha y competición. Prueba otra liga.");found.sortedBy{it.optString("matchDateTime")}.forEach{addCard(it)}}
  }catch(e:Exception){runOnUiThread{status.text="Error al cargar partidos: ${e.message}"}}}
 }
 private fun result(m:JSONObject):String{val a=m.optJSONArray("matchResults")?:JSONArray();var r:JSONObject?=null;for(i in 0 until a.length()){val x=a.optJSONObject(i)?:continue;if(x.optInt("resultTypeID")==2)r=x};if(r==null&&a.length()>0)r=a.optJSONObject(a.length()-1);return if(r==null)"- : -" else "${r.optInt("pointsTeam1")} - ${r.optInt("pointsTeam2")}"}
 private fun addText(s:String){output.addView(TextView(this).apply{text=s;textSize=15f;setTextColor(Color.WHITE);setPadding(0,12,0,12)})}
 private fun addCard(m:JSONObject){val a=m.optJSONObject("team1")?:JSONObject();val b=m.optJSONObject("team2")?:JSONObject();val n1=a.optString("teamName","Local");val n2=b.optString("teamName","Visitante");val id1=a.optInt("teamId",-1);val id2=b.optInt("teamId",-1)
  val card=LinearLayout(this).apply{orientation=1;setPadding(14,12,14,12);setBackgroundColor(panel)};card.layoutParams=LinearLayout.LayoutParams(-1,-2).apply{setMargins(0,0,0,12)}
  card.addView(TextView(this).apply{text=m.optString("leagueName");setTextColor(green)});card.addView(TextView(this).apply{text="$n1   ${result(m)}   $n2";textSize=17f;setTextColor(Color.WHITE);setPadding(0,8,0,8)});card.addView(TextView(this).apply{text=m.optString("matchDateTime");setTextColor(Color.LTGRAY)})
  card.addView(Button(this).apply{text="HISTORIAL DIRECTO";isEnabled=id1>0&&id2>0;setOnClickListener{h2h(id1,id2,n1,n2)}});output.addView(card)
 }
 private fun h2h(id1:Int,id2:Int,n1:String,n2:String){status.text="Consultando enfrentamientos directos...";net.execute{try{val a=arr("/getmatchdata/$id1/$id2");val list=mutableListOf<JSONObject>();for(i in 0 until a.length()){val m=a.optJSONObject(i)?:continue;if(m.optBoolean("matchIsFinished"))list.add(m)};val recent=list.sortedByDescending{it.optString("matchDateTime")}.take(10);val report=StringBuilder("HISTORIAL DIRECTO · ${recent.size} PARTIDOS\n");var w=0;var d=0;var loss=0;var goals=0;var homeVenue=0;var awayVenue=0
  for(m in recent){val x=m.optJSONObject("team1")?:JSONObject();val y=m.optJSONObject("team2")?:JSONObject();val res=m.optJSONArray("matchResults")?:JSONArray();var r:JSONObject?=null;for(i in 0 until res.length()){val q=res.optJSONObject(i)?:continue;if(q.optInt("resultTypeID")==2)r=q};if(r==null&&res.length()>0)r=res.optJSONObject(res.length()-1);if(r==null)continue
   val gx=r.optInt("pointsTeam1");val gy=r.optInt("pointsTeam2");val first=x.optInt("teamId")==id1;val s1=if(first)gx else gy;val s2=if(first)gy else gx;if(s1>s2)w++ else if(s1==s2)d++ else loss++;goals+=gx+gy;if(first)homeVenue++ else awayVenue++
   report.append("\n${m.optString("matchDateTime")} · ${x.optString("teamName")} $gx-$gy ${y.optString("teamName")}\n")
  }
  if(recent.isEmpty())report.append("No hay enfrentamientos finalizados disponibles.");else{val count=recent.size.toDouble();report.append("\nDesde $n1:\nVictorias $w (${String.format(Locale.US,"%.1f",100*w/count)}%)\nEmpates $d (${String.format(Locale.US,"%.1f",100*d/count)}%)\nDerrotas $loss (${String.format(Locale.US,"%.1f",100*loss/count)}%)\nMedia goles totales ${String.format(Locale.US,"%.2f",goals/count)}\nEn casa $n1: $homeVenue · En casa $n2: $awayVenue")}
  runOnUiThread{android.app.AlertDialog.Builder(this).setTitle("Enfrentamientos directos").setMessage(report.toString()).setPositiveButton("CERRAR",null).show();status.text="Historial obtenido de la fuente pública."}
 }catch(e:Exception){runOnUiThread{status.text="Error en el historial: ${e.message}"}}}}
 override fun onDestroy(){net.shutdownNow();super.onDestroy()}
}