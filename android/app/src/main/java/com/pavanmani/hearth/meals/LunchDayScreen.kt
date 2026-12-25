package com.pavanmani.hearth.meals

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.Category
import com.pavanmani.hearth.model.Diet
import com.pavanmani.hearth.model.Recipe
import com.pavanmani.hearth.model.RecipeStatus
import com.pavanmani.hearth.model.Role
import com.pavanmani.hearth.rules.allowedOn
import com.pavanmani.hearth.ui.Chili
import com.pavanmani.hearth.ui.ChoiceChip
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.Leaf
import com.pavanmani.hearth.ui.LeafSoft
import com.pavanmani.hearth.ui.Line
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.Panel
import com.pavanmani.hearth.ui.PrimaryButton
import com.pavanmani.hearth.ui.SearchBox
import com.pavanmani.hearth.ui.SectionTitle
import com.pavanmani.hearth.ui.Segmented
import com.pavanmani.hearth.ui.Serif
import com.pavanmani.hearth.ui.Surface
import com.pavanmani.hearth.ui.Yolk
import com.pavanmani.hearth.ui.format
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Plan one day's lunch: egg or veg day, the main dish and the sides. Every tap saves at once. */
@Composable
fun LunchDayScreen(app: HearthApp, date: LocalDate, onBack: () -> Unit) {
    val planner = lunchPlanner(app) ?: return
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val isEggDay = planner.isEggDay(date)
    val main = planner.main(date)
    val sides = planner.sides(date)

    fun save(main: Recipe?, sides: List<Recipe>) = app.saveLunch(date, main, sides)

    fun suggest() {
        val suggestion = planner.suggest(date, exclude = setOfNotNull(main?.id))
        // Keep the sides you already chose.
        if (suggestion.main != null) save(suggestion.main, sides.ifEmpty { suggestion.sides })
    }

    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        PageHeader(date.format("EEEE"), date.format("d MMMM yyyy"), onBack)
        EggDayBox(
            isEggDay,
            eggDishes = (listOfNotNull(main) + sides).filter { it.diet == Diet.EGG },
            onChange = { app.change { app.store.setEggDay(date, it) } },
            onRemoveEgg = { save(main?.takeIf { it.diet == Diet.VEG }, sides.filter { it.diet == Diet.VEG }) },
        )
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            SectionTitle("Main dish")
            Panel {
                MainDish(main, onSuggest = ::suggest, onClear = { save(null, sides) })
            }
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            SectionTitle("Sides") {
                TextButton(onClick = { save(main, planner.suggestSidesFor(date)) }) { Text("Suggest for protein") }
            }
            Panel {
                for (side in sides) {
                    Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${side.name} · ${side.proteinG} g", Modifier.weight(1f), color = Ink)
                        IconButton({ save(main, sides - side) }) {
                            Icon(painterResource(R.drawable.ic_x), "Remove ${side.name}", Modifier.size(18.dp), tint = Muted)
                        }
                    }
                    HorizontalDivider(color = Line)
                }
                Column(Modifier.padding(16.dp)) { ProteinMeter(planner.protein(date), planner.profile.proteinTargetG) }
            }
        }
        DishPicker(
            planner, date, main, sides,
            onPickMain = {
                save(it, sides)
                scope.launch { scroll.animateScrollTo(0) }
            },
            onToggleSide = { save(main, if (it in sides) sides - it else sides + it) },
        )
    }
}

@Composable
private fun EggDayBox(isEggDay: Boolean, eggDishes: List<Recipe>, onChange: (Boolean) -> Unit, onRemoveEgg: () -> Unit) {
    val color by animateColorAsState(if (isEggDay) Yolk.copy(alpha = 0.6f) else LeafSoft, label = "egg day box")
    Column(
        Modifier
            .padding(start = 16.dp, end = 16.dp, bottom = 24.dp)
            .fillMaxWidth()
            .background(color, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            EggDaySwitch(isEggDay, onChange)
            Text(
                if (isEggDay) "Veg and egg dishes" else "Vegetarian dishes only",
                color = Muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (!isEggDay && eggDishes.isNotEmpty()) {
            Row(
                Modifier.background(Surface, RoundedCornerShape(12.dp)).padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val verb = if (eggDishes.size == 1) "has" else "have"
                Text("${eggDishes.joinToString(" and ") { it.name }} $verb egg.", Modifier.weight(1f), color = Ink)
                TextButton(onRemoveEgg) { Text("Remove", color = Chili) }
            }
        }
    }
}

@Composable
private fun MainDish(main: Recipe?, onSuggest: () -> Unit, onClear: () -> Unit) {
    Column(Modifier.padding(16.dp)) {
        if (main == null) {
            Text("No dish picked yet. Get a suggestion, or choose one below.", color = Muted)
            PrimaryButton("Suggest a dish", onSuggest, Modifier.padding(top = 12.dp), icon = R.drawable.ic_shuffle)
        } else {
            Text(main.name, fontFamily = Serif, fontSize = 24.sp, lineHeight = 30.sp, color = Ink)
            Text(
                "${main.category.label} · ${main.proteinG} g protein",
                color = Muted,
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Suggest another", R.drawable.ic_shuffle, onSuggest)
                TextButton(onClear) { Text("Clear") }
            }
        }
    }
}

@Composable
private fun DishPicker(
    planner: LunchPlanner,
    date: LocalDate,
    main: Recipe?,
    sides: List<Recipe>,
    onPickMain: (Recipe) -> Unit,
    onToggleSide: (Recipe) -> Unit,
) {
    var role by rememberSaveable { mutableStateOf(Role.MAIN) }
    var category by rememberSaveable { mutableStateOf<Category?>(null) } // null shows all
    var search by rememberSaveable { mutableStateOf("") }

    val allowed = planner.recipes.filter { it.role == role && it.allowedOn(planner.isEggDay(date)) }
    val options = allowed.filter {
        (role == Role.SIDE || category == null || it.category == category) &&
            it.name.contains(search.trim(), ignoreCase = true)
    }

    Column(
        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionTitle(if (role == Role.MAIN) "Choose a dish" else "Add sides")
        Segmented(listOf(Role.MAIN to "Mains", Role.SIDE to "Sides"), role, onSelect = { role = it })
        SearchBox(search, onChange = { search = it })
        if (role == Role.MAIN) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip("All", category == null, onClick = { category = null })
                for (choice in allowed.map { it.category }.distinct().sorted()) {
                    ChoiceChip(choice.label, category == choice, onClick = { category = choice })
                }
            }
        }
        Panel {
            if (options.isEmpty()) {
                Text("No recipes match. Try another filter, or add one from Recipes.", Modifier.padding(16.dp), color = Muted)
            }
            options.forEachIndexed { index, recipe ->
                if (index > 0) HorizontalDivider(color = Line)
                DishRow(
                    recipe,
                    chosen = recipe == main || recipe in sides,
                    lastUsed = if (role == Role.MAIN) usedLabel(planner.nearestUse(recipe, date)) else null,
                    onClick = { if (role == Role.MAIN) onPickMain(recipe) else onToggleSide(recipe) },
                )
            }
        }
    }
}

@Composable
private fun DishRow(recipe: Recipe, chosen: Boolean, lastUsed: String?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(if (chosen) LeafSoft else Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(recipe.name, Modifier.weight(1f, fill = false), color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                RecipeMarks(recipe)
            }
            val details = listOfNotNull(
                "${recipe.proteinG} g protein",
                "want to try".takeIf { recipe.status == RecipeStatus.WANT_TO_TRY },
                lastUsed,
            )
            Text(details.joinToString(" · "), color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        if (chosen) {
            Text(if (recipe.role == Role.MAIN) "Picked" else "Added", color = Leaf, fontWeight = FontWeight.SemiBold)
        } else if (recipe.role == Role.SIDE) {
            Icon(painterResource(R.drawable.ic_plus), "Add", Modifier.size(18.dp), tint = Leaf)
        }
    }
}

/** Such as "had 3 days ago" or "planned in 1 day"; null when it is over two weeks away. */
private fun usedLabel(gap: Long?): String? {
    if (gap == null || abs(gap) > 14) return null
    val days = if (abs(gap) == 1L) "1 day" else "${abs(gap)} days"
    return if (gap > 0) "had $days ago" else "planned in $days"
}
