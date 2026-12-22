package com.avesdrop.stocks.data

import android.content.Context
import com.avesdrop.stocks.engine.GameSetup
import com.avesdrop.stocks.engine.GameState
import com.avesdrop.stocks.engine.RunRecord
import com.avesdrop.stocks.engine.Sim
import com.avesdrop.stocks.engine.Snapshot
import com.avesdrop.stocks.engine.Snapshots
import com.avesdrop.stocks.engine.Status
import com.avesdrop.stocks.engine.TradeResult
import com.avesdrop.stocks.engine.World
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.random.Random

/**
 * Owns the one-and-only run. The simulation is a pure function of wall-clock time, so the same code path
 * serves the foreground UI loop and the background worker: [advance] catches up to "now".
 */
class GameRepository(context: Context) {
    private val store = GameStore(context.applicationContext.filesDir)
    private val mutex = Mutex()
    private var sim: Sim? = null
    private var loaded = false
    private var lastSaveMs = 0L
    private var history: MutableList<RunRecord> = mutableListOf()

    private val _snapshot = MutableStateFlow<Snapshot?>(null)
    val snapshot: StateFlow<Snapshot?> = _snapshot.asStateFlow()

    private val _history = MutableStateFlow<List<RunRecord>>(emptyList())
    val runHistory: StateFlow<List<RunRecord>> = _history.asStateFlow()

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    /** True while the UI is on screen; the worker then leaves alerts to the in-app banners. */
    @Volatile
    var foreground: Boolean = false

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        history = store.loadHistory()
        _history.value = history.toList()
        store.load()?.let { sim = Sim(it) }
    }

    suspend fun init() = withContext(Dispatchers.Default) {
        mutex.withLock {
            ensureLoaded()
            sim?.let { _snapshot.value = Snapshots.build(it) }
            _ready.value = true
        }
    }

    /** Catch the simulation up to [nowMs]. Returns alert texts that have not yet been shown (when [consumeAlerts]). */
    suspend fun advance(nowMs: Long = System.currentTimeMillis(), consumeAlerts: Boolean = true): List<String> =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                ensureLoaded()
                val sm = sim
                if (sm == null) {
                    emptyList<String>()
                } else {
                    val n = sm.advance(nowMs)
                    val alerts = if (consumeAlerts) takeAlerts(sm.s) else emptyList<String>()
                    val ended = archiveIfEnded(sm.s)
                    if (n > 0 || ended || alerts.isNotEmpty()) {
                        _snapshot.value = Snapshots.build(sm)
                        if (ended || nowMs - lastSaveMs > 10_000L) saveLocked(sm.s, nowMs)
                    }
                    alerts
                }
            }
        }

    suspend fun flush() = withContext(Dispatchers.Default) {
        mutex.withLock { sim?.let { saveLocked(it.s, System.currentTimeMillis()) } }
    }

    suspend fun newGame(setup: GameSetup) = withContext(Dispatchers.Default) {
        mutex.withLock {
            ensureLoaded()
            val now = System.currentTimeMillis()
            val state = World.newGame(Random.nextLong(), setup, now)
            val sm = Sim(state)
            sim = sm
            saveLocked(state, now)
            _snapshot.value = Snapshots.build(sm)
        }
    }

    suspend fun trade(ticker: String, qty: Long): TradeResult = withContext(Dispatchers.Default) {
        mutex.withLock {
            val sm = sim
            if (sm == null) {
                TradeResult.Fail("No active run.")
            } else {
                val now = System.currentTimeMillis()
                sm.advance(now)
                val result = sm.playerTrade(ticker, qty)
                archiveIfEnded(sm.s)
                _snapshot.value = Snapshots.build(sm)
                saveLocked(sm.s, now)
                result
            }
        }
    }

    suspend fun protect(ticker: String, stop: Double?, target: Double?): TradeResult = withContext(Dispatchers.Default) {
        mutex.withLock {
            val sm = sim
            if (sm == null) {
                TradeResult.Fail("No active run.")
            } else {
                val now = System.currentTimeMillis()
                sm.advance(now)
                val result = sm.setProtection(ticker, stop, target)
                _snapshot.value = Snapshots.build(sm)
                saveLocked(sm.s, now)
                result
            }
        }
    }

    suspend fun abandon() = withContext(Dispatchers.Default) {
        mutex.withLock {
            val sm = sim
            if (sm != null) {
                sm.advance(System.currentTimeMillis())
                sm.abandon()
                archiveIfEnded(sm.s)
                _snapshot.value = Snapshots.build(sm)
                saveLocked(sm.s, System.currentTimeMillis())
            }
        }
    }

    /** Leave the end-of-run screen: the finished run is already in history, so clear the save slot. */
    suspend fun dismissEnd() = withContext(Dispatchers.Default) {
        mutex.withLock {
            val sm = sim
            if (sm != null && sm.s.status != Status.PLAYING) {
                sim = null
                store.delete()
                _snapshot.value = null
            }
        }
    }

    // ---- internals (call with the mutex held) ----

    private fun saveLocked(state: GameState, nowMs: Long) {
        try {
            store.save(state)
            lastSaveMs = nowMs
        } catch (e: Exception) {
            // Disk full or similar: keep playing from memory; the next save attempt will retry.
        }
    }

    private fun takeAlerts(s: GameState): List<String> {
        val items = ArrayList<Pair<Long, String>>()
        for (n in s.news) if (n.important && n.id > s.lastNotifiedId) items.add(n.id to n.headline)
        for (l in s.log) if (l.important && l.id > s.lastNotifiedId) items.add(l.id to l.text)
        s.lastNotifiedId = s.nextId - 1
        return items.sortedBy { it.first }.map { it.second }.distinct()
    }

    private fun archiveIfEnded(s: GameState): Boolean {
        if (s.status == Status.PLAYING || s.archived) return false
        s.archived = true
        // Runs that ended before scoring existed (old saves) have no record; fall back to the basics.
        val rec = s.record ?: RunRecord(
            difficulty = s.difficulty,
            status = s.status,
            days = s.endTick.coerceAtLeast(0L) / com.avesdrop.stocks.engine.Cfg.TICKS_PER_DAY,
            finalNetWorth = s.endNetWorth,
            peakNetWorth = s.account.peakNetWorth,
            trades = s.account.trades,
            endedMs = 0L,
        )
        rec.endedMs = System.currentTimeMillis()
        history.add(rec)
        try {
            store.saveHistory(history)
        } catch (e: Exception) {
            // Non-fatal: history is cosmetic.
        }
        _history.value = history.toList()
        return true
    }
}
