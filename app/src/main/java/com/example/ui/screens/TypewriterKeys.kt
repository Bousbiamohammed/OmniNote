package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val IN_PAGE_ROWS = listOf("1234567890", "QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")

/**
 * Optional in-page keyboard: round dark keys with light letters and a chrome ring. Only used when
 * the user turns it on in the typewriter options (the system keyboard stays the default input).
 * Calls [onKey] with the typed text, "\b" for backspace, "\n" for return.
 */
@Composable
internal fun TypewriterRoundKeys(onKey: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().background(Color(0xFF1B1718)).padding(vertical = 6.dp).testTag("typewriter_round_keys"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        IN_PAGE_ROWS.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                row.forEach { c -> RoundKey(c.toString(), 30) { onKey(c.toString().lowercase()) } }
                if (row == IN_PAGE_ROWS.last()) RoundKey("\u232B", 30) { onKey("\b") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundKey(",", 30) { onKey(",") }
            Box(
                Modifier.width(150.dp).height(30.dp).clip(RoundedCornerShape(15.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF3A3638), Color(0xFF121011))))
                    .border(1.5.dp, Color(0xFFB9BEC4), RoundedCornerShape(15.dp))
                    .semantics { contentDescription = "Space" }
                    .clickable { onKey(" ") }.testTag("tw_key_space")
            )
            RoundKey(".", 30) { onKey(".") }
            RoundKey("\u21B5", 30) { onKey("\n") }
        }
    }
}

@Composable
private fun RoundKey(label: String, sizeDp: Int, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(sizeDp.dp).clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF3A3638), Color(0xFF121011))))
            .border(1.5.dp, Color(0xFFB9BEC4), CircleShape)
            .semantics { contentDescription = "Key $label" }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color(0xFFEFE6D2), fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

/** Applies a key from [TypewriterRoundKeys] to the text field value (insert, backspace, return). */
internal fun applyRoundKey(v: androidx.compose.ui.text.input.TextFieldValue, key: String): androidx.compose.ui.text.input.TextFieldValue {
    val sel = v.selection
    val s = minOf(sel.start, sel.end)
    val e = maxOf(sel.start, sel.end)
    return if (key == "\b") {
        if (e > s) androidx.compose.ui.text.input.TextFieldValue(v.text.removeRange(s, e), androidx.compose.ui.text.TextRange(s))
        else if (s > 0) androidx.compose.ui.text.input.TextFieldValue(v.text.removeRange(s - 1, s), androidx.compose.ui.text.TextRange(s - 1))
        else v
    } else androidx.compose.ui.text.input.TextFieldValue(v.text.replaceRange(s, e, key), androidx.compose.ui.text.TextRange(s + key.length))
}
