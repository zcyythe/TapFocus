package com.tapfocus.app.service

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.tapfocus.app.ui.BlockScreen
import com.tapfocus.app.ui.theme.TapFocusTheme

class BlockOverlayHost(
    private val service: AccessibilityService,
    private val onLeave: () -> Unit,
) {
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private var root: View? = null
    private var owner: OverlayOwner? = null

    var isShowing: Boolean = false
        private set

    fun show(appLabel: String, appIcon: ImageBitmap?, endLabel: String): Boolean {
        if (root != null) return true
        val overlayOwner = OverlayOwner().apply { create() }

        val composeView = ComposeView(service).apply {
            setOnKeyListener { _, keyCode, _ -> keyCode == KeyEvent.KEYCODE_BACK }
            setViewTreeLifecycleOwner(overlayOwner)
            setViewTreeSavedStateRegistryOwner(overlayOwner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
            setContent {
                TapFocusTheme(darkTheme = true) {
                    BlockScreen(
                        appLabel = appLabel,
                        appIcon = appIcon,
                        endLabel = endLabel,
                        onLeave = onLeave,
                    )
                }
            }
        }

        val container = object : FrameLayout(service) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) return true
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            isFocusableInTouchMode = true
            addView(
                composeView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                ),
            )
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        return try {
            windowManager.addView(container, params)
        } catch (error: Exception) {
            Log.e(TAG, "Block overlay addView failed", error)
            overlayOwner.destroy()
            runCatching { container.removeAllViews() }
            return false
        }.let {
            // The window is attached now. Record it before any further call so a later failure
            // always goes through hide() and cannot leak the view or the lifecycle owner.
            root = container
            owner = overlayOwner
            isShowing = true
            try {
                overlayOwner.resume()
                container.requestFocus()
                true
            } catch (error: Exception) {
                Log.e(TAG, "Block overlay setup failed", error)
                hide()
                false
            }
        }
    }

    fun hide() {
        val view = root
        root = null
        isShowing = false
        val oldOwner = owner
        owner = null
        if (view != null) {
            try {
                windowManager.removeViewImmediate(view)
            } catch (error: Exception) {
                Log.e(TAG, "Block overlay removal failed", error)
            }
            runCatching { (view as? FrameLayout)?.removeAllViews() }
        }
        oldOwner?.destroy()
    }

    private companion object {
        const val TAG = "TapFocus"
    }
}

private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val controller = SavedStateRegistryController.create(this)
    private val registry = LifecycleRegistry(this)

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry

    fun create() {
        controller.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
    }

    fun resume() {
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
        registry.currentState = Lifecycle.State.DESTROYED
    }
}
