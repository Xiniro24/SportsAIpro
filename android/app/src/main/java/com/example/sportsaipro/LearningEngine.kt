package com.example.sportsaipro

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs

/**
 * Persistent, incremental calibration layer for SportsAIPro.
 *
 * It does not invent match data or retrain a neural network. It stores forecasts,
 * attaches verified outcomes, and learns empirical hit rates by market and
 * probability band. Calibration is blended conservatively with the model output.
 */
class LearningEngine(context: Context) {
    private val prefs = context.getSharedPreferences("sportsaipro_learning_v1", Context.MODE_PRIVATE)
    private val lock = Any()

    data class LearningStats(
        val market: String,
        val settled: Int,
        val hits: Int,
        val observedAccuracy: Double,
        val averagePredictedProbability: Double,
        val brierScore: Double,
        val logLoss: Double
    )

    /** Save one forecast before the event. probability must be between 0 and 1. */
    fun recordPrediction(
        matchId: String,
        market: String,
        selection: String,
        probability: Double,
        source: String = "model",
        timestamp: Long = System.currentTimeMillis()
    ): String {
        require(probability in 0.0..1.0) { "Probability must be between 0 and 1" }
        synchronized(lock) {
            val rows = readRows()
            val marketKey = market.trim().lowercase()
            // Re-analysis of the same pending selection within six hours updates
            // that forecast instead of inflating the learning sample.
            for (i in rows.length() - 1 downTo 0) {
                val row = rows.optJSONObject(i) ?: continue
                if (row.optString("matchId") == matchId &&
                    row.optString("market") == marketKey &&
                    row.optString("selection") == selection &&
                    !row.optBoolean("settled") &&
                    abs(timestamp - row.optLong("timestamp")) <= 6 * 60 * 60 * 1000L
                ) {
                    row.put("probability", probability)
                    row.put("source", source)
                    row.put("timestamp", timestamp)
                    saveRows(rows)
                    return row.optString("id")
                }
            }
            val id = UUID.randomUUID().toString()
            rows.put(JSONObject().apply {
                put("id", id)
                put("matchId", matchId)
                put("market", marketKey)
                put("selection", selection)
                put("probability", probability)
                put("source", source)
                put("timestamp", timestamp)
                put("settled", false)
            })
            saveRows(rows)
            return id
        }
    }

    /** Attach a verified result to a previously saved forecast. */
    fun recordOutcome(predictionId: String, won: Boolean, verified: Boolean = true): Boolean {
        if (!verified) return false
        synchronized(lock) {
            val rows = readRows()
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                if (row.optString("id") == predictionId && !row.optBoolean("settled")) {
                    row.put("settled", true)
                    row.put("won", won)
                    row.put("settledAt", System.currentTimeMillis())
                    saveRows(rows)
                    return true
                }
            }
        }
        return false
    }

    /**
     * Adjust a raw model probability using only settled forecasts from the same
     * market and a nearby probability band. Prior weight prevents tiny samples
     * from causing extreme corrections. Returns raw probability if sample < 8.
     */
    fun calibratedProbability(market: String, rawProbability: Double): Double {
        require(rawProbability in 0.0..1.0)
        synchronized(lock) {
            val key = market.trim().lowercase()
            val rows = readRows()
            var hits = 0
            var count = 0
            var predictedSum = 0.0
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                if (!row.optBoolean("settled") || row.optString("market") != key) continue
                val p = row.optDouble("probability", -1.0)
                if (p < 0.0 || abs(p - rawProbability) > 0.10) continue
                count++
                if (row.optBoolean("won")) hits++
                predictedSum += p
            }
            if (count < MIN_SAMPLE) return rawProbability
            val observed = (hits + PRIOR_WEIGHT * rawProbability) / (count + PRIOR_WEIGHT)
            return (rawProbability * (1.0 - BLEND) + observed * BLEND).coerceIn(0.01, 0.99)
        }
    }

    fun stats(): List<LearningStats> = synchronized(lock) {
        val rows = readRows()
        val grouped = mutableMapOf<String, MutableList<Pair<Double, Boolean>>>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            if (!row.optBoolean("settled")) continue
            val market = row.optString("market", "unknown")
            grouped.getOrPut(market) { mutableListOf() }
                .add(row.optDouble("probability") to row.optBoolean("won"))
        }
        grouped.map { (market, values) ->
            val hits = values.count { it.second }
            LearningStats(
                market = market,
                settled = values.size,
                hits = hits,
                observedAccuracy = hits.toDouble() / values.size,
                averagePredictedProbability = values.sumOf { it.first } / values.size,
                brierScore = values.sumOf { (probability, won) ->
                    val outcome = if (won) 1.0 else 0.0
                    (probability - outcome) * (probability - outcome)
                } / values.size,
                logLoss = values.sumOf { (probability, won) ->
                    val p = probability.coerceIn(0.000001, 0.999999)
                    if (won) -kotlin.math.ln(p) else -kotlin.math.ln(1.0 - p)
                } / values.size
            )
        }.sortedByDescending { it.settled }
    }

    /** Clear stored learning history only when the user explicitly requests it. */
    fun clearHistory() {
        synchronized(lock) { prefs.edit().remove(KEY).apply() }
    }

    private fun readRows(): JSONArray = try {
        JSONArray(prefs.getString(KEY, "[]") ?: "[]")
    } catch (_: Exception) {
        JSONArray()
    }

    private fun saveRows(rows: JSONArray) {
        // Keep the most recent records to bound local storage.
        val bounded = JSONArray()
        val start = (rows.length() - MAX_RECORDS).coerceAtLeast(0)
        for (i in start until rows.length()) bounded.put(rows.get(i))
        prefs.edit().putString(KEY, bounded.toString()).apply()
    }

    companion object {
        private const val KEY = "forecast_history"
        private const val MAX_RECORDS = 10000
        private const val MIN_SAMPLE = 8
        private const val PRIOR_WEIGHT = 20.0
        private const val BLEND = 0.25
    }
}
