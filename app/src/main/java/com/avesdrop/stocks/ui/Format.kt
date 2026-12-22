package com.avesdrop.stocks.ui

import com.avesdrop.stocks.engine.Cfg
import java.util.Locale

fun fmtPrice(v: Double): String = when {
    v >= 100_000 -> String.format(Locale.US, "$%,.0f", v)
    v >= 1.0 -> String.format(Locale.US, "$%,.2f", v)
    else -> String.format(Locale.US, "$%.3f", v)
}

fun fmtPct(v: Double, digits: Int = 1): String = String.format(Locale.US, "%+." + digits + "f%%", v * 100.0)

fun fmtPlainPct(v: Double, digits: Int = 0): String = String.format(Locale.US, "%." + digits + "f%%", v * 100.0)

fun fmtInt(v: Long): String = String.format(Locale.US, "%,d", v)

fun fmtSignedMoney(v: Double): String =
    (if (v >= 0) "+" else "-") + com.avesdrop.stocks.engine.money(kotlin.math.abs(v))

fun fmtDay(day: Long): String = "Y${day / 252 + 1} D${day % 252 + 1}"

fun hypeLabel(h: Double): String = when {
    h > 0.6 -> "Frenzy"
    h > 0.25 -> "Hot"
    h < -0.6 -> "Dumped"
    h < -0.25 -> "Cold"
    else -> "Neutral"
}

fun volLabel(sigma: Double): String = when {
    sigma < 0.25 -> "Low"
    sigma < 0.5 -> "Medium"
    sigma < 0.8 -> "High"
    else -> "Extreme"
}

fun depthLabel(depth: Double): String = when {
    depth >= 30e6 -> "Deep"
    depth >= 10e6 -> "Decent"
    depth >= 4e6 -> "Thin"
    else -> "Very thin"
}

/** Real-time length of one simulated trading day, for the rules text. */
fun dayLengthText(): String = "${Cfg.TICKS_PER_DAY * Cfg.TICK_MS / 1000} s"

/** "2y 40d" or "90d". */
fun fmtSpan(days: Long): String =
    if (days >= 252) "${days / 252}y ${days % 252}d" else "${days}d"

/** Wall-clock time that [days] trading days take, e.g. "about 3.0 h" or "about 2.1 days". */
fun realTimeText(days: Long): String {
    val secs = days * Cfg.TICKS_PER_DAY * Cfg.TICK_MS / 1000.0
    return when {
        secs < 3600 -> "about ${Math.round(secs / 60.0)} min"
        secs < 48 * 3600 -> String.format(Locale.US, "about %.1f h", secs / 3600.0)
        else -> String.format(Locale.US, "about %.1f days", secs / 86400.0)
    }
}

fun fmtYears(days: Int): String {
    val y = days / 252.0
    return if (y == Math.floor(y)) "${y.toInt()} yr" else String.format(Locale.US, "%.1f yr", y)
}
