package ru.plasmadynamics.visits.mobile.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** Профиль вошедшего пользователя (без токена — он хранится отдельно). */
data class AuthUser(
    val id: String,
    val fullName: String,
    val login: String,
    val role: String,
)

/**
 * Хранилище токена и профиля в EncryptedSharedPreferences (Android Keystore).
 * «Выйти» очищает всё; при 401 токен стирается отдельно (clearToken) — профиль
 * сохраняется, чтобы при повторном входе того же инспектора не потерять его
 * несинхронизированные данные.
 */
@Suppress("DEPRECATION") // EncryptedSharedPreferences помечен устаревшим, но это штатный Keystore-вариант.
class AuthStore(context: Context) {

    private val prefs: SharedPreferences = run {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    val token: String? get() = prefs.getString(KEY_TOKEN, null)
    val userId: String? get() = prefs.getString(KEY_USER_ID, null)
    val fullName: String? get() = prefs.getString(KEY_FULL_NAME, null)
    val login: String? get() = prefs.getString(KEY_LOGIN, null)
    val role: String? get() = prefs.getString(KEY_ROLE, null)

    val isLoggedIn: Boolean get() = token != null

    fun save(token: String, user: AuthUser) {
        prefs.edit()
            .putString(KEY_TOKEN, token)
            .putString(KEY_USER_ID, user.id)
            .putString(KEY_FULL_NAME, user.fullName)
            .putString(KEY_LOGIN, user.login)
            .putString(KEY_ROLE, user.role)
            .apply()
    }

    /** Стереть только токен (сессия истекла) — профиль остаётся для сравнения. */
    fun clearToken() {
        prefs.edit().remove(KEY_TOKEN).apply()
    }

    /** Полный сброс (явный выход). */
    fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val PREFS_NAME = "visits_auth"
        const val KEY_TOKEN = "token"
        const val KEY_USER_ID = "user_id"
        const val KEY_FULL_NAME = "full_name"
        const val KEY_LOGIN = "login"
        const val KEY_ROLE = "role"
    }
}
