package com.pavanmani.hearth.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pavanmani.hearth.R

// The frame of every page: its colour, its header and the space around its content.

/** One circle in a header's drawing, measured in dp from the top right corner of the screen. */
class Dot(val fromRight: Int, val fromTop: Int, val radius: Int, val color: Color)

/**
 * What makes one section look different from another. Everything else is shared.
 *
 * @param color behind the page's header, its icons and its button in the menu.
 * @param onColor for small icons on [color].
 */
class PageStyle(val color: Color, val onColor: Color, val dots: List<Dot> = emptyList(), val header: Color = color)

/** For the icon of something late. */
val LateStyle = PageStyle(Chili, Color.White)

private val Peach = Color(0xFFF6C3A4)
private val Lilac = Color(0xFFD9BCEB)
private val Sky = Color(0xFFB9D6EA)
private val Butter = Color(0xFFF4DC94)

val MoneyDark = Color(0xFF5B3B7A)
val MoneyMid = Color(0xFF9270B3)
val SkyDark = Color(0xFF1F4A68)

val MealsStyle = PageStyle(Peach, Ink)
val MoneyStyle = PageStyle(Lilac, MoneyDark, listOf(Dot(40, 20, 64, Color(0xFFBE9AD8)), Dot(116, 18, 24, Color(0xFFEFE1F6))))
val TrackerStyle = PageStyle(Sky, SkyDark)
val NotesStyle = PageStyle(Butter, Ink, listOf(Dot(60, -10, 76, YolkDeep), Dot(134, 40, 15, Yolk)))

/** Today gathers something from every page, so its header has a little of each colour. */
val TodayStyle = PageStyle(
    LeafBright, Ink, header = Color(0xFFDDE8C4),
    dots = listOf(Dot(40, 44, 70, Peach), Dot(142, 28, 24, Lilac), Dot(4, 172, 46, Sky), Dot(66, 136, 24, Butter)),
)

/** The style of the page being drawn. HearthUi sets it, so shared parts can read it from anywhere. */
val LocalPage = staticCompositionLocalOf { TodayStyle }

/** The floating menu covers this much of the bottom of a page. */
val MenuSpace = 104.dp

/**
 * A page that scrolls, with room at the end for the floating menu.
 *
 * @param addLabel shows a round + button with this name for screen readers, which runs [onAdd].
 */
@Composable
fun Page(
    scroll: ScrollState = rememberScrollState(),
    addLabel: String? = null,
    onAdd: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(scroll)) {
            content()
            Spacer(Modifier.navigationBarsPadding().height(if (addLabel == null) MenuSpace else MenuSpace + 68.dp))
        }
        StatusBarCover(scroll)
        if (addLabel != null) {
            FloatingActionButton(
                onAdd, Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 20.dp, bottom = MenuSpace - 4.dp).size(60.dp),
                shape = CircleShape, containerColor = Leaf, contentColor = Color.White,
            ) { Icon(painterResource(R.drawable.ic_plus), addLabel) }
        }
    }
}

/** Once the header has moved, this keeps cards from sliding under the clock. */
@Composable
private fun StatusBarCover(scroll: ScrollState) {
    val moved by remember(scroll) { derivedStateOf { scroll.value > 0 } }
    if (moved) Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(LocalPage.current.header))
}

/** A page for filling something in. The buttons stay in view at the bottom, above the keyboard. */
@Composable
fun FormPage(
    title: String,
    onClose: () -> Unit,
    buttons: @Composable () -> Unit,
    subtitle: String? = null,
    header: @Composable ColumnScope.() -> Unit = {},
    after: @Composable ColumnScope.() -> Unit = {},
    fields: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().imePadding()) {
        Box(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                PageHeader(title, subtitle, action = { RoundButton(R.drawable.ic_x, "Close", onClose) }, content = header)
                Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp), Arrangement.spacedBy(20.dp), content = fields)
                after()
            }
            StatusBarCover(scroll)
        }
        Box(
            Modifier
                .shadow(12.dp, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Surface)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) { buttons() }
    }
}

/** The coloured top of a page. [content] goes under the title, still on the colour. */
@Composable
fun PageHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    action: @Composable () -> Unit = {},
    joined: Boolean = false,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val page = LocalPage.current
    val shape = if (joined) RoundedCornerShape(0.dp) else RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp)
    Column(
        Modifier
            .padding(bottom = if (joined) 0.dp else 24.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(page.header)
            .drawBehind {
                for (dot in page.dots) {
                    drawCircle(dot.color, dot.radius.dp.toPx(), Offset(size.width - dot.fromRight.dp.toPx(), dot.fromTop.dp.toPx()))
                }
            }
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
    ) {
        if (onBack != null) {
            RoundButton(R.drawable.ic_chevron_left, "Back", onBack, Modifier.padding(bottom = 12.dp))
        }
        Row(Modifier.heightIn(min = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium, color = Ink)
                if (subtitle != null) Text(subtitle, Modifier.padding(top = 2.dp), color = OnHeader, style = MaterialTheme.typography.bodyLarge)
            }
            action()
        }
        content()
    }
}

/** Quieter than Ink, but still easy to read on every header colour. */
val OnHeader = Ink.copy(alpha = 0.82f)

/** A round white button with only an icon, for headers. */
@Composable
fun RoundButton(icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick, modifier.size(48.dp).background(Surface, CircleShape)) {
        Icon(painterResource(icon), label, Modifier.size(22.dp), tint = Ink)
    }
}

/** Moves something up by [by], so it overlaps what is above it, without leaving a gap below. */
fun Modifier.pullUp(by: Dp) = layout { content, limits ->
    val placed = content.measure(limits)
    val shift = by.roundToPx()
    layout(placed.width, (placed.height - shift).coerceAtLeast(0)) { placed.place(0, -shift) }
}
