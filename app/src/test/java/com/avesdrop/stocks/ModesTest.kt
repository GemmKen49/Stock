package com.avesdrop.stocks

import com.avesdrop.stocks.engine.Cfg
import com.avesdrop.stocks.engine.Difficulty
import com.avesdrop.stocks.engine.GameMode
import com.avesdrop.stocks.engine.GameSetup
import com.avesdrop.stocks.engine.Scoring
import com.avesdrop.stocks.engine.SetupOptions
import com.avesdrop.stocks.engine.Sim
import com.avesdrop.stocks.engine.Snapshots
import com.avesdrop.stocks.engine.Status
import com.avesdrop.stocks.engine.World
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModesTest {
    private fun sim(setup: GameSetup, seed: Long = 5L) = Sim(World.newGame(seed, setup, 0L))

    @Test
    fun customGoalMustBeAtLeastFiftyPercentAboveStart() {
        val bad = GameSetup(Difficulty.CUSTOM, GameMode.GOAL, 10_000.0, 11_000.0, 0).validated()
        assertEquals(15_000.0, bad.target, 1e-9)
        val low = GameSetup(Difficulty.CUSTOM, GameMode.GOAL, 1.0, 1e12, 0).validated()
        assertEquals(SetupOptions.MIN_CASH, low.startCash, 1e-9)
        assertEquals(1e12, low.target, 1.0)
        for (c in SetupOptions.cashOptions) {
            val goals = SetupOptions.goalOptions(c)
            assertTrue(goals.isNotEmpty())
            assertTrue(goals.all { it >= c * 1.5 - 1e-6 })
        }
        assertTrue(SetupOptions.cashOptions.first() == SetupOptions.MIN_CASH)
        assertTrue(SetupOptions.cashOptions.last() == SetupOptions.MAX_CASH)
    }

    @Test
    fun presetsIgnoreCustomNumbersAndTimeIsClamped() {
        val s = GameSetup(Difficulty.HARD, GameMode.TIMED_GOAL, 999_999.0, 5.0, 1).validated()
        assertEquals(Difficulty.HARD.startCash, s.startCash, 1e-9)
        assertEquals(Difficulty.HARD.target, s.target, 1e-9)
        assertEquals(SetupOptions.MIN_DAYS, s.timeLimitDays)
        assertEquals(0, GameSetup(Difficulty.NORMAL, GameMode.GOAL, 0.0, 0.0, 500).validated().timeLimitDays)
    }

    @Test
    fun runClockStartsAfterWarmupAndBaselinesAreEven() {
        val sm = sim(GameSetup.preset(Difficulty.NORMAL, GameMode.TIMED_RANK, 1.0))
        assertEquals(0L, sm.s.day)
        val snap = Snapshots.build(sm)
        assertEquals(0L, snap.day)
        assertTrue(snap.traders.all { kotlin.math.abs(it.returnPct) < 1e-9 })
        assertEquals(252L, snap.daysLeft)
        assertEquals(1, snap.rank.coerceAtLeast(1))
    }

    @Test
    fun timedGoalEndsAsTimeUpWhenGoalIsNotReached() {
        val setup = GameSetup(Difficulty.CUSTOM, GameMode.TIMED_GOAL, 10_000.0, 100_000_000.0, SetupOptions.MIN_DAYS).validated()
        val sm = sim(setup)
        var n = 0
        val limit = SetupOptions.MIN_DAYS * Cfg.TICKS_PER_DAY + 5
        while (sm.s.status == Status.PLAYING && n++ < limit) sm.step(true)
        assertEquals(Status.TIMEUP, sm.s.status)
        val rec = sm.s.record!!
        assertEquals(GameMode.TIMED_GOAL, rec.mode)
        assertEquals(SetupOptions.MIN_DAYS.toLong(), rec.days)
        assertTrue(rec.score >= 0)
        assertTrue(rec.board.size == 17 && rec.board.count { it.player } == 1)
    }

    @Test
    fun timedRankWinsOnlyWhenFirst() {
        val setup = GameSetup.preset(Difficulty.NORMAL, GameMode.TIMED_RANK, 0.5)
        val sm = sim(setup)
        val limit = setup.timeLimitDays * Cfg.TICKS_PER_DAY + 5
        var n = 0
        while (sm.s.status == Status.PLAYING && n++ < limit) sm.step(true)
        assertTrue(sm.s.status == Status.WON || sm.s.status == Status.TIMEUP || sm.s.status == Status.BANKRUPT)
        val rec = sm.s.record!!
        if (sm.s.status == Status.WON) assertEquals(1, rec.rank)
        if (sm.s.status == Status.TIMEUP) assertTrue(rec.rank > 1)
        assertEquals(17, rec.participants)
        assertEquals(0.0, rec.target, 1e-9)
    }

    @Test
    fun noGoalMeansHugeNetWorthDoesNotWinTimedRank() {
        val setup = GameSetup.preset(Difficulty.NORMAL, GameMode.TIMED_RANK, 1.0)
        val sm = sim(setup)
        sm.s.account.cash = 1e12
        repeat(60) { sm.step(true) }
        assertEquals(Status.PLAYING, sm.s.status)
    }

    @Test
    fun scoringOrdersOutcomesSensibly() {
        val won = sim(GameSetup.preset(Difficulty.NORMAL, GameMode.GOAL))
        won.s.account.cash = Difficulty.NORMAL.target + 5.0
        won.step(true)
        assertEquals(Status.WON, won.s.status)
        val w = won.s.record!!

        val broke = sim(GameSetup.preset(Difficulty.NORMAL, GameMode.GOAL))
        broke.s.account.cash = -1_000_000.0
        broke.step(true)
        assertEquals(Status.BANKRUPT, broke.s.status)
        val b = broke.s.record!!

        val quit = sim(GameSetup.preset(Difficulty.NORMAL, GameMode.GOAL))
        quit.abandon()
        val q = quit.s.record!!

        assertTrue(w.score > b.score)
        assertEquals(0, q.score)
        assertEquals(Scoring.title(w.score), w.title)
        assertTrue(w.breakdown.any { it.label.startsWith("Objective") })
    }

    @Test
    fun oldSavesWithoutNewFieldsStillResolveGoalAndCash() {
        val s = World.newGame(2, Difficulty.EASY, 0L)
        s.startCash = 0.0; s.target = 0.0
        assertEquals(Difficulty.EASY.startCash, s.initialCash, 1e-9)
        assertEquals(Difficulty.EASY.target, s.goal, 1e-9)
        assertFalse(s.mode.timed)
    }
}
