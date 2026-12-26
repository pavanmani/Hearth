package com.pavanmani.hearth.money

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.pavanmani.hearth.HearthApp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.CategoryKind
import com.pavanmani.hearth.model.MoneyCategory
import com.pavanmani.hearth.ui.Field
import com.pavanmani.hearth.ui.FormButtons
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.PageHeader
import com.pavanmani.hearth.ui.Panel
import com.pavanmani.hearth.ui.PrimaryButton
import com.pavanmani.hearth.ui.Segmented
import com.pavanmani.hearth.ui.SelectBox
import com.pavanmani.hearth.ui.Sheet
import com.pavanmani.hearth.ui.TextInput

@Composable
fun CategoriesScreen(app: HearthApp, onBack: () -> Unit) {
    val data = moneyData(app) ?: return
    var kind by rememberSaveable { mutableStateOf(CategoryKind.EXPENSE) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    // The category being edited. A new one isn't saved until you press Save.
    var editing by remember { mutableStateOf<MoneyCategory?>(null) }

    val shown = data.categories.filter { it.kind == kind && (showArchived || !it.archived) }
    val used = data.entries.groupingBy { it.categoryId }.eachCount()

    @Composable
    fun rows(list: List<MoneyCategory>, content: @Composable (MoneyCategory) -> Unit = {}) {
        list.forEachIndexed { index, category ->
            CategoryRow(
                category, used[category.id] ?: 0, isFirst = index == 0, isLast = index == list.lastIndex,
                onOpen = { editing = category },
                onMove = { by -> app.change { app.store.money.saveOrder(swapped(list, index, index + by)) } },
            )
            content(category)
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageHeader("Categories", "Tap one to rename, move or archive it.", onBack)
        Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Segmented(listOf(CategoryKind.EXPENSE to "Spending", CategoryKind.INCOME to "Income"), kind, { kind = it })
        }
        Panel(Modifier.padding(horizontal = 16.dp)) {
            rows(shown.filter { it.parentId == null }) { parent ->
                rows(shown.filter { it.parentId == parent.id })
                if (!parent.archived && kind == CategoryKind.EXPENSE) {
                    TextButton(
                        { editing = MoneyCategory(name = "", kind = kind, parentId = parent.id, sortOrder = nextOrder(data, parent.id)) },
                        Modifier.padding(start = 24.dp),
                    ) { Text("Add inside ${parent.name}") }
                }
            }
        }
        Column(Modifier.padding(16.dp)) {
            PrimaryButton(
                "Add a category", { editing = MoneyCategory(name = "", kind = kind, sortOrder = nextOrder(data, null)) },
                Modifier.fillMaxWidth(), icon = R.drawable.ic_plus,
            )
            TextButton({ showArchived = !showArchived }, Modifier.fillMaxWidth()) { Text(if (showArchived) "Hide archived" else "Show archived") }
        }
    }
    editing?.let { CategorySheet(app, data, it, onClose = { editing = null }) }
}

private fun nextOrder(data: MoneyData, parentId: String?) =
    (data.categories.filter { it.parentId == parentId }.maxOfOrNull { it.sortOrder } ?: 0) + 1

private fun <T> swapped(list: List<T>, a: Int, b: Int): List<T> = list.toMutableList().apply { this[a] = list[b]; this[b] = list[a] }

@Composable
private fun CategoryRow(category: MoneyCategory, used: Int, isFirst: Boolean, isLast: Boolean, onOpen: () -> Unit, onMove: (Int) -> Unit) {
    val isSub = category.parentId != null
    Row(Modifier.padding(start = if (isSub) 36.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = 48.dp).clickable(onClick = onOpen), verticalAlignment = Alignment.CenterVertically) {
            Text(
                category.name,
                color = if (category.archived) Muted else Ink,
                fontWeight = if (isSub) null else FontWeight.SemiBold,
                textDecoration = if (category.archived) TextDecoration.LineThrough else null,
            )
            if (used > 0) Text("  $used", color = Muted)
        }
        MoveButton(R.drawable.ic_arrow_up, "Move ${category.name} up", enabled = !isFirst, onClick = { onMove(-1) })
        MoveButton(R.drawable.ic_arrow_down, "Move ${category.name} down", enabled = !isLast, onClick = { onMove(1) })
    }
}

@Composable
private fun MoveButton(icon: Int, label: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick, enabled = enabled) {
        Icon(painterResource(icon), label, Modifier.size(18.dp), tint = Muted.copy(alpha = if (enabled) 1f else 0.25f))
    }
}

@Composable
private fun CategorySheet(app: HearthApp, data: MoneyData, category: MoneyCategory, onClose: () -> Unit) {
    val saving = rememberSaving(app)
    val isNew = data.categories.none { it.id == category.id }
    val hasChildren = data.categories.any { it.parentId == category.id }
    var name by rememberSaveable { mutableStateOf(category.name) }
    var parentId by rememberSaveable { mutableStateOf(category.parentId) }
    var archived by rememberSaveable { mutableStateOf(category.archived) }

    Sheet(if (isNew) "New category" else "Edit category", onClose) {
        Field("Name") { TextInput(name, { name = it }) }
        if (!hasChildren) {
            val parents = data.categories.filter { it.kind == category.kind && it.parentId == null && it.id != category.id && (!it.archived || it.id == parentId) }
            Field("Inside", hint = "Subcategories go one level deep.") {
                SelectBox(listOf<Pair<String?, String>>(null to "Top level") + parents.map { it.id to it.name }, parentId, { parentId = it })
            }
        }
        if (!isNew) {
            Field("Status", hint = "Archived categories keep their history but aren't offered for new entries.") {
                Segmented(listOf(false to "In use", true to "Archived"), archived, { archived = it })
            }
        }
        Problem(saving)
        FormButtons(
            saveLabel = "Save",
            canSave = name.isNotBlank() && !saving.busy,
            onSave = { saving.run({ app.store.money.save(category.copy(name = name, parentId = parentId, archived = archived)) }, onClose) },
            deleteQuestion = if (isNew) null else "Delete \"${category.name}\"? If anything uses it, it's archived instead.",
            onDelete = { saving.run({ app.tellRemoved(category.name, app.store.money.delete(category)) }, onClose) },
        )
    }
}
