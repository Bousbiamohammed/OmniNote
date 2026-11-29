package com.example.ui.components

import com.example.tr
import android.app.Activity
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import com.example.ui.viewmodel.NotesViewModel
import com.google.firebase.auth.FirebaseUser

/**
 * Microsoft sign-in, "Import from other apps" and the 30 day trash option, shown inside the sync dialog.
 * Uses the activity's NotesViewModel so no other screen needs new parameters.
 */
@Composable
fun ImportTrashSection(currentUser: FirebaseUser?) {
    val context = LocalContext.current
    // Unwrap themed contexts (dialogs can wrap the activity) before giving up.
    var base: android.content.Context = context
    while (base is android.content.ContextWrapper && base !is androidx.activity.ComponentActivity) base = base.baseContext
    val activity = base as? androidx.activity.ComponentActivity ?: return
    val vm = ViewModelProvider(activity)[NotesViewModel::class.java]
    val autoDelete by vm.trashAutoDelete.collectAsState()
    val consentNeeded by vm.syncConsentNeeded.collectAsState()

    val syncEnabled by vm.syncEnabled.collectAsState()

    if (consentNeeded && currentUser != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { /* must choose */ },
            title = { Text(tr("Sync notes with this account?")) },
            text = {
                Text(
                    "Signed in as ${currentUser.email ?: currentUser.displayName ?: "this account"}. " +
                        "Sync both ways copies the text notes on this phone to that account's cloud storage and brings its notes here (drawings and mind maps are not included). " +
                        "Keep on phone only means nothing is uploaded or downloaded. You can change this later in this dialog."
                )
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { vm.answerSyncConsent(true) }, modifier = Modifier.testTag("sync_upload_confirm")) { Text("Sync both ways") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { vm.answerSyncConsent(false) }, modifier = Modifier.testTag("sync_upload_decline")) { Text("Keep on phone only") } }
        )
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val files = ArrayList<Pair<String, String>>()
        for (uri in uris) {
            var name = "note"
            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (i >= 0 && c.moveToFirst()) name = c.getString(i) ?: name
                }
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                files.add(name to text)
            } catch (e: Exception) {
                files.add(name to "")
            }
        }
        vm.importFiles(files) { msg -> Toast.makeText(context, tr(msg), Toast.LENGTH_LONG).show() }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        if (currentUser == null) {
            OutlinedButton(
                onClick = { vm.signInWithMicrosoft(activity) { msg -> Toast.makeText(context, tr(msg), Toast.LENGTH_LONG).show() } },
                enabled = com.example.auth.AuthManager.MICROSOFT_SIGN_IN_CONFIGURED,
                modifier = Modifier.fillMaxWidth().testTag("microsoft_sign_in_button")
            ) { Text(tr("Sign in with Outlook / Microsoft")) }
            if (!com.example.auth.AuthManager.MICROSOFT_SIGN_IN_CONFIGURED) {
                Text(
                    "Outlook / Microsoft sign-in is not available yet. It needs a one-time setup of the app's cloud project. Google sign-in works.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        if (currentUser != null) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(tr("Sync notes with this account"), style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (syncEnabled) "On: text notes are copied to and from the cloud. Turn off to stop all transfer."
                        else "Off: nothing is uploaded or downloaded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = syncEnabled, onCheckedChange = { vm.answerSyncConsent(it) }, modifier = Modifier.testTag("sync_enabled_switch"))
            }
            if (!syncEnabled) {
                OutlinedButton(
                    onClick = { vm.downloadFromCloud { msg -> Toast.makeText(context, tr(msg), Toast.LENGTH_LONG).show() } },
                    modifier = Modifier.fillMaxWidth().testTag("download_from_cloud_button")
                ) { Text(tr("Download this account's notes (adds new notes, uploads nothing)")) }
            }
            Spacer(Modifier.height(8.dp))
        }
        Button(
            onClick = { picker.launch(arrayOf("*/*")) },
            modifier = Modifier.fillMaxWidth().testTag("import_files_button")
        ) { Text(tr("Import notes from files")) }
        Text(
            "Reads .json (OmniNote backup, Google Keep Takeout), .enex (Evernote), .md and .txt files. Your original files are not changed, and notes you already have are never replaced.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(tr("Delete Trash after 30 days"), style = MaterialTheme.typography.titleSmall)
                Text(
                    "When on, notes are permanently deleted 30 days after they were moved to Trash. Notes already in Trash get 30 days from the moment you turn this on. Off by default.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = autoDelete, onCheckedChange = { vm.setTrashAutoDelete(it) }, modifier = Modifier.testTag("trash_auto_delete_switch"))
        }
    }
}
