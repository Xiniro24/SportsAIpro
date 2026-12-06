package com.sportsaipro

import org.json.JSONObject
import org.json.JSONArray

/**
 * Estimates goal rates from the latest completed matches returned by SportAPI.
 * It keeps home/away splits and refuses to create a forecast with too little data.
 */
object FootballFormEngine {
    private data class Rates(
        val overallScored:Double, val overallConceded:Double,
        val homeScored:Double, val homeConceded:Double, val homeCount:Int,
        val awayScored:Double, val awayConceded:Double, val awayCount:Int,
        val count:Int
    )

    private fun rates(team:JSONObject?, teamId:Int):Rates? {
        val rows=team?.optJSONArray("matches") ?: return null
        var scored=0.0; var conceded=0.0; var count=0
        var hs=0.0; var hc=0.0; var hn=0
        var as_=0.0; var ac=0.0; var an=0
        for(i in 0 until rows.length()) {
            val m=rows.optJSONObject(i) ?: continue
            if(!m.optString("status").equals("FT",true)) continue
            if(m.isNull("home_score") || m.isNull("away_score")) continue
            val h=m.optInt("home_id",-1); val a=m.optInt("away_id",-1)
            val homeScore=m.optDouble("home_score",-1.0)
            val awayScore=m.optDouble("away_score",-1.0)
            if(homeScore<0 || awayScore<0) continue
            val isHome=h==teamId; val isAway=a==teamId
            if(!isHome && !isAway) continue
            val gf=if(isHome) homeScore else awayScore
            val ga=if(isHome) awayScore else homeScore
            scored+=gf; conceded+=ga; count++
            if(isHome) { hs+=gf; hc+=ga; hn++ }
            if(isAway) { as_+=gf; ac+=ga; an++ }
        }
        if(count<4) return null
        return Rates(scored/count,conceded/count,
            if(hn>0) hs/hn else scored/count,if(hn>0) hc/hn else conceded/count,hn,
            if(an>0) as_/an else scored/count,if(an>0) ac/an else conceded/count,an,count)
    }

    fun build(home:JSONObject?,away:JSONObject?,homeId:Int,awayId:Int):MatchModelInput? {
        val h=rates(home,homeId) ?: return null
        val a=rates(away,awayId) ?: return null
        val homeAttack=if(h.homeCount>=2) h.homeScored else h.overallScored
        val homeDefense=if(h.homeCount>=2) h.homeConceded else h.overallConceded
        val awayAttack=if(a.awayCount>=2) a.awayScored else a.overallScored
        val awayDefense=if(a.awayCount>=2) a.awayConceded else a.overallConceded
        val homeLambda=((homeAttack+awayDefense)/2.0).coerceIn(0.15,4.5)
        val awayLambda=((awayAttack+homeDefense)/2.0).coerceIn(0.15,4.5)
        return MatchModelInput(homeExpectedGoals=homeLambda,awayExpectedGoals=awayLambda)
    }

    fun sampleSizes(home:JSONObject?,away:JSONObject?,homeId:Int,awayId:Int):Pair<Int,Int> {
        fun count(team:JSONObject?,id:Int):Int {
            val rows=team?.optJSONArray("matches") ?: return 0
            var n=0
            for(i in 0 until rows.length()) {
                val m=rows.optJSONObject(i) ?: continue
                if(m.optString("status").equals("FT",true) && !m.isNull("home_score") && !m.isNull("away_score") &&
                    (m.optInt("home_id",-1)==id || m.optInt("away_id",-1)==id)) n++
            }
            return n
        }
        return count(home,homeId) to count(away,awayId)
    }
}
