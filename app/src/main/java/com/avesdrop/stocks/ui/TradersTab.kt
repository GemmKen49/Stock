package com.avesdrop.stocks.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.avesdrop.stocks.engine.Snapshot
import com.avesdrop.stocks.engine.TraderView
import com.avesdrop.stocks.engine.money

private data class Row2(val trader: TraderView?, val ret: Double, val worth: Double)

@Composable
fun TradersTab(snap: Snapshot, onOpen: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val myReturn = snap.netWorth / snap.startCash - 1.0
    val rows = (snap.traders.map { Row2(it, it.returnPct, it.netWorth) } + Row2(null, myReturn, snap.netWorth))
        .sortedByDescending { it.ret }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                "Leaderboard by return since the run began. Tap a trader to see their style, holdings and latest moves.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
        items(rows.withIndex().toList(), key = { it.value.trader?.id ?: -1 }) { (i, r) ->
            val t = r.trader
            Panel(if (t != null) Modifier.clickable { onOpen(t.id) } else Modifier) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${i + 1}", fontSize = 18.sp, fontWeight = FontWeight.Black, color = cs.onSurfaceVariant)
                    Column(Modifier.weight(1f)) {
                        Text(t?.name ?: "YOU", fontWeight = FontWeight.Bold, color = if (t == null) cs.primary else cs.onSurface)
                        Text(
                            t?.type?.label ?: "Stock Boss in training",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(money(r.worth), fontWeight = FontWeight.SemiBold)
                        Text(fmtPct(r.ret, 0), color = changeColor(r.ret), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
fun TraderDetail(snap: Snapshot, id: Int, onBack: () -> Unit, onOpenStock: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val t = snap.traders.firstOrNull { it.id == id }
    if (t == null) {
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            Text("Trader not found.")
            TextButton(onClick = onBack) { Text("\u2039 Back") }
        }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { TextButton(onClick = onBack) { Text("\u2039 Back to leaderboard") } }
        item {
            Panel {
                Text(t.name, fontSize = 22.sp, fontWeight = FontWeight.Black)
                Pill(t.type.label, cs.secondary)
                Text(t.type.blurb, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                StatLine("Net worth", money(t.netWorth), bold = true)
                StatLine("Return since run began", fmtPct(t.returnPct, 0), valueColor = changeColor(t.returnPct))
                StatLine("Cash", money(t.cash))
                if (t.generation > 1) StatLine("Times recapitalized", (t.generation - 1).toString())
                if (t.nwDaily.size >= 2) {
                    LineChart(t.nwDaily, Modifier.fillMaxWidth().height(110.dp), color = changeColor(t.returnPct))
                }
            }
        }
        if (t.holdings.isNotEmpty()) {
            item {
                Panel {
                    SectionTitle("Holdings")
                    t.holdings.take(10).forEach { (tk, v) ->
                        Row(Modifier.fillMaxWidth().clickable { onOpenStock(tk) }, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(tk, fontWeight = FontWeight.Bold, color = cs.secondary)
                            Text(money(v))
                        }
                    }
                }
            }
        }
        item {
            Panel {
                SectionTitle("Latest moves")
                if (t.actions.isEmpty()) Text("No trades yet.", color = cs.onSurfaceVariant)
                t.actions.take(12).forEach { a ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(fmtDay(a.day), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        Text(a.text, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
