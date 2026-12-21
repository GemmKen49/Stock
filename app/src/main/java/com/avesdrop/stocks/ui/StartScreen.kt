package com.avesdrop.stocks.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.avesdrop.stocks.engine.Cfg
import com.avesdrop.stocks.engine.Difficulty
import com.avesdrop.stocks.engine.RunRecord
import com.avesdrop.stocks.engine.Status
import com.avesdrop.stocks.engine.money
import java.text.DateFormat
import java.util.Date

@Composable
fun StartScreen(history: List<RunRecord>, onStart: (Difficulty) -> Unit, modifier: Modifier = Modifier) {
    var pick by rememberSaveable { mutableIntStateOf(1) }
    val all = Difficulty.values()
    val diff = all[pick.coerceIn(0, all.size - 1)]
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("STOCK BOSS", fontSize = 34.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
                Text(
                    "Fictional market. Real-time clock. One run, no do-overs.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            Panel {
                SectionTitle("How it works")
                val rules = listOf(
                    "Grow your bankroll to the target before your net worth hits zero.",
                    "The market runs on a real clock: 1 trading day = ${dayLengthText()}. It keeps running when the app is closed, so protect positions with stop-loss orders.",
                    "Every day costs you overhead, plus commissions, 8% margin interest and 3% short-borrow fees.",
                    "Leverage up to ${Cfg.MAX_LEVERAGE.toInt()}x. Below ${(Cfg.MAINTENANCE * 100).toInt()}% equity the broker force-liquidates you.",
                    "Crashes, bubbles, bankruptcies and squeezes happen. Most crashes have warning signs, but not all.",
                    "16 AI traders move prices: momentum chasers, whales, panic sellers, insiders and more. Watch what they do.",
                )
                rules.forEach {
                    Text("•  $it", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item { SectionTitle("Difficulty") }
        items(all.toList()) { d ->
            val selected = d == diff
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { pick = d.ordinal },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                ),
                border = BorderStroke(
                    if (selected) 2.dp else 1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(d.label, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("${money(d.startCash)}  \u2192  ${money(d.target)}", fontWeight = FontWeight.SemiBold)
                    }
                    Text(d.blurb, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Button(onClick = { onStart(diff) }, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                Text("START RUN", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
        if (history.isNotEmpty()) {
            item { SectionTitle("Past runs") }
            items(history.asReversed()) { r -> RunRow(r) }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun RunRow(r: RunRecord) {
    val won = r.status == Status.WON
    val color = if (won) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(
                    when (r.status) {
                        Status.WON -> "Reached the goal"
                        Status.BANKRUPT -> "Bankrupt"
                        else -> "Abandoned"
                    },
                    fontWeight = FontWeight.Bold,
                    color = color,
                )
                Text(
                    "${r.difficulty.label} \u00B7 ${fmtDay(r.days)} \u00B7 ${r.trades} trades",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(money(r.finalNetWorth), fontWeight = FontWeight.Bold)
                Text(
                    "peak ${money(r.peakNetWorth)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(r.endedMs)),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
