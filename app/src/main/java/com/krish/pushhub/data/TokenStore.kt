package com.krish.pushhub.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject

/** Keeps the GitHub tokens (one per account) encrypted on the device, backed by the Android Keystore. */
class TokenStore(private val context: Context) {

    private val prefs: SharedPreferences? = open()

    var accounts: List<Account> = load()
        private set

    var activeLogin: String? = prefs?.getString(KEY_ACTIVE, null)
        private set

    /** Token saved by the first version of the app (single account, no login name). */
    val legacyToken: String?
        get() = prefs?.getString(KEY_LEGACY, null)

    val active: Account?
        get() = accounts.firstOrNull { it.login == activeLogin } ?: accounts.firstOrNull()

    fun upsert(account: Account, makeActive: Boolean = true) {
        accounts = accounts.filter { it.login != account.login } + account
        if (makeActive) activeLogin = account.login
        save()
    }

    fun setActive(login: String) {
        activeLogin = login
        save()
    }

    fun remove(login: String) {
        accounts = accounts.filter { it.login != login }
        if (activeLogin == login) activeLogin = accounts.firstOrNull()?.login
        save()
    }

    fun clearLegacy() {
        prefs?.edit()?.remove(KEY_LEGACY)?.apply()
    }

    private fun load(): List<Account> {
        val raw = prefs?.getString(KEY_ACCOUNTS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Account(o.getString("login"), o.getString("token"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun save() {
        val p = prefs ?: return
        val arr = JSONArray()
        accounts.forEach { arr.put(JSONObject().put("login", it.login).put("token", it.token)) }
        p.edit().putString(KEY_ACCOUNTS, arr.toString()).apply {
            val a = activeLogin
            if (a == null) remove(KEY_ACTIVE) else putString(KEY_ACTIVE, a)
        }.apply()
    }

    private fun open(): SharedPreferences? {
        repeat(2) { attempt ->
            try {
                val key = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                return EncryptedSharedPreferences.create(
                    context,
                    FILE,
                    key,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
                )
            } catch (e: Exception) {
                // A corrupted keystore entry makes the file unreadable: wipe it once and retry.
                if (attempt == 0) context.deleteSharedPreferences(FILE)
            }
        }
        return null
    }

    private companion object {
        const val FILE = "pushhub_secure"
        const val KEY_LEGACY = "github_token"
        const val KEY_ACCOUNTS = "accounts"
        const val KEY_ACTIVE = "active_login"
    }
}
