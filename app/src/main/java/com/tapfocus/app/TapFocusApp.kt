package com.tapfocus.app

import android.app.Application
import com.tapfocus.app.data.FocusStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TapFocusApp : Application() {
    val store: FocusStore by lazy { FocusStore(this) }
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        appScope.launch { store.expireIfNeeded() }
    }
}
