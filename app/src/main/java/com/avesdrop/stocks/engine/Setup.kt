package com.avesdrop.stocks.engine

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/** Everything the player chooses before entering a run. */
data class GameSetup(
    val difficulty: Difficulty,
    val mode: GameMode,
    val startCash: Double,
    val target: Double,
    val timeLimitDays: Int,
) {
    /** Returns a copy that obeys every rule. Presets always use their own bankroll and goal. */
    fun validated(): GameSetup {
        val cash0 = if (difficulty == Difficulty.CUSTOM) startCash else difficulty.startCash
        val goal0 = if (difficulty == Difficulty.CUSTOM) target else difficulty.target
        val cash = cash0.coerceIn(SetupOptions.MIN_CASH, SetupOptions.MAX_CASH)
        val goal = max(goal0, cash * SetupOptions.MIN_GOAL_FACTOR)
        val days = if (mode.timed) timeLimitDays.coerceIn(SetupOptions.MIN_DAYS, SetupOptions.MAX_DAYS) else 0
        return GameSetup(difficulty, mode, cash, goal, days)
    }

    /** Annual growth needed to reach the goal in the time limit (null without both). */
    val requiredAnnualGrowth: Double?
        get() = if (mode.hasGoal && mode.timed && timeLimitDays > 0) {
            Math.exp(ln(target / startCash) * Cfg.DAYS_PER_YEAR / timeLimitDays) - 1.0
        } else null

    companion object {
        fun preset(d: Difficulty, mode: GameMode, years: Double = 3.0): GameSetup =
            GameSetup(d, mode, d.startCash, d.target, if (mode.timed) Math.round(years * Cfg.DAYS_PER_YEAR).toInt() else 0).validated()
    }
}

object SetupOptions {
    const val MIN_CASH = 1_000.0
    const val MAX_CASH = 1_000_000.0
    /** The goal must be at least 50% above the starting cash. */
    const val MIN_GOAL_FACTOR = 1.5
    val MIN_DAYS = (0.5 * Cfg.DAYS_PER_YEAR).toInt()
    val MAX_DAYS = (10 * Cfg.DAYS_PER_YEAR).toInt()

    private val mantissas = listOf(1.0, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 7.5)

    private fun ladder(fromExp: Int, toExp: Int): List<Double> {
        val out = ArrayList<Double>()
        var e = fromExp
        var scale = 1.0
        repeat(fromExp) { scale *= 10.0 }
        while (e <= toExp) {
            for (m in mantissas) out.add(m * scale)
            scale *= 10.0
            e++
        }
        return out
    }

    val cashOptions: List<Double> = (ladder(3, 5) + MAX_CASH).distinct().sorted()
    val goalOptionsAll: List<Double> = (ladder(3, 7) + 100_000_000.0).distinct().sorted()
    val yearOptions: List<Double> = (1..20).map { it * 0.5 }

    /** Goal choices that are at least 50% above [start]. */
    fun goalOptions(start: Double): List<Double> =
        goalOptionsAll.filter { it >= start * MIN_GOAL_FACTOR - 1e-6 }

    /** Smallest allowed goal at or above [start]*1.5, snapped to the ladder. */
    fun nearestGoal(start: Double, wanted: Double): Double {
        val opts = goalOptions(start)
        return opts.firstOrNull { it >= wanted - 1e-6 } ?: opts.last()
    }

    fun days(years: Double): Int = Math.round(years * Cfg.DAYS_PER_YEAR).toInt()
    fun clampDays(d: Int): Int = min(MAX_DAYS, max(MIN_DAYS, d))
}
