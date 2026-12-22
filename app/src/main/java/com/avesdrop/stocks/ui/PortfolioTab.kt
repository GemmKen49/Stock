package com.avesdrop.stocks.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.avesdrop.stocks.data.GameViewModel
import com.avesdrop.stocks.engine.Cfg
import com.avesdrop.stocks.engine.Snapshot
import com.avesdrop.stocks.engine.money
import kotlin.math.abs

@Composable
fun PortfolioTab(snap: Snapshot, vm: GameViewModel, onOpen: (String) -> Unit, onOpenActivity: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val a = snap.account
    var range by rememberSaveable { mutableIntStateOf(0) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    val series = if (range == 0) snap.nwIntraday else snap.nwDaily
    val ratioText = if (a.gross <= 0.0) "flat" else fmtPlainPct(a.marginRatio)
    val ratioColor = when {
        a.gross <= 0.0 -> cs.onSurface
        a.marginRatio < 0.26 -> cs.error
        a.marginRatio < 0.4 -> cs.primary
        else -> cs.tertiary
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Panel {
                SectionTitle("Net worth")
                LineChart(
                    series,
                    Modifier.fillMaxWidth().height(130.dp),
                    color = changeColor(snap.netWorth - snap.startCash),
                    baseline = snap.startCash,
                )
                ChoiceChips(listOf("Live", "Daily"), range, { range = it })
            }
        }
        item {
            Panel {
                SectionTitle("Account")
                StatLine("Cash", money(a.cash), valueColor = if (a.cash < 0) cs.error else cs.onSurface)
                StatLine("Exposure", "${money(a.gross)} (${String.format(java.util.Locale.US, "%.2f", a.leverage)}x)")
                StatLine("Equity / exposure", ratioText, valueColor = ratioColor, bold = true)
                StatLine("Buying power", money(a.buyingPower))
                Text(
                    "Margin call at ${fmtPlainPct(Cfg.MAINTENANCE)}: the broker sells your biggest position until you are back above ${fmtPlainPct(Cfg.LIQUIDATE_TO)}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }
        item {
            Panel {
                SectionTitle("Running costs")
                StatLine("Overhead per day", money(a.dailyOverhead))
                StatLine("Overhead paid", money(a.overheadPaid))
                StatLine("Commissions paid", money(a.feesPaid))
                StatLine("Interest + borrow fees", money(a.interestPaid))
                StatLine("Realized P&L", fmtSignedMoney(a.realizedPnl), valueColor = changeColor(a.realizedPnl))
                StatLine("Trades / margin calls", "${a.trades} / ${a.marginCalls}")
                StatLine("Peak net worth", money(a.peakNetWorth))
                StatLine("Rank vs. AI traders", "#${snap.rank} of ${snap.traders.size + 1}")
            }
        }
        item { SectionTitle("Open positions") }
        if (snap.positions.isEmpty()) {
            item { Text("No open positions. Idle cash does not grow, but overhead keeps ticking.", color = cs.onSurfaceVariant) }
        }
        snap.positions.forEach { p ->
            item(key = "pos_" + p.ticker) {
                Panel(Modifier.clickable { onOpen(p.ticker) }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(p.ticker, fontWeight = FontWeight.Black)
                                Pill(if (p.isShort) "SHORT" else "LONG", if (p.isShort) cs.error else cs.tertiary)
                            }
                            Text(
                                "${fmtInt(abs(p.shares))} sh @ ${fmtPrice(p.avgCost)} \u2192 ${fmtPrice(p.price)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                            if (p.stop != null || p.target != null) {
                                Text(
                                    "Stop ${p.stop?.let { fmtPrice(it) } ?: "-"} \u00B7 Target ${p.target?.let { fmtPrice(it) } ?: "-"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant,
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(fmtSignedMoney(p.pnl), color = changeColor(p.pnl), fontWeight = FontWeight.Bold)
                            Text(fmtPct(p.pnlPct), color = changeColor(p.pnl), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        item {
            Panel(Modifier.clickable(onClick = onOpenActivity)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Activity log", fontWeight = FontWeight.Bold)
                        Text(
                            snap.log.firstOrNull()?.text ?: "No activity yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text("\u203A", style = MaterialTheme.typography.headlineSmall, color = cs.onSurfaceVariant)
                }
            }
        }
        item {
            OutlinedButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth()) { Text("Abandon this run") }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Abandon run?") },
            text = { Text("Your run ends immediately and cannot be resumed. It will be recorded as abandoned.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    vm.abandon()
                }) { Text("Abandon") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Keep playing") } },
        )
    }
}
