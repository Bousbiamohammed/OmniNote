package com.example.ui.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tr

/**
 * Compact annotation toolbar for the editor on small phones: one scrolling row for tools and
 * undo/redo/clear (no wrapping labels) plus one row of colours. Same state and tools as
 * [NoteInkToolbar]; only the layout is tighter so the text keeps its viewport.
 */
@Composable
fun NoteInkCompactToolbar(state: NoteInkState, tools: NoteInkTools, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    Column(modifier = modifier.fillMaxWidth().testTag("note_ink_compact_toolbar")) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CompactChip(tr("Pen"), !tools.eraser && tools.tool == InkTool.PEN) { tools.tool = InkTool.PEN; tools.eraser = false }
            CompactChip(tr("Marker"), !tools.eraser && tools.tool == InkTool.MARKER) { tools.tool = InkTool.MARKER; tools.eraser = false }
            CompactChip(tr("Pencil"), !tools.eraser && tools.tool == InkTool.PENCIL) { tools.tool = InkTool.PENCIL; tools.eraser = false }
            CompactChip(tr("Eraser"), tools.eraser) { tools.eraser = true }
            CompactChip(tr("Undo"), false, state.canUndo) { state.undo() }
            CompactChip(tr("Redo"), false, state.canRedo) { state.redo() }
            CompactChip(tr("Clear"), false, state.canUndo) { state.clear() }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NOTE_INK_COLORS.forEach { (c, name) ->
                val shown = if (c == 0) ink else Color(c)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable { tools.color = c; tools.eraser = false }
                        .semantics { contentDescription = tr("Pen colour $name") }
                        .testTag("note_ink_color_$name"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (!tools.eraser && tools.color == c) 24.dp else 18.dp)
                            .clip(CircleShape)
                            .background(shown)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactChip(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
        ) {
            Text(
                label,
                fontSize = 13.sp,
                maxLines = 1,
                softWrap = false,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}
