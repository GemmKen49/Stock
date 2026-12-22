package com.avesdrop.stocks.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.avesdrop.stocks.engine.GameMode
import com.avesdrop.stocks.engine.RunRecord
import com.avesdrop.stocks.engine.Status
import com.avesdrop.stocks.engine.money
import java.text.DateFormat
import java.util.Date

@Composable
private fun statusColor(r: RunRecord): Color = when (r.status) {
    Status.WON -> MaterialTheme.colorScheme.tertiary
    Status.ABANDONED -> MaterialTheme.colorScheme.onSurfaceVariant
    else -> MaterialTheme.colorScheme.error
}

private fun statusText(r: RunRecord): String = when (r.status) {
    Status.WON -> if (r.mode == GameMode.TIMED_RANK) "Finished #1" else "Reached the goal"
    Status.BANKRUPT -> "Bankrupt"
    Status.TIMEUP -> if (r.mode == GameMode.TIMED_RANK) "Time up, #${r.rank} of ${r.participants}" else "Time up"
    Status.ABANDONED -> "Abandoned"
    Status.PLAYING -> "In progress"
}

private fun dateText(ms: Long): String =
    if (ms <= 0L) "" else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

@Composable
fun HistoryScreen(history: List<RunRecord>, onBack: () -> Unit, onOpen: (Int) -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("\u2039 Back") }
            Text("History", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        if (history.isEmpty()) {
            Text(
                "No finished runs yet.",
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Panel {
                    SectionTitle("Overview")
                    StatLine("Runs", history.size.toString())
                    StatLine("Wins", history.count { it.status == Status.WON }.toString())
                    StatLine("Best score", (history.maxOfOrNull { it.score } ?: 0).toString(), bold = true)
                    StatLine("Highest peak net worth", money(history.maxOf { it.peakNetWorth }))
                }
            }
            // Newest first; the index passed on is the position in the original list.
            val rows = history.withIndex().toList().asReversed()
            items(rows) { (i, r) -> RunRow(r, onClick = { onOpen(i) }) }
        }
    }
}

@Composable
private fun RunRow(r: RunRecord, onClick: () -> Unit) {
    Panel(Modifier.clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(statusText(r), fontWeight = FontWeight.Bold, color = statusColor(r))
                Text(
                    "${r.mode.label} \u00B7 ${r.difficulty.label} \u00B7 ${fmtSpan(r.days)} \u00B7 ${r.trades} trades",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(money(r.finalNetWorth), fontWeight = FontWeight.Bold)
                if (r.title.isNotEmpty()) {
                    Text("${r.score} \u00B7 ${r.title}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        Text(dateText(r.endedMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun RunDetailScreen(r: RunRecord, onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("\u2039 History") }
            Text("Run details", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Panel {
                    Text(statusText(r), fontSize = 22.sp, fontWeight = FontWeight.Black, color = statusColor(r))
                    if (r.title.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(r.score.toString(), fontSize = 40.sp, fontWeight = FontWeight.Black)
                            Text(r.title, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
                        }
                    }
                    Text(dateText(r.endedMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (r.breakdown.isNotEmpty() || r.score > 0) {
                item {
                    Panel {
                        SectionTitle("Score breakdown")
                        r.breakdown.forEach { l ->
                            if (l.multiplier) StatLine(l.label, "\u00D7" + String.format(java.util.Locale.US, "%.2f", l.value))
                            else StatLine(l.label, (if (l.value >= 0) "+" else "") + Math.round(l.value))
                        }
                        StatLine("Total", r.score.toString(), bold = true)
                    }
                }
            }
            item {
                Panel {
                    SectionTitle("Result")
                    StatLine("Mode", r.mode.label)
                    StatLine("Difficulty", r.difficulty.label)
                    val start = if (r.startCash > 0) r.startCash else r.difficulty.startCash
                    StatLine("Starting cash", money(start))
                    if (r.mode.hasGoal) StatLine("Goal", money(if (r.target > 0) r.target else r.difficulty.target))
                    if (r.mode.timed) StatLine("Time limit", fmtSpan(r.timeLimitDays.toLong()))
                    StatLine("Time played", fmtSpan(r.days))
                    StatLine("Final net worth", money(r.finalNetWorth), bold = true)
                    StatLine("Peak net worth", money(r.peakNetWorth))
                    if (r.participants > 0) StatLine("Leaderboard place", "#${r.rank} of ${r.participants}")
                    if (r.title.isNotEmpty()) StatLine("Worst drop", fmtPlainPct(r.maxDrawdown))
                }
            }
            if (r.nwSeries.size >= 2) {
                item {
                    Panel {
                        SectionTitle("Net worth over the run")
                        LineChart(r.nwSeries, Modifier.fillMaxWidth().height(130.dp), baseline = if (r.startCash > 0) r.startCash else null)
                    }
                }
            }
            item {
                Panel {
                    SectionTitle("Trading")
                    StatLine("Trades", r.trades.toString())
                    if (r.title.isNotEmpty()) {
                        StatLine("Realized profit and loss", fmtSignedMoney(r.realizedPnl), valueColor = changeColor(r.realizedPnl))
                        StatLine("Margin calls", r.marginCalls.toString())
                        StatLine("Commissions", money(r.feesPaid))
                        StatLine("Interest and borrow fees", money(r.interestPaid))
                        StatLine("Overhead", money(r.overheadPaid))
                    }
                }
            }
            if (r.board.isNotEmpty()) {
                item {
                    Panel {
                        SectionTitle("Final leaderboard")
                        r.board.forEachIndexed { i, b ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "${i + 1}. ${b.name}" + if (b.player) "" else "  \u00B7  ${b.label}",
                                    fontWeight = if (b.player) FontWeight.Bold else FontWeight.Normal,
                                    color = if (b.player) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                )
                                Text(fmtPct(b.ret, 0), color = changeColor(b.ret), fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
    }
}
