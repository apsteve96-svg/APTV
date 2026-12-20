package com.aptv.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun TvBackupControls(onRestored: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("Sauvegardez vos chaînes, favoris, historique et playlists.") }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val json = LiveTvStore.exportBackup(context)
                    val output = context.contentResolver.openOutputStream(uri)
                        ?: error("Impossible d'ouvrir le fichier de destination.")
                    output.bufferedWriter(Charsets.UTF_8).use { it.write(json) }
                }
            }
            status = result.fold(
                { "Sauvegarde APTV enregistrée." },
                { "Échec de la sauvegarde : ${it.localizedMessage ?: "erreur d'écriture"}" }
            )
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val json = context.contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("Impossible de lire ce fichier.")
                    LiveTvStore.restoreBackup(context, json)
                }
            }
            status = result.fold(
                { count -> onRestored(); "Restauration terminée : $count éléments restaurés." },
                { "Restauration refusée : ${it.localizedMessage ?: "fichier invalide"}" }
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { exportLauncher.launch("aptv-sauvegarde-tv.json") }) {
                Text("Exporter")
            }
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) }) {
                Text("Restaurer")
            }
        }
        Text(status)
    }
}
