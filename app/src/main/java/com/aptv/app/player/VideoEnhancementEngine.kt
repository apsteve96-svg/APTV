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
 * Hardware-accelerated, real-time video effects for the active Media3 player.
 *
 * The enhanced preset intentionally uses light color transforms and a Lanczos
 * resampling stage. It is not a neural upscaler and does not claim to denoise
 * or reconstruct details that are absent from the source.
 */
@OptIn(UnstableApi::class)
object VideoEnhancementEngine {

    private var activePlayer: ExoPlayer? = null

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
            glVersion >= 0x20000 &&
            memoryClass >= 192 &&
            cpuCores >= 4 &&
            !lowRam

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
        // Initialize the Media3 effect pipeline before the first prepare().
        runCatching { player.setVideoEffects(emptyList()) }
        apply(context, SettingsRepository.load(context).videoEnhancementMode)
    }

    fun detach(player: ExoPlayer) {
        if (activePlayer === player) activePlayer = null
    }

    fun apply(context: Context, mode: VideoEnhancementMode): Boolean {
        val player = activePlayer ?: return when (mode) {
            VideoEnhancementMode.STANDARD -> true
            VideoEnhancementMode.ENHANCED -> detectDevice(context).supportsGpuEffects
            VideoEnhancementMode.AI_EXPERIMENTAL -> false
        }
        if (mode == VideoEnhancementMode.AI_EXPERIMENTAL) return false

        if (mode == VideoEnhancementMode.ENHANCED && !detectDevice(context).supportsGpuEffects) {
            runCatching { player.setVideoEffects(emptyList()) }
            return false
        }

        val effects: List<Effect> = when (mode) {
            VideoEnhancementMode.STANDARD -> emptyList()
            VideoEnhancementMode.ENHANCED -> listOf(
                Brightness(0.015f),
                Contrast(0.10f),
                HslAdjustment.Builder().adjustSaturation(6f).build(),
                LanczosResample.scaleToFitWithFlexibleOrientation(1920, 1080)
            )
            VideoEnhancementMode.AI_EXPERIMENTAL -> emptyList()
        }

        val applied = runCatching { player.setVideoEffects(effects) }.isSuccess
        if (!applied) runCatching { player.setVideoEffects(emptyList()) }
        return applied
    }
}
