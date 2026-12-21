package com.avesdrop.stocks.engine

import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

fun mix(a: Long, b: Long): Long {
    var x = a xor (b * -7046029254386353131L)
    x = x xor (x ushr 33)
    x *= -49064778989728563L
    x = x xor (x ushr 33)
    x *= -4265267296055464877L
    x = x xor (x ushr 33)
    return x
}

fun Random.gauss(): Double {
    var u = nextDouble()
    while (u <= 1e-12) u = nextDouble()
    val v = nextDouble()
    return sqrt(-2.0 * ln(u)) * cos(2.0 * PI * v)
}

fun Random.range(lo: Double, hi: Double): Double = lo + nextDouble() * (hi - lo)

fun <T> Random.pick(list: List<T>): T = list[nextInt(list.size)]

fun clamp(v: Double, lo: Double, hi: Double): Double = if (v < lo) lo else if (v > hi) hi else v

fun <T> MutableList<T>.addCapped(item: T, cap: Int) {
    add(item)
    while (size > cap) removeAt(0)
}

fun money(v: Double): String {
    val a = kotlin.math.abs(v)
    val s = when {
        a >= 1e9 -> String.format(Locale.US, "%.2fB", a / 1e9)
        a >= 1e6 -> String.format(Locale.US, "%.2fM", a / 1e6)
        a >= 1e4 -> String.format(Locale.US, "%,.0f", a)
        else -> String.format(Locale.US, "%,.2f", a)
    }
    return (if (v < 0) "-$" else "$") + s
}

/** Price impact (as a fraction) of an order of [dollars] in a stock with market depth [depth]. */
fun impactFor(dollars: Double, depth: Double): Double = min(0.12, 0.25 * dollars / depth)
