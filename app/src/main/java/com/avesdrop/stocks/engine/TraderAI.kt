package com.avesdrop.stocks.engine

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Decision logic and order execution for the AI traders. Their orders move prices. */
class TraderAI(private val sim: Sim) {
    private val s get() = sim.s

    fun act() {
        for (t in s.traders) {
            if (sim.rnd.nextDouble() < t.actRate) decide(t)
        }
    }

    fun netWorth(t: Trader): Double {
        var v = t.cash
        for ((tk, sh) in t.holdings) v += sh * (sim.stock(tk)?.price ?: 0.0)
        return v
    }

    private fun gross(t: Trader): Double {
        var v = 0.0
        for ((tk, sh) in t.holdings) v += sh * (sim.stock(tk)?.price ?: 0.0)
        return v
    }

    private fun decide(t: Trader) {
        when (t.type) {
            TraderType.MOMENTUM -> momentum(t)
            TraderType.VALUE -> value(t)
            TraderType.CONTRARIAN -> contrarian(t)
            TraderType.PANIC -> panic(t)
            TraderType.WHALE -> whale(t)
            TraderType.NOISE -> noise(t)
            TraderType.INSIDER -> insider(t)
            TraderType.LEVERAGED -> leveraged(t)
        }
    }

    private fun heldStocks(t: Trader): List<Stock> = t.holdings.keys.mapNotNull { sim.stock(it) }

    private fun momentum(t: Trader) {
        val worstHeld = heldStocks(t).minByOrNull { sim.mom(it, 20) }
        if (worstHeld != null && sim.mom(worstHeld, 20) < -1.2) { sell(t, worstHeld, 0.6); return }
        val best = s.stocks.maxByOrNull { sim.mom(it, 20) } ?: return
        val z = sim.mom(best, 20)
        if (z > 1.0) buy(t, best, t.sizeFrac * t.startCapital * min(2.0, z / 1.5))
    }

    private fun value(t: Trader) {
        val noise = Math.exp(sim.rnd.gauss() * 0.15)
        val richest = heldStocks(t).maxByOrNull { it.price / (it.fair * noise) }
        if (richest != null && richest.price / (richest.fair * noise) > 1.12) { sell(t, richest, 0.5); return }
        val cheapest = s.stocks.minByOrNull { it.price / (it.fair * noise) } ?: return
        val ratio = cheapest.price / (cheapest.fair * noise)
        if (ratio < 0.88) buy(t, cheapest, t.sizeFrac * t.startCapital * clamp((1.0 - ratio) * 5.0, 1.0, 2.5))
    }

    private fun contrarian(t: Trader) {
        val bestHeld = heldStocks(t).maxByOrNull { sim.mom(it, 60) }
        if (bestHeld != null && sim.mom(bestHeld, 60) > 2.0) { sell(t, bestHeld, 0.5); return }
        val worst = s.stocks.minByOrNull { sim.mom(it, 60) } ?: return
        if (sim.mom(worst, 60) < -1.6) buy(t, worst, t.sizeFrac * t.startCapital)
    }

    private fun panic(t: Trader) {
        val d = sim.idxChange(40)
        val fear = sim.fearIndex()
        if (d < -0.03 || fear > 65.0) {
            val biggest = heldStocks(t).maxByOrNull { (t.holdings[it.ticker] ?: 0.0) * it.price } ?: return
            sell(t, biggest, 0.35)
        } else if (d > 0.01 && fear < 40.0) {
            val best = s.stocks.maxByOrNull { sim.mom(it, 20) } ?: return
            buy(t, best, t.sizeFrac * t.startCapital)
        }
    }

    private fun whale(t: Trader) {
        val tick = s.tick
        var target = t.target?.let { sim.stock(it) }
        if (target == null || t.phase == 2) {
            val pool = s.stocks.filter { it.depth >= 15e6 }
            target = pool[sim.rnd.nextInt(pool.size)]
            t.target = target.ticker
            t.phase = 0
            t.phaseEnd = tick + Cfg.TICKS_PER_DAY * sim.rnd.nextInt(4, 9).toLong()
            sim.newsItem(
                "${t.name} discloses a growing stake in ${target.name}",
                target.ticker, target.sector, 1, NewsKind.TRADER, false,
            )
        }
        when (t.phase) {
            0 -> {
                if (tick >= t.phaseEnd) {
                    t.phase = 1
                    t.phaseEnd = tick + Cfg.TICKS_PER_DAY * sim.rnd.nextInt(3, 7).toLong()
                } else {
                    val held = (t.holdings[target.ticker] ?: 0.0) * target.price
                    if (held < 0.5 * t.startCapital) buy(t, target, t.sizeFrac * t.startCapital)
                }
            }
            1 -> {
                sell(t, target, 0.3)
                val held = (t.holdings[target.ticker] ?: 0.0) * target.price
                if (held < 0.002 * t.startCapital || tick >= t.phaseEnd) {
                    sell(t, target, 1.0)
                    t.phase = 2
                }
            }
        }
    }

    private fun noise(t: Trader) {
        val r = sim.rnd
        if (r.nextBoolean() || t.holdings.isEmpty()) {
            buy(t, s.stocks[r.nextInt(s.stocks.size)], t.sizeFrac * t.startCapital * r.range(0.2, 1.0))
        } else {
            val held = heldStocks(t)
            if (held.isNotEmpty()) sell(t, held[r.nextInt(held.size)], r.range(0.3, 0.6))
        }
    }

    private fun insider(t: Trader) {
        val r = sim.rnd
        val upcoming = s.pending.filter { it.ticker != null && it.fireTick - s.tick in 1..30 }
        if (upcoming.isEmpty() || r.nextDouble() > 0.8) return
        val p = upcoming[r.nextInt(upcoming.size)]
        val st = p.ticker?.let { sim.stock(it) } ?: return
        val trueTip = r.nextDouble() < 0.7
        val bullish = (p.magnitude > 0) == trueTip
        if (bullish) buy(t, st, t.sizeFrac * t.startCapital * 1.5) else sell(t, st, 0.8)
    }

    private fun leveraged(t: Trader) {
        val eq = netWorth(t)
        val g = gross(t)
        if (eq < 0.1 * t.startCapital) {
            sim.newsItem("${t.name} collapses after leveraged bets go wrong", null, null, -1, NewsKind.TRADER, false)
            for (st in heldStocks(t)) sell(t, st, 1.0)
            t.holdings.clear()
            t.cash = t.startCapital * 0.5
            t.generation++
            t.actions.addCapped(TraderAction(s.tick, "Fund collapsed and was recapitalized"), 14)
            return
        }
        if (g > 0 && eq / g < 0.22) {
            sim.newsItem("${t.name} is margin-called and dumping positions", null, null, -1, NewsKind.TRADER, false)
            for (st in heldStocks(t)) sell(t, st, 0.5)
            return
        }
        val worstHeld = heldStocks(t).minByOrNull { sim.mom(it, 30) }
        if (worstHeld != null && sim.mom(worstHeld, 30) < -0.8) { sell(t, worstHeld, 0.5); return }
        val best = s.stocks.maxByOrNull { sim.mom(it, 30) } ?: return
        if (sim.mom(best, 30) > 0.8) buy(t, best, t.sizeFrac * t.startCapital)
    }

    // ---- execution ----

    private fun buyingPower(t: Trader): Double =
        if (t.type == TraderType.LEVERAGED) max(0.0, netWorth(t) * 2.5 - gross(t)) else max(0.0, t.cash)

    private fun buy(t: Trader, st: Stock, dollars: Double) {
        val d = min(dollars, buyingPower(t))
        if (d < max(100.0, st.price)) return
        val impact = sim.impactOf(d, st)
        val fill = st.price * (1.0 + impact * 0.5)
        val shares = d / fill
        t.cash -= shares * fill
        t.holdings[st.ticker] = (t.holdings[st.ticker] ?: 0.0) + shares
        sim.pushPrice(st, impact)
        t.actions.addCapped(TraderAction(s.tick, "Bought ${fmtShares(shares)} ${st.ticker} @ ${money(fill)}"), 14)
    }

    private fun sell(t: Trader, st: Stock, fraction: Double) {
        val have = t.holdings[st.ticker] ?: return
        var shares = have * fraction
        if (fraction >= 0.999 || shares * st.price < 100.0) shares = have
        if (shares <= 0.0) return
        val impact = sim.impactOf(shares * st.price, st)
        val fill = st.price * (1.0 - impact * 0.5)
        t.cash += shares * fill
        val left = have - shares
        if (left * st.price < 1.0) t.holdings.remove(st.ticker) else t.holdings[st.ticker] = left
        sim.pushPrice(st, -impact)
        t.actions.addCapped(TraderAction(s.tick, "Sold ${fmtShares(shares)} ${st.ticker} @ ${money(fill)}"), 14)
    }

    private fun fmtShares(v: Double): String = if (abs(v) >= 1000) String.format(java.util.Locale.US, "%,.0f", v) else String.format(java.util.Locale.US, "%.1f", v)
}
