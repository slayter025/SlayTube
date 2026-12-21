package com.slaytercitytv.slaytube.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.util.L
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Konto CDA Premium. Logowanie idzie przez mobilne API CDA, tak samo jak w silniku,
 * a token ląduje w jego cache (cda-bearer), więc silnik nie musi znać prawdziwego hasła.
 * Hasło jest trzymane tylko w trybie "zapamiętaj", szyfrowane kluczem z Android Keystore.
 */
object CdaPremium {
    data class Account(val login: String, val remember: Boolean)

    /** sesja wygasła, a hasło nie jest zapamiętane (albo przestało pasować) */
    class SessionExpired : Exception(L.s(R.string.err_cda_session))

    class LoginFailed(val wrongPassword: Boolean) : Exception()

    private const val API = "https://api.cda.pl"
    // stałe aplikacji CDA, te same co w ekstraktorze silnika
    private const val CLIENT_AUTH = "Basic YzU3YzBlZDUtYTIzOC00MWQwLWI2NjQtNmZmMWMxY2Y2YzVlOklBTm95QlhRRVR6U09MV1hnV3MwMW0xT2VyNWJNZzV4clRNTXhpNGZJUGVGZ0lWUlo5UGVYTDhtUGZaR1U1U3Q"
    private const val HMAC_KEY = "s01m1Oer5IANoyBXQETzSOLWXgWs01m1Oer5bMg5xrTMMxRZ9Pi4fIPeFgIVRZ9PeXL8mPfXQETZGUAN5StRZ9P"
    private const val USER_AGENT = "pl.cda 1.0 (version 1.2.255 build 21541; Android 13; Samsung Galaxy M13)"
    private const val KEY_ALIAS = "slaytube_cda"
    /** silnik dostaje login, a hasło zastępuje token z cache */
    private const val PLACEHOLDER = "-"

    private lateinit var prefs: SharedPreferences
    private lateinit var tokenDir: File

    private val _account = MutableStateFlow<Account?>(null)
    val account: StateFlow<Account?> = _account.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("slaytube_cda", Context.MODE_PRIVATE)
        tokenDir = File(File(context.noBackupFilesDir, "yt-dlp-cache"), "cda-bearer")
        _account.value = prefs.getString("login", null)?.let { Account(it, prefs.getBoolean("remember", true)) }
    }

    fun handles(url: String?): Boolean {
        val host = url?.let { runCatching { URL(it).host }.getOrNull() }?.lowercase() ?: return false
        return host == "cda.pl" || host.endsWith(".cda.pl")
    }

    /** do kiedy ważna jest sesja (ms), 0 = brak */
    fun sessionValidUntil(): Long {
        val login = _account.value?.login ?: return 0
        return runCatching {
            val j = JSONObject(tokenFile(login).readText())
            (j.getJSONObject("data").getDouble("valid_until") * 1000).toLong()
        }.getOrDefault(0)
    }

    /** logowanie z okna ustawień */
    suspend fun login(login: String, password: String, remember: Boolean) = withContext(Dispatchers.IO) {
        val user = login.trim()
        requestToken(user, password)
        prefs.edit {
            putString("login", user)
            putBoolean("remember", remember)
            if (remember) putString("password", encrypt(password)) else remove("password")
        }
        _account.value = Account(user, remember)
    }

    fun logout() {
        _account.value?.login?.let { tokenFile(it).delete() }
        prefs.edit { clear() }
        _account.value = null
    }

    /**
     * Login i hasło dla silnika przy linkach z CDA, null bez konta.
     * Przy wygasłej sesji loguje ponownie zapamiętanym hasłem (sieć, więc tylko poza wątkiem UI).
     */
    fun engineCredentials(): Pair<String, String>? {
        val acc = _account.value ?: return null
        if (sessionValidUntil() > System.currentTimeMillis() + 5 * 60_000) return acc.login to PLACEHOLDER
        val saved = if (acc.remember) prefs.getString("password", null)?.let { runCatching { decrypt(it) }.getOrNull() } else null
        val password = saved ?: throw SessionExpired()
        try {
            requestToken(acc.login, password)
        } catch (e: LoginFailed) {
            if (e.wrongPassword) throw SessionExpired()
            throw e
        }
        return acc.login to PLACEHOLDER
    }

    // --- API ---

    private fun requestToken(login: String, password: String) {
        val query = "grant_type=password&login=" + URLEncoder.encode(login, "UTF-8") +
            "&password=" + URLEncoder.encode(passwordHash(password), "UTF-8")
        val conn = (URL("$API/oauth/token?$query").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.cda.public+json")
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Authorization", CLIENT_AUTH)
        }
        val body = try {
            conn.outputStream.use { }
            val code = conn.responseCode
            if (code == 400 || code == 401 || code == 403) throw LoginFailed(wrongPassword = true)
            if (code !in 200..299) throw LoginFailed(wrongPassword = false)
            conn.inputStream.bufferedReader().readText()
        } catch (e: LoginFailed) {
            throw e
        } catch (_: Exception) {
            throw LoginFailed(wrongPassword = false)
        } finally {
            conn.disconnect()
        }
        val json = runCatching { JSONObject(body) }.getOrNull() ?: throw LoginFailed(wrongPassword = false)
        val token = json.optString("access_token").takeIf { it.isNotBlank() } ?: throw LoginFailed(wrongPassword = true)
        val validUntil = System.currentTimeMillis() / 1000.0 + json.optLong("expires_in", 3600)
        // ten sam format co cache silnika
        val file = tokenFile(login)
        file.parentFile?.mkdirs()
        file.writeText(
            JSONObject()
                .put("yt-dlp_version", "2026.12.12")
                .put("data", JSONObject().put("token", token).put("valid_until", validUntil))
                .toString()
        )
    }

    /** hasło jak w aplikacji CDA: HMAC-SHA256 z hexa MD5, base64 url bez "=" */
    private fun passwordHash(password: String): String {
        val md5 = MessageDigest.getInstance("MD5").digest(password.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(HMAC_KEY.toByteArray(), "HmacSHA256")) }
        return Base64.encodeToString(mac.doFinal(md5.toByteArray()), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    /** nazwa pliku jak w cache silnika: urllib quote(safe='') z "%" zamienionym na "," */
    private fun tokenFile(login: String): File {
        val name = buildString {
            login.toByteArray().forEach { b ->
                val c = b.toInt() and 0xFF
                if (c.toChar().isLetterOrDigit() && c < 128 || c.toChar() in "_.-~") append(c.toChar())
                else append(",%02X".format(c))
            }
        }
        return File(tokenDir, "$name.json")
    }

    // --- szyfrowanie hasła ---

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(text: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val out = c.iv + c.doFinal(text.toByteArray())
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    private fun decrypt(data: String): String {
        val bytes = Base64.decode(data, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
        return String(c.doFinal(bytes, 12, bytes.size - 12))
    }
}
