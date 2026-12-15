package com.tapfocus.app.service

import android.accessibilityservice.AccessibilityService
import android.text.format.DateFormat
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.tapfocus.app.TapFocusApp
import com.tapfocus.app.data.FocusData
import com.tapfocus.app.data.Session
import com.tapfocus.app.util.appIdentity
import com.tapfocus.app.util.homePackages
import com.tapfocus.app.util.launchablePackages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.util.Date

class FocusAccessibilityService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var data = FocusData()
    private var overlayHost: BlockOverlayHost? = null
    private var overlayPackage: String? = null
    private var expiryJob: Job? = null
    private var homeApps: Set<String> = emptySet()
    private var launchableApps: Set<String> = emptySet()

    private val store get() = (application as TapFocusApp).store

    override fun onCreate() {
        super.onCreate()
        homeApps = homePackages(this)
        launchableApps = launchablePackages(this)
        scope.launch {
            store.data.collect { value ->
                data = value
                onDataChanged(value)
            }
        }
    }

    private fun onDataChanged(value: FocusData) {
        val now = System.currentTimeMillis()
        val session = value.session
        if (!session.isActiveAt(now)) {
            hideOverlay()
            expiryJob?.cancel()
            expiryJob = null
            if (session.active) {
                scope.launch { store.expireIfNeeded() }
            }
            return
        }
        scheduleExpiry(session)
    }

    private fun scheduleExpiry(session: Session) {
        expiryJob?.cancel()
        if (session.endsAt <= 0L) {
            expiryJob = null
            return
        }
        expiryJob = scope.launch {
            val wait = session.endsAt - System.currentTimeMillis()
            if (wait > 0L) delay(wait)
            store.expireIfNeeded()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return

        val now = System.currentTimeMillis()
        val session = data.session
        if (!session.isActiveAt(now)) {
            if (overlayHost != null) hideOverlay()
            if (session.active) scope.launch { store.expireIfNeeded() }
            return
        }
        if (pkg in homeApps) {
            hideOverlay()
            return
        }
        if (pkg in session.blockedPackages) {
            if (overlayPackage == pkg && overlayHost?.isShowing == true) return
            showOverlay(pkg, session)
        } else if (pkg in launchableApps) {
            // Ignore keyboards, system dialogs and system UI so they cannot dismiss the pause screen.
            hideOverlay()
        }
    }

    private fun showOverlay(packageName: String, session: Session) {
        hideOverlay()
        val (label, icon) = appIdentity(this, packageName)
        val endLabel = if (session.endsAt > 0L) {
            "Ends at " + DateFormat.getTimeFormat(this).format(Date(session.endsAt))
        } else {
            "Ends when you tap your tag"
        }
        val host = BlockOverlayHost(this) {
            hideOverlay()
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
        if (host.show(label, icon, endLabel)) {
            overlayHost = host
            overlayPackage = packageName
        } else {
            Log.e(TAG, "Block overlay failed to show for $packageName")
        }
    }

    private fun hideOverlay() {
        overlayHost?.hide()
        overlayHost = null
        overlayPackage = null
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        hideOverlay()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        hideOverlay()
        expiryJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "TapFocus"
    }
}
