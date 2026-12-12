package com.aptv.app.player

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Sends saved APTV crash/player diagnostics to a GitHub Issue.
 * A fine-grained GitHub token with Issues: Read and write is entered once
 * by the owner and encrypted with a key held in Android Keystore.
 */
object GitHubDiagnosticsReporter {
    private const val PREFS = "aptv_github_diagnostics"
    private const val TOKEN = "encrypted_token"
    private const val SENT_CRASH = "sent_crash_hash"
    private const val SENT_ERROR = "sent_error_hash"
    private const val KEY_ALIAS = "aptv_github_diagnostics_key"
    private const val REPOSITORY = "apsteve96-svg/APTV"

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    fun saveToken(context: Context, token: String): Boolean {
        if (token.isBlank()) return false
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val encrypted = cipher.doFinal(token.trim().toByteArray(Charsets.UTF_8))
            val packed = cipher.iv + encrypted
            val encoded = Base64.encodeToString(packed, Base64.NO_WRAP)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(TOKEN, encoded).apply()
            uploadPending(context)
            true
        }.getOrDefault(false)
    }

    private fun readToken(context: Context): String? = runCatching {
        val encoded = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(TOKEN, null) ?: return null
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        require(packed.size > 12)
        val iv = packed.copyOfRange(0, 12)
        val ciphertext = packed.copyOfRange(12, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.getOrNull()

    fun uploadPending(context: Context) {
        val app = context.applicationContext
        Thread {
            val token = readToken(app) ?: return@Thread
            val diagnostics = app.getSharedPreferences("aptv_crash_diagnostics", Context.MODE_PRIVATE)
            val uploadPrefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val reports = listOf(
                Triple("plantage-fatal", "last_crash", SENT_CRASH),
                Triple("erreur-lecteur", "last_error", SENT_ERROR)
            )
            for ((kind, key, sentKey) in reports) {
                val report = diagnostics.getString(key, null)?.takeIf { it.isNotBlank() } ?: continue
                val hash = MessageDigest.getInstance("SHA-256")
                    .digest(report.toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) }
                if (uploadPrefs.getString(sentKey, null) == hash) continue
                val title = "APTV diagnostic — $kind — ${android.os.Build.MODEL}"
                val body = buildString {
                    appendLine("Rapport automatique APTV")
                    appendLine()
                    appendLine("- Type : $kind")
                    appendLine("- Appareil : ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
                    appendLine("- Android : ${android.os.Build.VERSION.RELEASE}")
                    appendLine("- Version APTV : ${app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "?"}")
                    appendLine("- Identifiant diagnostic : ${hash.take(16)}")
                    appendLine()
                    appendLine("```text")
                    appendLine(report.take(14000))
                    appendLine("```")
                }
                if (createIssue(token, title, body)) {
                    uploadPrefs.edit().putString(sentKey, hash).apply()
                }
            }
        }.start()
    }

    private fun redactSensitiveData(value: String): String {
        var safe = value
        safe = Regex("(?i)(https?://[^\\s?\\\"']+)\\?[^\\s\\\"']+")
            .replace(safe) { "${it.groupValues[1]}?[parametres masques]" }
        safe = Regex("(?i)(authorization|bearer|access[_-]?token|refresh[_-]?token|api[_-]?key|password|secret)(\\s*[:=]\\s*)[^\\s,;]+")
            .replace(safe) { "${it.groupValues[1]}${it.groupValues[2]}[masque]" }
        return safe
    }

    private fun createIssue(token: String, title: String, body: String): Boolean = runCatching {
        val connection = (URL("https://api.github.com/repos/$REPOSITORY/issues").openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 12000
            connection.readTimeout = 12000
            connection.doOutput = true
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            val json = JSONObject().put("title", title).put("body", redactSensitiveData(body))
            OutputStreamWriter(connection.outputStream, "UTF-8").use { it.write(json.toString()) }
            connection.responseCode in 200..299
        } finally {
            connection.disconnect()
        }
    }.getOrDefault(false)
}
