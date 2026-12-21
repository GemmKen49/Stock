package com.avesdrop.stocks.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.avesdrop.stocks.engine.Snapshot
import com.avesdrop.stocks.engine.StockView

@Composable
fun MarketTab(snap: Snapshot, onOpen: (String) -> Unit) {
    var sort by rememberSaveable { mutableIntStateOf(0) }
    var range by rememberSaveable { mutableIntStateOf(0) }
    val list = when (sort) {
        1 -> snap.stocks.sortedByDescending { it.dayChange }
        2 -> snap.stocks.sortedBy { it.dayChange }
        3 -> snap.stocks.sortedWith(compareBy({ it.sector.ordinal }, { it.ticker }))
        4 -> snap.stocks.sortedByDescending { kotlin.math.abs(it.heldShares) * it.price }
        else -> snap.stocks.sortedBy { it.ticker }
    }
    val cs = MaterialTheme.colorScheme
    val series = if (range == 0) snap.indexIntraday else snap.indexDaily
    val dayRef = snap.indexDaily.lastOrNull() ?: snap.index
    val idxChange = if (dayRef > 0) snap.index / dayRef - 1.0 else 0.0
    val fearColor = when {
        snap.fear < 30 -> cs.tertiary
        snap.fear < 60 -> cs.primary
        else -> cs.error
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Panel {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        SectionTitle("Market index")
                        Text(String.format(java.util.Locale.US, "%.2f", snap.index), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(fmtPct(idxChange, 2) + " today", color = changeColor(idxChange), fontWeight = FontWeight.SemiBold)
                }
                LineChart(series, Modifier.fillMaxWidth().height(110.dp), color = changeColor(idxChange))
                ChoiceChips(listOf("Live", "Daily"), range, { range = it })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Fear index ${snap.fear.toInt()}", fontWeight = FontWeight.SemiBold)
                    Text(snap.mood, color = fearColor, fontWeight = FontWeight.Bold)
                }
                BarMeter(snap.fear / 100.0, color = fearColor)
            }
        }
        item {
            ChoiceChips(listOf("A\u2013Z", "Gainers", "Losers", "Sector", "Held"), sort, { sort = it })
        }
        items(list, key = { it.ticker }) { st -> StockRow(st, onClick = { onOpen(st.ticker) }) }
    }
}

@Composable
private fun StockRow(st: StockView, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val color = changeColor(st.dayChange)
    Panel(Modifier.clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(st.ticker, fontWeight = FontWeight.Black)
                    if (st.heldShares > 0) Pill("LONG ${fmtInt(st.heldShares)}", cs.tertiary)
                    if (st.heldShares < 0) Pill("SHORT ${fmtInt(-st.heldShares)}", cs.error)
                    if (st.distressed) Pill("DISTRESS", cs.error)
                }
                Text(
                    st.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${st.sector.label} \u00B7 ${st.archetype.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                )
            }
            Sparkline(st.intraday, Modifier.width(72.dp).height(34.dp), color)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.width(88.dp), horizontalAlignment = Alignment.End) {
                Text(fmtPrice(st.price), fontWeight = FontWeight.Bold)
                Text(fmtPct(st.dayChange), color = color, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
