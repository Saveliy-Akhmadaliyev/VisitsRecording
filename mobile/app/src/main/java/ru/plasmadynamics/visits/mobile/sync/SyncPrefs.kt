package ru.plasmadynamics.visits.mobile.sync

import android.content.Context

/**
 * Настройки синхронизации. lastSyncedAt — serverTime из прошлого ответа
 * (часам телефона доверять нельзя, см. идеи/mobile_api.md).
 * Инспектор определяется JWT-токеном (см. auth/AuthStore), а не здесь.
 */
class SyncPrefs(context: Context) {

    private val sp = context.getSharedPreferences("visits_sync", Context.MODE_PRIVATE)

    var lastSyncedAt: String?
        get() = sp.getString(KEY_LAST_SYNC, null)
        set(value) = sp.edit().putString(KEY_LAST_SYNC, value).apply()

    private companion object {
        const val KEY_LAST_SYNC = "last_synced_at"
    }
}
