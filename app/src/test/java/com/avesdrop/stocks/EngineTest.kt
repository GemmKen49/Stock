package com.avesdrop.stocks

import com.avesdrop.stocks.engine.Archetype
import com.avesdrop.stocks.engine.Cfg
import com.avesdrop.stocks.engine.Difficulty
import com.avesdrop.stocks.engine.NewsKind
import com.avesdrop.stocks.engine.Sim
import com.avesdrop.stocks.engine.Snapshots
import com.avesdrop.stocks.engine.Status
import com.avesdrop.stocks.engine.TradeResult
import com.avesdrop.stocks.engine.World
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineTest {
    private fun newSim(seed: Long = 3L, d: Difficulty = Difficulty.NORMAL): Sim = Sim(World.newGame(seed, d, 0L))

    @Test
    fun worldHasExpectedShape() {
        val s = World.newGame(1, Difficulty.NORMAL, 0L)
        assertEquals(24, s.stocks.size)
        assertEquals(16, s.traders.size)
        assertEquals(24, s.stocks.map { it.ticker }.toSet().size)
        assertEquals(24, s.stocks.map { it.name }.toSet().size)
        assertTrue(s.stocks.all { it.price > 0 && it.intraday.isNotEmpty() && it.daily.isNotEmpty() })
        assertEquals(Status.PLAYING, s.status)
        assertEquals(Difficulty.NORMAL.startCash, s.account.cash, 1e-9)
        assertTrue(s.news.isNotEmpty())
    }

    @Test
    fun longRunStaysFiniteAndSane() {
        for (seed in 1L..3L) {
            val sim = newSim(seed)
            repeat(4 * 252 * Cfg.TICKS_PER_DAY) {
                sim.step(false)
                if (it % 50 == 0) {
                    for (st in sim.s.stocks) {
                        assertTrue(st.price.isFinite() && st.price > 0.0)
                        assertTrue(st.fair.isFinite() && st.fair > 0.0)
                    }
                }
            }
            assertTrue(sim.s.index.isFinite() && sim.s.index > 1.0)
            assertEquals(24, sim.s.stocks.size)
            assertEquals(24, sim.s.stocks.map { it.ticker }.toSet().size)
        }
    }

    @Test
    fun batchingDoesNotChangeTheOutcome() {
        val a = World.newGame(5, Difficulty.NORMAL, 1000L)
        val b = World.newGame(5, Difficulty.NORMAL, 1000L)
        Sim(a).advance(1000L + 3000 * Cfg.TICK_MS)
        val sb = Sim(b)
        for (k in 1..30) sb.advance(1000L + k * 100 * Cfg.TICK_MS)
        assertEquals(a.tick, b.tick)
        for (i in a.stocks.indices) assertEquals(a.stocks[i].price, b.stocks[i].price, 0.0)
    }

    @Test
    fun clockGoingBackwardsDoesNotFreezeTheGame() {
        val s = World.newGame(5, Difficulty.NORMAL, 10_000_000L)
        val sim = Sim(s)
        assertEquals(0, sim.advance(5_000_000L))
        assertEquals(5_000_000L, s.lastTickMs)
        assertEquals(2, sim.advance(5_000_000L + 2 * Cfg.TICK_MS))
    }

    @Test
    fun leverageIsCappedAndRoundTripCostsMoney() {
        val sim = newSim()
        val st = sim.s.stocks.first { it.archetype == Archetype.BLUE_CHIP }
        val max = sim.maxQuantity(st.ticker, true)
        assertTrue(max > 0)
        assertTrue(sim.playerTrade(st.ticker, max) is TradeResult.Ok)
        assertTrue(sim.playerTrade(st.ticker, max / 10 + 5) is TradeResult.Fail)
        assertTrue(sim.grossExposure() <= Cfg.MAX_LEVERAGE * sim.netWorth() + 1.0)
        assertTrue(sim.playerTrade(st.ticker, -max) is TradeResult.Ok)
        assertTrue(sim.s.account.positions.isEmpty())
        assertTrue(sim.netWorth() < Difficulty.NORMAL.startCash)
        assertTrue(sim.s.account.feesPaid > 0.0)
    }

    @Test
    fun shortingProfitsWhenPriceFalls() {
        val sim = newSim()
        val st = sim.s.stocks.first { it.archetype == Archetype.BLUE_CHIP }
        val q = (sim.netWorth() / st.price).toLong().coerceAtLeast(1L)
        assertTrue(sim.playerTrade(st.ticker, -q) is TradeResult.Ok)
        assertTrue(sim.s.account.positions.getValue(st.ticker).shares < 0)
        val before = sim.netWorth()
        st.price *= 0.9
        assertTrue(sim.netWorth() > before)
        assertTrue(sim.playerTrade(st.ticker, q) is TradeResult.Ok)
        assertTrue(sim.s.account.positions.isEmpty())
        assertTrue(sim.s.account.realizedPnl > 0.0)
    }

    @Test
    fun stopLossSellsOnAGapDown() {
        val sim = newSim()
        val st = sim.s.stocks.first { it.archetype == Archetype.BLUE_CHIP }
        assertTrue(sim.playerTrade(st.ticker, 40) is TradeResult.Ok)
        assertTrue(sim.setProtection(st.ticker, st.price * 0.9, null) is TradeResult.Ok)
        assertTrue(sim.setProtection(st.ticker, st.price * 1.1, null) is TradeResult.Fail)
        st.price *= 0.75
        sim.step(true)
        assertFalse(sim.s.account.positions.containsKey(st.ticker))
        assertTrue(sim.s.log.any { it.text.contains("Stop-loss") })
    }

    @Test
    fun marginCallLiquidatesPartiallyAndRestoresTheRatio() {
        val sim = newSim()
        val st = sim.s.stocks.first { it.archetype == Archetype.BLUE_CHIP }
        val max = sim.maxQuantity(st.ticker, true)
        assertTrue(sim.playerTrade(st.ticker, max) is TradeResult.Ok)
        st.price *= 0.82
        sim.step(true)
        assertEquals(Status.PLAYING, sim.s.status)
        assertEquals(1, sim.s.account.marginCalls)
        val left = sim.s.account.positions[st.ticker]?.shares ?: 0L
        assertTrue(left in 1 until max)
        assertTrue(sim.marginRatio() >= Cfg.MAINTENANCE)
    }

    @Test
    fun idlePlayerEventuallyGoesBankrupt() {
        val sim = newSim(9)
        var guard = 0
        while (sim.s.status == Status.PLAYING && guard++ < 40 * 252 * Cfg.TICKS_PER_DAY) sim.step(true)
        assertEquals(Status.BANKRUPT, sim.s.status)
        assertTrue(sim.s.news.any { it.kind == NewsKind.SYSTEM })
        val before = sim.s.tick
        sim.step(true)
        sim.advance(Long.MAX_VALUE / 4)
        assertEquals(before + 1, sim.s.tick)
    }

    @Test
    fun reachingTheTargetWins() {
        val sim = newSim()
        sim.s.account.cash = Difficulty.NORMAL.target + 5.0
        sim.step(true)
        assertEquals(Status.WON, sim.s.status)
    }

    @Test
    fun bankruptStockIsDelistedAndReplaced() {
        val sim = newSim()
        val st = sim.s.stocks.first { it.archetype == Archetype.PENNY }
        val ticker = st.ticker
        assertTrue(sim.playerTrade(ticker, 100) is TradeResult.Ok)
        st.distressAt = sim.s.tick + 1
        st.willFail = true
        sim.step(true)
        assertEquals(24, sim.s.stocks.size)
        assertTrue(sim.s.stocks.none { it.ticker == ticker })
        assertFalse(sim.s.account.positions.containsKey(ticker))
        assertTrue(sim.s.news.any { it.headline.contains("bankruptcy") })
    }

    @Test
    fun snapshotIsConsistentWithTheEngine() {
        val sim = newSim()
        repeat(300) { sim.step(true) }
        val snap = Snapshots.build(sim)
        assertEquals(sim.netWorth(), snap.netWorth, 1e-6)
        assertEquals(24, snap.stocks.size)
        assertEquals(16, snap.traders.size)
        assertTrue(snap.fear in 0.0..100.0)
        assertTrue(snap.rank in 1..17)
        assertNotEquals("", snap.mood)
    }
}
