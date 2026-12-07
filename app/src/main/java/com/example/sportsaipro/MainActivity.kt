package com.example.sportsaipro

import android.app.Activity
import android.app.DatePickerDialog
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.*
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors

class MainActivity : Activity() {
 data class League(val folder:String,val name:String)
 data class Game(val date:String,val time:String,val home:String,val away:String,val goalsH:String,val goalsA:String,val stats:Map<String,String>,val finished:Boolean,val competitionFolder:String="",val competitionName:String="")
 private val bg=Color.rgb(10,17,31); private val panel=Color.rgb(24,35,54); private val green=Color.rgb(61,220,151)
 private val net=Executors.newSingleThreadExecutor(); private val leagueWorkers=Executors.newFixedThreadPool(8)
 private lateinit var date:EditText; private lateinit var league:Spinner; private lateinit var status:TextView; private lateinit var output:LinearLayout
 private val leagues=mutableListOf<League>(); private var currentGames=listOf<Game>()
 private val season="2627"; private val base="https://raw.githubusercontent.com/oladeeayo/open-matchday/master"
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);screen();loadLeagueIndex()}
 private fun screen(){
  val scroll=ScrollView(this); val page=LinearLayout(this).apply{orientation=1;setPadding(22,24,22,28);setBackgroundColor(bg)};scroll.addView(page)
  fun label(s:String,z:Float=15f,c:Int=Color.WHITE)=TextView(this).apply{text=s;textSize=z;setTextColor(c);setPadding(0,8,0,8)}
  fun heading(s:String){page.addView(label(s,19f,green))}
  page.addView(label("SPORTSAIPRO 5.2.1",28f,green));page.addView(label("Análisis de fútbol · Fuentes públicas · Sin clave API",14f,Color.LTGRAY))
  heading("COMPETICIÓN");league=Spinner(this);page.addView(league);heading("PARTIDOS")
  date=EditText(this).apply{setText(today());textSize=18f;setTextColor(Color.WHITE);setPadding(14,8,14,8);setBackgroundColor(panel);isFocusable=false;isClickable=true}
  val row=LinearLayout(this).apply{orientation=0;gravity=Gravity.CENTER_VERTICAL}
  row.addView(date,LinearLayout.LayoutParams(0,-2,1f));row.addView(Button(this).apply{text="CALENDARIO";setOnClickListener{pickDate()}});date.setOnClickListener{pickDate()};page.addView(row)
  page.addView(Button(this).apply{text="CARGAR PARTIDOS DE LA FECHA";setOnClickListener{loadMatches()}})
  status=label("Cargando competiciones públicas...",13f,Color.YELLOW);status.setPadding(12,12,12,12);status.setBackgroundColor(panel);page.addView(status)
  heading("RESULTADOS Y ANÁLISIS");output=LinearLayout(this).apply{orientation=1};page.addView(output)
  page.addView(label("Datos de open-matchday: 75 competiciones, CSV públicos y actualización diaria. Los córners, tarjetas y tiros solo aparecen cuando la fuente los facilita. Los campos vacíos se muestran como no disponibles. Fuente informativa no comercial.",12f,Color.YELLOW))
  setContentView(scroll)
 }
 private fun today()=SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date())
 private fun pickDate(){val d=try{SimpleDateFormat("yyyy-MM-dd",Locale.US).parse(date.text.toString())}catch(e:Exception){null};val c=Calendar.getInstance();if(d!=null)c.time=d
  DatePickerDialog(this,{_,y,m,day->date.setText(String.format(Locale.US,"%04d-%02d-%02d",y,m+1,day));status.text="Fecha seleccionada. Pulsa cargar partidos."},c.get(Calendar.YEAR),c.get(Calendar.MONTH),c.get(Calendar.DAY_OF_MONTH)).show()
 }
 private fun fetch(url:String):String{var c:HttpURLConnection?=null;try{c=(URL(url).openConnection() as HttpURLConnection).apply{connectTimeout=18000;readTimeout=25000;setRequestProperty("User-Agent","SportsAIPro-Android/5.2.1");setRequestProperty("Accept","text/plain")};val code=c.responseCode;if(code !in 200..299)throw Exception("HTTP $code");return c.inputStream.bufferedReader(Charsets.UTF_8).use{it.readText()}}finally{c?.disconnect()}}
 private fun loadLeagueIndex(){status.text="Descargando índice de competiciones sin clave..."
  net.execute{try{val md=fetch("$base/LEAGUE_INDEX.md");val rx=Regex("^\\|\\s*`([^`]+)`\\s*\\|\\s*([^|]+)\\|",RegexOption.MULTILINE);val found=rx.findAll(md).map{League(it.groupValues[1].trim(),it.groupValues[2].trim())}.toList()
   runOnUiThread{leagues.clear();leagues.addAll(found);league.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,listOf("TODAS LAS LIGAS")+leagues.map{it.name});status.text="Listo · ${leagues.size} competiciones cargadas sin clave."}
  }catch(e:Exception){runOnUiThread{status.text="No se pudo cargar el índice: ${e.message}"}}}
 }
 private fun parseCsvLine(line:String):List<String>{val out=mutableListOf<String>();val b=StringBuilder();var quoted=false;var i=0
  while(i<line.length){val ch=line[i];if(ch=='"'){if(quoted&&i+1<line.length&&line[i+1]=='"'){b.append('"');i++}else quoted=!quoted}else if(ch==','&&!quoted){out.add(b.toString());b.setLength(0)}else b.append(ch);i++};out.add(b.toString());return out}
 private fun readCsv(csv:String):List<Map<String,String>>{val lines=csv.removePrefix("\uFEFF").lines().filter{it.isNotBlank()};if(lines.isEmpty())return emptyList();val headers=parseCsvLine(lines.first());return lines.drop(1).mapNotNull{line->val values=parseCsvLine(line);if(values.size!=headers.size)null else headers.indices.associate{headers[it] to values[it]}}}
 private fun game(row:Map<String,String>,finished:Boolean):Game=Game(row["date"]?:"",row["time"]?:"",row["home"]?:"",row["away"]?:"",row["ft_home"]?:"",row["ft_away"]?:"",row,finished)
 private fun loadMatches(){
  val position=league.selectedItemPosition
  if(position<0||leagues.isEmpty()){status.text="Todavía no hay competiciones.";return}
  val day=date.text.toString();output.removeAllViews()
  if(position==0){loadAllLeagues(day);return}
  val l=leagues.getOrNull(position-1)?:return
  status.text="Consultando partidos y estadísticas reales..."
  net.execute{try{
   val selected=gamesForLeague(l,day).distinctBy{"${it.date}|${it.home}|${it.away}|${it.competitionFolder}"}.sortedBy{it.time}
   runOnUiThread{status.text="${selected.size} partidos · ${l.name} · $day";if(selected.isEmpty())addText("No hay partidos registrados para esta fecha en esta competición.");selected.forEach{addCard(it)}}
  }catch(e:Exception){runOnUiThread{status.text="Error al descargar los datos: ${e.message}"}}}
 }
 private fun gamesForLeague(l:League,day:String):List<Game>{
  val root="$base/data/${l.folder}"
  val finished=try{readCsv(fetch("$root/results_$season.csv")).map{game(it,true).copy(competitionFolder=l.folder,competitionName=l.name)}}catch(e:Exception){emptyList()}
  val upcoming=try{readCsv(fetch("$root/fixtures_$season.csv")).map{game(it,false).copy(competitionFolder=l.folder,competitionName=l.name)}}catch(e:Exception){emptyList()}
  return (finished+upcoming).filter{it.date==day}
 }
 private fun loadAllLeagues(day:String){
  status.text="Consultando todas las competiciones disponibles...";output.removeAllViews()
  net.execute{try{
   val tasks=leagues.map{l->leagueWorkers.submit(java.util.concurrent.Callable{gamesForLeague(l,day)})}
   val matches=tasks.flatMap{future->try{future.get()}catch(e:Exception){emptyList()}}
    .distinctBy{"${it.date}|${it.home}|${it.away}|${it.competitionFolder}"}.sortedWith(compareBy<Game>{it.time}.thenBy{it.competitionName}.thenBy{it.home})
   runOnUiThread{status.text="${matches.size} partidos · TODAS LAS LIGAS · $day · ${leagues.size} competiciones consultadas";if(matches.isEmpty())addText("No hay partidos publicados para esta fecha en las competiciones consultadas.");matches.forEach{addCard(it)}}
  }catch(e:Exception){runOnUiThread{status.text="Error al consultar todas las ligas: ${e.message}"}}}
 }
 private fun value(g:Game,key:String)=g.stats[key]?.takeIf{it.isNotBlank()}?: "No disponible"
 private fun addText(s:String){output.addView(TextView(this).apply{text=s;textSize=15f;setTextColor(Color.WHITE);setPadding(0,12,0,12)})}
 private fun addCard(g:Game){val card=LinearLayout(this).apply{orientation=1;setPadding(14,12,14,12);setBackgroundColor(panel)};card.layoutParams=LinearLayout.LayoutParams(-1,-2).apply{setMargins(0,0,0,12)}
  if(g.competitionName.isNotBlank())card.addView(TextView(this).apply{text=g.competitionName;setTextColor(green);textSize=12f})
  card.addView(TextView(this).apply{text="${g.time}  ·  ${if(g.finished)"FINALIZADO" else "PRÓXIMO"}";setTextColor(green);textSize=13f})
  card.addView(TextView(this).apply{text="${g.home}  ${if(g.finished)"${g.goalsH} - ${g.goalsA}" else "vs"}  ${g.away}";textSize=18f;setTextColor(Color.WHITE);setPadding(0,8,0,8)})
  if(g.finished){card.addView(TextView(this).apply{text="Córners: ${value(g,"home_corners")} - ${value(g,"away_corners")}";setTextColor(Color.WHITE)});card.addView(TextView(this).apply{text="Amarillas: ${value(g,"home_yellow")} - ${value(g,"away_yellow")}   Rojas: ${value(g,"home_red")} - ${value(g,"away_red")}";setTextColor(Color.WHITE)});card.addView(TextView(this).apply{text="Tiros: ${value(g,"home_shots")} - ${value(g,"away_shots")}   A puerta: ${value(g,"home_target")} - ${value(g,"away_target")}";setTextColor(Color.WHITE)})
   card.addView(Button(this).apply{text="ANÁLISIS DE MERCADOS E HISTORIAL";setOnClickListener{showAnalysis(g)}})
  }else {card.addView(TextView(this).apply{text="Las estadísticas finales aún no existen para este partido.";setTextColor(Color.LTGRAY);textSize=13f});card.addView(Button(this).apply{text="ANÁLISIS HISTÓRICO Y MERCADOS";setOnClickListener{showAnalysis(g)}})}
  output.addView(card)
 }
 private fun showAnalysis(g:Game){
  val selected=leagues.firstOrNull{it.folder==g.competitionFolder} ?: leagues.getOrNull(league.selectedItemPosition-1)
  if(selected==null){status.text="No se pudo identificar la competición de este partido.";return}
  status.text="Buscando enfrentamientos directos de temporadas anteriores..."
  net.execute{
   try{
    val report=HistoricalRepository.analyze(this@MainActivity,selected.folder,g.home,g.away)
    runOnUiThread{
     status.text="Histórico consultado · ${g.home} vs ${g.away}"
     android.app.AlertDialog.Builder(this@MainActivity).setTitle("Análisis histórico · 5.2.1").setMessage(report).setPositiveButton("CERRAR",null).show()
    }
   }catch(e:Exception){
    runOnUiThread{status.text="No se pudo consultar el histórico: ${e.message}"}
   }
  }
 }
 override fun onDestroy(){net.shutdownNow();leagueWorkers.shutdownNow();super.onDestroy()}
}