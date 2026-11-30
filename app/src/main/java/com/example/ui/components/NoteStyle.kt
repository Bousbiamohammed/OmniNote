package com.example.ui.components

import com.example.tr
import com.example.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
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
data class NoteStyle(val size: Int = 1, val color: Int = 0, val font: Int = 0, val bg: Int = 0, val tw: Int = 0) {
    /** tw: 0 normal note, 1 typewriter page, 2 typewriter page with the lamp. Chosen per note, never global. */
    val isDefault: Boolean get() = size == 1 && color == 0 && font == 0 && bg == 0 && tw == 0
    val background: NoteBg? get() = if (bg <= 0) null else BACKGROUNDS[bg.coerceIn(0, BACKGROUNDS.lastIndex)]
    val fontSizeSp: Float get() = SIZES[size.coerceIn(0, SIZES.lastIndex)].second
    /** The title always reads bigger than the body, and grows with the chosen text size. */
    val titleSizeSp: Float get() = (fontSizeSp * 1.7f).coerceAtLeast(24f)
    val fontFamily: FontFamily? get() = if (font in 0..FONTS.lastIndex) FONTS[font].second else null // unknown index (e.g. from a newer app): default font, never another choice
    /** Chosen colour, else a readable ink for the chosen page background, else null (theme colour). */
    val textColor: Color? get() = if (color > 0) COLORS[color.coerceIn(0, COLORS.lastIndex)].second else background?.ink

    companion object {
        // Indexes are stored inside notes: only append, never reorder or remove.
        val SIZES = listOf("Small" to 13f, "Normal" to 15f, "Large" to 19f, "Huge" to 25f, "Giant" to 32f)
        val FONTS: List<Pair<String, FontFamily?>> = listOf(
            "Default" to null,
            "Serif" to FontFamily.Serif,
            "Mono" to FontFamily.Monospace,
            "Cursive" to FontFamily.Cursive,
            // Arabic fonts (SIL Open Font License, generated into res/font at build time from app/fonts-src).
            // Indexes 4..7 are stored inside notes: never reorder or remove.
            "تجوال" to FontFamily(Font(R.font.tajawal_regular)),
            "أميري" to FontFamily(Font(R.font.amiri_regular)),
            "رقعة" to FontFamily(Font(R.font.aref_ruqaa_regular)),
            "كوفي" to FontFamily(Font(R.font.reem_kufi)),
            // Indexes 8..9 are stored inside notes: never reorder or remove.
            "Typewriter" to FontFamily(Font(R.font.special_elite_regular)),
            "شهرزاد" to FontFamily(Font(R.font.scheherazade_new_regular))
        )
        val COLORS = listOf(
            "Auto" to Color.Unspecified,
            "Red" to Color(0xFFE53935),
            "Orange" to Color(0xFFF57C00),
            "Green" to Color(0xFF2E9E4F),
            "Blue" to Color(0xFF1E88E5),
            "Purple" to Color(0xFF8E24AA),
            "Pink" to Color(0xFFD81B60),
            "Brown" to Color(0xFF795548),
            // Appended later; indexes are stored inside notes: only append, never reorder.
            "Teal" to Color(0xFF00897B),
            "Indigo" to Color(0xFF3949AB),
            "Slate" to Color(0xFF546E7A)
        )
        val BACKGROUNDS = listOf(
            NoteBg("None", Color.Transparent, 0, Color.Unspecified),
            NoteBg("Cream paper", Color(0xFFFBF3E0), 0, Color(0xFF2B2520)),
            NoteBg("Mint", Color(0xFFDDF3E4), 0, Color(0xFF1F2A24)),
            NoteBg("Sky", Color(0xFFDDEBFA), 0, Color(0xFF1E2733)),
            NoteBg("Lavender", Color(0xFFEADFF7), 0, Color(0xFF28203A)),
            NoteBg("Peach", Color(0xFFFBE3D6), 0, Color(0xFF33231C)),
            NoteBg("Lined paper", Color(0xFFFFFDF5), 1, Color(0xFF222222)),
            NoteBg("Grid paper", Color(0xFFF4FAFF), 2, Color(0xFF222222)),
            NoteBg("Dotted paper", Color(0xFFFFF8F0), 3, Color(0xFF222222)),
            NoteBg("Night", Color(0xFF161B2E), 0, Color(0xFFE8ECF8)),
            NoteBg("Night grid", Color(0xFF14202B), 2, Color(0xFFE6F2F8)),
            // Appended later; indexes are stored inside notes: only append, never reorder.
            NoteBg("Pink paper", Color(0xFFF2D9E6), 0, Color(0xFF3A2A3F)),
            NoteBg("Parchment", Color(0xFFF1E3C2), 0, Color(0xFF3A2E1A))
        )
        private val MARK = Regex("""^<!--omni-style:(\d+),(\d+),(\d+)(?:,(\d+))?(?:,(\d+))?-->\n?""")

        /** Returns the style stored in [content] and the content without the marker line. */
        fun split(content: String): Pair<NoteStyle, String> {
            val m = MARK.find(content) ?: return NoteStyle() to content
            val s = NoteStyle(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt(), m.groupValues[4].ifEmpty { "0" }.toInt(), m.groupValues[5].ifEmpty { "0" }.toInt())
            return s to content.substring(m.range.last + 1)
        }

        fun strip(content: String): String = split(content).second

        fun join(style: NoteStyle, body: String): String =
            if (style.isDefault) body else "<!--omni-style:${style.size},${style.color},${style.font}${if (style.bg > 0 || style.tw > 0) "," + style.bg else ""}${if (style.tw > 0) "," + style.tw else ""}-->\n$body"
    }
}

/** A page background: base colour, optional pattern (0 none, 1 lines, 2 grid, 3 dots) and a readable text colour. */
data class NoteBg(val name: String, val base: Color, val pattern: Int, val ink: Color)

fun Modifier.noteBackground(bg: NoteBg?): Modifier = if (bg == null) this else this.drawBehind {
    drawRect(bg.base)
    val line = if (bg.base.luminance() < 0.4f) Color(0x33FFFFFF) else Color(0x33406080)
    val step = 30.dp.toPx()
    when (bg.pattern) {
        1 -> { var y = step; while (y < size.height) { drawLine(line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx()); y += step } }
        2 -> {
            var y = step; while (y < size.height) { drawLine(line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx()); y += step }
            var x = step; while (x < size.width) { drawLine(line, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx()); x += step }
        }
        3 -> { var y = step; while (y < size.height) { var x = step; while (x < size.width) { drawCircle(line, 1.5.dp.toPx(), Offset(x, y)); x += step }; y += step } }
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
            text = tr(label),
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
                        .semantics { contentDescription = tr("Colour $name") }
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
            NoteStyle.BACKGROUNDS.forEachIndexed { i, bgItem ->
                val picked = style.bg == i
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .noteBackground(if (i == 0) null else bgItem)
                        .background(if (i == 0) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                        .border(if (picked) 3.dp else 1.dp, if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                        .clickable { onChange(style.copy(bg = i)) }
                        .semantics { contentDescription = tr("Background ${bgItem.name}") }
                        .testTag("style_bg_$i"),
                    contentAlignment = Alignment.Center
                ) { if (i == 0) Text("-", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface) }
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

/**
 * Compact entry for the writing style. One row in the editor opens the full size, colour, background and font
 * controls in a bottom sheet, so the style chips never sit half cut off at the top of a scrolled page when the
 * keyboard is open. The sheet content is the unchanged NoteStyleBar (same test tags, same stored style).
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun NoteStyleEntry(style: NoteStyle, onChange: (NoteStyle) -> Unit, modifier: Modifier = Modifier) {
    val openState = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val open = openState.value
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        androidx.compose.material3.OutlinedButton(
            onClick = { openState.value = true },
            modifier = Modifier.testTag("style_open").semantics { contentDescription = tr("Text style") }
        ) { Text(tr("Text style")) }
        // Live sample in the note's own size, colour and font. No words, so it cannot be mistaken for a choice label.
        Text(
            text = "Aa",
            fontSize = minOf(style.fontSizeSp, 28f).sp,
            fontFamily = style.fontFamily,
            color = style.textColor ?: MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("style_sample")
        )
    }
    if (open) {
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { openState.value = false },
            sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Text style"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    androidx.compose.material3.TextButton(onClick = { openState.value = false }, modifier = Modifier.testTag("style_done")) { Text(tr("Done")) }
                }
                NoteStyleBar(style = style, onChange = onChange)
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
