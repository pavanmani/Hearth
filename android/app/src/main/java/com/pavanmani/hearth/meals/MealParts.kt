package com.pavanmani.hearth.meals

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pavanmani.hearth.R
import com.pavanmani.hearth.model.Diet
import com.pavanmani.hearth.model.Recipe
import com.pavanmani.hearth.model.RecipeStatus
import com.pavanmani.hearth.ui.EggText
import com.pavanmani.hearth.ui.Ink
import com.pavanmani.hearth.ui.Leaf
import com.pavanmani.hearth.ui.LeafSoft
import com.pavanmani.hearth.ui.Muted
import com.pavanmani.hearth.ui.Turmeric
import com.pavanmani.hearth.ui.Yolk

/** The day's diet switch. When on, a fried egg slides across a yolk-coloured track. */
@Composable
fun EggDaySwitch(isEggDay: Boolean, onChange: (Boolean) -> Unit) {
    // -1 is the left end and 1 is the right; Compose fills in the steps between them.
    val position by animateFloatAsState(if (isEggDay) 1f else -1f, label = "egg position")
    val track by animateColorAsState(if (isEggDay) Yolk else Color.White.copy(alpha = 0.7f), label = "egg track")
    Box(
        Modifier
            .size(width = 148.dp, height = 48.dp)
            .clip(CircleShape)
            .background(track)
            .toggleable(isEggDay, role = Role.Switch, onValueChange = onChange)
            .semantics { contentDescription = "Egg day" }
            .padding(4.dp),
    ) {
        Text(
            if (isEggDay) "Egg day" else "Veg day",
            Modifier.align(BiasAlignment(-position * 0.75f, 0f)),
            color = if (isEggDay) EggText else Leaf,
            fontWeight = FontWeight.SemiBold,
        )
        Box(
            Modifier
                .align(BiasAlignment(position, 0f))
                .size(40.dp)
                .background(if (isEggDay) Color.White else Leaf, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(16.dp).background(if (isEggDay) Turmeric else LeafSoft.copy(alpha = 0.4f), CircleShape))
        }
    }
}

@Composable
fun ProteinMeter(protein: Int, target: Int) {
    val met = protein >= target
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val style = MaterialTheme.typography.bodyMedium
            Text("$protein g protein", style = style, fontWeight = FontWeight.SemiBold, color = Ink)
            Text(if (met) "Target met" else "${target - protein} g short of $target g", style = style, color = Muted)
        }
        Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(LeafSoft)) {
            val progress = (protein.toFloat() / target.coerceAtLeast(1)).coerceIn(0f, 1f)
            Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(if (met) Leaf else Turmeric, CircleShape))
        }
    }
}

/** A star for a favourite and a yolk dot for a dish with egg. */
@Composable
fun RecipeMarks(recipe: Recipe) {
    if (recipe.status == RecipeStatus.FAVOURITE) {
        Icon(painterResource(R.drawable.ic_star), "Favourite", Modifier.padding(start = 6.dp).size(14.dp), tint = Turmeric)
    }
    if (recipe.diet == Diet.EGG) {
        Box(
            Modifier
                .padding(start = 6.dp)
                .size(8.dp)
                .background(Turmeric, CircleShape)
                .semantics { contentDescription = "Contains egg" },
        )
    }
}
