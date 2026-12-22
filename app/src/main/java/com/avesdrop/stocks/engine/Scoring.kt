package com.avesdrop.stocks.engine

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Personal score for a finished run.
 *
 *  Progress  up to 600  how far you got (log scale toward the goal, or leaderboard position)
 *  Win       +400       finishing the objective
 *  Speed     up to 300  winning faster than a "+100% a year" pace
 *  Discipline up to 200 a shallow worst drawdown, if you finished in profit
 *  Margin calls -25 each (max -150)
 *  Then multiplied by difficulty and time-pressure factors. Abandoned runs score 0.
 */
object Scoring {
    fun title(score: Int): String = when {
        score < 200 -> "Intern"
        score < 500 -> "Day trader"
        score < 800 -> "Portfolio manager"
        score < 1100 -> "Fund manager"
        score < 1500 -> "Market maker"
        else -> "Stock Boss"
    }

    fun parDays(start: Double, goal: Double): Double =
        Cfg.DAYS_PER_YEAR * (ln(goal / start) / ln(2.0))

    private fun logProgress(nw: Double, start: Double, goal: Double): Double =
        if (nw <= start || goal <= start) 0.0 else (ln(nw / start) / ln(goal / start)).coerceIn(0.0, 1.0)

    fun build(sim: Sim, status: Status): RunRecord {
        val s = sim.s
        val a = s.account
        val start = s.initialCash
        val goal = s.goal
        val nw = sim.netWorth()
        val days = max(1L, s.day)
        val board = sim.leaderboard()
        val rank = board.indexOfFirst { it.player } + 1
        val n = board.size

        val lines = ArrayList<ScoreLine>()
        var sum = 0.0
        var score = 0

        if (status != Status.ABANDONED) {
            val bankrupt = status == Status.BANKRUPT
            val progress = when {
                !s.mode.hasGoal -> if (bankrupt || n < 2) 0.0 else 1.0 - (rank - 1).toDouble() / (n - 1)
                bankrupt -> 0.5 * logProgress(a.peakNetWorth, start, goal)
                else -> logProgress(nw, start, goal)
            }
            val progressPts = 600.0 * progress
            lines.add(ScoreLine(if (s.mode.hasGoal) "Progress toward goal" else "Leaderboard position", progressPts))
            sum += progressPts

            if (status == Status.WON) {
                lines.add(ScoreLine("Objective complete", 400.0)); sum += 400.0
                if (s.mode.hasGoal) {
                    val speed = 300.0 * (parDays(start, goal) / days.toDouble()).coerceIn(0.0, 1.0)
                    lines.add(ScoreLine("Speed bonus", speed)); sum += speed
                }
            }
            if (!bankrupt && nw > start) {
                val d = 200.0 * (1.0 - (a.maxDrawdown / 0.6).coerceIn(0.0, 1.0))
                lines.add(ScoreLine("Discipline (worst drop ${(a.maxDrawdown * 100).roundToInt()}%)", d)); sum += d
            }
            if (a.marginCalls > 0) {
                val p = -min(150.0, 25.0 * a.marginCalls)
                lines.add(ScoreLine("Margin calls (${a.marginCalls})", p)); sum += p
            }
            val diffMult = when (s.difficulty) {
                Difficulty.EASY -> 0.8
                Difficulty.NORMAL -> 1.0
                Difficulty.HARD -> 1.25
                Difficulty.CUSTOM ->
                    if (s.mode.hasGoal) (0.7 + 0.15 * Math.log10(goal / start)).coerceIn(0.6, 1.5) else 1.0
            }
            if (abs(diffMult - 1.0) > 1e-9) lines.add(ScoreLine("${s.difficulty.label} difficulty", diffMult, true))
            var total = sum * diffMult
            if (s.mode == GameMode.TIMED_GOAL && s.timeLimitDays > 0) {
                val tp = (0.8 + 0.2 * parDays(start, goal) / s.timeLimitDays).coerceIn(0.8, 1.4)
                lines.add(ScoreLine("Time pressure", tp, true)); total *= tp
            }
            score = max(0.0, total).roundToInt()
        }

        val series = downsample(s.nwLong + nw, 120)
        return RunRecord(
            difficulty = s.difficulty,
            status = status,
            days = s.day,
            finalNetWorth = nw,
            peakNetWorth = max(a.peakNetWorth, nw),
            trades = a.trades,
            endedMs = 0L,
            mode = s.mode,
            startCash = start,
            target = if (s.mode.hasGoal) goal else 0.0,
            timeLimitDays = s.timeLimitDays,
            maxDrawdown = a.maxDrawdown,
            marginCalls = a.marginCalls,
            feesPaid = a.feesPaid,
            interestPaid = a.interestPaid,
            overheadPaid = a.overheadPaid,
            realizedPnl = a.realizedPnl,
            rank = rank,
            participants = n,
            score = score,
            title = title(score),
            breakdown = lines,
            board = board,
            nwSeries = series,
        )
    }

    private fun downsample(src: List<Double>, max: Int): List<Double> {
        if (src.size <= max) return src.toList()
        val out = ArrayList<Double>(max)
        for (i in 0 until max) out.add(src[(i.toLong() * (src.size - 1) / (max - 1)).toInt()])
        return out
    }
}
