package com.aptv.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yinnho.upnpcast.DLNACast
import kotlinx.coroutines.launch

/**
 * DLNA/UPnP device discovery and remote playback controls.
 * Only remote HTTP(S) media URLs can be sent to a renderer.
 */
@Composable
fun AptvDlnaCastControls(
    mediaUrl: String?,
    mediaTitle: String,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var devices by remember { mutableStateOf(emptyList<DLNACast.Device>()) }
    var selectedDevice by remember { mutableStateOf<DLNACast.Device?>(null) }
    var searching by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("DLNA : recherche disponible sur le réseau local.") }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111E32)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text("CAST DLNA / UPnP", color = Color.White, fontSize = 13.sp)
            Text(
                "Pour les téléviseurs compatibles DLNA connectés au même réseau local.",
                color = Color(0xFF9AA8BB),
                fontSize = 11.sp
            )
            Button(
                onClick = {
                    scope.launch {
                        searching = true
                        status = "Recherche des téléviseurs sur le réseau local…"
                        runCatching { DLNACast.search(timeout = 5000) }
                            .onSuccess { found ->
                                devices = found.distinctBy { it.id }
                                selectedDevice = selectedDevice?.let { current ->
                                    devices.firstOrNull { it.id == current.id }
                                }
                                status = if (devices.isEmpty()) {
                                    "Aucun appareil DLNA trouvé. Vérifiez le même Wi-Fi et l'isolation des appareils."
                                } else {
                                    "${devices.size} appareil(s) trouvé(s). Sélectionnez votre téléviseur."
                                }
                            }
                            .onFailure { error ->
                                status = "Recherche DLNA impossible : ${error.message ?: "erreur réseau"}"
                            }
                        searching = false
                    }
                },
                enabled = !searching,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (searching) "Recherche…" else "Rechercher les téléviseurs DLNA")
            }
            devices.take(12).forEach { device ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            selectedDevice = device
                            status = "Appareil sélectionné : ${device.name}"
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            (if (selectedDevice?.id == device.id) "✓ " else "") +
                                device.name + if (device.isTV) " · TV" else "",
                            maxLines = 1
                        )
                    }
                    Button(
                        onClick = {
                            val url = mediaUrl?.trim().orEmpty()
                            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                                status = "Lancez d'abord une vidéo HTTP ou HTTPS."
                            } else {
                                scope.launch {
                                    selectedDevice = device
                                    sending = true
                                    status = "Envoi de « $mediaTitle » vers ${device.name}…"
                                    runCatching {
                                        DLNACast.castToDevice(device, url, mediaTitle)
                                    }.onSuccess { success ->
                                        status = if (success) "Lecture envoyée vers ${device.name}."
                                            else "Le téléviseur a refusé ce flux ou son format."
                                    }.onFailure { error ->
                                        status = "Échec de l'envoi : ${error.message ?: "erreur DLNA"}"
                                    }
                                    sending = false
                                }
                            }
                        },
                        enabled = !sending && mediaUrl?.startsWith("http") == true
                    ) {
                        Text(if (sending) "Envoi…" else "Caster")
                    }
                }
            }
            if (selectedDevice != null && DLNACast.getState().isConnected) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = {
                        scope.launch { runCatching { DLNACast.pause() } }
                    }, modifier = Modifier.weight(1f)) { Text("Pause") }
                    OutlinedButton(onClick = {
                        scope.launch { runCatching { DLNACast.play() } }
                    }, modifier = Modifier.weight(1f)) { Text("Lire") }
                    OutlinedButton(onClick = {
                        scope.launch {
                            runCatching { DLNACast.stop() }
                            selectedDevice = null
                            status = "Lecture DLNA arrêtée."
                        }
                    }, modifier = Modifier.weight(1f)) { Text("Arrêter") }
                }
            }
            Text(status, color = Color(0xFF9AA8BB), fontSize = 11.sp)
        }
    }
}
