package com.tapfocus.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tapfocus.app.TapFocusApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        val app = context.applicationContext as TapFocusApp
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                app.store.expireIfNeeded()
            } finally {
                pending.finish()
            }
        }
    }
}
