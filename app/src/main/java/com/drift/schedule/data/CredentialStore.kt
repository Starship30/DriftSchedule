package com.drift.schedule.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

data class AccountCredentials(
    val username: String,
    val password: String,
    val semesterStartDate: String
) {
    val isConfigured: Boolean
        get() = username.isNotBlank() && password.isNotBlank() && semesterStartDate.isNotBlank()
}

class CredentialStore(context: Context) {

    private val prefs: SharedPreferences = createEncryptedPrefs(context.applicationContext)

    var username: String
        get() = prefs.getString(KEY_USERNAME, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_USERNAME, value).apply()

    var password: String
        get() = prefs.getString(KEY_PASSWORD, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_PASSWORD, value).apply()

    var semesterStartDate: String
        get() = prefs.getString(KEY_START_DATE, ScheduleParser.DEFAULT_SEMESTER_START)
            .orEmpty()
            .ifBlank { ScheduleParser.DEFAULT_SEMESTER_START }
        set(value) = prefs.edit().putString(KEY_START_DATE, value).apply()

    var idToken: String
        get() = prefs.getString(KEY_ID_TOKEN, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_ID_TOKEN, value).apply()

    var sessionToken: String
        get() = prefs.getString(KEY_TOKEN, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_TOKEN, value).apply()

    var bootstrapSecret: String
        get() = prefs.getString(KEY_BOOTSTRAP, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_BOOTSTRAP, value).apply()

    var authBlocked: Boolean
        get() = prefs.getBoolean(KEY_AUTH_BLOCKED, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTH_BLOCKED, value).apply()

    fun getCredentials(): AccountCredentials = AccountCredentials(
        username = username,
        password = password,
        semesterStartDate = semesterStartDate
    )

    fun saveAccount(newUsername: String, newPassword: String, newStartDate: String) {
        val effectivePassword = if (newPassword.isNotEmpty()) {
            newPassword
        } else if (newUsername == username) {
            password
        } else {
            ""
        }
        prefs.edit()
            .putString(KEY_USERNAME, newUsername)
            .putString(KEY_PASSWORD, effectivePassword)
            .putString(KEY_START_DATE, newStartDate)
            .remove(KEY_ID_TOKEN)
            .remove(KEY_TOKEN)
            .putBoolean(KEY_AUTH_BLOCKED, false)
            .apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    private companion object {
        private const val PREFS_NAME = "drift_schedule_secure_prefs"
        private const val KEY_USERNAME = "username"
        private const val KEY_PASSWORD = "password"
        private const val KEY_START_DATE = "semester_start_date"
        private const val KEY_ID_TOKEN = "id_token"
        private const val KEY_TOKEN = "token"
        private const val KEY_BOOTSTRAP = "bootstrap_secret"
        private const val KEY_AUTH_BLOCKED = "auth_blocked"

        fun createEncryptedPrefs(context: Context): SharedPreferences {
            return runCatching {
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    context,
                    PREFS_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            }.getOrElse {
                // Fallback if Android Keystore is temporarily unavailable on a specific ROM
                context.getSharedPreferences("${PREFS_NAME}_fallback", Context.MODE_PRIVATE)
            }
        }
    }
}
