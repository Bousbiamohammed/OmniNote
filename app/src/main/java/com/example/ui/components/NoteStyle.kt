package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.canvas.DrawingCodec
import com.example.ui.canvas.MindMapCodec

/**
 * Writing style of one note: text size, colour and font. It is stored inside the note content as a
 * first-line HTML comment, so it survives closing and reopening the note without any database change.
 * The comment is invisible in rendered markdown and is stripped everywhere the text is shown.
 */
data class NoteStyle(val size: Int = 1, val color: Int = 0, val font: Int = 0) {
    val isDefault: Boolean get() = size == 1 && color == 0 && font == 0
    val fontSizeSp: Float get() = SIZES[size.coerceIn(0, SIZES.lastIndex)].second
    val fontFamily: FontFamily? get() = FONTS[font.coerceIn(0, FONTS.lastIndex)].second
    val textColor: Color? get() = if (color <= 0) null else COLORS[color.coerceIn(0, COLORS.lastIndex)].second

    companion object {
        val SIZES = listOf("Small" to 13f, "Normal" to 15f, "Large" to 19f, "Huge" to 25f)
        val FONTS: List<Pair<String, FontFamily?>> = listOf(
            "Default" to null,
            "Serif" to FontFamily.Serif,
            "Mono" to FontFamily.Monospace,
            "Cursive" to FontFamily.Cursive
        )
        val COLORS = listOf(
            "Auto" to Color.Unspecified,
            "Red" to Color(0xFFE53935),
            "Orange" to Color(0xFFF57C00),
            "Green" to Color(0xFF2E9E4F),
            "Blue" to Color(0xFF1E88E5),
            "Purple" to Color(0xFF8E24AA),
            "Pink" to Color(0xFFD81B60),
            "Brown" to Color(0xFF795548)
        )
        private val MARK = Regex("""^<!--omni-style:(\d+),(\d+),(\d+)-->\n?""")

        /** Returns the style stored in [content] and the content without the marker line. */
        fun split(content: String): Pair<NoteStyle, String> {
            val m = MARK.find(content) ?: return NoteStyle() to content
            val s = NoteStyle(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
            return s to content.substring(m.range.last + 1)
        }

        fun strip(content: String): String = split(content).second

        fun join(style: NoteStyle, body: String): String =
            if (style.isDefault) body else "<!--omni-style:${style.size},${style.color},${style.font}-->\n$body"
    }
}

@Composable
private fun StyleChip(label: String, selected: Boolean, tag: String, fontFamily: FontFamily? = null, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag(tag)
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontFamily = fontFamily,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
        )
    }
}

/** Size, colour and font choices for the note text. */
@Composable
fun NoteStyleBar(style: NoteStyle, onChange: (NoteStyle) -> Unit, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Column(modifier = modifier.testTag("note_style_bar")) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NoteStyle.SIZES.forEachIndexed { i, (name, _) ->
                StyleChip(name, style.size == i, "style_size_$i") { onChange(style.copy(size = i)) }
            }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NoteStyle.COLORS.forEachIndexed { i, (name, c) ->
                val picked = style.color == i
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(if (i == 0) MaterialTheme.colorScheme.onSurface else c)
                        .border(if (picked) 3.dp else 1.dp, if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { onChange(style.copy(color = i)) }
                        .semantics { contentDescription = "Colour $name" }
                        .testTag("style_color_$i"),
                    contentAlignment = Alignment.Center
                ) { if (i == 0) Text("A", fontSize = 12.sp, color = MaterialTheme.colorScheme.surface) }
            }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NoteStyle.FONTS.forEachIndexed { i, (name, f) ->
                StyleChip(name, style.font == i, "style_font_$i", f) { onChange(style.copy(font = i)) }
            }
        }
    }
}

/** Small picture of a drawing or mind map for the home page card. */
@Composable
fun CanvasPreview(kind: String, content: String, modifier: Modifier = Modifier) {
    val paper = Color(0xFFFBF7F0)
    val inkColor = Color(0xFF2A2A2E)
    if (kind == com.example.data.CanvasDocEntity.KIND_MINDMAP) {
        val map = remember(content) { MindMapCodec.decode(content) }
        val layout = remember(map) { MindMapCodec.layout(map) }
        Canvas(modifier = modifier.background(paper)) {
            if (layout.isEmpty()) return@Canvas
            val maxDepth = layout.values.maxOf { it.depth }.coerceAtLeast(1)
            val maxRow = layout.values.maxOf { it.row }.coerceAtLeast(1f)
            val pad = 14.dp.toPx()
            fun pos(id: Int): Offset {
                val p = layout.getValue(id)
                val x = if (maxDepth == 0) size.width / 2 else pad + (size.width - 2 * pad) * p.depth / maxDepth
                val y = if (maxRow == 0f) size.height / 2 else pad + (size.height - 2 * pad) * p.row / maxRow
                return Offset(x, y)
            }
            for (n in map.nodes) {
                if (n.parent == -1 || !layout.containsKey(n.parent) || !layout.containsKey(n.id)) continue
                val a = pos(n.parent); val b = pos(n.id)
                val path = Path().apply {
                    moveTo(a.x, a.y)
                    cubicTo((a.x + b.x) / 2, a.y, (a.x + b.x) / 2, b.y, b.x, b.y)
                }
                drawPath(path, Color(0xFF8E7BB0), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
            }
            for (n in map.nodes) {
                if (!layout.containsKey(n.id)) continue
                drawCircle(if (n.parent == -1) Color(0xFFD81B60) else Color(0xFF1E88E5), if (n.parent == -1) 7.dp.toPx() else 4.5.dp.toPx(), pos(n.id))
            }
        }
    } else {
        val strokes = remember(content) { DrawingCodec.decode(content) }
        Canvas(modifier = modifier.background(paper)) {
            if (strokes.isEmpty()) return@Canvas
            var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
            for (s in strokes) {
                var i = 0
                while (i + 1 < s.points.size) {
                    minX = minOf(minX, s.points[i]); maxX = maxOf(maxX, s.points[i])
                    minY = minOf(minY, s.points[i + 1]); maxY = maxOf(maxY, s.points[i + 1])
                    i += 2
                }
            }
            if (minX > maxX) return@Canvas
            val pad = 10.dp.toPx()
            val w = (maxX - minX).coerceAtLeast(0.02f)
            val h = (maxY - minY).coerceAtLeast(0.02f)
            val scale = minOf((size.width - 2 * pad) / w, (size.height - 2 * pad) / h)
            val ox = (size.width - w * scale) / 2 - minX * scale
            val oy = (size.height - h * scale) / 2 - minY * scale
            for (s in strokes) {
                val col = if (s.color == 0) inkColor else Color(s.color)
                val lineW = (s.width * scale * 0.5f).coerceIn(1.5.dp.toPx(), 4.dp.toPx())
                if (s.points.size < 4) {
                    if (s.points.size >= 2) drawCircle(col, lineW / 2, Offset(s.points[0] * scale + ox, s.points[1] * scale + oy))
                    continue
                }
                val path = Path()
                path.moveTo(s.points[0] * scale + ox, s.points[1] * scale + oy)
                var i = 2
                while (i + 1 < s.points.size) {
                    path.lineTo(s.points[i] * scale + ox, s.points[i + 1] * scale + oy)
                    i += 2
                }
                drawPath(path, col, style = Stroke(width = lineW, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
