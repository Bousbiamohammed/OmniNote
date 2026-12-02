package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tr

/** Rounded bar with one smooth hill in the middle for the centre button. Plain path, no blur or shader. */
class HillBarShape(private val hillH: Float, private val hillW: Float, private val corner: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val top = hillH
        val r = corner
        val cx = w / 2f
        val p = Path().apply {
            moveTo(0f, top + r)
            arcTo(Rect(0f, top, 2 * r, top + 2 * r), 180f, 90f, false)
            lineTo(cx - hillW / 2f, top)
            cubicTo(cx - hillW / 4f, top, cx - hillW / 4f, 0f, cx, 0f)
            cubicTo(cx + hillW / 4f, 0f, cx + hillW / 4f, top, cx + hillW / 2f, top)
            lineTo(w - r, top)
            arcTo(Rect(w - 2 * r, top, w, top + 2 * r), 270f, 90f, false)
            lineTo(w, h - r)
            arcTo(Rect(w - 2 * r, h - 2 * r, w, h), 0f, 90f, false)
            lineTo(r, h)
            arcTo(Rect(0f, h - 2 * r, 2 * r, h), 90f, 90f, false)
            close()
        }
        return Outline.Generic(p)
    }
}

@Composable
private fun NavItem(icon: ImageVector, label: String, selected: Boolean, tag: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val col = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier.height(56.dp).clickable(onClick = onClick).testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = col, modifier = Modifier.size(22.dp))
        Text(label, fontSize = 10.sp, color = col, maxLines = 1)
        Box(
            modifier = Modifier.padding(top = 2.dp).size(4.dp)
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
        )
    }
}

/**
 * Bottom bar: Home, Create (opens the create menu, see [createMenu]), centre + (new note), Tasks, Graph.
 * Light in the light theme, dark in the dark theme (follows the app theme).
 */
@Composable
fun NotchedNavBar(
    onHome: () -> Unit,
    onCreate: () -> Unit,
    createMenu: @Composable () -> Unit,
    onNewNote: () -> Unit,
    onTasks: () -> Unit,
    onGraph: () -> Unit,
    modifier: Modifier = Modifier,
    items: List<String> = listOf("home", "create", "tasks", "graph"),
    onAlarms: () -> Unit = {}
) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val barColor = if (dark) Color(0xFF1E1E23) else Color.White
    val hillH = 16.dp
    val barH = 66.dp
    val shape = HillBarShape(hillH = with(androidx.compose.ui.platform.LocalDensity.current) { hillH.toPx() },
        hillW = with(androidx.compose.ui.platform.LocalDensity.current) { 112.dp.toPx() },
        corner = with(androidx.compose.ui.platform.LocalDensity.current) { 30.dp.toPx() })
    Box(modifier = modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Box(
            modifier = Modifier.fillMaxWidth().height(hillH + barH)
                .shadow(10.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .background(barColor, shape)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = hillH).height(barH).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val cut = (items.size + 1) / 2
                items.take(cut).forEach { BarSlot(it, onHome, onCreate, createMenu, onTasks, onGraph, onAlarms) }
                Spacer(Modifier.weight(1.1f))
                items.drop(cut).forEach { BarSlot(it, onHome, onCreate, createMenu, onTasks, onGraph, onAlarms) }
            }
        }
        // Centre + button, sitting in the hill
        val ring = if (dark) BorderStroke(3.dp, scheme.primary) else null
        Surface(
            onClick = onNewNote,
            shape = CircleShape,
            color = if (dark) barColor else scheme.primary,
            contentColor = if (dark) scheme.primary else scheme.onPrimary,
            border = ring,
            shadowElevation = 6.dp,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 2.dp).size(56.dp)
                .semantics { contentDescription = "New note" }.testTag("fab_new_note")
        ) {
            Box(contentAlignment = Alignment.Center) { Icon(com.example.ui.AppIcons.add(), contentDescription = null, modifier = Modifier.size(28.dp)) }
        }
    }
}

@Composable
private fun RowScope.BarSlot(
    id: String,
    onHome: () -> Unit,
    onCreate: () -> Unit,
    createMenu: @Composable () -> Unit,
    onTasks: () -> Unit,
    onGraph: () -> Unit,
    onAlarms: () -> Unit
) {
    when (id) {
        "home" -> NavItem(com.example.ui.AppIcons.home(), tr("Home"), true, "nav_home", onHome, Modifier.weight(1f))
        "create" -> Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            NavItem(com.example.ui.AppIcons.create(), tr("Create"), false, "fab_more_create", onCreate, Modifier.fillMaxWidth())
            createMenu()
        }
        "tasks" -> NavItem(com.example.ui.AppIcons.tasks(), tr("Tasks"), false, "nav_tasks", onTasks, Modifier.weight(1f))
        "graph" -> NavItem(com.example.ui.AppIcons.graph(), tr("Graph"), false, "nav_graph", onGraph, Modifier.weight(1f))
        "alarms" -> NavItem(com.example.ui.AppIcons.alarm(), tr("Alarms"), false, "nav_alarms", onAlarms, Modifier.weight(1f))
    }
}
