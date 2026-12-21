package com.avesdrop.stocks.engine

import kotlin.random.Random

object World {
    private const val WARMUP_DAYS = 130

    fun newGame(seed: Long, difficulty: Difficulty, nowMs: Long): GameState {
        val rnd = Random(seed)
        val s = GameState(
            seed = seed,
            difficulty = difficulty,
            startMs = nowMs,
            lastTickMs = nowMs,
            account = Account(cash = difficulty.startCash),
        )
        // Stocks: 4 per sector with a mix of archetypes.
        for (sec in Sector.values()) {
            val growthy = sec == Sector.TECH || sec == Sector.HEALTH || sec == Sector.CONSUMER
            val slots = listOf(
                Archetype.BLUE_CHIP,
                if (growthy) Archetype.GROWTH else Archetype.CYCLICAL,
                if (rnd.nextBoolean()) Archetype.PENNY else Archetype.MEME,
                rnd.pick(listOf(Archetype.GROWTH, Archetype.CYCLICAL, Archetype.BLUE_CHIP, Archetype.PENNY)),
            )
            for (a in slots) s.stocks.add(makeStock(rnd, sec, a, s, s.stocks))
        }
        s.stocks.sortBy { it.ticker }
        // Traders: two of each type.
        val usedNames = HashSet<String>()
        var id = 1
        for (type in TraderType.values()) {
            repeat(2) {
                val name = Names.traderName(type, rnd, usedNames)
                usedNames.add(name)
                val (cap, rate, size) = when (type) {
                    TraderType.MOMENTUM -> Triple(2.0e6, 0.15, 0.08)
                    TraderType.VALUE -> Triple(4.0e6, 0.08, 0.04)
                    TraderType.CONTRARIAN -> Triple(2.0e6, 0.10, 0.06)
                    TraderType.PANIC -> Triple(1.5e6, 0.15, 0.10)
                    TraderType.WHALE -> Triple(40.0e6, 0.12, 0.010)
                    TraderType.NOISE -> Triple(0.8e6, 0.35, 0.05)
                    TraderType.INSIDER -> Triple(3.0e6, 0.20, 0.04)
                    TraderType.LEVERAGED -> Triple(5.0e6, 0.12, 0.10)
                }
                val capital = cap * rnd.range(0.75, 1.3)
                s.traders.add(Trader(id++, name, type, capital, capital, actRate = rate, sizeFrac = size))
            }
        }
        // Warm-up so charts, regimes and trader books already have history on day one.
        val sim = Sim(s)
        sim.initSchedules()
        repeat(WARMUP_DAYS * Cfg.TICKS_PER_DAY) { sim.step(false) }
        sim.settleAfterWarmup()
        // Record the opening point of the player's net-worth chart.
        s.nwIntraday.add(difficulty.startCash)
        s.nwDaily.add(difficulty.startCash)
        s.account.peakNetWorth = difficulty.startCash
        s.lastTickMs = nowMs
        sim.newsItem("Markets open. Reach ${money(difficulty.target)} before your money runs out.", null, null, 0, NewsKind.SYSTEM, false)
        return s
    }

    fun makeStock(rnd: Random, sector: Sector, a: Archetype, s: GameState, others: List<Stock>): Stock {
        val (name, ticker) = Names.company(sector, rnd, others.map { it.name }.toSet(), others.map { it.ticker }.toSet())
        val base = when (a) {
            Archetype.BLUE_CHIP -> rnd.range(40.0, 180.0)
            Archetype.GROWTH -> rnd.range(20.0, 250.0)
            Archetype.CYCLICAL -> rnd.range(15.0, 90.0)
            Archetype.PENNY -> rnd.range(0.5, 6.0)
            Archetype.MEME -> rnd.range(3.0, 40.0)
        }
        val fair = base
        val price = fair * rnd.range(0.92, 1.08)
        val st = Stock(
            ticker = ticker,
            name = name,
            sector = sector,
            archetype = a,
            price = price,
            fair = fair,
            mu = a.mu + rnd.gauss() * 0.03,
            sigma = a.vol * rnd.range(0.85, 1.2),
            beta = a.beta * rnd.range(0.85, 1.15),
            depth = a.depth * rnd.range(0.6, 1.6),
            prevClose = price,
            listedTick = s.tick,
        )
        st.intraday.add(price)
        return st
    }
}
