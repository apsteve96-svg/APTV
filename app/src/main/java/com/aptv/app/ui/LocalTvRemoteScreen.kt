package com.aptv.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun LocalTvRemoteScreen(initialUrl: String = "") {
    val scope = rememberCoroutineScope()
    val tvDetected = LocalTvPairingSession.tvDetected
    val paired = LocalTvPairingSession.paired
    val message = LocalTvPairingSession.message
    var code by remember { mutableStateOf("") }
    var url by remember { mutableStateOf(initialUrl) }
    var busy by remember { mutableStateOf(false) }
    var commandStatus by remember { mutableStateOf("") }

    LaunchedEffect(initialUrl) {
        if (initialUrl.isNotBlank() && url.isBlank()) url = initialUrl
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("CONNECTER À APTV TV", color = Color.White, fontSize = 25.sp)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF121D32)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (paired) "Télévision associée"
                    else if (tvDetected) "Télévision détectée sur ton point d’accès"
                    else "En attente de la télévision APTV…",
                    color = Color(0xFF19D4C5), fontSize = 16.sp
                )
                Text("1. Active le point d’accès de ce téléphone.", color = Color.White)
                Text("2. Connecte la Smart TV à ce point d’accès et ouvre APTV TV.", color = Color.White)
                Text("3. Lorsque la TV affiche son code, saisis-le ci-dessous.", color = Color.White)
            }
        }

        if (!paired) {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.filter(Char::isDigit).take(6) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Code à 6 chiffres affiché sur la TV") },
                singleLine = true
            )
            Button(
                onClick = {
                    scope.launch {
                        busy = true
                        try {
                            val response = LocalTvPairingSession.pair(code)
                            commandStatus = if (response.optBoolean("ok")) "Connexion établie avec la TV."
                                else response.optString("error", "Code refusé.")
                        } catch (e: Exception) {
                            commandStatus = e.message ?: "Échec de l’association."
                        } finally { busy = false }
                    }
                },
                enabled = !busy && tvDetected && code.length == 6,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (busy) "CONNEXION…" else "ASSOCIER LA TÉLÉVISION") }
        } else {
            Text("La liaison locale est active.", color = Color(0xFF19D4C5), fontSize = 17.sp)
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Adresse du flux à lire sur la TV") },
                singleLine = true
            )
            Button(
                onClick = {
                    scope.launch {
                        busy = true
                        try {
                            val response = LocalTvPairingSession.send("play", url.trim())
                            commandStatus = if (response.optBoolean("ok")) "Lecture envoyée à la télévision."
                                else response.optString("error", "Commande refusée.")
                        } catch (e: Exception) { commandStatus = e.message ?: "Commande impossible." }
                        finally { busy = false }
                    }
                },
                enabled = !busy && url.startsWith("http"),
                modifier = Modifier.fillMaxWidth()
            ) { Text("LIRE SUR LA TÉLÉVISION") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { scope.launch { runCatching { LocalTvPairingSession.send("pause") }.onSuccess { commandStatus = "Pause envoyée." }.onFailure { commandStatus = it.message ?: "Erreur" } } },
                    modifier = Modifier.weight(1f)
                ) { Text("PAUSE") }
                OutlinedButton(
                    onClick = { scope.launch { runCatching { LocalTvPairingSession.send("resume") }.onSuccess { commandStatus = "Reprise envoyée." }.onFailure { commandStatus = it.message ?: "Erreur" } } },
                    modifier = Modifier.weight(1f)
                ) { Text("REPRENDRE") }
                OutlinedButton(
                    onClick = { scope.launch { runCatching { LocalTvPairingSession.send("stop") }.onSuccess { commandStatus = "Arrêt envoyé." }.onFailure { commandStatus = it.message ?: "Erreur" } } },
                    modifier = Modifier.weight(1f)
                ) { Text("ARRÊT") }
            }
            OutlinedButton(
                onClick = { LocalTvPairingSession.disconnect(); code = ""; commandStatus = "Association interrompue." },
                modifier = Modifier.fillMaxWidth()
            ) { Text("DÉCONNECTER") }
        }

        Spacer(Modifier.height(2.dp))
        Text(message, color = Color(0xFFB8C5D8), fontSize = 14.sp)
        if (commandStatus.isNotBlank()) Text(commandStatus, color = Color(0xFF19D4C5), fontSize = 14.sp)
    }
}
