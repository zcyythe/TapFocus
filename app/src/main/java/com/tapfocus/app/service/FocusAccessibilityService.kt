package com.tapfocus.app.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import com.tapfocus.app.TapFocusApp
import com.tapfocus.app.data.FocusData
import com.tapfocus.app.data.Session
import com.tapfocus.app.data.expiryDelayMs
import com.tapfocus.app.util.appIdentity
import com.tapfocus.app.util.homePackages
import com.tapfocus.app.util.launchablePackages
import kotlinx.coroutines.CoroutineExceptionHandler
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
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, error ->
            Log.e(TAG, "Accessibility service task failed", error)
        },
    )
    private var data = FocusData()
    private var overlayHost: BlockOverlayHost? = null
    private var overlayPackage: String? = null
    private var expiryJob: Job? = null
    private var homeApps: Set<String> = emptySet()
    private var launchableApps: Set<String> = emptySet()
    private var foregroundPackage: String? = null
    private var packageReceiverRegistered = false

    private val app get() = application as TapFocusApp
    private val store get() = app.store

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshPackageLists()
        }
    }

    override fun onCreate() {
        super.onCreate()
        refreshPackageLists()
        registerPackageReceiver()
        scope.launch {
            store.data.collect { value ->
                data = value
                onDataChanged(value)
            }
        }
    }

    private fun refreshPackageLists() {
        homeApps = homePackages(this)
        launchableApps = launchablePackages(this)
    }

    private fun registerPackageReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        runCatching {
            ContextCompat.registerReceiver(this, packageReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            packageReceiverRegistered = true
        }.onFailure { Log.e(TAG, "Package receiver registration failed", it) }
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
        // A session can start while a blocked app is already in the foreground (for example a
        // physical tap over that app, or a simulated tap in Setup). Reconcile the overlay now.
        reconcileForeground(session, ownUiVisible = app.mainUiVisible)
    }

    private fun reconcileForeground(session: Session, ownUiVisible: Boolean) {
        val now = System.currentTimeMillis()
        val pkg = foregroundPackage
        when (
            overlayDirectiveFor(
                foregroundPackage = pkg,
                session = session,
                homePackages = homeApps,
                launchablePackages = launchableApps,
                now = now,
                ownPackage = packageName,
                ownUiVisible = ownUiVisible,
            )
        ) {
            OverlayDirective.Show -> {
                if (pkg != null && !(overlayPackage == pkg && overlayHost?.isShowing == true)) {
                    showOverlay(pkg, session)
                }
            }
            OverlayDirective.Hide -> hideOverlay()
            OverlayDirective.Keep -> Unit
        }
    }

    private fun scheduleExpiry(session: Session) {
        expiryJob?.cancel()
        if (session.endsAt <= 0L) {
            expiryJob = null
            return
        }
        expiryJob = scope.launch {
            // Re-check the wall clock after every delay: a delayed coroutine can resume late
            // after deep sleep or clock changes. Expiry itself is always decided by wall time.
            while (true) {
                val wait = expiryDelayMs(session.endsAt, System.currentTimeMillis())
                if (wait <= 0L) break
                delay(wait)
            }
            store.expireIfNeeded()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return

        foregroundPackage = pkg
        val now = System.currentTimeMillis()
        val session = data.session
        when (
            overlayDirectiveFor(
                foregroundPackage = pkg,
                session = session,
                homePackages = homeApps,
                launchablePackages = launchableApps,
                now = now,
                ownPackage = packageName,
                ownUiVisible = false,
            )
        ) {
            OverlayDirective.Hide -> {
                if (overlayHost != null) hideOverlay()
                if (session.active && !session.isActiveAt(now)) scope.launch { store.expireIfNeeded() }
            }
            OverlayDirective.Show -> {
                if (overlayPackage == pkg && overlayHost?.isShowing == true) return
                showOverlay(pkg, session)
            }
            OverlayDirective.Keep -> Unit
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
        if (packageReceiverRegistered) {
            runCatching { unregisterReceiver(packageReceiver) }
            packageReceiverRegistered = false
        }
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "TapFocus"
    }
}
