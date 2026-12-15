package com.tapfocus.app.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

private val Context.dataStore by preferencesDataStore(name = "tapfocus")

data class FocusData(
    val blockedPackages: Set<String> = emptySet(),
    val tagUid: String? = null,
    val durationMinutes: Int = DEFAULT_DURATION_MINUTES,
    val session: Session = Session(),
    val sessionOrigin: SessionOrigin = SessionOrigin.NONE,
    val developerMode: Boolean = false,
    val lastScanAt: Long = 0L,
    val onboarded: Boolean = false,
)

class FocusStore(context: Context) {
    private val appContext = context.applicationContext
    private val mutex = Mutex()

    val data: Flow<FocusData> = appContext.dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs ->
            FocusData(
                blockedPackages = prefs[Keys.BLOCKED] ?: emptySet(),
                tagUid = prefs[Keys.TAG],
                durationMinutes = prefs[Keys.DURATION] ?: DEFAULT_DURATION_MINUTES,
                session = Session(
                    active = prefs[Keys.SESSION_ACTIVE] == true,
                    tagUid = prefs[Keys.TAG],
                    blockedPackages = prefs[Keys.SESSION_BLOCKED] ?: emptySet(),
                    startedAt = prefs[Keys.SESSION_STARTED] ?: 0L,
                    endsAt = prefs[Keys.SESSION_ENDS] ?: 0L,
                ),
                sessionOrigin = SessionOrigin.entries.firstOrNull { it.name == prefs[Keys.SESSION_SOURCE] }
                    ?: SessionOrigin.NONE,
                developerMode = prefs[Keys.DEVELOPER_MODE] == true,
                lastScanAt = prefs[Keys.LAST_SCAN] ?: 0L,
                onboarded = prefs[Keys.ONBOARDED] == true,
            )
        }

    suspend fun completeOnboarding() {
        appContext.dataStore.edit { it[Keys.ONBOARDED] = true }
    }

    suspend fun setDuration(minutes: Int) {
        appContext.dataStore.edit { it[Keys.DURATION] = minutes }
    }

    suspend fun setDeveloperMode(enabled: Boolean) {
        appContext.dataStore.edit { it[Keys.DEVELOPER_MODE] = enabled }
    }

    suspend fun setBlocked(packageName: String, blocked: Boolean) {
        appContext.dataStore.edit { prefs ->
            val current = prefs[Keys.BLOCKED] ?: emptySet()
            prefs[Keys.BLOCKED] = if (blocked) current + packageName else current - packageName
        }
    }

    suspend fun setTag(rawUid: String): Boolean = mutex.withLock {
        var saved = false
        appContext.dataStore.edit { prefs ->
            val now = System.currentTimeMillis()
            if (!isActive(prefs, now)) {
                if (prefs[Keys.SESSION_ACTIVE] == true) clearSession(prefs)
                prefs[Keys.TAG] = normalizeUid(rawUid)
                prefs[Keys.LAST_SCAN] = 0L
                saved = true
            }
        }
        saved
    }

    suspend fun toggleByTag(
        rawUid: String,
        origin: SessionOrigin = SessionOrigin.PHYSICAL,
    ): ToggleResult = mutex.withLock {
        var result: ToggleResult? = null
        appContext.dataStore.edit { prefs ->
            val now = System.currentTimeMillis()
            val configured = prefs[Keys.TAG]
            val current = Session(
                active = prefs[Keys.SESSION_ACTIVE] == true,
                tagUid = configured,
                blockedPackages = prefs[Keys.BLOCKED] ?: emptySet(),
                startedAt = prefs[Keys.SESSION_STARTED] ?: 0L,
                endsAt = prefs[Keys.SESSION_ENDS] ?: 0L,
            )
            val outcome = toggleSession(
                current = current,
                configuredTag = configured,
                scannedTag = rawUid,
                now = now,
                durationMinutes = prefs[Keys.DURATION] ?: DEFAULT_DURATION_MINUTES,
                lastScanAt = prefs[Keys.LAST_SCAN] ?: 0L,
            )
            result = outcome
            val hadActiveFlag = prefs[Keys.SESSION_ACTIVE] == true
            when (outcome.action) {
                TagAction.Started -> {
                    prefs[Keys.SESSION_ACTIVE] = true
                    prefs[Keys.SESSION_STARTED] = outcome.session.startedAt
                    prefs[Keys.SESSION_ENDS] = outcome.session.endsAt
                    prefs[Keys.SESSION_BLOCKED] = outcome.session.blockedPackages
                    prefs[Keys.SESSION_SOURCE] = origin.name
                    prefs[Keys.LAST_SCAN] = outcome.lastScanAt
                }
                TagAction.Ended -> {
                    clearSession(prefs)
                    prefs[Keys.LAST_SCAN] = outcome.lastScanAt
                }
                TagAction.Ignored -> Unit
                TagAction.NoTag, TagAction.WrongTag -> {
                    if (hadActiveFlag && !current.isActiveAt(now)) clearSession(prefs)
                }
            }
        }
        result ?: ToggleResult(TagAction.Ignored, Session(), 0L)
    }

    suspend fun endSession() {
        mutex.withLock {
            appContext.dataStore.edit { clearSession(it) }
        }
    }

    suspend fun expireIfNeeded() {
        mutex.withLock {
            appContext.dataStore.edit { prefs ->
                val endsAt = prefs[Keys.SESSION_ENDS] ?: 0L
                if (prefs[Keys.SESSION_ACTIVE] == true && endsAt > 0L && System.currentTimeMillis() >= endsAt) {
                    clearSession(prefs)
                }
            }
        }
    }

    private fun isActive(prefs: Preferences, now: Long): Boolean {
        if (prefs[Keys.SESSION_ACTIVE] != true) return false
        val endsAt = prefs[Keys.SESSION_ENDS] ?: 0L
        return endsAt == 0L || now < endsAt
    }

    private fun clearSession(prefs: MutablePreferences) {
        prefs[Keys.SESSION_ACTIVE] = false
        prefs[Keys.SESSION_STARTED] = 0L
        prefs[Keys.SESSION_ENDS] = 0L
        prefs.remove(Keys.SESSION_BLOCKED)
        prefs.remove(Keys.SESSION_SOURCE)
    }

    private object Keys {
        val BLOCKED = stringSetPreferencesKey("blocked_packages")
        val SESSION_BLOCKED = stringSetPreferencesKey("session_blocked_packages")
        val TAG = stringPreferencesKey("tag_uid")
        val DURATION = intPreferencesKey("duration_minutes")
        val SESSION_ACTIVE = booleanPreferencesKey("session_active")
        val SESSION_STARTED = longPreferencesKey("session_started_at")
        val SESSION_ENDS = longPreferencesKey("session_ends_at")
        val LAST_SCAN = longPreferencesKey("last_scan_at")
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val SESSION_SOURCE = stringPreferencesKey("session_origin")
        val DEVELOPER_MODE = booleanPreferencesKey("developer_mode")
    }
}
