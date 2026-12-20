package com.tapfocus.app.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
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
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.dataStore by preferencesDataStore(
    name = "tapfocus",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

enum class ThemeMode {
    SYSTEM, LIGHT, DARK;

    companion object {
        fun fromKey(value: String?): ThemeMode = entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

data class FocusData(
    val blockedPackages: Set<String> = emptySet(),
    val tagUid: String? = null,
    val durationMinutes: Int = DEFAULT_DURATION_MINUTES,
    val session: Session = Session(),
    val sessionOrigin: SessionOrigin = SessionOrigin.NONE,
    val developerMode: Boolean = false,
    val lastScanAt: Long = 0L,
    val onboarded: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
)

private sealed class StoreRead {
    data class Ok(val prefs: Preferences) : StoreRead()
    data class Failed(val error: Throwable) : StoreRead()
}

class FocusStore(context: Context) {
    private val appContext = context.applicationContext
    private val mutex = Mutex()

    /**
     * Emits the stored data. A read failure is logged, emits safe defaults so the UI and the
     * Accessibility service do not keep stale state, then the read is retried. The collector
     * never gets a cancelled flow from a transient storage error.
     */
    val data: Flow<FocusData> = flow {
        while (currentCoroutineContext().isActive) {
            var failed = false
            appContext.dataStore.data
                .map<Preferences, StoreRead> { StoreRead.Ok(it) }
                .catch { error -> emit(StoreRead.Failed(error)) }
                .collect { read ->
                    when (read) {
                        is StoreRead.Ok -> emit(read.prefs.toFocusData())
                        is StoreRead.Failed -> {
                            Log.e(TAG, "DataStore read failed; using defaults and retrying", read.error)
                            failed = true
                        }
                    }
                }
            if (!failed) return@flow
            emit(FocusData())
            delay(READ_RETRY_MS)
        }
    }

    suspend fun completeOnboarding() {
        appContext.dataStore.edit { it[Keys.ONBOARDED] = true }
    }

    suspend fun setDuration(minutes: Int) {
        appContext.dataStore.edit { it[Keys.DURATION] = minutes }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        appContext.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    /** Turning Developer/Test Mode off also removes a simulated test tag and ends a simulated session. */
    suspend fun setDeveloperMode(enabled: Boolean) = mutex.withLock {
        appContext.dataStore.edit { prefs ->
            prefs[Keys.DEVELOPER_MODE] = enabled
            applyDeveloperModeReconcile(prefs, enabled)
        }
    }

    /** Startup cleanup for data written by older builds (simulated tag left with Developer Mode off). */
    suspend fun reconcileDeveloperMode() = mutex.withLock {
        appContext.dataStore.edit { prefs ->
            applyDeveloperModeReconcile(prefs, prefs[Keys.DEVELOPER_MODE] == true)
        }
    }

    suspend fun setBlocked(packageName: String, blocked: Boolean) {
        appContext.dataStore.edit { prefs ->
            val current = prefs[Keys.BLOCKED] ?: emptySet()
            prefs[Keys.BLOCKED] = if (blocked) current + packageName else current - packageName
        }
    }

    suspend fun setTag(rawUid: String): SetTagResult = mutex.withLock {
        if (!isValidTagUid(rawUid)) return@withLock SetTagResult.InvalidUid
        var result = SetTagResult.SessionActive
        appContext.dataStore.edit { prefs ->
            val now = System.currentTimeMillis()
            if (!isActive(prefs, now)) {
                if (prefs[Keys.SESSION_ACTIVE] == true) clearSession(prefs)
                prefs[Keys.TAG] = normalizeUid(rawUid)
                prefs[Keys.LAST_SCAN] = 0L
                result = SetTagResult.Saved
            }
        }
        result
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

    /** Manual end from the Focus screen: clears the session and resets the scan debounce. */
    suspend fun endSession() {
        mutex.withLock {
            appContext.dataStore.edit { prefs ->
                clearSession(prefs)
                prefs[Keys.LAST_SCAN] = 0L
            }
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

    private fun applyDeveloperModeReconcile(prefs: MutablePreferences, developerMode: Boolean) {
        val session = Session(
            active = prefs[Keys.SESSION_ACTIVE] == true,
            tagUid = prefs[Keys.TAG],
            blockedPackages = prefs[Keys.SESSION_BLOCKED] ?: emptySet(),
            startedAt = prefs[Keys.SESSION_STARTED] ?: 0L,
            endsAt = prefs[Keys.SESSION_ENDS] ?: 0L,
        )
        val origin = SessionOrigin.entries.firstOrNull { it.name == prefs[Keys.SESSION_SOURCE] }
            ?: SessionOrigin.NONE
        val plan = reconcileDeveloperMode(
            developerMode = developerMode,
            tagUid = prefs[Keys.TAG],
            session = session,
            origin = origin,
            now = System.currentTimeMillis(),
        )
        if (plan.clearSession) clearSession(prefs)
        if (plan.clearTag) {
            prefs.remove(Keys.TAG)
            prefs[Keys.LAST_SCAN] = 0L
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

    private fun Preferences.toFocusData(): FocusData = FocusData(
        blockedPackages = this[Keys.BLOCKED] ?: emptySet(),
        tagUid = this[Keys.TAG],
        durationMinutes = this[Keys.DURATION] ?: DEFAULT_DURATION_MINUTES,
        session = Session(
            active = this[Keys.SESSION_ACTIVE] == true,
            tagUid = this[Keys.TAG],
            blockedPackages = this[Keys.SESSION_BLOCKED] ?: emptySet(),
            startedAt = this[Keys.SESSION_STARTED] ?: 0L,
            endsAt = this[Keys.SESSION_ENDS] ?: 0L,
        ),
        sessionOrigin = SessionOrigin.entries.firstOrNull { it.name == this[Keys.SESSION_SOURCE] }
            ?: SessionOrigin.NONE,
        developerMode = this[Keys.DEVELOPER_MODE] == true,
        lastScanAt = this[Keys.LAST_SCAN] ?: 0L,
        onboarded = this[Keys.ONBOARDED] == true,
        themeMode = ThemeMode.fromKey(this[Keys.THEME_MODE]),
    )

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
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    private companion object {
        const val TAG = "TapFocus"
        const val READ_RETRY_MS = 2_000L
    }
}
