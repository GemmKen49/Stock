package com.avesdrop.stocks.engine

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max

/** Immutable, UI-friendly view of the game. Built from the mutable engine state at emit time. */

data class OwnerView(val name: String, val type: TraderType, val value: Double)

data class StockView(
    val ticker: String,
    val name: String,
    val sector: Sector,
    val archetype: Archetype,
    val price: Double,
    val prevClose: Double,
    val dayChange: Double,
    val intraday: List<Double>,
    val daily: List<Double>,
    val hype: Double,
    val depth: Double,
    val volatility: Double,
    val distressed: Boolean,
    val heldShares: Long,
    val avgCost: Double,
    val stop: Double?,
    val target: Double?,
    val owners: List<OwnerView>,
    val maxBuy: Long,
    val maxShort: Long,
)

data class PositionView(
    val ticker: String,
    val name: String,
    val shares: Long,
    val avgCost: Double,
    val price: Double,
    val value: Double,
    val pnl: Double,
    val pnlPct: Double,
    val stop: Double?,
    val target: Double?,
) {
    val isShort: Boolean get() = shares < 0
}

data class ActionView(val day: Long, val text: String)

data class TraderView(
    val id: Int,
    val name: String,
    val type: TraderType,
    val netWorth: Double,
    val returnPct: Double,
    val cash: Double,
    val holdings: List<Pair<String, Double>>,
    val actions: List<ActionView>,
    val nwDaily: List<Double>,
    val generation: Int,
)

data class NewsView(
    val id: Long,
    val day: Long,
    val headline: String,
    val ticker: String?,
    val sector: Sector?,
    val sentiment: Int,
    val kind: NewsKind,
    val important: Boolean,
)

data class LogView(val id: Long, val day: Long, val text: String, val kind: LogKind, val important: Boolean)

data class AccountView(
    val cash: Double,
    val netWorth: Double,
    val gross: Double,
    val marginRatio: Double,
    val leverage: Double,
    val buyingPower: Double,
    val feesPaid: Double,
    val interestPaid: Double,
    val overheadPaid: Double,
    val realizedPnl: Double,
    val trades: Int,
    val marginCalls: Int,
    val peakNetWorth: Double,
    val dailyOverhead: Double,
)

data class Snapshot(
    val status: Status,
    val difficulty: Difficulty,
    val day: Long,
    val tickInDay: Int,
    val netWorth: Double,
    val target: Double,
    val startCash: Double,
    val progress: Double,
    val account: AccountView,
    val stocks: List<StockView>,
    val positions: List<PositionView>,
    val traders: List<TraderView>,
    val news: List<NewsView>,
    val log: List<LogView>,
    val index: Double,
    val indexIntraday: List<Double>,
    val indexDaily: List<Double>,
    val fear: Double,
    val mood: String,
    val nwIntraday: List<Double>,
    val nwDaily: List<Double>,
    val rank: Int,
    val marginWarning: Boolean,
    val endTick: Long,
    val endNetWorth: Double,
    val lastNotifiedId: Long,
    val mode: GameMode,
    val timeLimitDays: Int,
    /** Trading days remaining, or -1 when the run has no time limit. */
    val daysLeft: Long,
    val participants: Int,
    val record: RunRecord?,
) {
    val year: Long get() = day / 252 + 1
    val dayOfYear: Long get() = day % 252 + 1
}

object Snapshots {
    fun moodOf(fear: Double): String = when {
        fear < 25 -> "Calm"
        fear < 45 -> "Uneasy"
        fear < 65 -> "Nervous"
        fear < 85 -> "Fearful"
        else -> "PANIC"
    }

    fun build(sim: Sim): Snapshot {
        val s = sim.s
        val ai = TraderAI(sim)
        val a = s.account
        val nw = sim.netWorth()
        val gross = sim.grossExposure()

        val traderViews = s.traders.map { t ->
            val tnw = ai.netWorth(t)
            TraderView(
                id = t.id,
                name = t.name,
                type = t.type,
                netWorth = tnw,
                returnPct = tnw / (if (t.baseNw > 0.0) t.baseNw else t.startCapital) - 1.0,
                cash = t.cash,
                holdings = t.holdings.entries
                    .map { (tk, sh) -> tk to sh * (sim.stock(tk)?.price ?: 0.0) }
                    .filter { it.second > 0.0 }
                    .sortedByDescending { it.second },
                actions = t.actions.asReversed().map { ActionView(s.dayOf(it.tick), it.text) },
                nwDaily = t.nwDaily.toList(),
                generation = t.generation,
            )
        }

        val stockViews = s.stocks.map { st ->
            val pos = a.positions[st.ticker]
            val owners = s.traders.mapNotNull { t ->
                val sh = t.holdings[st.ticker] ?: return@mapNotNull null
                val v = sh * st.price
                if (v < 1000.0) null else OwnerView(t.name, t.type, v)
            }.sortedByDescending { it.value }.take(6)
            StockView(
                ticker = st.ticker,
                name = st.name,
                sector = st.sector,
                archetype = st.archetype,
                price = st.price,
                prevClose = st.prevClose,
                dayChange = if (st.prevClose > 0) st.price / st.prevClose - 1.0 else 0.0,
                intraday = st.intraday.toList(),
                daily = st.daily.toList(),
                hype = st.hype,
                depth = st.depth,
                volatility = st.sigma,
                distressed = st.distressAt > 0,
                heldShares = pos?.shares ?: 0L,
                avgCost = pos?.avgCost ?: 0.0,
                stop = pos?.stop,
                target = pos?.target,
                owners = owners,
                maxBuy = sim.maxQuantity(st.ticker, true),
                maxShort = sim.maxQuantity(st.ticker, false),
            )
        }

        val positionViews = a.positions.values.mapNotNull { p ->
            val st = sim.stock(p.ticker) ?: return@mapNotNull null
            val value = p.shares * st.price
            val pnl = p.shares * (st.price - p.avgCost)
            val basis = abs(p.shares) * p.avgCost
            PositionView(
                p.ticker, st.name, p.shares, p.avgCost, st.price, value, pnl,
                if (basis > 0) pnl / basis else 0.0, p.stop, p.target,
            )
        }.sortedByDescending { abs(it.value) }

        val fear = sim.fearIndex()
        val ratio = sim.marginRatio()
        val start = s.initialCash
        val goal = s.goal
        val progress = if (nw <= start) {
            0.0
        } else {
            (ln(nw / start) / ln(goal / start)).coerceIn(0.0, 1.0)
        }
        val myReturn = nw / start - 1.0
        val daysLeft = if (s.mode.timed && s.timeLimitDays > 0) {
            val left = s.deadlineTick - s.tick
            if (left <= 0L) 0L else (left + Cfg.TICKS_PER_DAY - 1) / Cfg.TICKS_PER_DAY
        } else -1L
        val rank = 1 + traderViews.count { it.returnPct > myReturn }

        return Snapshot(
            status = s.status,
            difficulty = s.difficulty,
            day = s.day,
            tickInDay = (s.tick % Cfg.TICKS_PER_DAY).toInt(),
            netWorth = nw,
            target = goal,
            startCash = start,
            progress = progress,
            account = AccountView(
                cash = a.cash,
                netWorth = nw,
                gross = gross,
                marginRatio = ratio,
                leverage = if (nw > 0) gross / nw else 0.0,
                buyingPower = max(0.0, Cfg.MAX_LEVERAGE * nw - gross),
                feesPaid = a.feesPaid,
                interestPaid = a.interestPaid,
                overheadPaid = a.overheadPaid,
                realizedPnl = a.realizedPnl,
                trades = a.trades,
                marginCalls = a.marginCalls,
                peakNetWorth = a.peakNetWorth,
                dailyOverhead = start * s.difficulty.dailyBurnPct,
            ),
            stocks = stockViews,
            positions = positionViews,
            traders = traderViews,
            news = s.news.asReversed().map {
                NewsView(it.id, s.dayOf(it.tick), it.headline, it.ticker, it.sector, it.sentiment, it.kind, it.important)
            },
            log = s.log.asReversed().map { LogView(it.id, s.dayOf(it.tick), it.text, it.kind, it.important) },
            index = s.index,
            indexIntraday = s.indexIntraday.toList(),
            indexDaily = s.indexDaily.toList(),
            fear = fear,
            mood = moodOf(fear),
            nwIntraday = s.nwIntraday.toList(),
            nwDaily = s.nwDaily.toList(),
            rank = rank,
            marginWarning = gross > 0 && ratio < 0.26,
            endTick = s.endTick,
            endNetWorth = s.endNetWorth,
            lastNotifiedId = s.lastNotifiedId,
            mode = s.mode,
            timeLimitDays = s.timeLimitDays,
            daysLeft = daysLeft,
            participants = s.traders.size + 1,
            record = s.record,
        )
    }
}
