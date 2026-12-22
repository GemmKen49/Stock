package com.avesdrop.stocks.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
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
import com.avesdrop.stocks.engine.GameMode
import com.avesdrop.stocks.engine.GameSetup
import com.avesdrop.stocks.engine.SetupOptions
import com.avesdrop.stocks.engine.money

private val presetYears = listOf(1.0, 2.0, 3.0, 5.0, 10.0)

@Composable
fun SetupScreen(onBack: () -> Unit, onEnter: (GameSetup) -> Unit, modifier: Modifier = Modifier) {
    var modeIdx by rememberSaveable { mutableIntStateOf(0) }
    var diffIdx by rememberSaveable { mutableIntStateOf(1) }
    var cash by rememberSaveable { mutableDoubleStateOf(10_000.0) }
    var goal by rememberSaveable { mutableDoubleStateOf(1_000_000.0) }
    var presetYearIdx by rememberSaveable { mutableIntStateOf(2) }
    var customDays by rememberSaveable { mutableIntStateOf(SetupOptions.days(3.0)) }

    BackHandler(onBack = onBack)

    val mode = GameMode.values()[modeIdx]
    val diff = Difficulty.values()[diffIdx]
    val custom = diff == Difficulty.CUSTOM
    val days = if (!mode.timed) 0 else if (custom) customDays else SetupOptions.days(presetYears[presetYearIdx])
    val setup = GameSetup(diff, mode, cash, goal, days).validated()

    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("\u2039 Back") }
            Text("Simulation setup", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionTitle("Mode")
            GameMode.values().forEachIndexed { i, m ->
                OptionCard(m.label, m.blurb, selected = i == modeIdx) { modeIdx = i }
            }

            SectionTitle("Difficulty")
            ChoiceChips(Difficulty.values().map { it.label }, diffIdx, { diffIdx = it })
            Text(diff.blurb, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (custom) {
                Panel {
                    SectionTitle("Custom values")
                    SliderRow(
                        label = "Starting cash",
                        valueText = money(setup.startCash),
                        options = SetupOptions.cashOptions,
                        value = setup.startCash,
                        format = ::money,
                    ) { v ->
                        val ratio = goal / cash
                        cash = v
                        goal = SetupOptions.nearestGoal(v, v * ratio)
                    }
                    if (mode.hasGoal) {
                        SliderRow(
                            label = "Goal",
                            valueText = money(setup.target),
                            options = SetupOptions.goalOptions(setup.startCash),
                            value = setup.target,
                            format = ::money,
                        ) { v -> goal = v }
                        Text(
                            "The goal must be at least 50% above your starting cash (minimum ${money(setup.startCash * SetupOptions.MIN_GOAL_FACTOR)}).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (mode.timed) {
                        SliderRow(
                            label = "Time limit",
                            valueText = fmtYears(setup.timeLimitDays),
                            options = SetupOptions.yearOptions.map { it },
                            value = setup.timeLimitDays / Cfg.DAYS_PER_YEAR,
                            format = { fmtYears(SetupOptions.days(it)) },
                        ) { v -> customDays = SetupOptions.days(v) }
                    }
                }
            } else if (mode.timed) {
                SectionTitle("Time limit")
                ChoiceChips(presetYears.map { "${it.toInt()} yr" }, presetYearIdx, { presetYearIdx = it })
            }

            Panel {
                SectionTitle("Your run")
                StatLine("Starting cash", money(setup.startCash))
                when (mode) {
                    GameMode.TIMED_RANK -> StatLine("Objective", "Finish #1 of 17")
                    else -> StatLine("Goal", money(setup.target), bold = true)
                }
                if (mode.timed) {
                    StatLine("Time limit", "${fmtSpan(setup.timeLimitDays.toLong())} (${fmtYears(setup.timeLimitDays)})")
                    StatLine("In real time", realTimeText(setup.timeLimitDays.toLong()))
                }
                setup.requiredAnnualGrowth?.let { g ->
                    val hard = g > 1.5
                    StatLine(
                        "Growth needed",
                        "+${Math.round(g * 100)}% per year",
                        valueColor = if (hard) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                    if (hard) {
                        Text(
                            "That is a very aggressive pace. Expect to take big risks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                StatLine("Daily overhead", money(setup.startCash * setup.difficulty.dailyBurnPct))
                StatLine("Commission", fmtPlainPct(setup.difficulty.commission, 2))
            }

            Panel {
                SectionTitle("How scoring works")
                listOf(
                    "Progress: up to 600 for how far you got toward the goal (or your leaderboard place).",
                    "Objective: +400 for winning, plus up to 300 for finishing faster than a +100% a year pace.",
                    "Discipline: up to 200 for a shallow worst drop, if you end in profit.",
                    "Margin calls: -25 each, up to -150.",
                    "Multipliers for difficulty and, in timed goal runs, time pressure. Abandoned runs score 0.",
                ).forEach { Text("\u2022  $it", style = MaterialTheme.typography.bodySmall) }
            }
        }
        Button(
            onClick = { onEnter(setup) },
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp),
        ) { Text("Enter Simulation", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
    }
}

@Composable
private fun OptionCard(title: String, blurb: String, selected: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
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
            Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(blurb, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A slider that snaps to the entries of [options]. */
@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    options: List<Double>,
    value: Double,
    format: (Double) -> String,
    onChange: (Double) -> Unit,
) {
    val idx = options.indexOfFirst { it >= value - 1e-6 }.let { if (it < 0) options.lastIndex else it }
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(valueText, fontWeight = FontWeight.Bold)
        }
        if (options.size > 1) {
            Slider(
                value = idx.toFloat(),
                onValueChange = { onChange(options[Math.round(it).coerceIn(0, options.lastIndex)]) },
                valueRange = 0f..options.lastIndex.toFloat(),
                steps = (options.size - 2).coerceAtLeast(0),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(format(options.first()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(format(options.last()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
