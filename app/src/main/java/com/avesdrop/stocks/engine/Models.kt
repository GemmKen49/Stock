package com.avesdrop.stocks.engine

import kotlinx.serialization.Serializable

/** Global tuning constants. One simulated trading day lasts TICKS_PER_DAY * TICK_MS of real time (30 s). */
object Cfg {
    const val TICK_MS = 1500L
    const val TICKS_PER_DAY = 20
    const val DAYS_PER_YEAR = 252.0
    const val DT = 1.0 / (TICKS_PER_DAY * DAYS_PER_YEAR)
    const val MAX_CATCHUP_TICKS = 200_000L
    const val INTRADAY_POINTS = 90
    const val DAILY_POINTS = 150
    const val NEWS_KEEP = 90
    const val LOG_KEEP = 120
    const val MAX_LEVERAGE = 3.0
    const val MAINTENANCE = 0.20
    const val LIQUIDATE_TO = 0.30
    const val MARGIN_RATE = 0.08
    const val BORROW_RATE = 0.03
    const val BASE_MARKET_VOL = 0.16
    const val SECTOR_VOL = 0.12
}

@Serializable
enum class Difficulty(
    val label: String,
    val startCash: Double,
    val target: Double,
    val commission: Double,
    val dailyBurnPct: Double,
    val crashMult: Double,
    val volMult: Double,
    val blurb: String,
) {
    EASY("Easy", 25_000.0, 500_000.0, 0.0005, 0.0003, 0.7, 0.9, "Bigger bankroll, lower target, gentler crashes."),
    NORMAL("Normal", 10_000.0, 1_000_000.0, 0.001, 0.0006, 1.0, 1.0, "The standard climb from $10K to $1M."),
    HARD("Hard", 5_000.0, 1_000_000.0, 0.002, 0.001, 1.4, 1.15, "Tiny bankroll, heavy costs, frequent brutal crashes."),
    CUSTOM("Custom", 10_000.0, 1_000_000.0, 0.001, 0.0006, 1.0, 1.0, "Pick your own bankroll, goal and time limit."),
}

@Serializable
enum class GameMode(val label: String, val blurb: String, val hasGoal: Boolean, val timed: Boolean) {
    GOAL("Goal run", "Reach the goal amount before you go bankrupt. No time limit.", true, false),
    TIMED_GOAL("Timed + goal", "Reach the goal before the clock runs out.", true, true),
    TIMED_RANK("Timed leaderboard", "No goal. When time is up, finish #1 on the leaderboard against the AI traders.", false, true),
}

@Serializable
enum class Status { PLAYING, WON, BANKRUPT, ABANDONED, TIMEUP }

@Serializable
enum class Sector(val label: String) {
    TECH("Technology"), ENERGY("Energy"), FINANCE("Finance"),
    HEALTH("Healthcare"), CONSUMER("Consumer"), INDUSTRIAL("Industrial"),
}

@Serializable
enum class Archetype(val label: String, val vol: Double, val mu: Double, val depth: Double, val beta: Double) {
    BLUE_CHIP("Blue chip", 0.20, 0.08, 40e6, 0.9),
    GROWTH("Growth", 0.38, 0.16, 15e6, 1.2),
    CYCLICAL("Cyclical", 0.30, 0.09, 15e6, 1.3),
    PENNY("Penny stock", 0.70, 0.04, 2e6, 1.4),
    MEME("Meme stock", 0.95, 0.00, 5e6, 1.1),
}

@Serializable
enum class Regime(val label: String, val mu: Double, val vol: Double) {
    BULL("Bull market", 0.35, 0.85),
    SIDEWAYS("Sideways", 0.0, 1.0),
    BEAR("Bear market", -0.35, 1.3),
    RECOVERY("Recovery", 0.5, 1.1),
    CRASH("Crash", -2.5, 2.2),
}

@Serializable
enum class EventKind {
    EARNINGS_BEAT, EARNINGS_MISS, BREAKTHROUGH, SCANDAL, BUYOUT, UPGRADE, DOWNGRADE, SQUEEZE, DISTRESS,
    SECTOR_BOOM, SECTOR_SLUMP,
}

@Serializable
enum class CrashKind(val label: String) {
    CREDIT_CRUNCH("Credit crunch"), BUBBLE_POP("Bubble pop"), SUPPLY_SHOCK("Supply shock"),
    BANK_RUN("Bank run"), FLASH_CRASH("Flash crash"),
}

@Serializable
enum class NewsKind { COMPANY, SECTOR, MACRO, WARNING, CRASH, TRADER, SYSTEM }

@Serializable
enum class LogKind { TRADE, STOP, MARGIN, SYSTEM }

@Serializable
enum class TraderType(val label: String, val blurb: String) {
    MOMENTUM("Momentum chaser", "Buys what is rising, dumps what is falling. Feeds bubbles and crashes."),
    VALUE("Value investor", "Buys beaten-down stocks, sells expensive ones. Slow, patient, stabilizing."),
    CONTRARIAN("Contrarian", "Fades big moves: buys panics, sells euphoria."),
    PANIC("Panic seller", "Retail crowd. Sells into drops, chases rallies when calm."),
    WHALE("Whale", "Huge capital. Accumulates one stock for days, then distributes it."),
    NOISE("Noise trader", "Random small trades. Adds chatter and liquidity."),
    INSIDER("Insider", "Often trades just before news breaks. Not always right."),
    LEVERAGED("Leveraged fund", "Trend-following with borrowed money. Forced selling when margin-called."),
}

@Serializable
class Stock(
    val ticker: String,
    val name: String,
    val sector: Sector,
    val archetype: Archetype,
    var price: Double,
    var fair: Double,
    val mu: Double,
    val sigma: Double,
    val beta: Double,
    val depth: Double,
    var hype: Double = 0.0,
    var prevClose: Double = 0.0,
    var listedTick: Long = 0,
    var distressAt: Long = -1,
    var willFail: Boolean = false,
    val intraday: MutableList<Double> = mutableListOf(),
    val daily: MutableList<Double> = mutableListOf(),
)

@Serializable
class Shock(
    val sector: Sector?,
    val ticker: String?,
    val perTick: Double,
    var remaining: Int,
    var delay: Int = 0,
    val scaleByBeta: Boolean = true,
    val fairShare: Double = 0.0,
)

@Serializable
class Pending(
    val fireTick: Long,
    val kind: EventKind,
    val ticker: String?,
    val sector: Sector?,
    val magnitude: Double,
)

@Serializable
class News(
    val id: Long,
    val tick: Long,
    val headline: String,
    val ticker: String?,
    val sector: Sector?,
    val sentiment: Int,
    val kind: NewsKind,
    val important: Boolean,
)

@Serializable
class LogEntry(
    val id: Long,
    val tick: Long,
    val text: String,
    val kind: LogKind,
    val important: Boolean,
)

@Serializable
class TraderAction(val tick: Long, val text: String)

@Serializable
class Trader(
    val id: Int,
    var name: String,
    val type: TraderType,
    var cash: Double,
    var startCapital: Double,
    val holdings: MutableMap<String, Double> = mutableMapOf(),
    val actRate: Double,
    val sizeFrac: Double,
    var target: String? = null,
    var phase: Int = 0,
    var phaseEnd: Long = 0,
    var generation: Int = 1,
    val nwDaily: MutableList<Double> = mutableListOf(),
    val actions: MutableList<TraderAction> = mutableListOf(),
    /** Net worth when the run began; 0 means "use startCapital" (old saves). */
    var baseNw: Double = 0.0,
)

@Serializable
class Position(
    val ticker: String,
    var shares: Long,
    var avgCost: Double,
    var stop: Double? = null,
    var target: Double? = null,
)

@Serializable
class Account(
    var cash: Double,
    val positions: MutableMap<String, Position> = mutableMapOf(),
    var feesPaid: Double = 0.0,
    var interestPaid: Double = 0.0,
    var overheadPaid: Double = 0.0,
    var realizedPnl: Double = 0.0,
    var trades: Int = 0,
    var marginCalls: Int = 0,
    var peakNetWorth: Double = 0.0,
    var maxDrawdown: Double = 0.0,
)

@Serializable
class GameState(
    val seed: Long,
    val difficulty: Difficulty,
    val startMs: Long,
    var lastTickMs: Long,
    var status: Status = Status.PLAYING,
    var tick: Long = 0,
    val stocks: MutableList<Stock> = mutableListOf(),
    val traders: MutableList<Trader> = mutableListOf(),
    val account: Account,
    val shocks: MutableList<Shock> = mutableListOf(),
    val pending: MutableList<Pending> = mutableListOf(),
    val news: MutableList<News> = mutableListOf(),
    val log: MutableList<LogEntry> = mutableListOf(),
    var regime: Regime = Regime.BULL,
    var regimeEnd: Long = 0,
    var nextCrashTick: Long = 0,
    var crashKind: CrashKind = CrashKind.CREDIT_CRUNCH,
    var crashWarnTick: Long = -1,
    var falseAlarmTick: Long = -1,
    var nextMacroTick: Long = 0,
    var index: Double = 100.0,
    val indexIntraday: MutableList<Double> = mutableListOf(),
    val indexDaily: MutableList<Double> = mutableListOf(),
    val idxRets: MutableList<Double> = mutableListOf(),
    val nwIntraday: MutableList<Double> = mutableListOf(),
    val nwDaily: MutableList<Double> = mutableListOf(),
    var nextId: Long = 1,
    var lastNotifiedId: Long = 0,
    var endTick: Long = -1,
    var endNetWorth: Double = 0.0,
    var archived: Boolean = false,
    var mode: GameMode = GameMode.GOAL,
    var startCash: Double = 0.0,
    var target: Double = 0.0,
    var timeLimitDays: Int = 0,
    var runStartTick: Long = 0,
    val nwLong: MutableList<Double> = mutableListOf(),
    var nwStride: Int = 5,
    var record: RunRecord? = null,
) {
    /** Opening bankroll; falls back to the preset for saves from before custom setups existed. */
    val initialCash: Double get() = if (startCash > 0.0) startCash else difficulty.startCash
    val goal: Double get() = if (target > 0.0) target else difficulty.target
    /** Trading days since the run began (the world's warm-up does not count). */
    val day: Long get() = dayOf(tick)
    fun dayOf(t: Long): Long = maxOf(0L, t - runStartTick) / Cfg.TICKS_PER_DAY
    val deadlineTick: Long get() = if (mode.timed && timeLimitDays > 0) runStartTick + timeLimitDays.toLong() * Cfg.TICKS_PER_DAY else Long.MAX_VALUE
}

@Serializable
class ScoreLine(val label: String, val value: Double, val multiplier: Boolean = false)

@Serializable
class BoardLine(val name: String, val label: String, val ret: Double, val player: Boolean = false)

@Serializable
class RunRecord(
    val difficulty: Difficulty,
    val status: Status,
    val days: Long,
    val finalNetWorth: Double,
    val peakNetWorth: Double,
    val trades: Int,
    var endedMs: Long,
    val mode: GameMode = GameMode.GOAL,
    val startCash: Double = 0.0,
    val target: Double = 0.0,
    val timeLimitDays: Int = 0,
    val maxDrawdown: Double = 0.0,
    val marginCalls: Int = 0,
    val feesPaid: Double = 0.0,
    val interestPaid: Double = 0.0,
    val overheadPaid: Double = 0.0,
    val realizedPnl: Double = 0.0,
    val rank: Int = 0,
    val participants: Int = 0,
    val score: Int = 0,
    val title: String = "",
    val breakdown: List<ScoreLine> = emptyList(),
    val board: List<BoardLine> = emptyList(),
    val nwSeries: List<Double> = emptyList(),
)

@Serializable
class RunHistory(val runs: MutableList<RunRecord> = mutableListOf())
