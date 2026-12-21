package com.avesdrop.stocks.engine

import kotlin.random.Random

/** Fictional company, trader and headline text. Nothing here refers to real companies. */
object Names {
    private val prefixes = listOf(
        "Nova", "Quantum", "Apex", "Helix", "Zenith", "Orbit", "Vertex", "Lumen", "Cobalt", "Ember",
        "Atlas", "Borealis", "Cinder", "Delta", "Echo", "Flux", "Granite", "Horizon", "Ion", "Juniper",
        "Kestrel", "Lattice", "Meridian", "Nimbus", "Onyx", "Pinnacle", "Quill", "Radiant", "Solstice", "Tundra",
        "Umbra", "Vortex", "Willow", "Xenon", "Yarrow", "Zephyr", "Ardent", "Basalt", "Crimson", "Driftwood",
        "Falcon", "Glacier", "Harbor", "Ironwood", "Jasper", "Keystone", "Lantern", "Monolith", "Northwind", "Obsidian",
    )

    private val suffixes = mapOf(
        Sector.TECH to listOf("Systems", "Labs", "Dynamics", "Networks", "Robotics", "Cloudworks", "Semiconductor"),
        Sector.ENERGY to listOf("Energy", "Petroleum", "Power", "Solar", "Fuel Co", "Drilling", "Renewables"),
        Sector.FINANCE to listOf("Capital", "Bancorp", "Financial", "Trust", "Holdings", "Mutual", "Credit"),
        Sector.HEALTH to listOf("Therapeutics", "Biosciences", "Health", "Pharma", "Medical", "Genomics", "Diagnostics"),
        Sector.CONSUMER to listOf("Brands", "Foods", "Retail", "Outfitters", "Beverage", "Home Goods", "Leisure"),
        Sector.INDUSTRIAL to listOf("Industries", "Logistics", "Aerospace", "Materials", "Machinery", "Freight", "Construction"),
    )

    private val traderFirst = listOf(
        "Silver", "Iron", "Red", "Blue", "Golden", "Black", "Lone", "Paper", "Midnight", "Rapid",
        "Crown", "Harbor", "Tiger", "Orca", "Raven", "Stone", "Summit", "Delta", "Kite", "Mango",
    )

    private val traderSecond = mapOf(
        TraderType.MOMENTUM to listOf("Surge Partners", "Trend Desk", "Breakout Fund", "Wave Riders"),
        TraderType.VALUE to listOf("Value Co", "Patience Fund", "Cellar Capital", "Ledger & Sons"),
        TraderType.CONTRARIAN to listOf("Counterweight", "Fade Fund", "Opposite Day LP", "Reversal Group"),
        TraderType.PANIC to listOf("Retail Mob", "Weekend Traders", "Coffee Club", "Forum Crowd"),
        TraderType.WHALE to listOf("Leviathan Capital", "Behemoth Partners", "Titan Reserve", "Colossus Fund"),
        TraderType.NOISE to listOf("Dart Board", "Coin Flip LLC", "Hunch Fund", "Random Walk Co"),
        TraderType.INSIDER to listOf("Back Channel", "Quiet Money", "Whisper Fund", "Golf Course Club"),
        TraderType.LEVERAGED to listOf("Gearbox Fund", "Redline Capital", "Maxed Out LP", "Torque Partners"),
    )

    fun traderName(type: TraderType, rnd: Random, used: Set<String>): String {
        repeat(60) {
            val n = rnd.pick(traderFirst) + " " + rnd.pick(traderSecond.getValue(type))
            if (n !in used) return n
        }
        return rnd.pick(traderFirst) + " " + rnd.pick(traderSecond.getValue(type)) + " " + rnd.nextInt(2, 99)
    }

    fun company(sector: Sector, rnd: Random, usedNames: Set<String>, usedTickers: Set<String>): Pair<String, String> {
        repeat(200) {
            val p = rnd.pick(prefixes)
            val s = rnd.pick(suffixes.getValue(sector))
            val name = "$p $s"
            if (name in usedNames) return@repeat
            val t = ticker(p, s, rnd, usedTickers) ?: return@repeat
            return name to t
        }
        val p = rnd.pick(prefixes)
        val s = rnd.pick(suffixes.getValue(sector))
        var serial = 2
        var name = "$p $s $serial"
        while (name in usedNames) { serial++; name = "$p $s $serial" }
        var t = (p.take(3) + "X").uppercase()
        var n = 2
        while (t in usedTickers) { t = (p.take(3) + n).uppercase(); n++ }
        return name to t
    }

    private fun ticker(p: String, s: String, rnd: Random, used: Set<String>): String? {
        val pu = p.uppercase()
        val su = s.replace(" ", "").uppercase()
        val candidates = listOf(
            pu.take(3) + su.take(1), pu.take(4), pu.take(2) + su.take(2), pu.take(3) + su.take(2),
            pu.take(1) + su.take(3), pu.take(3),
        ).map { it.filter { c -> c in 'A'..'Z' } }.filter { it.length in 3..5 }.shuffled(rnd)
        return candidates.firstOrNull { it !in used }
    }

    // ---- Headlines. %s = company name (or sector label). ----
    val beat = listOf(
        "%s smashes earnings estimates, raises full-year guidance",
        "%s posts record quarter as margins expand",
        "%s profits jump well above analyst forecasts",
    )
    val miss = listOf(
        "%s misses earnings badly, cuts outlook",
        "%s reports surprise loss as costs balloon",
        "%s revenue falls short, shares under pressure",
    )
    val breakthrough = listOf(
        "%s unveils breakthrough product, orders pour in",
        "%s wins landmark contract worth billions",
        "%s announces game-changing technology partnership",
    )
    val scandal = listOf(
        "%s under investigation over accounting irregularities",
        "%s CEO resigns amid fraud allegations",
        "%s hit by massive data breach and class action",
    )
    val buyout = listOf(
        "%s receives takeover bid at steep premium",
        "%s agrees to be acquired in blockbuster deal",
    )
    val upgrade = listOf("Analysts upgrade %s to Strong Buy", "Brokerage raises %s price target sharply")
    val downgrade = listOf("Analysts downgrade %s to Sell", "Brokerage slashes %s price target")
    val squeeze = listOf(
        "%s explodes as retail crowd triggers short squeeze",
        "Social media frenzy sends %s soaring",
    )
    val distress = listOf(
        "%s auditors raise going-concern doubt, lenders circling",
        "%s misses debt payment, restructuring talks under way",
    )
    val rescue = listOf("%s secures emergency financing, survival in sight")
    val bankrupt = listOf("%s files for bankruptcy, shares wiped out")
    val ipo = listOf("%s debuts on the exchange as a new listing")
    val bubbleBurst = listOf(
        "Short-seller report accuses %s of inflated valuation",
        "%s valuation questioned as insiders sell into the rally",
    )
    val sectorBoom = listOf(
        "%s sector surges on policy tailwinds and strong demand",
        "Investors pile into %s stocks as outlook brightens",
    )
    val sectorSlump = listOf(
        "%s sector slides as regulators tighten the screws",
        "Demand worries hammer %s stocks",
    )
    val rateHike = listOf("Central bank hikes rates, markets wobble")
    val rateCut = listOf("Central bank cuts rates, stocks cheer")
    val stimulus = listOf("Government unveils huge stimulus package, markets rally")
    val recessionScare = listOf("Recession fears grow as economic data disappoints")

    val warnings = listOf(
        "Credit spreads widen sharply as lenders turn cautious",
        "Insider selling hits multi-year high across the market",
        "Hedge funds quietly cut risk, trading desks report",
        "Market breadth deteriorates despite index strength",
        "Margin debt at record levels, analysts warn of fragility",
        "Volatility gauge creeps higher, options traders buying protection",
        "Funding markets show unusual stress overnight",
    )

    val crashHeadline = mapOf(
        CrashKind.CREDIT_CRUNCH to "CREDIT CRUNCH: lenders freeze funding, markets plunge",
        CrashKind.BUBBLE_POP to "BUBBLE POPS: speculative stocks collapse as sentiment flips",
        CrashKind.SUPPLY_SHOCK to "SUPPLY SHOCK: global disruption sends markets tumbling",
        CrashKind.BANK_RUN to "BANK RUN: panic spreads through the financial system",
        CrashKind.FLASH_CRASH to "FLASH CRASH: algorithms dump stocks, prices in freefall",
    )

    fun fmt(templates: List<String>, rnd: Random, subject: String): String = rnd.pick(templates).replace("%s", subject)
}
