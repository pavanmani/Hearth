package com.pavanmani.hearth.meals

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.rules.weekDates
import com.pavanmani.hearth.ui.EggText
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.Leaf
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.PanelSection
import com.pavanmani.hearth.ui.Serif
import com.pavanmani.hearth.ui.Surface
import com.pavanmani.hearth.ui.Yolk
import com.pavanmani.hearth.ui.format
import com.pavanmani.hearth.ui.rememberToday
import java.time.LocalDate

/** The week's lunches. */
@Composable
fun MealsScreen(app: HearthApp, onOpenDay: (LocalDate) -> Unit, onRecipes: () -> Unit) {
    val today = rememberToday()
    var weeksAhead by rememberSaveable { mutableLongStateOf(0L) }
    val planner = lunchPlanner(app) ?: return
    val dates = today.plusWeeks(weeksAhead).weekDates()
    val openDays = dates.filter { it >= today && planner.main(it) == null }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageHeader("Lunch", if (weeksAhead == 0L) "This week" else "Week of ${dates.first().format("d MMMM")}") {
            SecondaryButton("Recipes", R.drawable.ic_book_open, onRecipes)
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton({ weeksAhead-- }) { Icon(painterResource(R.drawable.ic_chevron_left), "Previous week", tint = Leaf) }
            Text("${dates.first().format("d MMM")} – ${dates.last().format("d MMM")}", color = Muted)
            IconButton({ weeksAhead++ }) { Icon(painterResource(R.drawable.ic_chevron_right), "Next week", tint = Leaf) }
        }
        PanelSection(null, dates) { date -> DayRow(planner, date, today, onOpen = { onOpenDay(date) }) }

        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            SecondaryButton(
                text = when (openDays.size) {
                    0 -> "Every day is planned"
                    1 -> "Suggest dishes for 1 open day"
                    else -> "Suggest dishes for ${openDays.size} open days"
                },
                icon = R.drawable.ic_sparkles,
                modifier = Modifier.fillMaxWidth(),
                enabled = openDays.isNotEmpty(),
                onClick = {
                    for ((date, lunch) in planner.fill(openDays)) app.saveLunch(date, lunch.main, lunch.sides)
                },
            )
            Text(
                "Suggestions skip anything planned within ${planner.profile.noRepeatDays} days and follow each day's egg setting.",
                Modifier.padding(8.dp),
                color = Muted,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun DayRow(planner: LunchPlanner, date: LocalDate, today: LocalDate, onOpen: () -> Unit) {
    val main = planner.main(date)
    val sides = planner.sides(date)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .alpha(if (date < today) 0.6f else 1f)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(date.format("EEE"), color = Muted, style = MaterialTheme.typography.labelMedium)
            Box(
                Modifier.size(36.dp).background(if (date == today) Leaf else Color.Transparent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(date.format("d"), fontFamily = Serif, fontSize = 18.sp, color = if (date == today) Color.White else Ink)
            }
        }
        Column(Modifier.weight(1f)) {
            if (main != null) {
                Text(main.name, fontFamily = Serif, fontSize = 18.sp, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Text(if (date < today) "Nothing planned" else "Pick a dish", color = Muted)
            }
            if (sides.isNotEmpty()) {
                Text(
                    "with ${sides.joinToString { it.name }}",
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            if (planner.isEggDay(date)) {
                Text(
                    "Egg day",
                    Modifier.background(Yolk, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
                    color = EggText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (main != null) Text("${planner.protein(date)} g", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** A white button with an icon. */
@Composable
fun SecondaryButton(
    text: String,
    icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick,
        modifier.heightIn(min = 44.dp),
        enabled,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Surface),
    ) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(18.dp))
        Text(text, Modifier.padding(start = 8.dp))
    }
}
