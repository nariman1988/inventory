package com.nardeban.inventory.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.nardeban.inventory.data.InventoryStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Export the inventory (items + pictures) to a zip, or restore it from one. */
@Composable
fun BackupDialog(store: InventoryStore, onClose: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { store.exportTo(uri) }
            message = if (ok) "Backup saved" else "Export failed"
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) pendingImport = uri
    }

    Dialog(onDismissRequest = onClose) {
        McPanel(Modifier.fillMaxWidth()) {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                McText("Backup")
                McText("Save all items, chest icons, and pictures to a zip file, or restore them later.", size = 14.dp)
                McButton(
                    "Export backup",
                    { exportLauncher.launch("inventory-backup.zip") },
                    Modifier.fillMaxWidth()
                )
                if (pendingImport == null) {
                    McButton(
                        "Import backup",
                        {
                            importLauncher.launch(
                                arrayOf("application/zip", "application/octet-stream")
                            )
                        },
                        Modifier.fillMaxWidth()
                    )
                } else {
                    McText("Replace the current inventory with the backup?", size = 14.dp)
                    McButton(
                        "Replace everything",
                        {
                            val uri = pendingImport
                            pendingImport = null
                            if (uri != null) scope.launch {
                                val ok = withContext(Dispatchers.IO) { store.importFrom(uri) }
                                message = if (ok) "Backup restored" else "Import failed"
                            }
                        },
                        Modifier.fillMaxWidth(),
                        face = Mc.Danger
                    )
                    McButton("Cancel import", { pendingImport = null }, Modifier.fillMaxWidth())
                }
                if (message.isNotEmpty()) McText(message, size = 14.dp)
                McButton("Close", onClose, Modifier.fillMaxWidth())
            }
        }
    }
}
