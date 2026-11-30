package com.example.ui.screens

/** Applies a key from the machine keyboard to the text field value (insert, backspace, return). */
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
