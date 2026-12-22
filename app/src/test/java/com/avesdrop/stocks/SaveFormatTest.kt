package com.avesdrop.stocks

import com.avesdrop.stocks.engine.Difficulty
import com.avesdrop.stocks.engine.GameMode
import com.avesdrop.stocks.engine.GameSetup
import com.avesdrop.stocks.engine.GameState
import com.avesdrop.stocks.engine.SetupOptions
import com.avesdrop.stocks.engine.RunHistory
import com.avesdrop.stocks.engine.RunRecord
import com.avesdrop.stocks.engine.Sim
import com.avesdrop.stocks.engine.Status
import com.avesdrop.stocks.engine.TradeResult
import com.avesdrop.stocks.engine.World
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The save file must capture the *entire* state: a reloaded game has to evolve identically. */
class SaveFormatTest {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        allowSpecialFloatingPointValues = true
    }

    @Test
    fun savedGameContinuesIdentically() {
        val a = World.newGame(9, Difficulty.HARD, 123L)
        val simA = Sim(a)
        val st = a.stocks.first()
        assertTrue(simA.playerTrade(st.ticker, 10) is TradeResult.Ok)
        simA.setProtection(st.ticker, st.price * 0.8, st.price * 1.5)
        repeat(700) { simA.step(true) }

        val text = json.encodeToString(GameState.serializer(), a)
        val b = json.decodeFromString(GameState.serializer(), text)
        val simB = Sim(b)
        repeat(1500) {
            simA.step(true)
            simB.step(true)
        }
        assertEquals(a.tick, b.tick)
        assertEquals(simA.netWorth(), simB.netWorth(), 0.0)
        assertEquals(a.index, b.index, 0.0)
        assertEquals(a.news.size, b.news.size)
        assertEquals(a.log.size, b.log.size)
        for (i in a.stocks.indices) {
            assertEquals(a.stocks[i].ticker, b.stocks[i].ticker)
            assertEquals(a.stocks[i].price, b.stocks[i].price, 0.0)
        }
        for (i in a.traders.indices) assertEquals(a.traders[i].cash, b.traders[i].cash, 0.0)
    }

    @Test
    fun historyRoundTrips() {
        val h = RunHistory(mutableListOf(RunRecord(Difficulty.EASY, Status.WON, 400, 600_000.0, 650_000.0, 120, 99L)))
        val back = json.decodeFromString(RunHistory.serializer(), json.encodeToString(RunHistory.serializer(), h))
        assertEquals(1, back.runs.size)
        assertEquals(Status.WON, back.runs[0].status)
    }

    @Test
    fun timedRunAndFinishedRecordRoundTrip() {
        val setup = GameSetup(Difficulty.CUSTOM, GameMode.TIMED_GOAL, 5_000.0, 50_000.0, SetupOptions.MIN_DAYS).validated()
        val state = World.newGame(4, setup, 0L)
        val sim = Sim(state)
        sim.abandon()
        val back = json.decodeFromString(GameState.serializer(), json.encodeToString(GameState.serializer(), state))
        assertEquals(GameMode.TIMED_GOAL, back.mode)
        assertEquals(5_000.0, back.initialCash, 0.0)
        assertEquals(50_000.0, back.goal, 0.0)
        assertEquals(SetupOptions.MIN_DAYS, back.timeLimitDays)
        assertEquals(state.runStartTick, back.runStartTick)
        assertEquals(16, back.record!!.board.size - 1)
        assertEquals(Status.ABANDONED, back.record!!.status)
    }

    @Test
    fun savesFromBeforeModesStillLoad() {
        val state = World.newGame(6, Difficulty.NORMAL, 0L)
        val text = json.encodeToString(GameState.serializer(), state)
        val stripped = Json.parseToJsonElement(text).jsonObject.filterKeys {
            it !in setOf("mode", "startCash", "target", "timeLimitDays", "runStartTick", "nwLong", "nwStride", "record")
        }
        val old = json.decodeFromString(GameState.serializer(), JsonObject(stripped).toString())
        assertEquals(GameMode.GOAL, old.mode)
        assertEquals(Difficulty.NORMAL.startCash, old.initialCash, 0.0)
        assertEquals(Difficulty.NORMAL.target, old.goal, 0.0)
    }
}
