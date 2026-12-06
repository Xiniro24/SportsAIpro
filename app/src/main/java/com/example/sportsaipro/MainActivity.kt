package com.example.sportsaipro

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.*
import android.graphics.drawable.GradientDrawable

class MainActivity : Activity() {
    private val bg = Color.rgb(9, 15, 29)
    private val panel = Color.rgb(20, 30, 48)
    private val panel2 = Color.rgb(27, 40, 61)
    private val green = Color.rgb(50, 220, 145)
    private val muted = Color.rgb(157, 174, 197)
    private lateinit var list: LinearLayout
    private lateinit var leagueFilter: Spinner
    private lateinit var status: TextView
    private var selectedLeague = "Todas las ligas"

    data class Match(val league:String,val country:String,val home:String,val away:String,val time:String,val homePct:Int,val drawPct:Int,val awayPct:Int,val goals:String,val corners:String,val cards:String)
    private val matches = listOf(
        Match("LaLiga","ESPAÑA","Real Madrid","Sevilla","20:00",67,20,13,"Más de 1.5: 82%","Más de 7.5: 76%","Más de 2.5: 69%"),
        Match("LaLiga","ESPAÑA","Barcelona","Villarreal","18:30",61,22,17,"Ambos marcan: 64%","Más de 8.5: 71%","Más de 3.5: 58%"),
        Match("Premier League","INGLATERRA","Arsenal","Brighton","17:30",58,24,18,"Más de 1.5: 79%","Más de 8.5: 73%","Más de 2.5: 66%"),
        Match("Champions League","EUROPA","Bayern Múnich","Inter","21:00",46,27,27,"Más de 1.5: 77%","Más de 8.5: 68%","Más de 3.5: 54%")
    )

    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); renderHome() }

    private fun rounded(color:Int, radius:Float=18f): GradientDrawable = GradientDrawable().apply { setColor(color); cornerRadius=radius }
    private fun text(value:String,size:Float,color:Int=Color.WHITE,bold:Boolean=false):TextView = TextView(this).apply {
        text=value; textSize=size; setTextColor(color); if(bold) setTypeface(null,Typeface.BOLD)
    }
    private fun button(value:String,onClick:()->Unit):Button = Button(this).apply {
        text=value; isAllCaps=false; setTextColor(Color.BLACK); background=rounded(green,14f); setOnClickListener{onClick()}
    }
    private fun renderHome() {
        val scroll=ScrollView(this)
        val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(20,22,20,28); setBackgroundColor(bg) }
        scroll.addView(root)
        val brand=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
        val brandText=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; layoutParams=LinearLayout.LayoutParams(0,-2,1f) }
        brandText.addView(text("SPORTS",13f,muted,true)); brandText.addView(text("AI PRO",29f,green,true))
        brand.addView(brandText)
        brand.addView(text("5.0.3",13f,green,true).apply { setPadding(12,8,12,8); background=rounded(panel2,30f) })
        root.addView(brand)
        root.addView(text("CENTRO DE ANÁLISIS DE FÚTBOL",11f,muted,true).apply { setPadding(0,5,0,18) })
        val hero=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(18,18,18,18); background=rounded(panel) }
        hero.addView(text("MODO DEMOSTRACIÓN",12f,green,true))
        hero.addView(text("Prueba SportsAIPro sin API",21f,Color.WHITE,true).apply { setPadding(0,7,0,4) })
        hero.addView(text("Datos ficticios de ejemplo. No son partidos ni pronósticos en directo.",13f,muted))
        hero.addView(button("CARGAR DEMO Y VER ANÁLISIS") { showMatches() }.apply { setPadding(4,4,4,4) })
        root.addView(hero)
        root.addView(text("COMPETICIONES",13f,muted,true).apply { setPadding(0,22,0,8) })
        leagueFilter=Spinner(this)
        val leagues=listOf("Todas las ligas","LaLiga","Premier League","Champions League")
        leagueFilter.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,leagues)
        leagueFilter.setSelection(0)
        leagueFilter.onItemSelectedListener=object:AdapterView.OnItemSelectedListener{
            override fun onNothingSelected(parent:AdapterView<*>?) {}
            override fun onItemSelected(parent:AdapterView<*>?,view:View?,position:Int,id:Long){ selectedLeague=leagues[position]; if(::list.isInitialized) showMatches() }
        }
        root.addView(leagueFilter)
        val header=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL; setPadding(0,20,0,10) }
        header.addView(text("PARTIDOS DE EJEMPLO",16f,Color.WHITE,true),LinearLayout.LayoutParams(0,-2,1f))
        header.addView(text("DEMO",11f,green,true))
        root.addView(header)
        status=text("Pulsa «Cargar demo» para mostrar los partidos.",12f,muted).apply { setPadding(0,0,0,10) }
        root.addView(status)
        list=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        root.addView(list)
        root.addView(text("Los porcentajes son valores ilustrativos creados para probar la interfaz. No representan datos reales ni garantizan resultados.",11f,muted).apply { setPadding(0,18,0,0) })
        setContentView(scroll)
    }
    private fun showMatches(){
        if(!::list.isInitialized) return
        list.removeAllViews()
        val filtered=matches.filter{selectedLeague=="Todas las ligas" || it.league==selectedLeague}
        status.text="${filtered.size} partidos de demostración · ${selectedLeague}"
        filtered.forEach{ m ->
            val card=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(16,15,16,15);background=rounded(panel);isClickable=true;isFocusable=true}
            val top=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
            top.addView(text(m.country+"  ·  "+m.league,12f,green,true),LinearLayout.LayoutParams(0,-2,1f))
            top.addView(text(m.time,12f,muted,true))
            card.addView(top)
            card.addView(text(m.home+"   VS   "+m.away,18f,Color.WHITE,true).apply{setPadding(0,12,0,10)})
            val probs=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER}
            listOf("1  "+m.homePct+"%","X  "+m.drawPct+"%","2  "+m.awayPct+"%").forEachIndexed{index,s->
                val p=TextView(this).apply{text=s;textSize=13f;gravity=Gravity.CENTER;setTextColor(if(index==0)green else Color.WHITE);setPadding(7,10,7,10);background=rounded(panel2,10f)}
                val lp=LinearLayout.LayoutParams(0,-2,1f);lp.setMargins(3,0,3,0);probs.addView(p,lp)
            }
            card.addView(probs)
            card.addView(text("VER ANÁLISIS COMPLETO  ›",12f,green,true).apply{setPadding(0,13,0,0)})
            card.setOnClickListener{showDetail(m)}
            val params=LinearLayout.LayoutParams(-1,-2);params.setMargins(0,0,0,12);list.addView(card,params)
        }
    }
    private fun showDetail(m:Match){
        val body=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(20,10,20,8)}
        body.addView(text(m.home+"  -  "+m.away,20f,Color.WHITE,true))
        body.addView(text("DEMO · ${m.league}",12f,green,true).apply{setPadding(0,5,0,14)})
        body.addView(text("PROBABILIDADES 1X2",13f,muted,true))
        body.addView(text("Victoria local: ${m.homePct}%\nEmpate: ${m.drawPct}%\nVictoria visitante: ${m.awayPct}%",15f,Color.WHITE).apply{setPadding(0,8,0,14)})
        body.addView(text("MERCADOS DE EJEMPLO",13f,muted,true))
        body.addView(text("Goles · ${m.goals}\nCórners · ${m.corners}\nTarjetas · ${m.cards}",15f,Color.WHITE).apply{setPadding(0,8,0,14)})
        body.addView(text("Riesgo orientativo: MEDIO\nConfianza: simulación de interfaz",13f,green,true))
        body.addView(text("Aviso: datos inventados para la demostración. No usar como pronóstico real.",11f,muted).apply{setPadding(0,14,0,0)})
        android.app.AlertDialog.Builder(this).setTitle("ANÁLISIS DEL PARTIDO").setView(body).setPositiveButton("CERRAR",null).show()
    }
}
