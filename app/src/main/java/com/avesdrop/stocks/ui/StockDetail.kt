package com.avesdrop.stocks.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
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

    // The trade controls live in a fixed bar at the bottom, so nothing above them can push them around.
    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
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
                item { ProtectionPanel(st, vm, onMessage) }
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
        TradeBar(st, snap, vm, onMessage)
    }
}

/** Fixed-size trade controls. Every element is always present, so taps never land on a moved button. */
@Composable
private fun TradeBar(st: StockView, snap: Snapshot, vm: GameViewModel, onMessage: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var text by rememberSaveable(st.ticker) { mutableStateOf("") }
    val qty = text.toLongOrNull() ?: 0L
    val held = st.heldShares
    val notional = qty * st.price
    val impact = impactFor(notional, st.depth)
    val fee = max(1.0, notional * snap.difficulty.commission)
    // Share of buying power that sizing chips refer to (never more than the engine would accept).
    val base = when {
        held > 0 -> st.maxBuy
        held < 0 -> st.maxShort
        else -> minOf(st.maxBuy, st.maxShort)
    }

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

    fun fill(fraction: Double) {
        val q = (base * fraction).toLong()
        text = if (q > 0L) q.toString() else ""
    }

    Surface(Modifier.fillMaxWidth(), color = cs.surface, tonalElevation = 3.dp, shadowElevation = 8.dp) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Buying power ${money(snap.account.buyingPower)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(
                    when {
                        held > 0 -> "Long ${fmtInt(held)}"
                        held < 0 -> "Short ${fmtInt(-held)}"
                        else -> "No position"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        held > 0 -> cs.tertiary
                        held < 0 -> cs.error
                        else -> cs.onSurfaceVariant
                    },
                    maxLines = 1,
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() }.take(9) },
                    label = { Text("Shares") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                Column(Modifier.width(120.dp).height(56.dp), verticalArrangement = Arrangement.Center) {
                    Text(
                        if (qty > 0) "\u2248 ${money(notional)}" else "\u2248 \u2014",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (qty > 0) "fee ${money(fee)}" else "fee \u2014",
                        fontSize = 11.sp,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Text(
                        if (qty > 0) "impact ${fmtPlainPct(impact, 1)}" else "impact \u2014",
                        fontSize = 11.sp,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("10%" to 0.10, "25%" to 0.25, "50%" to 0.50, "75%" to 0.75, "Max" to 1.0).forEach { (label, f) ->
                    OutlinedButton(
                        onClick = { fill(f) },
                        enabled = base > 0,
                        modifier = Modifier.weight(1f).height(36.dp),
                        contentPadding = PaddingValues(0.dp),
                    ) { Text(label, fontSize = 12.sp, maxLines = 1) }
                }
                OutlinedButton(
                    onClick = { text = abs(held).toString() },
                    enabled = held != 0L,
                    modifier = Modifier.weight(1f).height(36.dp),
                    contentPadding = PaddingValues(0.dp),
                ) { Text("Held", fontSize = 12.sp, maxLines = 1) }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val pad = PaddingValues(horizontal = 4.dp)
                Button(
                    onClick = { if (qty > st.maxBuy) onMessage("Not enough buying power. Max is ${fmtInt(st.maxBuy)} shares.") else exec(qty) },
                    enabled = held >= 0 && qty > 0,
                    modifier = Modifier.weight(1f).height(46.dp),
                    contentPadding = pad,
                    colors = ButtonDefaults.buttonColors(containerColor = cs.tertiary, contentColor = cs.onTertiary),
                ) { Text("Buy", maxLines = 1) }
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = { exec(-minOf(qty, held)) },
                    enabled = held > 0 && qty > 0,
                    modifier = Modifier.weight(1f).height(46.dp),
                    contentPadding = pad,
                    colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
                ) { Text("Sell", maxLines = 1) }
                Spacer(Modifier.width(20.dp))
                Button(
                    onClick = { if (qty > st.maxShort) onMessage("Not enough buying power. Max is ${fmtInt(st.maxShort)} shares.") else exec(-qty) },
                    enabled = held <= 0 && qty > 0,
                    modifier = Modifier.weight(1f).height(46.dp),
                    contentPadding = pad,
                    colors = ButtonDefaults.buttonColors(containerColor = cs.secondary, contentColor = cs.onSecondary),
                ) { Text("Short", maxLines = 1) }
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = { exec(minOf(qty, -held)) },
                    enabled = held < 0 && qty > 0,
                    modifier = Modifier.weight(1f).height(46.dp),
                    contentPadding = pad,
                    colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                ) { Text("Cover", maxLines = 1) }
            }
        }
    }
}

@Composable
private fun ProtectionPanel(st: StockView, vm: GameViewModel, onMessage: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val long = st.heldShares > 0
    var stopOpen by remember { mutableStateOf(false) }
    var targetOpen by remember { mutableStateOf(false) }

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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick = { stopOpen = true }, modifier = Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Stop-loss \u25BE", fontSize = 11.sp, color = cs.onSurfaceVariant, maxLines = 1)
                        Text(st.stop?.let { fmtPrice(it) } ?: "None", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                DropdownMenu(expanded = stopOpen, onDismissRequest = { stopOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("None") },
                        onClick = {
                            stopOpen = false
                            setOrders(null, st.target)
                        },
                    )
                    listOf(0.05, 0.10, 0.15, 0.20, 0.30).forEach { p ->
                        val level = if (long) st.price * (1 - p) else st.price * (1 + p)
                        DropdownMenuItem(
                            text = { Text("${if (long) "-" else "+"}${(p * 100).toInt()}%  \u00B7  ${fmtPrice(level)}") },
                            onClick = {
                                stopOpen = false
                                setOrders(level, st.target)
                            },
                        )
                    }
                }
            }
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick = { targetOpen = true }, modifier = Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Take-profit \u25BE", fontSize = 11.sp, color = cs.onSurfaceVariant, maxLines = 1)
                        Text(st.target?.let { fmtPrice(it) } ?: "None", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                DropdownMenu(expanded = targetOpen, onDismissRequest = { targetOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("None") },
                        onClick = {
                            targetOpen = false
                            setOrders(st.stop, null)
                        },
                    )
                    listOf(0.10, 0.25, 0.50, 0.75).forEach { p ->
                        val level = if (long) st.price * (1 + p) else st.price * (1 - p)
                        DropdownMenuItem(
                            text = { Text("${if (long) "+" else "-"}${(p * 100).toInt()}%  \u00B7  ${fmtPrice(level)}") },
                            onClick = {
                                targetOpen = false
                                setOrders(st.stop, level)
                            },
                        )
                    }
                }
            }
        }
        Text(
            "Levels are set from the current price and keep working while the app is closed.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
    }
}
