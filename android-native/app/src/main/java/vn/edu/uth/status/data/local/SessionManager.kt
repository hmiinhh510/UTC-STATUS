package vn.edu.uth.status.data.local

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import vn.edu.uth.status.data.model.UserDto

class SessionManager(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("uth_status_native_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()

    companion object {
        private const val KEY_TOKEN = "auth_token"
        private const val KEY_USER = "user_json"
        private const val KEY_DARK_MODE = "dark_mode"
        private const val KEY_REMEMBER_CREDS = "remember_credentials"
        private const val KEY_SAVED_ACCOUNT = "saved_account"
        private const val KEY_SAVED_PASSWORD = "saved_password"
    }

    fun getToken(): String? = prefs.getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun saveSession(token: String, user: UserDto) {
        prefs.edit()
            .putString(KEY_TOKEN, token)
            .putString(KEY_USER, gson.toJson(user))
            .apply()
    }

    fun getUser(): UserDto? {
        val raw = prefs.getString(KEY_USER, null) ?: return null
        return try {
            gson.fromJson(raw, UserDto::class.java)
        } catch (_: Exception) {
            null
        }
    }

    fun clearSession() {
        prefs.edit()
            .remove(KEY_TOKEN)
            .remove(KEY_USER)
            .apply()
    }

    fun isDarkMode(): Boolean = prefs.getBoolean(KEY_DARK_MODE, false)

    fun setDarkMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_MODE, enabled).apply()
    }

    fun isRememberCredentialsEnabled(): Boolean = prefs.getBoolean(KEY_REMEMBER_CREDS, false)

    fun getSavedAccount(): String = prefs.getString(KEY_SAVED_ACCOUNT, "") ?: ""

    fun getSavedPassword(): String = prefs.getString(KEY_SAVED_PASSWORD, "") ?: ""

    fun saveRememberedCredentials(account: String, password: String) {
        prefs.edit()
            .putBoolean(KEY_REMEMBER_CREDS, true)
            .putString(KEY_SAVED_ACCOUNT, account)
            .putString(KEY_SAVED_PASSWORD, password)
            .commit()
    }

    fun clearRememberedCredentials() {
        prefs.edit()
            .putBoolean(KEY_REMEMBER_CREDS, false)
            .remove(KEY_SAVED_ACCOUNT)
            .remove(KEY_SAVED_PASSWORD)
            .commit()
    }
}
