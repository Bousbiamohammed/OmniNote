package com.example.ui.screens

import com.example.tr
import com.example.tr
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

const val TEMPLATE_TODO = "todo"
const val TEMPLATE_NOTE = "note"
const val TEMPLATE_DRAWING = "drawing"
const val TEMPLATE_MINDMAP = "mindmap"
const val TEMPLATE_TYPEWRITER = "typewriter"

private data class TemplateInfo(val id: String, val title: String, val description: String)

private val TEMPLATES = listOf(
    TemplateInfo(TEMPLATE_TODO, "To-do list", "Three starter tasks with priorities. Tick, edit or delete them."),
    TemplateInfo(TEMPLATE_NOTE, "Meeting note", "Headings, a checklist and a notes section, ready to type over."),
    TemplateInfo(TEMPLATE_DRAWING, "Sketch", "A simple doodle on the drawing page. Draw over it or clear it."),
    TemplateInfo(TEMPLATE_MINDMAP, "Project mind map", "A project map with four branches. Rename, add or delete nodes."),
    TemplateInfo(TEMPLATE_TYPEWRITER, "Typewriter letter", "A short letter on the typewriter paper with the machine below.")
).filter { com.example.BuildConfig.TYPEWRITER_ENABLED || it.id != TEMPLATE_TYPEWRITER }

/**
 * Gallery of starting points. Each card previews what the format looks like. Picking one makes a
 * NEW editable copy (nothing is created until a card is tapped, and no existing data is touched).
 */
@Composable
fun TemplateGalleryDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Templates")) },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.heightIn(max = 420.dp).testTag("template_gallery")
            ) {
                items(TEMPLATES, key = { it.id }) { t ->
                    Surface(
                        onClick = { onPick(t.id) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("template_${t.id}")
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (t.id == TEMPLATE_TYPEWRITER) 124.dp else 96.dp)
                                    .clearAndSetSemantics { }
                            ) { TemplatePreview(t.id) }
                            Spacer(Modifier.height(8.dp))
                            Text(tr(t.title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                tr(t.description),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(tr("Close")) }
        }
    )
}

@Composable
private fun TemplatePreview(id: String) {
    val ink = MaterialTheme.colorScheme.onSurface
    val soft = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val accent = MaterialTheme.colorScheme.primary
    when (id) {
        TEMPLATE_TODO -> Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
            listOf(tr("Plan the week") to true, tr("Reply to messages") to false, tr("Buy groceries") to false).forEach { (label, done) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(modifier = Modifier.size(18.dp)) {
                        drawRoundRect(accent, Offset.Zero, Size(size.width, size.height), CornerRadius(4.dp.toPx()), style = Stroke(2.dp.toPx()))
                        if (done) {
                            val p = Path().apply {
                                moveTo(size.width * 0.22f, size.height * 0.52f)
                                lineTo(size.width * 0.43f, size.height * 0.72f)
                                lineTo(size.width * 0.78f, size.height * 0.28f)
                            }
                            drawPath(p, accent, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(label, style = MaterialTheme.typography.bodyMedium, color = if (done) soft else ink)
                }
            }
        }
        TEMPLATE_NOTE -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("Meeting note"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ink)
            Text(tr("Agenda"), style = MaterialTheme.typography.labelLarge, color = accent)
            Canvas(modifier = Modifier.fillMaxWidth().height(40.dp)) {
                for (i in 0..2) {
                    val y = 6.dp.toPx() + i * 14.dp.toPx()
                    drawRoundRect(soft, Offset(0f, y), Size(size.width * (if (i == 1) 0.7f else 0.92f), 5.dp.toPx()), CornerRadius(3.dp.toPx()))
                }
            }
        }
        TEMPLATE_DRAWING -> Canvas(modifier = Modifier.fillMaxWidth().height(96.dp)) {
            val w = size.width
            val sw = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(Color(0xFFF5A623), 14.dp.toPx(), Offset(w * 0.8f, 24.dp.toPx()), style = sw)
            val house = Path().apply {
                moveTo(w * 0.25f, 90.dp.toPx()); lineTo(w * 0.25f, 52.dp.toPx()); lineTo(w * 0.4f, 30.dp.toPx())
                lineTo(w * 0.55f, 52.dp.toPx()); lineTo(w * 0.55f, 90.dp.toPx()); close()
            }
            drawPath(house, ink, style = sw)
            drawLine(ink, Offset(w * 0.08f, 90.dp.toPx()), Offset(w * 0.95f, 90.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
        }
        TEMPLATE_MINDMAP -> Canvas(modifier = Modifier.fillMaxWidth().height(96.dp)) {
            val w = size.width
            val root = Offset(w * 0.2f, size.height / 2f)
            val kids = listOf(Offset(w * 0.62f, 14.dp.toPx()), Offset(w * 0.62f, 40.dp.toPx()), Offset(w * 0.62f, 66.dp.toPx()), Offset(w * 0.62f, 90.dp.toPx()))
            for (k in kids) {
                val p = Path().apply { moveTo(root.x + 22.dp.toPx(), root.y); cubicTo(w * 0.4f, root.y, w * 0.4f, k.y, k.x, k.y) }
                drawPath(p, Color(0xFFFFB300), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                drawLine(Color(0xFFFFB300), Offset(k.x, k.y), Offset(w * 0.95f, k.y), 2.5.dp.toPx(), StrokeCap.Round)
                drawRoundRect(soft, Offset(k.x + 6.dp.toPx(), k.y - 9.dp.toPx()), Size(w * 0.22f, 5.dp.toPx()), CornerRadius(3.dp.toPx()))
            }
            drawRoundRect(Color(0xFFFFB300), Offset(root.x - 22.dp.toPx(), root.y - 12.dp.toPx()), Size(44.dp.toPx(), 24.dp.toPx()), CornerRadius(6.dp.toPx()))
        }
        else -> TypewriterMachineView(
            charCount = 0,
            lastChar = ' ',
            lineCount = 0,
            column = 0,
            reduceMotion = true
        )
    }
}
