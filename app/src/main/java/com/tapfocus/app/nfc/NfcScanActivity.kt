package com.tapfocus.app.nfc

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.tapfocus.app.TapFocusApp
import com.tapfocus.app.data.SessionOrigin
import com.tapfocus.app.data.TagAction
import com.tapfocus.app.ui.BrandMark
import com.tapfocus.app.ui.theme.Forest
import com.tapfocus.app.ui.theme.Ink
import com.tapfocus.app.ui.theme.Muted
import com.tapfocus.app.ui.theme.Paper
import com.tapfocus.app.ui.theme.PrimaryContainer
import com.tapfocus.app.ui.theme.TapFocusTheme
import com.tapfocus.app.util.openNfcSettings
import com.tapfocus.app.util.readSystemAccess
import kotlinx.coroutines.launch
import java.util.Locale

class NfcScanActivity : ComponentActivity(), NfcAdapter.ReaderCallback {
    private val store by lazy { (application as TapFocusApp).store }
    private var configuring = false
    private var handled = false
    private var readerEnabled = false
    private var nfcAdapter: NfcAdapter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configuring = intent.getStringExtra(EXTRA_MODE) == MODE_CONFIGURE
        if (configuring) {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            )
            setContent {
                TapFocusTheme {
                    ConfigureTagScreen(onCancel = { finish() })
                }
            }
        } else {
            val uid = uidFromIntent(intent)
            if (uid != null) toggle(uid) else finish()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val uid = uidFromIntent(intent) ?: return
        if (configuring) configure(uid) else toggle(uid)
    }

    override fun onResume() {
        super.onResume()
        if (!configuring || handled) return
        val adapter = NfcAdapter.getDefaultAdapter(this)
        nfcAdapter = adapter
        if (adapter?.isEnabled == true) {
            val flags = NfcAdapter.FLAG_READER_NFC_A or
                NfcAdapter.FLAG_READER_NFC_B or
                NfcAdapter.FLAG_READER_NFC_F or
                NfcAdapter.FLAG_READER_NFC_V or
                NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK
            readerEnabled = runCatching {
                adapter.enableReaderMode(this, this, flags, null)
                true
            }.getOrDefault(false)
        }
    }

    override fun onPause() {
        disableReader()
        super.onPause()
    }

    override fun onTagDiscovered(tag: Tag) {
        val uid = uidFromBytes(tag.id)
        runOnUiThread {
            if (configuring) configure(uid) else toggle(uid)
        }
    }

    private fun disableReader() {
        if (!readerEnabled) return
        readerEnabled = false
        runCatching { nfcAdapter?.disableReaderMode(this) }
    }

    private fun configure(uid: String) {
        if (handled) return
        handled = true
        disableReader()
        lifecycleScope.launch {
            val saved = store.setTag(uid)
            val message = if (saved) {
                "Tag saved."
            } else {
                "End the current session before changing your tag."
            }
            Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun toggle(uid: String) {
        lifecycleScope.launch {
            val result = store.toggleByTag(uid, SessionOrigin.PHYSICAL)
            val message = when (result.action) {
                TagAction.Started -> "Physical NFC tag: focus session started."
                TagAction.Ended -> "Physical NFC tag: focus session ended."
                TagAction.NoTag -> "No tag saved yet. Open TapFocus to register this tag."
                TagAction.WrongTag -> "That is not your registered tag."
                TagAction.Ignored -> null
            }
            if (message != null) {
                Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
            }
            finish()
        }
    }

    @Composable
    private fun ConfigureTagScreen(onCancel: () -> Unit) {
        val context = LocalContext.current
        var access by remember { mutableStateOf(readSystemAccess(context)) }
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    access = readSystemAccess(context)
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        Column(
            Modifier
                .fillMaxSize()
                .background(Paper)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BrandMark()
                Spacer(Modifier.width(10.dp))
                Text("TapFocus", style = MaterialTheme.typography.titleMedium, color = Ink)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onCancel) {
                    Text("Cancel", color = Muted)
                }
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .size(128.dp)
                    .clip(CircleShape)
                    .background(PrimaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Nfc,
                    contentDescription = null,
                    tint = Forest,
                    modifier = Modifier.size(62.dp),
                )
            }
            Spacer(Modifier.height(28.dp))
            Text(
                "Hold your phone\nagainst the tag.",
                style = MaterialTheme.typography.displayMedium,
                color = Ink,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                when {
                    !access.nfcAvailable -> "This phone does not report an NFC reader."
                    !access.nfcEnabled -> "NFC is off. Turn it on, then come back to scan."
                    else -> "Keep the phone still near the sticker until you feel or hear a short confirmation."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = Muted,
                textAlign = TextAlign.Center,
            )
            if (access.nfcAvailable && !access.nfcEnabled) {
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = { openNfcSettings(context) },
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Ink, contentColor = Paper),
                ) {
                    Text("Open NFC settings")
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                "Registering a tag only stores its public ID on this phone. Nothing is written to the sticker.",
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
                textAlign = TextAlign.Center,
            )
        }
    }

    override fun onDestroy() {
        disableReader()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_MODE = "mode"
        private const val MODE_CONFIGURE = "configure"

        fun configureIntent(context: Context): Intent =
            Intent(context, NfcScanActivity::class.java).putExtra(EXTRA_MODE, MODE_CONFIGURE)

        private fun uidFromIntent(intent: Intent): String? {
            val id = intent.getByteArrayExtra(NfcAdapter.EXTRA_ID)
                ?: tagFromIntent(intent)?.id
            return id?.let(::uidFromBytes)
        }

        @Suppress("DEPRECATION")
        private fun tagFromIntent(intent: Intent): Tag? =
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)

        private fun uidFromBytes(bytes: ByteArray): String =
            bytes.joinToString(":") { String.format(Locale.US, "%02X", it) }
    }
}
