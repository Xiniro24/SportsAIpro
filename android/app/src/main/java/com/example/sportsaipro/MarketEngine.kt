package com.example.sportsaipro

import kotlin.math.exp

/**
 * Market probability engine.
 * Probabilities are conditional on expected values supplied by a data provider/model.
 * They are estimates, not bookmaker prices or guarantees.
 */
data class MarketProbability(
    val category: String,
    val market: String,
    val probability: Double,
    val confidence: String,
    val sourceNote: String
)

data class MatchModelInput(
    val homeExpectedGoals: Double,
    val awayExpectedGoals: Double,
    val expectedCorners: Double? = null,
    val expectedCards: Double? = null,
    val expectedYellowCards: Double? = null,
    val expectedHomeShots: Double? = null,
    val expectedAwayShots: Double? = null,
    val expectedHomeShotsOnTarget: Double? = null,
    val expectedAwayShotsOnTarget: Double? = null,
    val expectedHomeCorners: Double? = null,
    val expectedAwayCorners: Double? = null,
    val expectedHomeFouls: Double? = null,
    val expectedAwayFouls: Double? = null,
    val expectedHomeYellowCards: Double? = null,
    val expectedAwayYellowCards: Double? = null
)

object MarketEngine {
    private const val MAX_GOALS = 12

    private fun poisson(lambda: Double): DoubleArray {
        val safe = lambda.coerceIn(0.0, 40.0)
        val maxCount = maxOf(MAX_GOALS, kotlin.math.ceil(safe + 10.0 * kotlin.math.sqrt(safe + 1.0)).toInt())
        val p = DoubleArray(maxCount + 1)
        p[0] = exp(-safe)
        for (i in 1..maxCount) p[i] = p[i - 1] * safe / i
        val sum = p.sum()
        return if (sum > 0.0) DoubleArray(p.size) { p[it] / sum } else p
    }

    private fun overFromDistribution(p: DoubleArray, line: Int): Double =
        p.indices.filter { it >= line }.sumOf { p[it] }.coerceIn(0.0, 1.0)

    private fun confidence(input: MatchModelInput): String {
        val values = listOfNotNull(input.expectedCorners, input.expectedCards, input.expectedYellowCards,
            input.expectedHomeShots, input.expectedAwayShots,
            input.expectedHomeShotsOnTarget, input.expectedAwayShotsOnTarget,
            input.expectedHomeCorners, input.expectedAwayCorners, input.expectedHomeFouls,
            input.expectedAwayFouls, input.expectedHomeYellowCards, input.expectedAwayYellowCards)
        return when {
            values.size >= 5 -> "Cobertura de datos amplia (sin calibración suficiente)"
            values.size >= 2 -> "Cobertura de datos parcial"
            else -> "Cobertura limitada: solo medias esperadas"
        }
    }

    fun calculate(input: MatchModelInput): List<MarketProbability> {
        val home = poisson(input.homeExpectedGoals)
        val away = poisson(input.awayExpectedGoals)
        val total = DoubleArray(home.size + away.size - 1)
        var homeWin = 0.0
        var draw = 0.0
        var awayWin = 0.0
        var btts = 0.0

        for (h in home.indices) for (a in away.indices) {
            val probability = home[h] * away[a]
            total[h + a] += probability
            when {
                h > a -> homeWin += probability
                h == a -> draw += probability
                else -> awayWin += probability
            }
            if (h > 0 && a > 0) btts += probability
        }

        val confidence = confidence(input)
        val result = mutableListOf<MarketProbability>()
        fun add(category: String, market: String, probability: Double, note: String = "Estimación del modelo") {
            result += MarketProbability(category, market, probability.coerceIn(0.0, 1.0), confidence, note)
        }

        add("Resultado", "Victoria local", homeWin)
        add("Resultado", "Empate", draw)
        add("Resultado", "Victoria visitante", awayWin)
        add("Resultado", "Local o empate (1X)", homeWin + draw)
        add("Resultado", "Empate o visitante (X2)", draw + awayWin)
        add("Resultado", "Local o visitante (12)", homeWin + awayWin)
        add("Goles", "Ambos equipos marcan - Sí", btts)
        add("Goles", "Ambos equipos marcan - No", 1.0 - btts)

        // Team goal totals: derived independently from each team's goal distribution.
        for (line in listOf(0.5, 1.5, 2.5, 3.5)) {
            val need = kotlin.math.floor(line).toInt() + 1
            val homeOver = overFromDistribution(home, need)
            val awayOver = overFromDistribution(away, need)
            val label = String.format(java.util.Locale.US, "%.1f", line)
            add("Goles por equipo", "Local más de $label goles", homeOver)
            add("Goles por equipo", "Local menos de $label goles", 1.0 - homeOver)
            add("Goles por equipo", "Visitante más de $label goles", awayOver)
            add("Goles por equipo", "Visitante menos de $label goles", 1.0 - awayOver)
        }

        // Common exact-score outcomes, not an exhaustive score catalogue.
        for (h in 0..3) for (a in 0..3) {
            add("Marcador correcto", "$h-$a", home[h] * away[a],
                "Probabilidad exacta según las medias de goles introducidas")
        }

        // Goal difference / three-way handicap outcomes.
        for (handicap in listOf(-2, -1, 1, 2)) {
            var local = 0.0
            var drawResult = 0.0
            var visitor = 0.0
            for (h in home.indices) for (a in away.indices) {
                val adjusted = h + handicap
                val p = home[h] * away[a]
                when {
                    adjusted > a -> local += p
                    adjusted == a -> drawResult += p
                    else -> visitor += p
                }
            }
            val label = if (handicap > 0) "+$handicap" else handicap.toString()
            add("Hándicap europeo (3 vías)", "Local $label (resultado ajustado)", local)
            add("Hándicap europeo (3 vías)", "Empate con hándicap $label", drawResult)
            add("Hándicap europeo (3 vías)", "Visitante contra local $label", visitor)
        }

        for (halfLine in 1..11) {
            val threshold = halfLine / 2.0
            val integerLine = kotlin.math.floor(threshold).toInt() + 1
            val over = total.indices.filter { it >= integerLine }.sumOf { total[it] }.coerceIn(0.0, 1.0)
            val label = String.format(java.util.Locale.US, "%.1f", threshold)
            add("Goles", "Más de $label goles", over)
            add("Goles", "Menos de $label goles", 1.0 - over)
        }

        fun addCountMarkets(category: String, mean: Double?, thresholds: List<Double>) {
            if (mean == null || mean !in 0.0..40.0) return
            val distribution = poisson(mean)
            thresholds.forEach { line ->
                val over = overFromDistribution(distribution, kotlin.math.floor(line).toInt() + 1)
                val label = String.format(java.util.Locale.US, "%.1f", line)
                add(category, "Más de $label", over, "Media esperada introducida/proporcionada: $mean")
                add(category, "Menos de $label", 1.0 - over, "Media esperada introducida/proporcionada: $mean")
            }
        }
        addCountMarkets("Córners", input.expectedCorners, listOf(5.5, 6.5, 7.5, 8.5, 9.5, 10.5, 11.5, 12.5))
        addCountMarkets("Tarjetas totales (media manual)", input.expectedCards, listOf(1.5, 2.5, 3.5, 4.5, 5.5, 6.5))
        addCountMarkets("Tarjetas amarillas (media histórica API)", input.expectedYellowCards, listOf(1.5, 2.5, 3.5, 4.5, 5.5, 6.5))
        addCountMarkets("Córners local (media histórica API)", input.expectedHomeCorners, listOf(1.5, 2.5, 3.5, 4.5, 5.5, 6.5, 7.5))
        addCountMarkets("Córners visitante (media histórica API)", input.expectedAwayCorners, listOf(1.5, 2.5, 3.5, 4.5, 5.5, 6.5, 7.5))
        addCountMarkets("Faltas local (media histórica API)", input.expectedHomeFouls, listOf(5.5, 7.5, 9.5, 11.5, 13.5, 15.5, 17.5))
        addCountMarkets("Faltas visitante (media histórica API)", input.expectedAwayFouls, listOf(5.5, 7.5, 9.5, 11.5, 13.5, 15.5, 17.5))
        addCountMarkets("Amarillas local (media histórica API)", input.expectedHomeYellowCards, listOf(0.5, 1.5, 2.5, 3.5, 4.5))
        addCountMarkets("Amarillas visitante (media histórica API)", input.expectedAwayYellowCards, listOf(0.5, 1.5, 2.5, 3.5, 4.5))
        // Team-level shot markets use each side's own historical sample.
        // Do not split the combined total evenly: home and away rates are distinct.
        addCountMarkets("Tiros local", input.expectedHomeShots,
            listOf(3.5, 5.5, 7.5, 9.5, 11.5, 13.5, 15.5))
        addCountMarkets("Tiros visitante", input.expectedAwayShots,
            listOf(3.5, 5.5, 7.5, 9.5, 11.5, 13.5, 15.5))
        addCountMarkets("Tiros a puerta local", input.expectedHomeShotsOnTarget,
            listOf(0.5, 1.5, 2.5, 3.5, 4.5, 5.5, 6.5))
        addCountMarkets("Tiros a puerta visitante", input.expectedAwayShotsOnTarget,
            listOf(0.5, 1.5, 2.5, 3.5, 4.5, 5.5, 6.5))

        val totalShots = if (input.expectedHomeShots != null && input.expectedAwayShots != null)
            input.expectedHomeShots + input.expectedAwayShots else null
        val totalShotsOnTarget = if (input.expectedHomeShotsOnTarget != null && input.expectedAwayShotsOnTarget != null)
            input.expectedHomeShotsOnTarget + input.expectedAwayShotsOnTarget else null
        addCountMarkets("Tiros totales", totalShots,
            listOf(15.5, 17.5, 19.5, 21.5, 23.5, 25.5, 27.5))
        addCountMarkets("Tiros a puerta", totalShotsOnTarget,
            listOf(3.5, 5.5, 7.5, 9.5, 11.5, 13.5))

        return result
    }
}
