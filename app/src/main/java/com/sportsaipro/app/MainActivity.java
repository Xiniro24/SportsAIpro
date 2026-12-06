package com.sportsaipro.app;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.text.InputType;
import java.util.Locale;

public class MainActivity extends Activity {
    private final int bg = Color.rgb(8, 16, 29), panel = Color.rgb(24, 36, 55), green = Color.rgb(55, 220, 164);
    private EditText home, away, hg, ag, corners, cards;
    private TextView output;
    @Override public void onCreate(Bundle b) { super.onCreate(b); build(); }
    private void build() {
        ScrollView scroll = new ScrollView(this); scroll.setBackgroundColor(bg);
        LinearLayout root = new LinearLayout(this); root.setOrientation(1); root.setPadding(22,28,22,32); scroll.addView(root);
        TextView title = text("SPORTSAIPRO 4.0", 29, green, true); root.addView(title);
        root.addView(text("Análisis híbrido · Modo manual sin API", 15, Color.LTGRAY, false));
        root.addView(space(22));
        section(root,"DATOS DEL PARTIDO");
        home = field(root,"Equipo local","Real Madrid"); away = field(root,"Equipo visitante","Barcelona");
        section(root,"PROMEDIOS ESPERADOS (introducción manual)");
        hg = number(root,"Goles esperados local (0–5)","1.5");
        ag = number(root,"Goles esperados visitante (0–5)","1.1");
        corners = number(root,"Córners totales esperados (0–20)","9.5");
        cards = number(root,"Tarjetas totales esperadas (0–12)","4.2");
        Button analyze = button("ANALIZAR PARTIDO"); root.addView(analyze);
        analyze.setOnClickListener(v -> analyze());
        Button clear = button("LIMPIAR DATOS"); root.addView(clear);
        clear.setOnClickListener(v -> { home.setText(""); away.setText(""); hg.setText(""); ag.setText(""); corners.setText(""); cards.setText(""); output.setText("Introduce los datos y pulsa ANALIZAR PARTIDO."); });
        section(root,"RESULTADOS");
        output = text("Introduce los datos y pulsa ANALIZAR PARTIDO.",16,Color.WHITE,false);
        output.setBackgroundColor(panel); output.setPadding(16,16,16,16); root.addView(output);
        root.addView(space(18)); section(root,"MODO HÍBRIDO");
        TextView api = text("Modo sin API: disponible. Puedes analizar partidos introduciendo datos manualmente. El conector SportAPI será opcional y se activará en una actualización posterior; esta compilación no consulta datos externos ni partidos en directo automáticamente.",14,Color.LTGRAY,false);
        api.setBackgroundColor(panel); api.setPadding(16,16,16,16); root.addView(api);
        root.addView(space(16));
        root.addView(text("Las probabilidades son estimaciones matemáticas basadas en los promedios introducidos. No garantizan resultados ni beneficios.",12,Color.GRAY,false));
        setContentView(scroll);
    }
    private void section(LinearLayout l,String s){ TextView t=text(s,18,green,true); t.setPadding(0,18,0,8); l.addView(t); }
    private TextView text(String s,int size,int color,boolean bold){ TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color); if(bold)t.setTypeface(null,Typeface.BOLD); return t; }
    private View space(int h){ View v=new View(this); v.setLayoutParams(new LinearLayout.LayoutParams(1,h)); return v; }
    private EditText field(LinearLayout l,String hint,String value){ EditText e=new EditText(this); e.setSingleLine(true); e.setHint(hint); e.setText(value); style(e); l.addView(e); return e; }
    private EditText number(LinearLayout l,String hint,String value){ EditText e=field(l,hint,value); e.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL); return e; }
    private void style(EditText e){ e.setTextColor(Color.WHITE); e.setHintTextColor(Color.GRAY); e.setTextSize(16); e.setPadding(14,8,14,8); e.setBackgroundColor(panel); LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.setMargins(0,5,0,8); e.setLayoutParams(p); }
    private Button button(String s){ Button b=new Button(this); b.setText(s); b.setTextColor(Color.WHITE); b.setTextSize(15); b.setAllCaps(false); b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(65,75,92))); LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.setMargins(0,8,0,8); b.setLayoutParams(p); return b; }
    private double val(EditText e,double min,double max){ double x=Double.parseDouble(e.getText().toString().trim().replace(",",".")); if(x<min||x>max) throw new IllegalArgumentException(); return x; }
    private double[] poisson(double lambda){ double[] p=new double[11]; p[0]=Math.exp(-lambda); for(int i=1;i<p.length;i++)p[i]=p[i-1]*lambda/i; return p; }
    private void analyze(){
        try{
            String h=home.getText().toString().trim(), a=away.getText().toString().trim(); if(h.isEmpty()||a.isEmpty()) throw new IllegalArgumentException();
            double l1=val(hg,0,5),l2=val(ag,0,5),c=val(corners,0,20),t=val(cards,0,12);
            double[] p1=poisson(l1),p2=poisson(l2); double win=0,draw=0,lose=0,over15=0,over25=0,over35=0,btts=0;
            for(int i=0;i<p1.length;i++)for(int j=0;j<p2.length;j++){double q=p1[i]*p2[j];if(i>j)win+=q;else if(i==j)draw+=q;else lose+=q;if(i+j>=2)over15+=q;if(i+j>=3)over25+=q;if(i+j>=4)over35+=q;if(i>0&&j>0)btts+=q;}
            String result=String.format(Locale.getDefault(),"LOCAL: %s\nVISITANTE: %s\n\n1X2 (modelo Poisson)\nVictoria local: %.1f%%\nEmpate: %.1f%%\nVictoria visitante: %.1f%%\n\nGOLES\nMás de 1.5: %.1f%%\nMás de 2.5: %.1f%%\nMás de 3.5: %.1f%%\nAmbos marcan: %.1f%%\n\nCÓRNERS (aprox. Poisson)\nMás de 7.5: %.1f%%\nMás de 8.5: %.1f%%\nMás de 9.5: %.1f%%\n\nTARJETAS (aprox. Poisson)\nMás de 3.5: %.1f%%\nMás de 4.5: %.1f%%\n\nDatos introducidos manualmente. No son estadísticas oficiales.",h,a,win*100,draw*100,lose*100,over15*100,over25*100,over35*100,btts*100,tail(c,7)*100,tail(c,8)*100,tail(c,9)*100,tail(t,3)*100,tail(t,4)*100);
            output.setText(result);
        }catch(Exception ex){ Toast.makeText(this,"Revisa los nombres y los valores numéricos permitidos.",Toast.LENGTH_LONG).show(); }
    }
    private double tail(double mean,int threshold){ double[] p=poisson(mean); double sum=0; for(int i=0;i<threshold&&i<p.length;i++)sum+=p[i]; return Math.max(0,1-sum); }
}
