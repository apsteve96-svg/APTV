package com.aptv.tv

import android.content.Context
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class TvNetworkProfile(val title: String, val minBufferMs: Int, val maxBufferMs: Int,
    val playbackBufferMs: Int, val rebufferMs: Int, val maxBitrate: Int) {
    ECONOMY("Réseau lent", 18000, 55000, 3500, 6500, 1800000),
    BALANCED("Équilibré", 25000, 65000, 3000, 6000, 0),
    STABLE("Wi-Fi stable", 35000, 90000, 3000, 6000, 0),
    FAST("Connexion rapide", 12000, 40000, 1200, 2500, 0)
}

data class TvPlaybackConfig(
    val profile: TvNetworkProfile = TvNetworkProfile.BALANCED,
    val maxHeight: Int = 1080,
    val audioLanguage: String = "",
    val subtitleLanguage: String = "",
    val subtitlesEnabled: Boolean = true,
    val speed: Float = 1.0f
) {
    companion object {
        fun read(context: Context): TvPlaybackConfig {
            val p = context.getSharedPreferences("aptv_tv_player_settings", Context.MODE_PRIVATE)
            val profile = runCatching { TvNetworkProfile.valueOf(p.getString("profile", "BALANCED") ?: "BALANCED") }
                .getOrDefault(TvNetworkProfile.BALANCED)
            return TvPlaybackConfig(
                profile = profile,
                maxHeight = p.getInt("max_height", 1080),
                audioLanguage = p.getString("audio_language", "").orEmpty(),
                subtitleLanguage = p.getString("subtitle_language", "").orEmpty(),
                subtitlesEnabled = p.getBoolean("subtitles_enabled", true),
                speed = p.getFloat("speed", 1f).coerceIn(0.5f, 2f)
            )
        }
    }

    fun save(context: Context) {
        context.getSharedPreferences("aptv_tv_player_settings", Context.MODE_PRIVATE).edit()
            .putString("profile", profile.name)
            .putInt("max_height", maxHeight)
            .putString("audio_language", audioLanguage.trim())
            .putString("subtitle_language", subtitleLanguage.trim())
            .putBoolean("subtitles_enabled", subtitlesEnabled)
            .putFloat("speed", speed)
            .apply()
    }
}

@Composable
fun TvPlayerSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(TvPlaybackConfig.read(context)) }
    fun change(next: TvPlaybackConfig) {
        config = next
        next.save(context)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 42.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("PARAMÈTRES AVANCÉS DU LECTEUR", color = Color(0xFF42D6A4), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                Text("Réglages appliqués au prochain lancement d'une vidéo.", color = Color.LightGray)
            }
            Button(onClick = onBack, modifier = Modifier.tvFocusIntoView().focusable()) { Text("RETOUR") }
        }
        HorizontalDivider()
        Text("PROFIL RÉSEAU", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text("Adapte la mémoire tampon et, pour les réseaux lents, limite le débit vidéo demandé.", color = Color.LightGray, fontSize = 13.sp)
        TvNetworkProfile.values().forEach { profile ->
            FilterChip(
                selected = config.profile == profile,
                onClick = { change(config.copy(profile = profile)) },
                label = { Text(profile.title) },
                modifier = Modifier.tvFocusIntoView().focusable()
            )
        }
        Text(when (config.profile) {
            TvNetworkProfile.ECONOMY -> "Profil économe : limite indicative à 1,8 Mbit/s pour réduire les coupures."
            TvNetworkProfile.BALANCED -> "Profil équilibré : tampon moyen, sans plafond de débit imposé."
            TvNetworkProfile.STABLE -> "Wi-Fi stable : tampon plus important pour absorber les variations."
            TvNetworkProfile.FAST -> "Connexion rapide : tampon plus court pour réduire le délai de démarrage."
        }, color = Color(0xFF42D6A4), fontSize = 13.sp)
        HorizontalDivider()
        Text("RÉSOLUTION VIDÉO MAXIMALE", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(480, 720, 1080, 2160).forEach { h ->
                FilterChip(selected = config.maxHeight == h, onClick = { change(config.copy(maxHeight = h)) },
                    label = { Text(if (h == 2160) "4K" else "${h}p") }, modifier = Modifier.tvFocusIntoView().focusable())
            }
        }
        HorizontalDivider()
        Text("LANGUES", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = config.audioLanguage,
            onValueChange = { change(config.copy(audioLanguage = it)) },
            modifier = Modifier.fillMaxWidth().tvFocusIntoView(), singleLine = true,
            label = { Text("Langue audio préférée (ex. fr, en)") }
        )
        OutlinedTextField(
            value = config.subtitleLanguage,
            onValueChange = { change(config.copy(subtitleLanguage = it)) },
            modifier = Modifier.fillMaxWidth().tvFocusIntoView(), singleLine = true,
            label = { Text("Langue des sous-titres (ex. fr, en)") }
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Activer les sous-titres quand disponibles", modifier = Modifier.weight(1f))
            Switch(checked = config.subtitlesEnabled, onCheckedChange = { change(config.copy(subtitlesEnabled = it)) }, modifier = Modifier.tvFocusIntoView().focusable())
        }
        HorizontalDivider()
        Text("VITESSE DE LECTURE", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { rate ->
                FilterChip(selected = config.speed == rate, onClick = { change(config.copy(speed = rate)) },
                    label = { Text("${rate}x") }, modifier = Modifier.tvFocusIntoView().focusable())
            }
        }
        Text("Le décodage vidéo reste confié aux décodeurs Android/Media3 disponibles sur le téléviseur. Le lecteur ne force pas un faux mode logiciel ou matériel.", color = Color.LightGray, fontSize = 12.sp)
        Spacer(Modifier.height(18.dp))
    }
}
