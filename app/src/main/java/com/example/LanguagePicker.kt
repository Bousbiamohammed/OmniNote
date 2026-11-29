package com.example

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** Drawer row that opens the language list. Language names are shown in their own language. */
@Composable
fun LanguageDrawerItem() {
    var open by remember { mutableStateOf(false) }
    val current = AppLang.SUPPORTED.firstOrNull { it.first == AppLang.choice }?.second ?: "System default"
    NavigationDrawerItem(
        label = { Text(tr("Language") + ": " + (if (AppLang.choice == "system") tr("System default") else current)) },
        icon = { Icon(Icons.Default.Language, contentDescription = null) },
        selected = false,
        onClick = { open = true },
        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).testTag("drawer_language")
    )
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(tr("Language")) },
            text = {
                Column {
                    AppLang.SUPPORTED.forEach { (code, name) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { AppLang.set(code); open = false }.testTag("lang_$code"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = AppLang.choice == code, onClick = { AppLang.set(code); open = false })
                            Text(if (code == "system") tr(name) else name)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text(tr("Close")) } }
        )
    }
}
