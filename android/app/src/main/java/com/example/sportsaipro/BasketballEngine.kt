package com.example.sportsaipro

import kotlin.math.*

data class BasketballInput(val homeExpectedPoints: Double, val awayExpectedPoints: Double, val homePointsStdDev: Double = 11.5, val awayPointsStdDev: Double = 11.5)
data class BasketballMarket(val category: String, val market: String, val probability: Double, val note: String)

object BasketballEngine {
    private fun normalCdf(x: Double): Double {
        val z = abs(x); val t = 1.0 / (1.0 + 0.2316419 * z); val d = 0.3989423 * exp(-z * z / 2.0)
        val tail = d * t * (0.3193815 + t * (-0.3565638 + t * (1.781478 + t * (-1.821256 + t * 1.330274))))
        return if (x >= 0.0) 1.0 - tail else tail
    }
    private fun over(mean: Double, sd: Double, line: Double) = (1.0 - normalCdf((line - mean) / sd)).coerceIn(0.0, 1.0)
    fun calculate(input: BasketballInput): List<BasketballMarket> {
        require(input.homeExpectedPoints in 40.0..180.0 && input.awayExpectedPoints in 40.0..180.0)
        require(input.homePointsStdDev in 5.0..25.0 && input.awayPointsStdDev in 5.0..25.0)
        val totalMean = input.homeExpectedPoints + input.awayExpectedPoints
        val totalSd = hypot(input.homePointsStdDev, input.awayPointsStdDev)
        val marginMean = input.homeExpectedPoints - input.awayExpectedPoints
        val out = mutableListOf<BasketballMarket>()
        fun add(cat: String, name: String, p: Double, note: String = "Estimación normal basada en las medias introducidas") { out += BasketballMarket(cat, name, p.coerceIn(0.0, 1.0), note) }
        val homeWin = 1.0 - normalCdf((0.5 - marginMean) / totalSd)
        val awayWin = normalCdf((-0.5 - marginMean) / totalSd)
        add("Ganador", "Victoria local", homeWin); add("Ganador", "Victoria visitante", awayWin)
        add("Ganador", "Local o visitante (sin empate)", (homeWin + awayWin).coerceIn(0.0, 1.0))
        for (line in listOf(139.5, 144.5, 149.5, 154.5, 159.5, 164.5, 169.5, 174.5, 179.5, 184.5, 189.5, 194.5, 199.5, 204.5, 209.5, 214.5, 219.5, 224.5, 229.5, 234.5)) {
            val p = over(totalMean, totalSd, line); add("Total puntos", "Más de $line puntos", p); add("Total puntos", "Menos de $line puntos", 1.0 - p)
        }
        for (line in listOf(69.5, 74.5, 79.5, 84.5, 89.5, 94.5, 99.5, 104.5, 109.5, 114.5)) {
            val h = over(input.homeExpectedPoints, input.homePointsStdDev, line); val a = over(input.awayExpectedPoints, input.awayPointsStdDev, line)
            add("Puntos local", "Local más de $line", h); add("Puntos local", "Local menos de $line", 1.0 - h)
            add("Puntos visitante", "Visitante más de $line", a); add("Puntos visitante", "Visitante menos de $line", 1.0 - a)
        }
        for (handicap in listOf(-12.5, -9.5, -7.5, -5.5, -3.5, 3.5, 5.5, 7.5, 9.5, 12.5)) {
            val p = 1.0 - normalCdf((-handicap - marginMean) / totalSd)
            add("Hándicap", "Local $handicap", p); add("Hándicap", "Visitante ${-handicap}", 1.0 - p)
        }
        add("Modelo", "Puntos esperados totales", 0.5, "Media calculada: %.1f puntos".format(totalMean))
        return out
    }
}