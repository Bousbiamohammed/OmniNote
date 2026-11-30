package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.LanguageDrawerItem
import com.example.tr
import com.example.ui.components.ImportTrashSection
import com.google.firebase.auth.FirebaseUser

/**
 * App settings in one place: language, cloud backup (Google sign-in sync), import and trash, about.
 * It reuses the existing pieces, so what each control does is unchanged. Nothing here runs a sync by itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentUser: FirebaseUser?,
    isSyncing: Boolean,
    lastSyncTime: Long?,
    onOpenBackupAndSync: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        modifier = Modifier.testTag("settings_screen"),
        topBar = {
            TopAppBar(
                title = { Text(tr("Settings"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back"))
                    }
                }
            )
        }
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                SettingsCard(tr("Language")) {
                    Text(tr("Only the app's own text changes. Your notes are never translated."), style = MaterialTheme.typography.bodySmall)
                    LanguageDrawerItem()
                }
            }
            item {
                SettingsCard(tr("Cloud backup")) {
                    val state = when {
                        currentUser == null -> tr("Not signed in. Notes stay on this phone only.")
                        isSyncing -> tr("Syncing now")
                        lastSyncTime != null -> tr("Signed in. A sync finished earlier; see the details for the time and result.")
                        else -> tr("Signed in. No sync has finished yet.")
                    }
                    Text(state, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("settings_sync_state"))
                    Text(
                        tr("This backup is stored in this app's own cloud space, tied to the Google account you sign in with. It is not Google Drive."),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        tr("Cloud sync covers notes only. Tasks, drawings and mind maps stay on this phone. The backup file includes them."),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("settings_sync_scope")
                    )
                    Button(onClick = onOpenBackupAndSync, modifier = Modifier.fillMaxWidth().testTag("settings_open_sync")) {
                        Text(tr("Account, sync and backup file"))
                    }
                }
            }
            item {
                SettingsCard(tr("Import and trash")) {
                    ImportTrashSection(currentUser)
                }
            }
            item {
                SettingsCard(tr("About")) {
                    Text("OmniNote Exp 1.0-exp", style = MaterialTheme.typography.bodyMedium)
                    Text(tr("Experimental build. It runs next to your other OmniNote and does not touch its notes."), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            content()
        }
    }
}
