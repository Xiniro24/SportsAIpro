package com.example.sportsaipro

/**
 * Bet builder probability bounds.
 *
 * Individual market probabilities do not determine the exact joint probability.
 * Without a validated joint model or event-level historical sample, multiplying
 * every leg would falsely assume independence. This engine therefore exposes
 * Frechet bounds and an independence reference, never disguising it as AI truth.
 */
data class BetLeg(
    val matchId: String,
    val market: String,
    val selection: String,
    val probability: Double
)

data class BetEstimate(
    val legs: Int,
    val independenceReference: Double,
    val minimumPossible: Double,
    val maximumPossible: Double,
    val sameMatchPairs: Int,
    val warning: String
)

object BetBuilderEngine {
    fun estimate(legs: List<BetLeg>): BetEstimate {
        require(legs.isNotEmpty()) { "Añade al menos una selección." }
        require(legs.all { it.probability in 0.0..1.0 }) { "Cada probabilidad debe estar entre 0 y 100%." }
        val p = legs.map { it.probability }
        val independent = p.fold(1.0) { acc, value -> acc * value }
        val lower = (p.sum() - (p.size - 1)).coerceAtLeast(0.0)
        val upper = p.minOrNull() ?: 0.0
        var sameMatchPairs = 0
        for (i in legs.indices) for (j in i + 1 until legs.size) {
            if (legs[i].matchId == legs[j].matchId) sameMatchPairs++
        }
        return BetEstimate(
            legs = legs.size,
            independenceReference = independent,
            minimumPossible = lower,
            maximumPossible = upper,
            sameMatchPairs = sameMatchPairs,
            warning = if (sameMatchPairs > 0)
                "Hay mercados del mismo partido: pueden estar correlacionados. El valor exacto requiere datos conjuntos históricos."
            else
                "La referencia multiplicada supone independencia. El intervalo muestra lo que puede afirmarse sin un modelo conjunto validado."
        )
    }
}
