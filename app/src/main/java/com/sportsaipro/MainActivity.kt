package com.sportsaipro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

private val Ink = Color(0xFF080D17)
private val Panel = Color(0xFF151F30)
private val Panel2 = Color(0xFF1D2A3E)
private val Lime = Color(0xFFB7FF2A)
private val Mint = Color(0xFF45D6A0)
private val Muted = Color(0xFF9BA9BA)
private val White = Color(0xFFF4F7FA)

data class MatchItem(val id:Int,val leagueId:Int,val league:String,val homeId:Int,val awayId:Int,val home:String,val away:String,val hs:String,val ascore:String,val status:String,val minute:String,val kickoff:String)
data class LeagueItem(val id:Int,val name:String,val country:String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) { super.onCreate(savedInstanceState); setContent { SportsAIProApp() } }
}

@Composable
fun SportsAIProApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("sportsaipro_private", android.content.Context.MODE_PRIVATE) }
    var apiKey by remember { mutableStateOf(prefs.getString("api_key","") ?: "") }
    var keyDraft by remember { mutableStateOf(apiKey) }
    var showKey by remember { mutableStateOf(false) }
    var demoMode by remember { mutableStateOf(apiKey.isBlank()) }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var matches by remember { mutableStateOf(if(apiKey.isBlank()) demoFixtures() else listOf()) }
    var leagues by remember { mutableStateOf(if(apiKey.isBlank()) demoLeagues() else listOf()) }
    var selectedLeague by remember { mutableStateOf<Int?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf<JSONObject?>(null) }
    var stats by remember { mutableStateOf<JSONObject?>(null) }
    var events by remember { mutableStateOf<JSONArray?>(null) }
    var lineups by remember { mutableStateOf<JSONObject?>(null) }
    var h2h by remember { mutableStateOf<JSONArray?>(null) }
    var homeTeamData by remember { mutableStateOf<JSONObject?>(null) }
    var awayTeamData by remember { mutableStateOf<JSONObject?>(null) }
    var selectedMatch by remember { mutableStateOf<MatchItem?>(null) }
    var tab by remember { mutableStateOf("PARTIDOS") }
    val scope = rememberCoroutineScope()

    fun loadFixtures(targetDate:LocalDate = date) {
        if (apiKey.isBlank()) { demoMode=true; matches=demoFixtures(); leagues=demoLeagues(); selectedLeague=null; error=""; return }
        demoMode=false
        scope.launch {
            loading = true; error = ""
            try {
                val json = withContext(Dispatchers.IO) { apiGet("/fixtures/date/" + targetDate.toString(), apiKey) }
                val array = json.optJSONArray("data") ?: JSONArray()
                val list = mutableListOf<MatchItem>()
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    list.add(MatchItem(o.optInt("id"),o.optInt("league_id"),o.optString("league_name","Competición"),o.optInt("home_id"),o.optInt("away_id"),
                        o.optString("home_team","Local"),o.optString("away_team","Visitante"),
                        if(o.isNull("home_score")) "–" else o.optString("home_score"),
                        if(o.isNull("away_score")) "–" else o.optString("away_score"),
                        o.optString("status","Scheduled"),o.optString("minute",""),o.optString("datetime","")))
                }
                matches = list
                if(list.isEmpty()) error = "No hay partidos disponibles para esta fecha."
            } catch(e:Exception) { error = friendlyError(e) }
            loading = false
        }
    }

    fun loadLeagues() {
        if(apiKey.isBlank()) { demoMode=true; leagues=demoLeagues(); return }
        demoMode=false
        scope.launch {
            try {
                val json = withContext(Dispatchers.IO) { apiGet("/leagues",apiKey) }
                val root = json.optJSONArray("data") ?: JSONArray()
                val list = mutableListOf<LeagueItem>()
                for(i in 0 until root.length()) {
                    val country = root.optJSONObject(i) ?: continue
                    val countryName = country.optString("country","Otras")
                    val arr = country.optJSONArray("leagues") ?: JSONArray()
                    for(j in 0 until arr.length()) {
                        val league = arr.optJSONObject(j) ?: continue
                        if(league.optBoolean("has_fixtures",true)) list.add(LeagueItem(league.optInt("id"),league.optString("name"),countryName))
                    }
                }
                leagues = list.sortedWith(compareBy({it.country},{it.name}))
            } catch(e:Exception) { error = friendlyError(e) }
        }
    }

    LaunchedEffect(apiKey) {
        if(apiKey.isNotBlank()) { demoMode=false; loadLeagues(); loadFixtures() }
        else { demoMode=true; leagues=demoLeagues(); matches=demoFixtures(); error="" }
    }
    LaunchedEffect(tab,apiKey,date) {
        if(tab=="EN DIRECTO" && apiKey.isNotBlank()) {
            while(true) {
                delay(120_000)
                loadFixtures()
            }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(background=Ink,surface=Panel,primary=Lime,onPrimary=Ink,onBackground=White,onSurface=White,secondary=Mint)) {
        Column(Modifier.fillMaxSize().background(Ink)) {
            Row(Modifier.fillMaxWidth().padding(20.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("SPORTS",color=White,fontSize=12.sp,fontWeight=FontWeight.Bold,letterSpacing=3.sp)
                    Text("AI PRO",color=Lime,fontSize=29.sp,fontWeight=FontWeight.Black,letterSpacing=1.sp)
                }
                Column(horizontalAlignment=Alignment.End) {
                    Text("FÚTBOL · ANALÍTICA",color=Mint,fontSize=10.sp,fontWeight=FontWeight.Bold)
                    Text("VERSIÓN 5.0",color=Muted,fontSize=11.sp)
                }
                Spacer(Modifier.width(12.dp))
                Surface(color=Panel2,shape=CircleShape,modifier=Modifier.size(44.dp).clickable { keyDraft=apiKey; showKey=true }) {
                    Box(contentAlignment=Alignment.Center) { Text("⚙",color=Lime,fontSize=22.sp) }
                }
            }
            Surface(
                color=if(demoMode) Color(0xFF26351D) else Lime,
                shape=RoundedCornerShape(14.dp),
                modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp, vertical=4.dp)
                    .clickable {
                        apiKey = ""; keyDraft = ""; prefs.edit().remove("api_key").apply()
                        demoMode = true; matches = demoFixtures(); leagues = demoLeagues()
                        selectedLeague = null; selectedMatch = null; error = ""; tab = "PARTIDOS"
                    }
            ) {
                Row(Modifier.padding(horizontal=16.dp, vertical=13.dp), verticalAlignment=Alignment.CenterVertically) {
                    Text("▶", color=if(demoMode) Lime else Ink, fontSize=16.sp, fontWeight=FontWeight.Black)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if(demoMode) "MODO DEMO ACTIVO" else "PROBAR SIN API · ENTRAR EN DEMO",
                            color=if(demoMode) Lime else Ink, fontSize=12.sp, fontWeight=FontWeight.Black)
                        Text("Acceso inmediato con partidos y estadísticas simulados",
                            color=if(demoMode) Color(0xFFC5D6B8) else Color(0xFF26351D), fontSize=10.sp)
                    }
                    Text(if(demoMode) "ACTIVO" else "ENTRAR", color=if(demoMode) Lime else Ink,
                        fontSize=10.sp, fontWeight=FontWeight.Black)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal=14.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                listOf("PARTIDOS","EN DIRECTO","ANÁLISIS").forEach { label ->
                    val active=tab==label
                    Surface(color=if(active)Lime else Panel,shape=RoundedCornerShape(12.dp),modifier=Modifier.weight(1f).clickable { tab=label }) {
                        Text(label,color=if(active)Ink else Muted,fontSize=10.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center,modifier=Modifier.padding(vertical=13.dp))
                    }
                }
            }
            if(demoMode) {
                Surface(color=Color(0xFF3B321B),shape=RoundedCornerShape(12.dp),modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp)) {
                    Text("MODO DEMO · PARTIDOS Y ESTADÍSTICAS SIMULADOS",color=Color(0xFFFFD36A),fontSize=9.sp,fontWeight=FontWeight.Bold,
                        modifier=Modifier.padding(horizontal=12.dp,vertical=9.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.fillMaxWidth().padding(horizontal=16.dp).clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF243E2B),Color(0xFF172B27),Color(0xFF18283A))))
                    .border(1.dp,Color(0xFF46634A),RoundedCornerShape(22.dp)).padding(18.dp)
            ) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("TU CENTRO DE FÚTBOL",color=White,fontSize=17.sp,fontWeight=FontWeight.Black,letterSpacing=0.4.sp)
                        Spacer(Modifier.height(4.dp))
                        Text("Partidos, marcadores y datos en un solo lugar",color=Color(0xFFB8C8BE),fontSize=11.sp)
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.size(7.dp).background(Mint,CircleShape))
                            Spacer(Modifier.width(6.dp))
                            Text(matches.count { it.status.equals("LIVE",true) }.toString()+" EN DIRECTO",color=Mint,fontSize=10.sp,fontWeight=FontWeight.ExtraBold,letterSpacing=1.sp)
                        }
                    }
                    Box(Modifier.size(58.dp).clip(CircleShape).background(Color(0xFFB7FF2A).copy(alpha=0.12f)),contentAlignment=Alignment.Center) {
                        Text("⚽",fontSize=30.sp)
                    }
                }
            }
            Column(Modifier.weight(1f).padding(top=18.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal=18.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("CENTRO DE PARTIDOS",color=White,fontSize=18.sp,fontWeight=FontWeight.Bold)
                        Text("Selecciona fecha y competición",color=Muted,fontSize=12.sp)
                    }
                    Surface(color=Panel2,shape=RoundedCornerShape(12.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.padding(horizontal=8.dp,vertical=5.dp)) {
                            Text("‹",color=Lime,fontSize=24.sp,modifier=Modifier.clickable { val next=date.minusDays(1); date=next; loadFixtures(next) }.padding(horizontal=8.dp))
                            Column(horizontalAlignment=Alignment.CenterHorizontally) {
                                Text(date.dayOfMonth.toString(),color=White,fontSize=18.sp,fontWeight=FontWeight.Bold)
                                Text(date.month.name.take(3),color=Muted,fontSize=9.sp)
                            }
                            Text("›",color=Lime,fontSize=24.sp,modifier=Modifier.clickable { val next=date.plusDays(1); date=next; loadFixtures(next) }.padding(horizontal=8.dp))
                        }
                    }
                }
                Spacer(Modifier.height(15.dp))
                Text("COMPETICIONES",color=Mint,fontSize=11.sp,fontWeight=FontWeight.Bold,letterSpacing=1.5.sp,modifier=Modifier.padding(horizontal=18.dp))
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=15.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    LeagueChip("TODAS",selectedLeague==null) { selectedLeague=null }
                    leagues.forEach { league -> LeagueChip(league.country+" · "+league.name,selectedLeague==league.id) { selectedLeague=league.id } }
                }
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal=18.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(if(tab=="EN DIRECTO") "AHORA EN JUEGO" else if(tab=="ANÁLISIS") "PARTIDOS PARA ANALIZAR" else "AGENDA DE PARTIDOS",color=White,fontSize=16.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
                    Text(matches.count { selectedLeague==null || it.leagueId==selectedLeague }.toString()+" PARTIDOS",color=Lime,fontSize=10.sp,fontWeight=FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                when {
                    loading -> Box(Modifier.fillMaxWidth().padding(35.dp),contentAlignment=Alignment.Center) { CircularProgressIndicator(color=Lime) }
                    error.isNotBlank() -> Surface(color=Panel,shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp)) {
                        Column(Modifier.padding(18.dp)) {
                            Text("No se pudieron cargar los datos",color=Lime,fontWeight=FontWeight.Bold)
                            Spacer(Modifier.height(6.dp)); Text(error,color=Muted,fontSize=13.sp)
                            Spacer(Modifier.height(12.dp)); Button(onClick={loadLeagues();loadFixtures()},colors=ButtonDefaults.buttonColors(containerColor=Lime)) { Text("REINTENTAR",color=Ink) }
                        }
                    }
                    else -> {
                        val visible=matches.filter { (selectedLeague==null || it.leagueId==selectedLeague) && (tab!="EN DIRECTO" || it.status.equals("LIVE",true)) }
                        if(visible.isEmpty()) Box(Modifier.fillMaxWidth().padding(30.dp),contentAlignment=Alignment.Center) {
                            Text(if(tab=="EN DIRECTO") "No hay encuentros en directo ahora mismo." else "No hay partidos para los filtros seleccionados.",color=Muted)
                        } else LazyColumn(contentPadding=PaddingValues(start=16.dp,end=16.dp,bottom=20.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                            items(visible,key={it.id}) { match ->
                                MatchCard(match,apiKey) {
                                    selectedMatch=match; detail=null; stats=null; events=null; lineups=null; h2h=null; homeTeamData=null; awayTeamData=null
                                    if(demoMode) {
                                        detail=JSONObject().put("fixture",JSONObject().put("status",match.status).put("datetime",match.kickoff))
                                        stats=JSONObject().put("available",true).put("data",JSONObject()
                                            .put("home",JSONObject().put("shots",14).put("shots_on_target",6).put("total_passes",480).put("pass_accuracy",87).put("fouls",11).put("tackles",16).put("saves",2).put("yellow_cards",2))
                                            .put("away",JSONObject().put("shots",9).put("shots_on_target",3).put("total_passes",390).put("pass_accuracy",82).put("fouls",15).put("tackles",19).put("saves",4).put("yellow_cards",3)))
                                        h2h=JSONArray()
                                        homeTeamData=demoTeamHistory(0,true)
                                        awayTeamData=demoTeamHistory(0,false)
                                    } else scope.launch {
                                        try { detail=withContext(Dispatchers.IO){apiGet("/fixtures/"+match.id,apiKey)} }
                                        catch(e:Exception) { error=friendlyError(e) }
                                        try { stats=withContext(Dispatchers.IO){apiGet("/fixtures/"+match.id+"/stats",apiKey)} }
                                        catch(_:Exception) { stats=null }
                                        try { events=withContext(Dispatchers.IO){apiGet("/fixtures/"+match.id+"/events",apiKey).optJSONArray("data")} }
                                        catch(_:Exception) { events=null }
                                        try { lineups=withContext(Dispatchers.IO){apiGet("/fixtures/"+match.id+"/lineups",apiKey)} }
                                        catch(_:Exception) { lineups=null }
                                        try { h2h=withContext(Dispatchers.IO){apiGet("/fixtures/h2h/"+match.homeId+"/"+match.awayId,apiKey).optJSONArray("data")} }
                                        catch(_:Exception) { h2h=null }
                                        try { homeTeamData=withContext(Dispatchers.IO){apiGet("/teams/"+match.homeId,apiKey)} }
                                        catch(_:Exception) { homeTeamData=null }
                                        try { awayTeamData=withContext(Dispatchers.IO){apiGet("/teams/"+match.awayId,apiKey)} }
                                        catch(_:Exception) { awayTeamData=null }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().background(Panel).padding(vertical=13.dp),horizontalArrangement=Arrangement.SpaceEvenly) {
                Text("⚽ PARTIDOS",color=if(tab=="PARTIDOS")Lime else Muted,fontSize=10.sp,fontWeight=FontWeight.Bold,modifier=Modifier.clickable { tab="PARTIDOS" })
                Text("● EN DIRECTO",color=if(tab=="EN DIRECTO")Lime else Muted,fontSize=10.sp,modifier=Modifier.clickable { tab="EN DIRECTO" })
                Text("✦ ANÁLISIS",color=if(tab=="ANÁLISIS")Lime else Muted,fontSize=10.sp,modifier=Modifier.clickable { tab="ANÁLISIS" })
            }
        }
    }

    if(showKey) AlertDialog(onDismissRequest={showKey=false},containerColor=Panel,
        title={Text("Conectar SportAPI",color=White,fontWeight=FontWeight.Bold)},
        text={Column {
            Text("Puedes conectar SportAPI o continuar sin clave en modo DEMO. En DEMO los partidos y estadísticas son simulados.",color=Muted,fontSize=13.sp)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(value=keyDraft,onValueChange={keyDraft=it},label={Text("Clave API (opcional)")},singleLine=true,
                colors=OutlinedTextFieldDefaults.colors(focusedBorderColor=Lime,focusedLabelColor=Lime,cursorColor=Lime))
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick={
                apiKey=""; keyDraft=""; prefs.edit().remove("api_key").apply()
                demoMode=true; showKey=false; loadLeagues(); loadFixtures()
            },modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.outlinedButtonColors(contentColor=Lime),
                border=BorderStroke(1.dp,Lime)) { Text("CONTINUAR EN MODO DEMO",fontWeight=FontWeight.Bold) }
        }},
        confirmButton={Button(onClick={
            apiKey=keyDraft.trim(); prefs.edit().putString("api_key",apiKey).apply(); showKey=false
            if(apiKey.isBlank()) { demoMode=true; loadLeagues(); loadFixtures() } else { demoMode=false; loadLeagues(); loadFixtures() }
        },colors=ButtonDefaults.buttonColors(containerColor=Lime)){Text("GUARDAR Y CONECTAR",color=Ink)}}
    )

    if(selectedMatch!=null) AlertDialog(onDismissRequest={selectedMatch=null;detail=null},containerColor=Panel,
        title={Text(selectedMatch!!.home+"  vs  "+selectedMatch!!.away,color=White,fontWeight=FontWeight.Bold)},
        text={Column(Modifier.heightIn(max=560.dp).verticalScroll(rememberScrollState())) {
            Text(selectedMatch!!.hs+"  –  "+selectedMatch!!.ascore,color=Lime,fontSize=30.sp,fontWeight=FontWeight.Black)
            Text(selectedMatch!!.league,color=Mint,fontSize=12.sp)
            Spacer(Modifier.height(10.dp))
            val fixture=detail?.optJSONObject("fixture")
            if(fixture==null) Text("Cargando ficha del encuentro…",color=Muted)
            else {
                Text(fixture.optString("status",selectedMatch!!.status)+" · "+fixture.optString("datetime",selectedMatch!!.kickoff),color=Muted,fontSize=12.sp)
                Spacer(Modifier.height(16.dp))
                Text("ESTADÍSTICAS",color=Mint,fontSize=11.sp,fontWeight=FontWeight.ExtraBold,letterSpacing=1.sp)
                val statData=stats?.optJSONObject("data")
                val home=statData?.optJSONObject("home")
                val away=statData?.optJSONObject("away")
                if(stats?.optBoolean("available",false)==true && home!=null && away!=null) {
                    StatCompare("Tiros",home.optDouble("shots"),away.optDouble("shots"))
                    StatCompare("A puerta",home.optDouble("shots_on_target"),away.optDouble("shots_on_target"))
                    StatCompare("Pases",home.optDouble("total_passes"),away.optDouble("total_passes"))
                    StatCompare("Precisión de pase",home.optDouble("pass_accuracy"),away.optDouble("pass_accuracy"),"%")
                    StatCompare("Faltas",home.optDouble("fouls"),away.optDouble("fouls"))
                    StatCompare("Entradas",home.optDouble("tackles"),away.optDouble("tackles"))
                    StatCompare("Paradas",home.optDouble("saves"),away.optDouble("saves"))
                    StatCompare("Tarjetas amarillas",home.optDouble("yellow_cards"),away.optDouble("yellow_cards"))
                } else Text("Estadísticas no disponibles para este encuentro.",color=Muted,fontSize=12.sp)
                Spacer(Modifier.height(16.dp))
                Text("EVENTOS DEL PARTIDO",color=Mint,fontSize=11.sp,fontWeight=FontWeight.ExtraBold,letterSpacing=1.sp)
                val eventList=events
                if(eventList==null || eventList.length()==0) Text("No hay eventos disponibles todavía.",color=Muted,fontSize=12.sp)
                else for(i in 0 until eventList.length()) {
                    val ev=eventList.optJSONObject(i) ?: continue
                    Row(Modifier.fillMaxWidth().padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text(ev.optString("minute",""),color=Lime,fontSize=11.sp,fontWeight=FontWeight.Bold,modifier=Modifier.width(42.dp))
                        Column(Modifier.weight(1f)) {
                            Text(ev.optString("player_name","Evento"),color=White,fontSize=12.sp,fontWeight=FontWeight.SemiBold)
                            Text(ev.optString("event_type","").replace("_"," ").uppercase(),color=Muted,fontSize=9.sp)
                        }
                        Text(if(ev.optString("team_side")=="home") selectedMatch!!.home else selectedMatch!!.away,color=Muted,fontSize=9.sp)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("HISTORIAL ENTRE AMBOS",color=Mint,fontSize=11.sp,fontWeight=FontWeight.ExtraBold,letterSpacing=1.sp)
                H2hSummary(selectedMatch!!.homeId,selectedMatch!!.awayId,h2h)
                Spacer(Modifier.height(18.dp))
                Text("MOTOR DE PREDICCIÓN",color=Mint,fontSize=11.sp,fontWeight=FontWeight.ExtraBold,letterSpacing=1.sp)
                val modelInput=FootballFormEngine.build(homeTeamData,awayTeamData,selectedMatch!!.homeId,selectedMatch!!.awayId)
                if(modelInput!=null) PredictionPanel(MarketEngine.calculate(modelInput),modelInput)
                else {
                    val samples=FootballFormEngine.sampleSizes(homeTeamData,awayTeamData,selectedMatch!!.homeId,selectedMatch!!.awayId)
                    Text("Todavía no hay muestra suficiente de partidos finalizados para ambos equipos. Muestras disponibles: "+samples.first+" local y "+samples.second+" visitante. No se generan porcentajes sin datos suficientes.",color=Muted,fontSize=11.sp)
                }
                Spacer(Modifier.height(16.dp))
                Text("ALINEACIONES",color=Mint,fontSize=11.sp,fontWeight=FontWeight.ExtraBold,letterSpacing=1.sp)
                val lineupData=lineups?.optJSONObject("data")
                if(lineups?.optBoolean("available",false)==true && lineupData!=null) {
                    LineupColumn(selectedMatch!!.home,lineupData.optJSONObject("home"))
                    Spacer(Modifier.height(8.dp))
                    LineupColumn(selectedMatch!!.away,lineupData.optJSONObject("away"))
                } else Text("Alineaciones pendientes o no disponibles.",color=Muted,fontSize=12.sp)
                Text(if(demoMode) "Fuente: datos de demostración · no reales" else "Fuente: SportAPI · ID "+selectedMatch!!.id,color=Muted,fontSize=9.sp,modifier=Modifier.padding(top=12.dp))
            }
        }},
        confirmButton={TextButton(onClick={selectedMatch=null;detail=null;stats=null;events=null;lineups=null;h2h=null;homeTeamData=null;awayTeamData=null}){Text("CERRAR",color=Lime)}}
    )
}

@Composable
private fun StatCompare(label:String,home:Double,away:Double,suffix:String="") {
    Column(Modifier.fillMaxWidth().padding(vertical=5.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(home.toString().removeSuffix(".0")+suffix,color=White,fontSize=11.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
            Text(label,color=Muted,fontSize=10.sp)
            Text(away.toString().removeSuffix(".0")+suffix,color=White,fontSize=11.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.End,modifier=Modifier.weight(1f))
        }
        Spacer(Modifier.height(4.dp))
        val total=(home+away).coerceAtLeast(1.0)
        Row(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Panel2)) {
            Box(Modifier.weight((home/total).toFloat().coerceAtLeast(0.01f)).fillMaxHeight().background(Lime))
            Box(Modifier.weight((away/total).toFloat().coerceAtLeast(0.01f)).fillMaxHeight().background(Mint))
        }
    }
}

@Composable
private fun PredictionPanel(markets:List<MarketProbability>,input:MatchModelInput) {
    Column(Modifier.fillMaxWidth().background(Panel2,RoundedCornerShape(14.dp)).padding(12.dp)) {
        Text("ESTIMACIÓN 1X2",color=White,fontSize=10.sp,fontWeight=FontWeight.Bold)
        val results=markets.filter { it.category=="Resultado" && it.market in listOf("Victoria local","Empate","Victoria visitante") }
        results.forEach { MarketProbabilityRow(it.market,it.probability) }
        Spacer(Modifier.height(10.dp))
        Text("MERCADOS DE GOLES",color=White,fontSize=10.sp,fontWeight=FontWeight.Bold)
        val goals=markets.filter { it.category=="Goles" && (it.market.startsWith("Más de") || it.market.startsWith("Ambos equipos")) }
        goals.forEach { MarketProbabilityRow(it.market,it.probability) }
        Spacer(Modifier.height(8.dp))
        Text("Medias estimadas: local "+String.format(java.util.Locale.US,"%.2f",input.homeExpectedGoals)+" · visitante "+String.format(java.util.Locale.US,"%.2f",input.awayExpectedGoals),color=Lime,fontSize=10.sp,fontWeight=FontWeight.Bold)
        Text("Modelo Poisson sobre partidos recientes finalizados, separando rendimiento en casa y fuera. Estimaciones estadísticas; no garantizan resultados.",color=Muted,fontSize=9.sp,modifier=Modifier.padding(top=6.dp))
    }
}

@Composable
private fun MarketProbabilityRow(label:String,probability:Double) {
    Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(label,color=White,fontSize=11.sp,modifier=Modifier.weight(1f))
        Box(Modifier.width(90.dp).height(6.dp).clip(CircleShape).background(Panel)) {
            Box(Modifier.fillMaxWidth(probability.toFloat().coerceIn(0f,1f)).fillMaxHeight().background(if(probability>=0.65)Lime else Mint))
        }
        Text(String.format(java.util.Locale.US,"%.1f%%",probability*100),color=Lime,fontSize=11.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.End,modifier=Modifier.width(54.dp))
    }
}

@Composable
private fun H2hSummary(homeId:Int,awayId:Int,history:JSONArray?) {
    if(history==null || history.length()==0) {
        Text("No hay historial disponible para estos equipos.",color=Muted,fontSize=12.sp)
        return
    }
    var homeWins=0; var draws=0; var awayWins=0; var over15=0; var over25=0; var btts=0; var total=0; var goals=0
    for(i in 0 until history.length()) {
        val game=history.optJSONObject(i) ?: continue
        if(game.isNull("home_score") || game.isNull("away_score")) continue
        val hId=game.optInt("home_id"); val aId=game.optInt("away_id")
        val hs=game.optInt("home_score"); val ascore=game.optInt("away_score")
        val homeScore=if(hId==homeId) hs else if(aId==homeId) ascore else continue
        val awayScore=if(hId==awayId) hs else if(aId==awayId) ascore else continue
        if(homeScore>awayScore) homeWins++ else if(homeScore==awayScore) draws++ else awayWins++
        val sum=homeScore+awayScore
        if(sum>=2) over15++
        if(sum>=3) over25++
        if(homeScore>0 && awayScore>0) btts++
        goals+=sum
        total++
    }
    if(total==0) { Text("Sin resultados históricos completos.",color=Muted,fontSize=12.sp); return }
    Text("RESULTADOS DIRECTOS",color=White,fontSize=10.sp,fontWeight=FontWeight.Bold)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        H2hCell("LOCAL",homeWins,total,Lime,Modifier.weight(1f))
        H2hCell("EMPATE",draws,total,Muted,Modifier.weight(1f))
        H2hCell("VISITA",awayWins,total,Mint,Modifier.weight(1f))
    }
    Spacer(Modifier.height(10.dp))
    Text("TENDENCIAS DE GOLES",color=White,fontSize=10.sp,fontWeight=FontWeight.Bold)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        H2hCell("MÁS 1.5",over15,total,Lime,Modifier.weight(1f))
        H2hCell("MÁS 2.5",over25,total,Mint,Modifier.weight(1f))
        H2hCell("AMBOS",btts,total,White,Modifier.weight(1f))
    }
    Text("Media de goles: "+String.format(java.util.Locale.US,"%.2f",goals.toDouble()/total)+" · Muestra: "+total+" partidos. Son frecuencias históricas, no probabilidades predictivas.",color=Muted,fontSize=9.sp,modifier=Modifier.padding(top=7.dp))
}

@Composable
private fun H2hCell(label:String,count:Int,total:Int,tint:Color,modifier:Modifier=Modifier) {
    Column(modifier.background(Panel2,RoundedCornerShape(10.dp)).padding(8.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Text(String.format(java.util.Locale.US,"%.0f%%",count*100.0/total),color=tint,fontSize=17.sp,fontWeight=FontWeight.Black)
        Text(label,color=Muted,fontSize=8.sp,fontWeight=FontWeight.Bold)
        Text(count.toString()+" / "+total,color=Muted,fontSize=8.sp)
    }
}

@Composable
private fun LineupColumn(team:String,side:JSONObject?) {
    Column(Modifier.fillMaxWidth().background(Panel2,RoundedCornerShape(12.dp)).padding(10.dp)) {
        Text(team,color=White,fontSize=12.sp,fontWeight=FontWeight.Bold)
        val starters=side?.optJSONArray("starters")
        if(starters==null || starters.length()==0) Text("Once inicial no disponible",color=Muted,fontSize=10.sp)
        else for(i in 0 until starters.length()) {
            val player=starters.optJSONObject(i) ?: continue
            Text(player.optString("shirt","")+"  "+player.optString("name","Jugador")+" · "+player.optString("position",""),color=Muted,fontSize=10.sp,modifier=Modifier.padding(top=4.dp))
        }
    }
}

@Composable
private fun LeagueChip(label:String,selected:Boolean,onClick:()->Unit) {
    Surface(color=if(selected)Lime else Panel2,shape=RoundedCornerShape(20.dp),modifier=Modifier.clickable(onClick=onClick)) {
        Text(label,color=if(selected)Ink else White,fontSize=11.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(horizontal=14.dp,vertical=10.dp))
    }
}

@Composable
private fun MatchCard(match:MatchItem,apiKey:String,onClick:()->Unit) {
    val live=match.status.equals("LIVE",true)
    val shape=RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF1B2A3D),Color(0xFF111A29),Color(0xFF18283A))))
            .border(1.dp,if(live)Mint.copy(alpha=0.45f) else Color(0xFF2C3B50),shape)
            .clickable(onClick=onClick).padding(16.dp)
    ) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).background(Mint,CircleShape))
            Spacer(Modifier.width(7.dp))
            Text(match.league.uppercase(),color=Mint,fontSize=10.sp,fontWeight=FontWeight.ExtraBold,letterSpacing=0.8.sp,modifier=Modifier.weight(1f))
            if(live) Surface(color=Color(0xFF4A202A),shape=RoundedCornerShape(20.dp)) {
                Text("●  EN DIRECTO  "+match.minute,color=Color(0xFFFF8791),fontSize=9.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(horizontal=10.dp,vertical=6.dp))
            } else {
                Text(if(match.status=="Scheduled") match.kickoff.substringAfter(" ").take(5) else match.status.uppercase(),color=Muted,fontSize=10.sp,fontWeight=FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                TeamLine(match.homeId,match.home,apiKey)
                TeamLine(match.awayId,match.away,apiKey)
            }
            Column(horizontalAlignment=Alignment.End) {
                Text(match.hs,color=if(live)Lime else White,fontSize=24.sp,fontWeight=FontWeight.Black)
                Spacer(Modifier.height(6.dp))
                Text(match.ascore,color=if(live)Lime else White,fontSize=24.sp,fontWeight=FontWeight.Black)
            }
            Spacer(Modifier.width(14.dp))
            Box(Modifier.size(34.dp).clip(CircleShape).background(Panel2),contentAlignment=Alignment.Center) {
                Text("›",color=Lime,fontSize=24.sp,fontWeight=FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text("VER ESTADÍSTICAS Y ANÁLISIS",color=Lime,fontSize=9.sp,fontWeight=FontWeight.ExtraBold,letterSpacing=0.7.sp,modifier=Modifier.weight(1f))
            Text("ID "+match.id,color=Muted.copy(alpha=0.7f),fontSize=9.sp)
        }
    }
}

@Composable
private fun TeamLine(teamId:Int,name:String,apiKey:String) {
    val context=androidx.compose.ui.platform.LocalContext.current
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        if(teamId>0) {
            AsyncImage(
                model=ImageRequest.Builder(context).data("https://sportapi.ai/api/teams/"+teamId+"/logo")
                    .addHeader("X-Api-Key",apiKey).crossfade(true).build(),
                contentDescription="Escudo de "+name,contentScale=ContentScale.Fit,
                modifier=Modifier.size(30.dp)
            )
        } else {
            Box(Modifier.size(30.dp).clip(CircleShape).background(Panel2),contentAlignment=Alignment.Center) {
                Text(name.take(1).uppercase(),color=Lime,fontWeight=FontWeight.Bold)
            }
        }
        Text(name,color=White,fontSize=14.sp,fontWeight=FontWeight.SemiBold,maxLines=1)
    }
}

private fun apiGet(path:String,key:String):JSONObject {
    val c=URL("https://sportapi.ai/api"+path).openConnection() as HttpURLConnection
    c.requestMethod="GET"; c.connectTimeout=12000; c.readTimeout=12000
    c.setRequestProperty("X-Api-Key",key); c.setRequestProperty("Accept","application/json")
    try {
        val code=c.responseCode
        val stream=if(code in 200..299)c.inputStream else c.errorStream
        val body=stream.bufferedReader().use{it.readText()}
        if(code !in 200..299) throw IllegalStateException(when(code) {
            401 -> "SportAPI rechazó la clave (401). Comprueba que sea válida y esté activa."
            429 -> "Se alcanzó el límite de peticiones de SportAPI (429)."
            else -> "SportAPI respondió con error HTTP "+code+": "+body
        })
        val json=JSONObject(body)
        if(!json.optBoolean("success",true))throw IllegalStateException(json.optString("error","Respuesta no válida de SportAPI"))
        return json
    } finally { c.disconnect() }
}

private fun friendlyError(e:Exception):String=when(e) {
    is java.net.UnknownHostException -> "No hay conexión a Internet. Comprueba los datos móviles o el Wi‑Fi."
    is java.net.SocketTimeoutException -> "SportAPI está tardando demasiado. Inténtalo de nuevo."
    else -> e.message ?: "Error desconocido al conectar con SportAPI."
}


private fun demoLeagues(): List<LeagueItem> = listOf(
    LeagueItem(101,"LaLiga","España"),
    LeagueItem(102,"Premier League","Inglaterra"),
    LeagueItem(103,"Serie A","Italia"),
    LeagueItem(104,"Bundesliga","Alemania"),
    LeagueItem(105,"Ligue 1","Francia")
)

private fun demoFixtures(): List<MatchItem> = listOf(
    MatchItem(9001,101,"LaLiga · España",0,0,"Real Madrid","Sevilla","–","–","Scheduled","","18:00"),
    MatchItem(9002,101,"LaLiga · España",0,0,"Barcelona","Real Sociedad","–","–","Scheduled","","20:00"),
    MatchItem(9003,102,"Premier League · Inglaterra",0,0,"Arsenal","Chelsea","–","–","Scheduled","","17:30"),
    MatchItem(9004,103,"Serie A · Italia",0,0,"Inter","Roma","–","–","Scheduled","","19:45"),
    MatchItem(9005,104,"Bundesliga · Alemania",0,0,"Bayern","Dortmund","2","1","LIVE","67'","16:30"),
    MatchItem(9006,105,"Ligue 1 · Francia",0,0,"PSG","Marseille","–","–","Scheduled","","21:00")
)


private fun demoTeamHistory(teamId:Int,isHome:Boolean):JSONObject {
    val scores=listOf(2 to 1,1 to 1,3 to 0,0 to 1,2 to 0,1 to 2)
    val rows=JSONArray()
    scores.forEachIndexed { index, score ->
        rows.put(JSONObject()
            .put("status","FT")
            .put("home_id",if(isHome) teamId else 99)
            .put("away_id",if(isHome) 99 else teamId)
            .put("home_score",score.first)
            .put("away_score",score.second))
    }
    return JSONObject().put("matches",rows)
}
