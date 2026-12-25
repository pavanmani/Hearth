package com.pavanmani.hearth.meals

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.Category
import com.pavanmani.hearth.model.Diet
import com.pavanmani.hearth.model.Recipe
import com.pavanmani.hearth.model.RecipeStatus
import com.pavanmani.hearth.model.Role
import com.pavanmani.hearth.ui.ChoiceChip
import com.pavanmani.hearth.ui.Field
import com.pavanmani.hearth.ui.FormButtons
import com.pavanmani.hearth.ui.InputShape
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.Segmented
import com.pavanmani.hearth.ui.inputColors

/** Adds a recipe when [recipeId] is null, otherwise edits that recipe. */
@Composable
fun RecipeForm(app: HearthApp, recipeId: String?, onDone: () -> Unit) {
    val recipes by app.store.recipes.collectAsStateWithLifecycle(initialValue = null)
    if (recipeId == null) {
        RecipeFields(app, null, onDone)
        return
    }
    val recipe = (recipes ?: return).find { it.id == recipeId }
    if (recipe == null) PageHeader("Recipe not found", onBack = onDone) else RecipeFields(app, recipe, onDone)
}

@Composable
private fun RecipeFields(app: HearthApp, existing: Recipe?, onDone: () -> Unit) {
    val start = existing ?: Recipe(name = "")
    var name by rememberSaveable { mutableStateOf(start.name) }
    var role by rememberSaveable { mutableStateOf(start.role) }
    var diet by rememberSaveable { mutableStateOf(start.diet) }
    var category by rememberSaveable { mutableStateOf(start.category) }
    var protein by rememberSaveable { mutableStateOf(if (existing == null) "" else start.proteinG.toString()) }
    var status by rememberSaveable { mutableStateOf(start.status) }
    var link by rememberSaveable { mutableStateOf(start.sourceUrl ?: "") }
    var notes by rememberSaveable { mutableStateOf(start.notes ?: "") }

    val proteinG = if (protein.isEmpty()) 0 else protein.toIntOrNull()?.takeIf { it <= 200 }

    fun save() {
        val recipe = start.copy(
            name = name.trim(),
            role = role,
            diet = diet,
            category = category,
            proteinG = proteinG ?: return,
            status = status,
            sourceUrl = link.trim().ifEmpty { null },
            notes = notes.trim().ifEmpty { null },
        )
        app.change { app.store.save(recipe) }
        onDone()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageHeader(if (existing == null) "New recipe" else "Edit recipe", onBack = onDone)
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            val sentences = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            Field("Name") {
                OutlinedTextField(
                    name, { name = it }, Modifier.fillMaxWidth(),
                    placeholder = { Text("e.g. Gongura pappu") },
                    singleLine = true, shape = InputShape, colors = inputColors(), keyboardOptions = sentences,
                )
            }
            Field("Used as") {
                Segmented(listOf(Role.MAIN to "Main dish", Role.SIDE to "Side"), role, onSelect = {
                    role = it
                    if (it == Role.SIDE) category = Category.SIDE
                })
            }
            Field("Contains egg?") {
                Segmented(listOf(Diet.VEG to "Vegetarian", Diet.EGG to "Has egg"), diet, onSelect = { diet = it })
            }
            Field("Category") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (choice in Category.entries) {
                        ChoiceChip(choice.label, category == choice, onClick = { category = choice })
                    }
                }
            }
            Field(
                "Protein per serving (g)",
                hint = if (proteinG == null) "Enter 200 g or less." else "A rough estimate is fine. It drives the protein meter and side suggestions.",
            ) {
                OutlinedTextField(
                    protein, { text -> protein = text.filter { it.isDigit() }.take(3) }, Modifier.fillMaxWidth(),
                    placeholder = { Text("0") }, isError = proteinG == null,
                    singleLine = true, shape = InputShape, colors = inputColors(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
            Field("Status") {
                Segmented(
                    listOf(
                        RecipeStatus.FAVOURITE to "Favourite",
                        RecipeStatus.REGULAR to "Regular",
                        RecipeStatus.WANT_TO_TRY to "Want to try",
                    ),
                    status,
                    onSelect = { status = it },
                )
            }
            Field("Recipe link", hint = "Paste an Instagram reel or any recipe page.") {
                OutlinedTextField(
                    link, { link = it }, Modifier.fillMaxWidth(),
                    placeholder = { Text("https://") },
                    singleLine = true, shape = InputShape, colors = inputColors(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }
            OpenLinkButton(app, link.trim())
            Field("Notes and ingredients") {
                OutlinedTextField(
                    notes, { notes = it }, Modifier.fillMaxWidth(),
                    minLines = 5, shape = InputShape, colors = inputColors(), keyboardOptions = sentences,
                )
            }
            FormButtons(
                saveLabel = if (existing == null) "Add recipe" else "Save changes",
                canSave = name.isNotBlank() && proteinG != null,
                onSave = ::save,
                deleteQuestion = existing?.let { "Delete ${it.name}? Past lunch plans will lose this dish." },
                onDelete = {
                    if (existing != null) app.change { app.store.delete(existing) }
                    onDone()
                },
            )
        }
    }
}

/** Opens the link in Instagram or the browser. */
@Composable
private fun OpenLinkButton(app: HearthApp, link: String) {
    if (!link.startsWith("https://") && !link.startsWith("http://")) return
    val context = LocalContext.current
    SecondaryButton("Open link", R.drawable.ic_external_link, onClick = {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, link.toUri()))
        } catch (_: ActivityNotFoundException) {
            app.error.value = "No app on this phone can open that link."
        }
    })
}
