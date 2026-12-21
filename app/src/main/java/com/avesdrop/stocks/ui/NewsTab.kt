package com.avesdrop.stocks.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import com.avesdrop.stocks.engine.NewsKind
import com.avesdrop.stocks.engine.NewsView
import com.avesdrop.stocks.engine.Snapshot

@Composable
fun NewsItemRow(n: NewsView, onOpen: ((String) -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    val dot = when {
        n.kind == NewsKind.WARNING -> cs.primary
        n.sentiment > 0 -> cs.tertiary
        n.sentiment < 0 -> cs.error
        else -> cs.onSurfaceVariant
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        Text("\u25CF", color = dot)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                n.headline,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (n.important) FontWeight.Bold else FontWeight.Normal,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(fmtDay(n.day), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                if (n.kind == NewsKind.WARNING) Pill("WARNING", cs.primary)
                if (n.kind == NewsKind.CRASH) Pill("CRASH", cs.error)
                val t = n.ticker
                if (t != null && onOpen != null) {
                    Pill(t, cs.secondary, Modifier.clickable { onOpen(t) })
                }
                val s = n.sector
                if (s != null && t == null) Text(s.label, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun NewsTab(snap: Snapshot, onOpen: (String) -> Unit) {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val held = snap.positions.map { it.ticker }.toSet()
    val list = when (filter) {
        1 -> snap.news.filter { it.important }
        2 -> snap.news.filter { it.ticker != null && it.ticker in held }
        3 -> snap.news.filter { it.kind == NewsKind.TRADER }
        else -> snap.news
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { ChoiceChips(listOf("All", "Alerts", "My stocks", "Traders"), filter, { filter = it }) }
        if (list.isEmpty()) {
            item { Text("Nothing here yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(list, key = { it.id }) { n ->
            Panel { NewsItemRow(n, onOpen) }
        }
    }
}
