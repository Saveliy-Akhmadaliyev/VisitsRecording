package ru.plasmadynamics.visits.mobile.auth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.plasmadynamics.visits.mobile.db.AppDatabase
import ru.plasmadynamics.visits.mobile.net.LoginRequest
import ru.plasmadynamics.visits.mobile.net.VisitsApi
import ru.plasmadynamics.visits.mobile.sync.SyncPrefs
import java.io.File

/**
 * Вход/выход. Сотрудников создаёт только админ в админке (POST /api/admin/users),
 * здесь регистрации нет — инспектор лишь вводит логин/пароль.
 *
 * Локальная БД привязана к инспектору: при смене пользователя чистим Room и
 * неотправленные фото, чтобы данные не «подтекали» другому сотруднику.
 */
class AuthRepository(
    private val api: VisitsApi,
    private val authStore: AuthStore,
    private val db: AppDatabase,
    private val prefs: SyncPrefs,
    private val filesDir: File,
) {

    suspend fun login(login: String, password: String) {
        val response = api.login(LoginRequest(login.trim(), password))
        val previousUserId = authStore.userId

        // Другой инспектор (или первая сессия после сброса) — стираем чужую локальную копию.
        if (previousUserId != response.user.id) {
            wipeLocalData()
        }
        authStore.save(
            token = response.token,
            user = AuthUser(
                id = response.user.id,
                fullName = response.user.fullName,
                login = response.user.login,
                role = response.user.role,
            ),
        )
    }

    /** Явный выход: сначала гарантированно завершаем сессию, затем чистим данные. */
    suspend fun logout() {
        authStore.clear()
        try {
            wipeLocalData()
        } catch (e: Exception) {
            // Очистка данных не критична: при следующем входе другого пользователя
            // они перезапишутся (см. login). Главное — токен уже стёрт.
        }
    }

    /** Сессия истекла (401): стираем только токен, данные оставляем для повторного входа. */
    fun handleUnauthorized() {
        authStore.clearToken()
    }

    private suspend fun wipeLocalData() = withContext(Dispatchers.IO) {
        // clearAllTables() — блокирующий вызов Room: должен идти не на главном потоке.
        db.clearAllTables()
        prefs.lastSyncedAt = null
        File(filesDir, PENDING_PHOTOS_DIR).deleteRecursively()
    }

    private companion object {
        const val PENDING_PHOTOS_DIR = "pending_photos"
    }
}
