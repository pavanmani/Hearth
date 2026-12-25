package com.pavanmani.hearth.meals

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.Category
import com.pavanmani.hearth.model.Diet
import com.pavanmani.hearth.model.Recipe
import com.pavanmani.hearth.model.RecipeStatus
import com.pavanmani.hearth.model.Role
import com.pavanmani.hearth.ui.ChoiceChip
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.PanelSection
import com.pavanmani.hearth.ui.PrimaryButton
import com.pavanmani.hearth.ui.SearchBox

private enum class Filter(val label: String, val accepts: (Recipe) -> Boolean) {
    ALL("All", { true }),
    MAINS("Mains", { it.role == Role.MAIN }),
    SIDES("Sides", { it.role == Role.SIDE }),
    FAVOURITES("Favourites", { it.status == RecipeStatus.FAVOURITE }),
    TO_TRY("Want to try", { it.status == RecipeStatus.WANT_TO_TRY }),
    EGG("Egg", { it.diet == Diet.EGG }),
}

/** @param onEdit opens the form for a recipe, or for a new one when the id is null. */
@Composable
fun RecipesScreen(app: HearthApp, onEdit: (String?) -> Unit, onBack: () -> Unit) {
    val loaded by app.store.recipes.collectAsStateWithLifecycle(initialValue = null)
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var search by rememberSaveable { mutableStateOf("") }
    val recipes = loaded ?: return
    val shown = recipes
        .filter { filter.accepts(it) && it.name.contains(search.trim(), ignoreCase = true) }
        .groupBy { it.category }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageHeader("Recipes", "${recipes.size} dishes", onBack) {
            PrimaryButton("Add", onClick = { onEdit(null) }, icon = R.drawable.ic_plus)
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 20.dp), Arrangement.spacedBy(12.dp)) {
            SearchBox(search, onChange = { search = it })
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (choice in Filter.entries) ChoiceChip(choice.label, filter == choice, onClick = { filter = choice })
            }
        }
        if (shown.isEmpty()) {
            Text(
                "No recipes match. Clear the search or add a new recipe.",
                Modifier.padding(horizontal = 20.dp),
                color = Muted,
            )
        }
        for (category in Category.entries) {
            PanelSection(category.label, shown[category].orEmpty()) { recipe -> RecipeRow(recipe) { onEdit(recipe.id) } }
        }
    }
}

@Composable
private fun RecipeRow(recipe: Recipe, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(recipe.name, Modifier.weight(1f, fill = false), color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            RecipeMarks(recipe)
        }
        val toTry = if (recipe.status == RecipeStatus.WANT_TO_TRY) "to try · " else ""
        Text(
            "$toTry${recipe.proteinG} g",
            Modifier.padding(start = 12.dp),
            color = Muted,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
