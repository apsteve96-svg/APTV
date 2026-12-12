package com.aptv.app.player

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.LanczosResample
import androidx.media3.exoplayer.ExoPlayer
import com.aptv.app.settings.SettingsRepository
import com.aptv.app.settings.VideoEnhancementMode

/**
 * Optional GPU enhancement. The default STANDARD mode deliberately leaves
 * Media3's native video pipeline untouched, matching the original player.
 */
@OptIn(UnstableApi::class)
object VideoEnhancementEngine {
    private var activePlayer: ExoPlayer? = null
    private var effectsEnabled = false

    data class DeviceProfile(
        val supportsGpuEffects: Boolean,
        val memoryClassMb: Int,
        val cpuCores: Int,
        val openGlEsVersion: Int,
        val reason: String
    )

    fun detectDevice(context: Context): DeviceProfile {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryClass = activityManager.memoryClass
        val cpuCores = Runtime.getRuntime().availableProcessors()
        val glVersion = activityManager.deviceConfigurationInfo.reqGlEsVersion
        val lowRam = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            activityManager.isLowRamDevice
        } else {
            memoryClass < 192
        }
        val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            glVersion >= 0x20000 && memoryClass >= 192 && cpuCores >= 4 && !lowRam
        val reason = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.M -> "Version Android trop ancienne"
            glVersion < 0x20000 -> "OpenGL ES 2.0 requis"
            lowRam || memoryClass < 192 -> "Mémoire limitée : mode Standard conseillé"
            cpuCores < 4 -> "Processeur limité : mode Standard conseillé"
            else -> "GPU et ressources suffisants pour les filtres légers"
        }
        return DeviceProfile(supported, memoryClass, cpuCores, glVersion, reason)
    }

    fun attach(context: Context, player: ExoPlayer) {
        activePlayer = player
        effectsEnabled = false
        // Do not call setVideoEffects(emptyList()) here: even an empty effect
        // list initializes the frame-processing path on some Media3 versions.
        if (SettingsRepository.load(context).videoEnhancementMode == VideoEnhancementMode.ENHANCED) {
            apply(context, VideoEnhancementMode.ENHANCED)
        }
    }

    fun detach(player: ExoPlayer) {
        if (activePlayer === player) {
            activePlayer = null
            effectsEnabled = false
        }
    }

    fun apply(context: Context, mode: VideoEnhancementMode): Boolean {
        val player = activePlayer ?: return when (mode) {
            VideoEnhancementMode.STANDARD -> true
            VideoEnhancementMode.ENHANCED -> detectDevice(context).supportsGpuEffects
            VideoEnhancementMode.AI_EXPERIMENTAL -> false
        }
        if (mode == VideoEnhancementMode.AI_EXPERIMENTAL) return false

        if (mode == VideoEnhancementMode.STANDARD) {
            if (!effectsEnabled) return true
            val cleared = runCatching { player.setVideoEffects(emptyList()) }.isSuccess
            if (cleared) effectsEnabled = false
            return cleared
        }

        if (!detectDevice(context).supportsGpuEffects) return false

        val effects: List<Effect> = listOf(
            Brightness(0.015f),
            Contrast(0.10f),
            HslAdjustment.Builder().adjustSaturation(6f).build(),
            LanczosResample.scaleToFitWithFlexibleOrientation(1920, 1080)
        )
        val applied = runCatching { player.setVideoEffects(effects) }.isSuccess
        if (applied) effectsEnabled = true
        return applied
    }
}
