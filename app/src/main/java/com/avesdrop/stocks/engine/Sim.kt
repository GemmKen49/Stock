package com.avesdrop.stocks.engine

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

sealed class TradeResult {
    data class Ok(val message: String) : TradeResult()
    data class Fail(val reason: String) : TradeResult()
}

/**
 * Deterministic market simulation. All randomness for a tick derives from (seed, tick), so the same
 * state always evolves the same way regardless of how the ticks are batched (foreground, background, catch-up).
 * Pure Kotlin: no Android dependencies.
 */
class Sim(val s: GameState) {
    internal var rnd: Random = Random(mix(s.seed, s.tick))
    private val traders = TraderAI(this)
    private val sqrtDt = sqrt(Cfg.DT)

    // ------------------------------------------------------------------ public API

    /** Advance the simulation to wall-clock [nowMs]. Returns number of ticks processed. */
    fun advance(nowMs: Long): Int {
        if (s.status != Status.PLAYING) { s.lastTickMs = nowMs; return 0 }
        if (nowMs < s.lastTickMs) { s.lastTickMs = nowMs; return 0 }
        val due = (nowMs - s.lastTickMs) / Cfg.TICK_MS
        if (due <= 0L) return 0
        val n = min(due, Cfg.MAX_CATCHUP_TICKS).toInt()
        var i = 0
        while (i < n && s.status == Status.PLAYING) { step(true); i++ }
        s.lastTickMs = if (due > Cfg.MAX_CATCHUP_TICKS) nowMs else s.lastTickMs + n * Cfg.TICK_MS
        return i
    }

    fun step(player: Boolean) {
        s.tick++
        rnd = Random(mix(s.seed, s.tick))
        updateRegime()
        scheduleRandomEvents()
        scheduleMacro()
        firePending()
        updatePrices()
        traders.act()
        bubbleBursts()
        resolveDistress()
        if (player) playerTick()
        record(player)
    }

    fun stock(ticker: String): Stock? {
        for (st in s.stocks) if (st.ticker == ticker) return st
        return null
    }

    fun traderNetWorth(t: Trader): Double = traders.netWorth(t)

    fun netWorth(): Double {
        val a = s.account
        var v = a.cash
        for (p in a.positions.values) v += p.shares * (stock(p.ticker)?.price ?: 0.0)
        return v
    }

    fun grossExposure(): Double {
        var g = 0.0
        for (p in s.account.positions.values) g += abs(p.shares) * (stock(p.ticker)?.price ?: 0.0)
        return g
    }

    /** Equity / gross exposure. Large when flat. */
    fun marginRatio(): Double {
        val g = grossExposure()
        return if (g <= 0.0) 99.0 else netWorth() / g
    }

    fun fearIndex(): Double {
        val r = s.idxRets
        if (r.size < 10) return 15.0
        val mean = r.average()
        var v = 0.0
        for (x in r) v += (x - mean) * (x - mean)
        val sd = sqrt(v / (r.size - 1))
        val rv = sd * sqrt(Cfg.TICKS_PER_DAY * Cfg.DAYS_PER_YEAR)
        val rvScore = clamp((rv - 0.10) / 0.5, 0.0, 1.0) * 70.0
        val peak = s.indexIntraday.maxOrNull() ?: s.index
        val dd = if (peak > 0) 1.0 - s.index / peak else 0.0
        val ddScore = clamp(dd / 0.2, 0.0, 1.0) * 30.0
        return clamp(rvScore + ddScore, 0.0, 100.0)
    }

    // ------------------------------------------------------------------ helpers shared with TraderAI

    internal fun impactOf(dollars: Double, st: Stock): Double = impactFor(dollars, st.depth)

    internal fun pushPrice(st: Stock, signedImpact: Double) {
        st.price = max(0.01, st.price * (1.0 + signedImpact))
        st.hype = clamp(st.hype + signedImpact * 3.0, -1.0, 1.0)
    }

    internal fun mom(st: Stock, n: Int): Double {
        val h = st.intraday
        if (h.size < 6) return 0.0
        val ref = h[max(0, h.size - 1 - n)]
        val span = min(n, h.size - 1)
        return ln(st.price / ref) / (st.sigma * sqrt(span * Cfg.DT))
    }

    internal fun idxChange(n: Int): Double {
        val h = s.indexIntraday
        if (h.size < 3) return 0.0
        val ref = h[max(0, h.size - 1 - n)]
        return ln(s.index / ref)
    }

    internal fun newsItem(
        headline: String, ticker: String?, sector: Sector?, sentiment: Int,
        kind: NewsKind, important: Boolean,
    ) {
        s.news.addCapped(News(s.nextId++, s.tick, headline, ticker, sector, sentiment, kind, important), Cfg.NEWS_KEEP)
    }

    private fun logEntry(text: String, kind: LogKind, important: Boolean) {
        s.log.addCapped(LogEntry(s.nextId++, s.tick, text, kind, important), Cfg.LOG_KEEP)
    }

    private fun <T> weighted(vararg opts: Pair<T, Double>): T {
        var total = 0.0
        for (o in opts) total += o.second
        var r = rnd.nextDouble() * total
        for (o in opts) { r -= o.second; if (r <= 0.0) return o.first }
        return opts.last().first
    }

    private fun days(d: Double): Long = (d * Cfg.TICKS_PER_DAY).toLong().coerceAtLeast(1L)

    // ------------------------------------------------------------------ regime

    private fun updateRegime() {
        if (s.tick < s.regimeEnd) return
        val next = when (s.regime) {
            Regime.BULL -> weighted(Regime.BULL to 0.35, Regime.SIDEWAYS to 0.40, Regime.BEAR to 0.25)
            Regime.SIDEWAYS -> weighted(Regime.BULL to 0.40, Regime.SIDEWAYS to 0.20, Regime.BEAR to 0.40)
            Regime.BEAR -> weighted(Regime.RECOVERY to 0.50, Regime.SIDEWAYS to 0.30, Regime.BEAR to 0.20)
            Regime.RECOVERY -> weighted(Regime.BULL to 0.60, Regime.SIDEWAYS to 0.40)
            Regime.CRASH -> Regime.RECOVERY
        }
        setRegime(next)
    }

    internal fun setRegime(r: Regime) {
        s.regime = r
        val d = when (r) {
            Regime.BULL -> rnd.range(60.0, 200.0)
            Regime.SIDEWAYS -> rnd.range(30.0, 100.0)
            Regime.BEAR -> rnd.range(50.0, 140.0)
            Regime.RECOVERY -> rnd.range(25.0, 70.0)
            Regime.CRASH -> rnd.range(6.0, 14.0)
        }
        s.regimeEnd = s.tick + days(d)
    }

    // ------------------------------------------------------------------ event scheduling

    private fun scheduleRandomEvents() {
        val pCompany = 1.0 / (40.0 * Cfg.TICKS_PER_DAY)
        for (st in s.stocks) {
            if (st.distressAt > 0) continue
            if (rnd.nextDouble() < pCompany) createCompanyEvent(st)
        }
        val pSector = 1.0 / (45.0 * Cfg.TICKS_PER_DAY)
        for (sec in Sector.values()) {
            if (rnd.nextDouble() < pSector) {
                val boom = rnd.nextBoolean()
                val mag = rnd.range(0.08, 0.20) * (if (boom) 1 else -1)
                s.pending.add(
                    Pending(s.tick + rnd.nextInt(3, 12), if (boom) EventKind.SECTOR_BOOM else EventKind.SECTOR_SLUMP, null, sec, mag),
                )
            }
        }
    }

    private fun createCompanyEvent(st: Stock) {
        val a = st.archetype
        val growthy = st.sector == Sector.TECH || st.sector == Sector.HEALTH
        val kind = weighted(
            EventKind.EARNINGS_BEAT to 3.0, EventKind.EARNINGS_MISS to 3.0,
            EventKind.UPGRADE to 1.5, EventKind.DOWNGRADE to 1.5, EventKind.SCANDAL to 0.8,
            EventKind.BREAKTHROUGH to (if (growthy) 1.5 else 0.5),
            EventKind.BUYOUT to 0.3,
            EventKind.SQUEEZE to (if (a == Archetype.MEME || a == Archetype.PENNY) 1.5 else 0.0),
            EventKind.DISTRESS to (if (a == Archetype.PENNY) 0.5 else if (a == Archetype.CYCLICAL) 0.15 else 0.0),
        )
        val mag = when (kind) {
            EventKind.EARNINGS_BEAT -> rnd.range(0.06, 0.18)
            EventKind.EARNINGS_MISS -> -rnd.range(0.06, 0.18)
            EventKind.BREAKTHROUGH -> rnd.range(0.15, 0.35)
            EventKind.SCANDAL -> -rnd.range(0.15, 0.35)
            EventKind.BUYOUT -> rnd.range(0.25, 0.45)
            EventKind.UPGRADE -> rnd.range(0.03, 0.07)
            EventKind.DOWNGRADE -> -rnd.range(0.03, 0.07)
            EventKind.SQUEEZE -> rnd.range(0.40, 0.90)
            EventKind.DISTRESS -> -rnd.range(0.20, 0.35)
            else -> 0.0
        }
        s.pending.add(Pending(s.tick + rnd.nextInt(8, 40), kind, st.ticker, null, mag))
    }

    private fun scheduleMacro() {
        if (s.tick >= s.nextMacroTick) {
            s.nextMacroTick = s.tick + days(rnd.range(35.0, 70.0))
            mildMacroEvent()
        }
        // warnings ahead of a scheduled crash
        if (s.crashWarnTick >= 0 && s.tick >= s.crashWarnTick && s.tick < s.nextCrashTick &&
            (s.tick - s.crashWarnTick) % Cfg.TICKS_PER_DAY == 0L && rnd.nextDouble() < 0.75
        ) {
            newsItem(rnd.pick(Names.warnings), null, null, -1, NewsKind.WARNING, true)
        }
        // false alarms: a few days of scary headlines that lead nowhere
        if (s.falseAlarmTick in 0..s.tick) {
            val since = s.tick - s.falseAlarmTick
            if (since > 3L * Cfg.TICKS_PER_DAY) {
                s.falseAlarmTick = s.tick + days(rnd.range(30.0, 90.0))
            } else if (since % Cfg.TICKS_PER_DAY == 0L) {
                newsItem(rnd.pick(Names.warnings), null, null, -1, NewsKind.WARNING, true)
            }
        }
        if (s.tick >= s.nextCrashTick) triggerCrash()
    }

    private fun mildMacroEvent() {
        val diff = s.difficulty
        when (weighted("hike" to 1.0, "cut" to 1.0, "stim" to 0.8, "scare" to 1.0)) {
            "hike" -> {
                macroShock(-rnd.range(0.03, 0.06), 12, 0.3)
                sectorShock(Sector.FINANCE, rnd.range(0.03, 0.05), 12)
                sectorShock(Sector.TECH, -rnd.range(0.02, 0.04), 12)
                newsItem(rnd.pick(Names.rateHike), null, null, -1, NewsKind.MACRO, false)
            }
            "cut" -> {
                macroShock(rnd.range(0.03, 0.06), 12, 0.3)
                sectorShock(Sector.TECH, rnd.range(0.02, 0.04), 12)
                newsItem(rnd.pick(Names.rateCut), null, null, 1, NewsKind.MACRO, false)
            }
            "stim" -> {
                macroShock(rnd.range(0.05, 0.10), 20, 0.4)
                if (s.regime == Regime.SIDEWAYS || s.regime == Regime.BEAR) setRegime(Regime.RECOVERY)
                newsItem(rnd.pick(Names.stimulus), null, null, 1, NewsKind.MACRO, false)
            }
            else -> {
                macroShock(-rnd.range(0.04, 0.09) * (0.8 + 0.2 * diff.crashMult), 16, 0.3)
                if (s.regime == Regime.BULL && rnd.nextDouble() < 0.4) setRegime(Regime.SIDEWAYS)
                newsItem(rnd.pick(Names.recessionScare), null, null, -1, NewsKind.MACRO, false)
            }
        }
    }

    private fun macroShock(total: Double, dur: Int, fairShare: Double) {
        for (sec in Sector.values()) {
            s.shocks.add(Shock(sec, null, total / dur, dur, 0, true, fairShare))
        }
    }

    private fun sectorShock(sec: Sector, total: Double, dur: Int, delay: Int = 0) {
        s.shocks.add(Shock(sec, null, total / dur, dur, delay, true, 0.4))
    }

    private fun scheduleNextCrash() {
        val meanDays = 150.0 / s.difficulty.crashMult
        var u = rnd.nextDouble()
        if (u < 1e-9) u = 1e-9
        val d = clamp(-ln(u) * meanDays, 50.0, 400.0)
        s.nextCrashTick = s.tick + days(d)
        s.crashKind = weighted(
            CrashKind.CREDIT_CRUNCH to 2.0, CrashKind.BUBBLE_POP to 2.0, CrashKind.SUPPLY_SHOCK to 1.5,
            CrashKind.BANK_RUN to 1.0, CrashKind.FLASH_CRASH to 1.5,
        )
        val warned = s.crashKind != CrashKind.FLASH_CRASH && rnd.nextDouble() < 0.75
        s.crashWarnTick = if (warned) s.nextCrashTick - days(rnd.range(3.0, 6.0)) else -1
        if (s.falseAlarmTick < 0) s.falseAlarmTick = s.tick + days(rnd.range(20.0, 60.0))
    }

    internal fun initSchedules() {
        scheduleNextCrash()
        s.nextMacroTick = s.tick + days(rnd.range(20.0, 50.0))
        setRegime(Regime.BULL)
    }

    /** After warm-up: make sure the player starts in calm waters. */
    internal fun settleAfterWarmup() {
        if (s.regime == Regime.CRASH) setRegime(Regime.RECOVERY)
        s.shocks.clear()
        s.pending.removeAll { it.fireTick < s.tick + 10 }
        if (s.nextCrashTick < s.tick + days(18.0)) {
            s.nextCrashTick = s.tick + days(rnd.range(18.0, 45.0))
            s.crashKind = if (s.crashKind == CrashKind.FLASH_CRASH) CrashKind.CREDIT_CRUNCH else s.crashKind
            s.crashWarnTick = s.nextCrashTick - days(rnd.range(3.0, 5.0))
        }
        s.falseAlarmTick = s.tick + days(rnd.range(10.0, 30.0))
        s.news.clear()
        s.log.clear()
    }

    private fun triggerCrash() {
        val kind = s.crashKind
        val scale = (0.75 + 0.25 * s.difficulty.crashMult) * 0.85
        val (lo, hi, durLo, durHi) = when (kind) {
            CrashKind.CREDIT_CRUNCH -> listOf(0.28, 0.40, 40.0, 80.0)
            CrashKind.BUBBLE_POP -> listOf(0.25, 0.38, 30.0, 60.0)
            CrashKind.SUPPLY_SHOCK -> listOf(0.22, 0.35, 40.0, 70.0)
            CrashKind.BANK_RUN -> listOf(0.28, 0.42, 30.0, 50.0)
            CrashKind.FLASH_CRASH -> listOf(0.14, 0.22, 4.0, 6.0)
        }
        val total = -rnd.range(lo, hi) * scale
        val dur = rnd.range(durLo, durHi).toInt().coerceAtLeast(2)
        for (sec in Sector.values()) {
            val m = crashSectorMult(kind, sec)
            s.shocks.add(Shock(sec, null, total * m / dur, dur, 0, true, 0.25))
        }
        if (kind == CrashKind.FLASH_CRASH) {
            // Algorithms rebound most of the drop shortly afterwards.
            val rebound = -total * 0.6
            for (sec in Sector.values()) {
                s.shocks.add(Shock(sec, null, rebound / 10, 10, dur + 4, true, 0.0))
            }
        } else {
            s.regime = Regime.CRASH
            s.regimeEnd = s.tick + dur + 25
            if (rnd.nextDouble() < 0.4) {
                val after = -rnd.range(0.06, 0.12) * scale
                val delay = dur + rnd.nextInt(Cfg.TICKS_PER_DAY, 3 * Cfg.TICKS_PER_DAY)
                for (sec in Sector.values()) s.shocks.add(Shock(sec, null, after / 20, 20, delay, true, 0.3))
            }
        }
        newsItem(Names.crashHeadline.getValue(kind), null, null, -1, NewsKind.CRASH, true)
        scheduleNextCrash()
    }

    private fun crashSectorMult(kind: CrashKind, sec: Sector): Double = when (kind) {
        CrashKind.CREDIT_CRUNCH -> when (sec) {
            Sector.FINANCE -> 1.5; Sector.INDUSTRIAL -> 1.1; Sector.TECH -> 1.0
            Sector.CONSUMER -> 0.9; Sector.ENERGY -> 0.9; Sector.HEALTH -> 0.6
        }
        CrashKind.BUBBLE_POP -> when (sec) {
            Sector.TECH -> 1.6; Sector.HEALTH -> 1.0; Sector.FINANCE -> 0.8
            Sector.CONSUMER -> 0.7; Sector.ENERGY -> 0.5; Sector.INDUSTRIAL -> 0.6
        }
        CrashKind.SUPPLY_SHOCK -> when (sec) {
            Sector.INDUSTRIAL -> 1.4; Sector.CONSUMER -> 1.2; Sector.ENERGY -> 0.8
            Sector.TECH -> 0.9; Sector.FINANCE -> 0.8; Sector.HEALTH -> 0.6
        }
        CrashKind.BANK_RUN -> when (sec) {
            Sector.FINANCE -> 2.0; Sector.HEALTH -> 0.5; else -> 0.8
        }
        CrashKind.FLASH_CRASH -> 1.0
    }

    // ------------------------------------------------------------------ event firing

    private fun firePending() {
        if (s.pending.isEmpty()) return
        val due = s.pending.filter { it.fireTick <= s.tick }
        if (due.isEmpty()) return
        s.pending.removeAll { it.fireTick <= s.tick }
        for (p in due) applyEvent(p)
    }

    private fun neighbours(sec: Sector): List<Sector> = when (sec) {
        Sector.TECH -> listOf(Sector.CONSUMER, Sector.INDUSTRIAL)
        Sector.ENERGY -> listOf(Sector.INDUSTRIAL, Sector.CONSUMER)
        Sector.FINANCE -> listOf(Sector.TECH, Sector.CONSUMER, Sector.INDUSTRIAL, Sector.ENERGY)
        Sector.HEALTH -> listOf(Sector.CONSUMER)
        Sector.CONSUMER -> listOf(Sector.INDUSTRIAL)
        Sector.INDUSTRIAL -> listOf(Sector.ENERGY)
    }

    private fun applyEvent(p: Pending) {
        if (p.kind == EventKind.SECTOR_BOOM || p.kind == EventKind.SECTOR_SLUMP) {
            val sec = p.sector ?: return
            val boom = p.kind == EventKind.SECTOR_BOOM
            sectorShock(sec, p.magnitude, 15)
            for (nb in neighbours(sec)) sectorShock(nb, p.magnitude * 0.25, 15, 5)
            for (st in s.stocks) if (st.sector == sec) st.hype = clamp(st.hype + (if (boom) 0.4 else -0.4), -1.0, 1.0)
            val tpl = if (boom) Names.sectorBoom else Names.sectorSlump
            newsItem(Names.fmt(tpl, rnd, sec.label), null, sec, if (boom) 1 else -1, NewsKind.SECTOR, false)
            return
        }
        val st = p.ticker?.let { stock(it) } ?: return
        val sign = if (p.magnitude >= 0) 1 else -1
        when (p.kind) {
            EventKind.DISTRESS -> {
                s.shocks.add(Shock(null, st.ticker, p.magnitude / 3, 3, 0, false, 0.5))
                st.distressAt = s.tick + days(rnd.range(3.0, 9.0))
                st.willFail = rnd.nextDouble() < 0.55
                st.hype = clamp(st.hype - 0.5, -1.0, 1.0)
                newsItem(Names.fmt(Names.distress, rnd, st.name), st.ticker, st.sector, -1, NewsKind.COMPANY, true)
            }
            else -> {
                val (dur, fairShare, tpl) = when (p.kind) {
                    EventKind.EARNINGS_BEAT -> Triple(4, 0.8, Names.beat)
                    EventKind.EARNINGS_MISS -> Triple(4, 0.8, Names.miss)
                    EventKind.BREAKTHROUGH -> Triple(4, 0.8, Names.breakthrough)
                    EventKind.SCANDAL -> Triple(6, 0.8, Names.scandal)
                    EventKind.BUYOUT -> Triple(3, 0.9, Names.buyout)
                    EventKind.UPGRADE -> Triple(4, 0.3, Names.upgrade)
                    EventKind.DOWNGRADE -> Triple(4, 0.3, Names.downgrade)
                    else -> Triple(8, 0.0, Names.squeeze)
                }
                s.shocks.add(Shock(null, st.ticker, p.magnitude / dur, dur, 0, false, fairShare))
                st.hype = if (p.kind == EventKind.SQUEEZE) 0.9 else clamp(st.hype + sign * 0.35, -1.0, 1.0)
                newsItem(Names.fmt(tpl, rnd, st.name), st.ticker, st.sector, sign, NewsKind.COMPANY, false)
            }
        }
    }

    // ------------------------------------------------------------------ prices

    private val sectorRets = DoubleArray(Sector.values().size)
    private val activeShocks = ArrayList<Shock>()

    private fun updatePrices() {
        val volMult = s.difficulty.volMult * s.regime.vol
        val mkt = s.regime.mu * Cfg.DT + Cfg.BASE_MARKET_VOL * volMult * sqrtDt * rnd.gauss()
        for (i in sectorRets.indices) sectorRets[i] = Cfg.SECTOR_VOL * volMult * sqrtDt * rnd.gauss()

        activeShocks.clear()
        for (sh in s.shocks) {
            if (sh.delay > 0) sh.delay-- else if (sh.remaining > 0) activeShocks.add(sh)
        }
        for (st in s.stocks) {
            var shockSum = 0.0
            var fairSum = 0.0
            for (sh in activeShocks) {
                val match = (sh.ticker != null && sh.ticker == st.ticker) || (sh.sector != null && sh.sector == st.sector)
                if (!match) continue
                val m = if (sh.scaleByBeta) st.beta else 1.0
                shockSum += sh.perTick * m
                fairSum += sh.perTick * m * sh.fairShare
            }
            val idio = st.sigma * 0.8 * volMult * sqrtDt * rnd.gauss()
            var ret = st.mu * Cfg.DT + st.hype * 1.5 * Cfg.DT + st.beta * mkt + sectorRets[st.sector.ordinal] + idio
            val gap = ln(st.fair / st.price)
            ret += (6.0 + 10.0 * abs(gap)) * gap * Cfg.DT
            ret += shockSum
            ret = clamp(ret, -0.35, 0.60)
            st.price = max(0.01, st.price * exp(ret))
            val zr = clamp(ret / (st.sigma * sqrtDt), -3.0, 3.0)
            st.hype = clamp(st.hype * 0.995 + 0.015 * zr, -1.0, 1.0)
            st.fair = max(0.01, st.fair * exp(st.mu * Cfg.DT + 0.35 * st.sigma * sqrtDt * rnd.gauss() + fairSum))
        }
        for (sh in activeShocks) sh.remaining--
        s.shocks.removeAll { it.remaining <= 0 && it.delay <= 0 }
    }

    private fun bubbleBursts() {
        for (st in s.stocks) {
            val ratio = st.price / st.fair
            if (ratio > 1.5) {
                val p = 0.0015 * (ratio - 1.4) * 10.0
                if (rnd.nextDouble() < p) {
                    s.shocks.add(Shock(null, st.ticker, -rnd.range(0.20, 0.45) / 6, 6, 0, false, 0.0))
                    st.hype = clamp(st.hype - 0.9, -1.0, 1.0)
                    newsItem(Names.fmt(Names.bubbleBurst, rnd, st.name), st.ticker, st.sector, -1, NewsKind.COMPANY, false)
                }
            }
        }
    }

    private fun resolveDistress() {
        for (i in s.stocks.indices) {
            val st = s.stocks[i]
            if (st.distressAt <= 0 || s.tick < st.distressAt) continue
            if (st.willFail) {
                delist(i)
            } else {
                st.distressAt = -1
                s.shocks.add(Shock(null, st.ticker, 0.4 / 4, 4, 0, false, 0.5))
                st.hype = clamp(st.hype + 0.5, -1.0, 1.0)
                newsItem(Names.fmt(Names.rescue, rnd, st.name), st.ticker, st.sector, 1, NewsKind.COMPANY, true)
            }
        }
    }

    private fun delist(index: Int) {
        val old = s.stocks[index]
        newsItem(Names.fmt(Names.bankrupt, rnd, old.name), old.ticker, old.sector, -1, NewsKind.COMPANY, true)
        val pos = s.account.positions.remove(old.ticker)
        if (pos != null) {
            val pnl = pos.shares * (0.0 - pos.avgCost)
            s.account.realizedPnl += pnl
            logEntry(
                if (pos.shares > 0) "${old.ticker} went bankrupt: your ${pos.shares} shares are worthless (${money(pnl)})."
                else "${old.ticker} went bankrupt: your short of ${-pos.shares} shares pays out in full (+${money(pnl)}).",
                LogKind.SYSTEM, true,
            )
        }
        for (t in s.traders) t.holdings.remove(old.ticker)
        val sector = old.sector
        val arch = weighted(
            Archetype.BLUE_CHIP to 1.0, Archetype.GROWTH to 1.5, Archetype.CYCLICAL to 1.0,
            Archetype.PENNY to 1.0, Archetype.MEME to 0.6,
        )
        val fresh = World.makeStock(rnd, sector, arch, s, s.stocks.filterIndexed { i, _ -> i != index })
        s.stocks[index] = fresh
        newsItem(Names.fmt(Names.ipo, rnd, fresh.name), fresh.ticker, fresh.sector, 0, NewsKind.COMPANY, false)
    }

    // ------------------------------------------------------------------ record keeping

    private fun record(player: Boolean) {
        var r = 0.0
        var n = 0
        for (st in s.stocks) {
            val prev = st.intraday.lastOrNull()
            if (prev != null && prev > 0) { r += ln(st.price / prev); n++ }
            st.intraday.addCapped(st.price, Cfg.INTRADAY_POINTS)
        }
        val idxRet = if (n > 0) r / n else 0.0
        s.index *= exp(idxRet)
        s.indexIntraday.addCapped(s.index, Cfg.INTRADAY_POINTS)
        s.idxRets.addCapped(idxRet, 40)
        for (t in s.traders) if (t.cash < 0) t.cash += t.cash * Cfg.MARGIN_RATE * Cfg.DT
        if (player) s.nwIntraday.addCapped(netWorth(), Cfg.INTRADAY_POINTS)
        if (s.tick % Cfg.TICKS_PER_DAY == 0L) {
            for (st in s.stocks) { st.daily.addCapped(st.price, Cfg.DAILY_POINTS); st.prevClose = st.price }
            s.indexDaily.addCapped(s.index, Cfg.DAILY_POINTS)
            for (t in s.traders) t.nwDaily.addCapped(traders.netWorth(t), Cfg.DAILY_POINTS)
            if (player) {
                s.nwDaily.addCapped(netWorth(), Cfg.DAILY_POINTS)
                if (s.dayOf(s.tick) % s.nwStride == 0L) {
                    s.nwLong.add(netWorth())
                    if (s.nwLong.size > 600) {
                        val keep = s.nwLong.filterIndexed { i, _ -> i % 2 == 0 }
                        s.nwLong.clear(); s.nwLong.addAll(keep); s.nwStride *= 2
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ player

    private fun playerTick() {
        val a = s.account
        val d = s.difficulty
        val burn = s.initialCash * d.dailyBurnPct / Cfg.TICKS_PER_DAY
        a.cash -= burn
        a.overheadPaid += burn
        if (a.cash < 0) {
            val i = -a.cash * Cfg.MARGIN_RATE * Cfg.DT
            a.cash -= i; a.interestPaid += i
        }
        var shortValue = 0.0
        for (p in a.positions.values) if (p.shares < 0) shortValue += -p.shares * (stock(p.ticker)?.price ?: 0.0)
        if (shortValue > 0) {
            val f = shortValue * Cfg.BORROW_RATE * Cfg.DT
            a.cash -= f; a.interestPaid += f
        }
        for (p in a.positions.values.toList()) {
            val st = stock(p.ticker) ?: continue
            val stop = p.stop
            val tgt = p.target
            val long = p.shares > 0
            if (stop != null && ((long && st.price <= stop) || (!long && st.price >= stop))) {
                closeForced(p, st, "Stop-loss triggered", LogKind.STOP)
            } else if (tgt != null && ((long && st.price >= tgt) || (!long && st.price <= tgt))) {
                closeForced(p, st, "Target reached", LogKind.STOP)
            }
        }
        checkMargin()
        val nw = netWorth()
        if (nw > a.peakNetWorth) a.peakNetWorth = nw
        if (a.peakNetWorth > 0.0) {
            val dd = (a.peakNetWorth - nw) / a.peakNetWorth
            if (dd > a.maxDrawdown) a.maxDrawdown = dd
        }
        if (nw <= 0.0) endGame(Status.BANKRUPT)
        else if (s.mode.hasGoal && nw >= s.goal) endGame(Status.WON)
        else if (s.tick >= s.deadlineTick) {
            endGame(if (s.mode == GameMode.TIMED_RANK && rankNow() == 1) Status.WON else Status.TIMEUP)
        }
    }

    /** Player's leaderboard position by return since the run began (1 = best). */
    fun rankNow(): Int = leaderboard().indexOfFirst { it.player } + 1

    /** Player and all AI traders, best return first. */
    fun leaderboard(): List<BoardLine> {
        val rows = ArrayList<BoardLine>(s.traders.size + 1)
        rows.add(BoardLine("You", "Player", netWorth() / s.initialCash - 1.0, true))
        for (t in s.traders) {
            val base = if (t.baseNw > 0.0) t.baseNw else t.startCapital
            rows.add(BoardLine(t.name, t.type.label, traders.netWorth(t) / base - 1.0))
        }
        return rows.sortedByDescending { it.ret }
    }

    private fun closeForced(p: Position, st: Stock, label: String, kind: LogKind) {
        val qty = -p.shares
        executeTrade(st, qty, "$label: ", kind, true)
    }

    private fun checkMargin() {
        val a = s.account
        if (marginRatio() >= Cfg.MAINTENANCE) return
        a.marginCalls++
        var guard = 0
        while (guard++ < 40 && a.positions.isNotEmpty() && marginRatio() < Cfg.LIQUIDATE_TO) {
            val biggest = a.positions.values.maxByOrNull { abs(it.shares) * (stock(it.ticker)?.price ?: 0.0) } ?: break
            val st = stock(biggest.ticker)
            if (st == null) { a.positions.remove(biggest.ticker); continue }
            val nw = netWorth()
            val needValue = grossExposure() - max(0.0, nw) / Cfg.LIQUIDATE_TO
            val sharesNeeded = Math.ceil(needValue / st.price).toLong().coerceAtLeast(1L)
            val q = min(abs(biggest.shares), sharesNeeded)
            val signed = if (biggest.shares > 0) -q else q
            executeTrade(st, signed, "MARGIN CALL, forced liquidation: ", LogKind.MARGIN, true)
        }
    }

    private fun endGame(status: Status) {
        if (s.status != Status.PLAYING) return
        s.status = status
        s.endTick = s.tick
        s.endNetWorth = netWorth()
        val record = Scoring.build(this, status)
        s.record = record
        val msg = when (status) {
            Status.WON ->
                if (s.mode.hasGoal) "You reached ${money(s.goal)}. You are the Stock Boss!"
                else "Time's up. You finished #1 of ${record.participants}. You are the Stock Boss!"
            Status.BANKRUPT -> "Bankrupt. Your net worth fell to ${money(s.endNetWorth)}."
            Status.TIMEUP ->
                if (s.mode.hasGoal) "Time's up. You finished with ${money(s.endNetWorth)}, short of ${money(s.goal)}."
                else "Time's up. You finished #${record.rank} of ${record.participants}."
            else -> "Run abandoned."
        }
        logEntry(msg, LogKind.SYSTEM, true)
        newsItem(msg, null, null, if (status == Status.WON) 1 else -1, NewsKind.SYSTEM, true)
    }

    fun abandon() = endGame(Status.ABANDONED)

    /** Signed quantity: positive buys (or covers), negative sells (or shorts). */
    fun playerTrade(ticker: String, qty: Long): TradeResult {
        if (s.status != Status.PLAYING) return TradeResult.Fail("The run is over.")
        if (qty == 0L) return TradeResult.Fail("Enter a quantity.")
        val st = stock(ticker) ?: return TradeResult.Fail("Unknown stock.")
        val fillEst = st.price * (1.0 + (if (qty > 0) 1 else -1) * impactOf(abs(qty) * st.price, st) * 0.5)
        val fee = max(1.0, abs(qty) * fillEst * s.difficulty.commission)
        if (!marginOk(st, qty, fillEst, fee)) {
            return TradeResult.Fail("Not enough buying power (max leverage ${Cfg.MAX_LEVERAGE.toInt()}x).")
        }
        val msg = executeTrade(st, qty, "", LogKind.TRADE, false)
        return TradeResult.Ok(msg)
    }

    private fun marginOk(st: Stock, qty: Long, fill: Double, fee: Double): Boolean {
        val a = s.account
        var nw = a.cash - qty * fill - fee
        var gross = 0.0
        var oldGross = 0.0
        var seen = false
        for ((t, p) in a.positions) {
            val pr = stock(t)?.price ?: 0.0
            val sh = if (t == st.ticker) { seen = true; p.shares + qty } else p.shares
            nw += sh * pr
            gross += abs(sh) * pr
            oldGross += abs(p.shares) * pr
        }
        if (!seen) { nw += qty * st.price; gross += abs(qty) * st.price }
        return nw > 0.0 && (gross <= Cfg.MAX_LEVERAGE * nw + 1e-6 || gross <= oldGross + 1e-6)
    }

    /** Largest quantity the player can add on the given side right now. */
    fun maxQuantity(ticker: String, buy: Boolean): Long {
        val st = stock(ticker) ?: return 0L
        if (s.status != Status.PLAYING) return 0L
        var lo = 0L
        var hi = max(1L, ((netWorth() * Cfg.MAX_LEVERAGE * 2.0) / st.price).toLong() + 1L)
        // Closing-only limits are handled by the caller; here we find the margin-limited size.
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            val q = if (buy) mid else -mid
            val fill = st.price * (1.0 + (if (buy) 1 else -1) * impactOf(mid * st.price, st) * 0.5)
            val fee = max(1.0, mid * fill * s.difficulty.commission)
            if (marginOk(st, q, fill, fee)) lo = mid else hi = mid - 1
        }
        return lo
    }

    private fun executeTrade(st: Stock, qty: Long, prefix: String, kind: LogKind, forced: Boolean): String {
        val a = s.account
        val sign = if (qty > 0) 1 else -1
        val notional = abs(qty) * st.price
        val impact = impactOf(notional, st)
        val fill = st.price * (1.0 + sign * impact * 0.5)
        val value = abs(qty) * fill
        val fee = max(1.0, value * s.difficulty.commission)
        val pos = a.positions[st.ticker]
        val old = pos?.shares ?: 0L
        val new = old + qty
        var pnl = 0.0
        if (pos != null && old != 0L && (old > 0) != (qty > 0)) {
            val closed = min(abs(qty), abs(old))
            pnl = closed * (fill - pos.avgCost) * (if (old > 0) 1 else -1)
            a.realizedPnl += pnl
        }
        a.cash -= qty * fill + fee
        a.feesPaid += fee
        a.trades++
        when {
            new == 0L -> a.positions.remove(st.ticker)
            pos == null -> a.positions[st.ticker] = Position(st.ticker, new, fill)
            old == 0L || (old > 0) == (qty > 0) -> {
                pos.avgCost = (abs(old) * pos.avgCost + abs(qty) * fill) / abs(new)
                pos.shares = new
            }
            (new > 0) == (old > 0) -> pos.shares = new
            else -> { pos.shares = new; pos.avgCost = fill; pos.stop = null; pos.target = null }
        }
        pushPrice(st, sign * impact)
        val verb = when {
            qty > 0 && old < 0 -> "Covered"
            qty > 0 -> "Bought"
            old > 0 -> "Sold"
            else -> "Shorted"
        }
        val pnlText = if (pnl != 0.0) ", P&L ${if (pnl >= 0) "+" else ""}${money(pnl)}" else ""
        val msg = "$prefix$verb ${abs(qty)} ${st.ticker} @ ${money(fill)} (fee ${money(fee)}$pnlText)"
        logEntry(msg, kind, forced)
        return msg
    }

    fun setProtection(ticker: String, stop: Double?, target: Double?): TradeResult {
        val p = s.account.positions[ticker] ?: return TradeResult.Fail("No open position.")
        val st = stock(ticker) ?: return TradeResult.Fail("Unknown stock.")
        val long = p.shares > 0
        if (stop != null && ((long && stop >= st.price) || (!long && stop <= st.price))) {
            return TradeResult.Fail("Stop must be ${if (long) "below" else "above"} the current price.")
        }
        if (target != null && ((long && target <= st.price) || (!long && target >= st.price))) {
            return TradeResult.Fail("Target must be ${if (long) "above" else "below"} the current price.")
        }
        p.stop = stop
        p.target = target
        return TradeResult.Ok("Protective orders updated.")
    }
}
