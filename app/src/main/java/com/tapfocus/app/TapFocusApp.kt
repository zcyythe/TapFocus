package com.tapfocus.app

import android.app.Application
import android.util.Log
import com.tapfocus.app.data.FocusStore
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.UUID

class TapFocusApp : Application() {
    val store: FocusStore by lazy { FocusStore(this) }

    /** Per-process secret used to prove that configure-mode launches come from TapFocus itself. */
    val configureToken: String = UUID.randomUUID().toString()

    /** True while MainActivity is resumed; the Accessibility service must not cover our own UI. */
    @Volatile
    var mainUiVisible: Boolean = false

    private val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, error ->
            Log.e(TAG, "Background startup task failed", error)
        },
    )

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            store.expireIfNeeded()
            store.reconcileDeveloperMode()
        }
    }

    private companion object {
        const val TAG = "TapFocus"
    }
}
