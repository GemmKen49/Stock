package com.avesdrop.stocks.data

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.avesdrop.stocks.StockApp
import com.avesdrop.stocks.engine.GameSetup
import com.avesdrop.stocks.engine.Status
import com.avesdrop.stocks.engine.TradeResult
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GameViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as StockApp).repo

    val snapshot = repo.snapshot
    val history = repo.runHistory
    val ready = repo.ready

    private val _banners = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val banners: SharedFlow<String> = _banners.asSharedFlow()

    init {
        viewModelScope.launch {
            repo.init()
            if (repo.snapshot.value?.status == Status.PLAYING) Scheduler.ensure(getApplication<Application>())
        }
    }

    /** Foreground clock: runs while the screen is visible and catches up the sim in real time. */
    suspend fun runLoop() {
        repo.foreground = true
        try {
            while (true) {
                val alerts = repo.advance()
                // One calm toast per batch, however many alerts piled up.
                if (alerts.size == 1) _banners.tryEmit(alerts[0])
                else if (alerts.size > 1) _banners.tryEmit("${alerts.size} alerts. Latest: ${alerts.last()}")
                delay(400)
            }
        } finally {
            withContext(NonCancellable) {
                repo.flush()
                repo.foreground = false
            }
        }
    }

    fun start(setup: GameSetup) {
        viewModelScope.launch {
            repo.newGame(setup)
            Scheduler.ensure(getApplication<Application>())
        }
    }

    fun trade(ticker: String, qty: Long, onResult: (TradeResult) -> Unit) {
        viewModelScope.launch { onResult(repo.trade(ticker, qty)) }
    }

    fun protect(ticker: String, stop: Double?, target: Double?, onResult: (TradeResult) -> Unit) {
        viewModelScope.launch { onResult(repo.protect(ticker, stop, target)) }
    }

    fun abandon() {
        viewModelScope.launch {
            repo.abandon()
            Scheduler.cancel(getApplication<Application>())
        }
    }

    fun dismissEnd() {
        viewModelScope.launch {
            repo.dismissEnd()
            Scheduler.cancel(getApplication<Application>())
        }
    }
}
