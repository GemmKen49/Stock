package com.avesdrop.stocks.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.avesdrop.stocks.StockApp
import java.util.concurrent.TimeUnit

/** Wakes up periodically so the market keeps running (and alerts you) while the app is closed. */
class TickWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = (applicationContext as StockApp).repo
        repo.init()
        val alerts = repo.advance(System.currentTimeMillis(), consumeAlerts = !repo.foreground)
        Notifier.post(applicationContext, alerts)
        return Result.success()
    }
}

object Scheduler {
    private const val NAME = "market_tick"

    fun ensure(context: Context) {
        val req = PeriodicWorkRequestBuilder<TickWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(NAME)
    }
}
