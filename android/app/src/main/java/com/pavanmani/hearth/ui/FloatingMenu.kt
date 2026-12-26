package com.pavanmani.hearth.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** One button in the menu. */
class MenuItem(val route: Any, val home: Any, val label: String, @param:DrawableRes val icon: Int, val style: PageStyle)

/** The white bar that floats over every main page. It shows only icons; holding one shows its name. */
@Composable
fun FloatingMenu(items: List<MenuItem>, isSelected: (MenuItem) -> Boolean, onSelect: (MenuItem) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .navigationBarsPadding()
            .padding(start = 28.dp, end = 28.dp, bottom = 16.dp)
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .height(68.dp)
            .shadow(14.dp, CircleShape)
            .background(Surface)
            .padding(horizontal = 10.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (item in items) MenuButton(item, isSelected(item), onClick = { onSelect(item) })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MenuButton(item: MenuItem, selected: Boolean, onClick: () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip(containerColor = Ink, contentColor = Color.White) { Text(item.label) } },
        state = rememberTooltipState(),
    ) {
        Box(
            Modifier
                .size(width = 56.dp, height = 52.dp)
                .clip(CircleShape)
                .background(if (selected) item.style.color else Color.Transparent)
                .selectable(selected, role = Role.Tab, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(item.icon), item.label, Modifier.size(25.dp), tint = if (selected) Ink else Muted)
        }
    }
}
