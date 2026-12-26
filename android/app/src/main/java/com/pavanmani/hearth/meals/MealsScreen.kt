package com.pavanmani.hearth.meals

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.Message
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.Diet
import com.pavanmani.hearth.rules.weekDates
import com.pavanmani.hearth.ui.DayStrip
import com.pavanmani.hearth.ui.Fill
import com.pavanmani.hearth.ui.FoodDrawing
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.LeafMid
import com.pavanmani.hearth.ui.Line
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.Page
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.PanelSection
import com.pavanmani.hearth.ui.PanelShape
import com.pavanmani.hearth.ui.PrimaryButton
import com.pavanmani.hearth.ui.SecondaryButton
import com.pavanmani.hearth.ui.StepButtons
import com.pavanmani.hearth.ui.Surface
import com.pavanmani.hearth.ui.Tag
import com.pavanmani.hearth.ui.Yolk
import com.pavanmani.hearth.ui.format
import com.pavanmani.hearth.ui.pullUp
import com.pavanmani.hearth.ui.rememberToday
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/** The week's lunches: seven days to choose from, the chosen day, then the rest of the week. */
@Composable
fun MealsScreen(app: HearthApp, onOpenDay: (LocalDate) -> Unit, onRecipes: () -> Unit) {
    val today = rememberToday()
    var weeksAhead by rememberSaveable { mutableLongStateOf(0L) }
    var picked by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    val planner = lunchPlanner(app) ?: return
    val dates = today.plusWeeks(weeksAhead).weekDates()
    val openDays = dates.filter { it >= today && planner.main(it) == null }
    val day = picked?.takeIf { it in dates } ?: if (today in dates) today else dates.first()

    Page {
        PageHeader("Meals", action = { SecondaryButton("Recipes", onRecipes, icon = R.drawable.ic_book_open, color = Surface) }) {
            StepButtons("week", onBack = { weeksAhead-- }, onNext = { weeksAhead++ }) {
                val week = "${dates.first().format("d MMM")} to ${dates.last().format("d MMM")}"
                Text(if (weeksAhead == 0L) "This week, $week" else week, color = Ink, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(44.dp))
        }
        Column(Modifier.pullUp(72.dp).padding(horizontal = 20.dp), Arrangement.spacedBy(16.dp)) {
            DayStrip(dates, day, onChoose = { picked = it }, mark = { if (planner.main(it) == null) Line else LeafMid })
            DayCard(app, planner, day, today, onOpen = { onOpenDay(day) })
        }
        Spacer(Modifier.height(24.dp))
        PanelSection("Rest of the week", dates - day, action = {
            if (openDays.isNotEmpty()) {
                TextButton({
                    for ((date, lunch) in planner.fill(openDays)) app.saveLunch(date, lunch.main, lunch.sides)
                }) { Text(if (openDays.size == 1) "Fill 1 open day" else "Fill ${openDays.size} open days") }
            }
        }) { date -> DayRow(planner, date, today, onOpen = { onOpenDay(date) }) }
        Text(
            "Suggestions skip anything planned within ${planner.profile.noRepeatDays} days and follow each day's egg setting.",
            Modifier.padding(horizontal = 20.dp), color = Muted, style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** The chosen day's lunch, with the plate drawing in its corner. */
@Composable
private fun DayCard(app: HearthApp, planner: LunchPlanner, date: LocalDate, today: LocalDate, onOpen: () -> Unit) {
    val main = planner.main(date)
    val sides = planner.sides(date)
    Box(Modifier.fillMaxWidth().clip(PanelShape).background(Surface).clickable(onClick = onOpen)) {
        if (main != null) FoodDrawing(hasEgg = main.diet == Diet.EGG, Modifier.align(Alignment.TopEnd).size(width = 140.dp, height = 128.dp))
        Column(Modifier.padding(20.dp)) {
            Column(Modifier.fillMaxWidth(0.62f).heightIn(min = 92.dp)) {
                Text(if (date == today) "Today" else date.format("EEEE d MMMM"), color = Muted)
                Text(main?.name ?: "Nothing planned", color = Ink, style = MaterialTheme.typography.headlineSmall)
                if (sides.isNotEmpty()) Text("with ${sides.joinToString { it.name }}", color = Muted)
            }
            Row(Modifier.padding(top = 12.dp, bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
                if (planner.isEggDay(date)) Tag("Egg day", Yolk) else Tag("Veg day")
                if (main != null) Tag("${planner.protein(date)} g protein")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (main == null) {
                    PrimaryButton("Suggest", {
                        val lunch = planner.suggest(date)
                        if (lunch.main == null) app.message.value = Message("No dish fits this day")
                        else app.saveLunch(date, lunch.main, sides.ifEmpty { lunch.sides })
                    }, icon = R.drawable.ic_sparkles)
                    SecondaryButton("Choose a dish", onOpen)
                } else {
                    PrimaryButton("Change lunch", onOpen)
                }
            }
        }
    }
}

@Composable
private fun DayRow(planner: LunchPlanner, date: LocalDate, today: LocalDate, onOpen: () -> Unit) {
    val main = planner.main(date)
    val sides = planner.sides(date)
    val past = date < today
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(date.format("EEE"), color = Muted, style = MaterialTheme.typography.bodySmall)
            Text(date.format("d"), color = if (past) Muted else Ink, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        Column(Modifier.weight(1f)) {
            Text(
                main?.name ?: if (past) "Nothing planned" else "Pick a dish",
                color = if (past || main == null) Muted else Ink, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val about = listOfNotNull(
                if (sides.isEmpty()) null else "with ${sides.joinToString { it.name }}",
                if (planner.isEggDay(date)) "egg day" else null,
            ).joinToString(", ")
            if (about.isNotEmpty()) Text(about, color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (main != null) Text("${planner.protein(date)} g", color = Muted, style = MaterialTheme.typography.bodySmall)
        Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(16.dp), tint = Muted)
    }
}
