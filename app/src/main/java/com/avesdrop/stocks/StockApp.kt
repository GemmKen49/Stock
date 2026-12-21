package com.avesdrop.stocks

import android.app.Application
import com.avesdrop.stocks.data.GameRepository
import com.avesdrop.stocks.data.Notifier

class StockApp : Application() {
    val repo: GameRepository by lazy { GameRepository(this) }

    override fun onCreate() {
        super.onCreate()
        Notifier.ensureChannel(this)
    }
}
