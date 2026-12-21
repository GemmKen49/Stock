@file:OptIn(ExperimentalMaterial3Api::class)

package com.avesdrop.stocks.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.avesdrop.stocks.data.GameViewModel
import com.avesdrop.stocks.engine.Snapshot
import com.avesdrop.stocks.engine.StockView
import com.avesdrop.stocks.engine.TradeResult
import com.avesdrop.stocks.engine.impactFor
import com.avesdrop.stocks.engine.money
import kotlin.math.abs
import kotlin.math.max

@Composable
fun StockDetail(snap: Snapshot, ticker: String, vm: GameViewModel, onBack: () -> Unit, onMessage: (String) -> Unit) {
    val st = snap.stocks.firstOrNull { it.ticker == ticker }
    if (st == null) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("This stock is no longer listed.", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onBack) { Text("\u2039 Back") }
        }
        return
    }
    var range by rememberSaveable { mutableIntStateOf(0) }
    val cs = MaterialTheme.colorScheme
    val series = if (range == 0) st.intraday else st.daily
    val color = changeColor(st.dayChange)
    val position = snap.positions.firstOrNull { it.ticker == st.ticker }
    val related = snap.news.filter { it.ticker == st.ticker }.take(5)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TextButton(onClick = onBack) { Text("\u2039 Back to list") }
        }
        item {
            Panel {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(st.ticker, fontSize = 28.sp, fontWeight = FontWeight.Black)
                        Text(st.name, color = cs.onSurfaceVariant)
                        Text(
                            "${st.sector.label} \u00B7 ${st.archetype.label}",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(fmtPrice(st.price), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Text(fmtPct(st.dayChange, 2) + " today", color = color, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (st.distressed) {
                    Pill("GOING-CONCERN WARNING: this company may go bankrupt", cs.error)
                }
                LineChart(series, Modifier.fillMaxWidth().height(170.dp), color = color)
                if (series.size >= 2) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Low ${fmtPrice(series.min())}", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        Text("High ${fmtPrice(series.max())}", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    }
                }
                ChoiceChips(listOf("Live", "Daily"), range, { range = it })
            }
        }
        item {
            Panel {
                SectionTitle("Profile")
                StatLine("Volatility", "${volLabel(st.volatility)} (${fmtPlainPct(st.volatility)} / yr)")
                StatLine("Liquidity", "${depthLabel(st.depth)} (${money(st.depth)} depth)")
                StatLine("Crowd sentiment", hypeLabel(st.hype), valueColor = changeColor(st.hype))
                Text(
                    "Large orders move the price against you. Thin stocks slip the most.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }
        if (position != null) {
            item {
                Panel {
                    SectionTitle(if (position.isShort) "Your short position" else "Your long position")
                    StatLine("Shares", fmtInt(abs(position.shares)))
                    StatLine("Average price", fmtPrice(position.avgCost))
                    StatLine("Market value", money(abs(position.value)))
                    StatLine(
                        "Unrealized P&L",
                        "${fmtSignedMoney(position.pnl)} (${fmtPct(position.pnlPct)})",
                        valueColor = changeColor(position.pnl),
                        bold = true,
                    )
                }
            }
        }
        item { TradePanel(st, snap, vm, onMessage) }
        if (st.heldShares != 0L) {
            item { ProtectionPanel(st, vm, onMessage) }
        }
        if (st.owners.isNotEmpty()) {
            item {
                Panel {
                    SectionTitle("Biggest holders among traders")
                    st.owners.forEach { o ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(o.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(o.type.label, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            }
                            Text(money(o.value), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        if (related.isNotEmpty()) {
            item {
                Panel {
                    SectionTitle("Latest news")
                    related.forEach { n -> NewsItemRow(n, onOpen = null) }
                }
            }
        }
    }
}

@Composable
private fun TradePanel(st: StockView, snap: Snapshot, vm: GameViewModel, onMessage: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var text by rememberSaveable(st.ticker) { mutableStateOf("") }
    val qty = text.toLongOrNull() ?: 0L
    val held = st.heldShares
    val notional = qty * st.price
    val impact = impactFor(notional, st.depth)
    val fee = max(1.0, notional * snap.difficulty.commission)

    fun exec(signed: Long) {
        vm.trade(st.ticker, signed) { r ->
            when (r) {
                is TradeResult.Ok -> {
                    onMessage(r.message)
                    text = ""
                }
                is TradeResult.Fail -> onMessage(r.reason)
            }
        }
    }

    Panel {
        SectionTitle("Trade")
        OutlinedTextField(
            value = text,
            onValueChange = { v -> text = v.filter { it.isDigit() }.take(9) },
            label = { Text("Number of shares") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (held >= 0) TextButton(onClick = { text = st.maxBuy.toString() }) { Text("Max buy ${fmtInt(st.maxBuy)}") }
            if (held <= 0) TextButton(onClick = { text = st.maxShort.toString() }) { Text("Max short ${fmtInt(st.maxShort)}") }
            if (held != 0L) TextButton(onClick = { text = abs(held).toString() }) { Text("All ${fmtInt(abs(held))}") }
        }
        if (qty > 0) {
            Text(
                "\u2248 ${money(notional)} \u00B7 fee ${money(fee)} \u00B7 price impact ${fmtPlainPct(impact, 2)}",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { if (qty > st.maxBuy) onMessage("Not enough buying power. Max is ${fmtInt(st.maxBuy)} shares.") else exec(qty) },
                enabled = held >= 0 && qty > 0,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = cs.tertiary, contentColor = cs.onTertiary),
            ) { Text("Buy") }
            Button(
                onClick = { exec(-minOf(qty, held)) },
                enabled = held > 0 && qty > 0,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
            ) { Text("Sell") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { if (qty > st.maxShort) onMessage("Not enough buying power. Max is ${fmtInt(st.maxShort)} shares.") else exec(-qty) },
                enabled = held <= 0 && qty > 0,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = cs.secondary, contentColor = cs.onSecondary),
            ) { Text("Short") }
            Button(
                onClick = { exec(minOf(qty, -held)) },
                enabled = held < 0 && qty > 0,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
            ) { Text("Cover") }
        }
        Text(
            "Buying power: ${money(snap.account.buyingPower)} \u00B7 Leverage ${String.format(java.util.Locale.US, "%.1f", snap.account.leverage)}x",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
    }
}

@Composable
private fun ProtectionPanel(st: StockView, vm: GameViewModel, onMessage: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val long = st.heldShares > 0

    fun setOrders(stop: Double?, target: Double?) {
        vm.protect(st.ticker, stop, target) { r ->
            onMessage(
                when (r) {
                    is TradeResult.Ok -> r.message
                    is TradeResult.Fail -> r.reason
                },
            )
        }
    }

    Panel {
        SectionTitle("Protective orders")
        StatLine("Stop-loss", st.stop?.let { fmtPrice(it) } ?: "none")
        StatLine("Take-profit", st.target?.let { fmtPrice(it) } ?: "none")
        Text(
            "These keep working while the app is closed.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.05, 0.10, 0.20).forEach { p ->
                AssistChip(
                    onClick = { setOrders(if (long) st.price * (1 - p) else st.price * (1 + p), st.target) },
                    label = { Text("Stop ${if (long) "-" else "+"}${(p * 100).toInt()}%") },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.10, 0.25, 0.50).forEach { p ->
                AssistChip(
                    onClick = { setOrders(st.stop, if (long) st.price * (1 + p) else st.price * (1 - p)) },
                    label = { Text("Target ${if (long) "+" else "-"}${(p * 100).toInt()}%") },
                )
            }
        }
        TextButton(onClick = { setOrders(null, null) }) { Text("Clear both") }
    }
}
