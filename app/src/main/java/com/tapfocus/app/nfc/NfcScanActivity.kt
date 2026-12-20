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
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.tapfocus.app.TapFocusApp
import com.tapfocus.app.data.SessionOrigin
import com.tapfocus.app.data.SetTagResult
import com.tapfocus.app.data.TagAction
import com.tapfocus.app.data.ThemeMode
import com.tapfocus.app.data.formatTagUid
import com.tapfocus.app.ui.BrandMark
import com.tapfocus.app.ui.HeadingPart
import com.tapfocus.app.ui.IndexLabel
import com.tapfocus.app.ui.MetaLine
import com.tapfocus.app.ui.PosterButton
import com.tapfocus.app.ui.PosterHeading
import com.tapfocus.app.ui.theme.ApplySystemBars
import com.tapfocus.app.ui.theme.Forest
import com.tapfocus.app.ui.theme.Ink
import com.tapfocus.app.ui.theme.Muted
import com.tapfocus.app.ui.theme.Outline
import com.tapfocus.app.ui.theme.Paper
import com.tapfocus.app.ui.theme.PrimaryContainer
import com.tapfocus.app.ui.theme.TapFocusTheme
import com.tapfocus.app.ui.theme.resolveDarkTheme
import com.tapfocus.app.util.openNfcSettings
import com.tapfocus.app.util.readSystemAccess
import kotlinx.coroutines.launch

class NfcScanActivity : ComponentActivity(), NfcAdapter.ReaderCallback {
    private val store by lazy { (application as TapFocusApp).store }
    private var configuring = false
    private var handled = false
    private var readerEnabled = false
    private var nfcAdapter: NfcAdapter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as TapFocusApp
        // Configure mode is internal UI only. The per-process token stops other apps from
        // opening the scan screen (or replaying a configure intent) from outside TapFocus.
        configuring = intent.getStringExtra(EXTRA_MODE) == MODE_CONFIGURE &&
            intent.getStringExtra(EXTRA_TOKEN) == app.configureToken
        if (configuring) {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            )
            setContent {
                val data by store.data.collectAsStateWithLifecycle(initialValue = null)
                val dark = resolveDarkTheme(data?.themeMode ?: ThemeMode.SYSTEM, isSystemInDarkTheme())
                TapFocusTheme(darkTheme = dark) {
                    ApplySystemBars(dark)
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
        val uid = formatTagUid(tag.id) ?: return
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
            val message = when (store.setTag(uid)) {
                SetTagResult.Saved -> "Tag saved."
                SetTagResult.SessionActive -> "End the current session before changing your tag."
                SetTagResult.InvalidUid -> "This tag has no readable ID."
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
                .padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BrandMark(size = 34.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "TAPFOCUS / TAG",
                        style = MaterialTheme.typography.labelMedium,
                        color = Ink,
                    )
                    MetaLine("REGISTER AN NFC TAG")
                }
                TextButton(
                    onClick = onCancel,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
                ) {
                    Text(
                        "CANCEL",
                        style = MaterialTheme.typography.labelLarge,
                        color = Muted,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            IndexLabel("01", "SCAN TAG")
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier
                    .size(126.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(PrimaryContainer)
                    .border(1.dp, Forest.copy(alpha = 0.45f), RoundedCornerShape(2.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Nfc,
                    contentDescription = null,
                    tint = Forest,
                    modifier = Modifier.size(60.dp),
                )
            }
            Spacer(Modifier.height(26.dp))
            PosterHeading(
                parts = listOf(
                    HeadingPart("HOLD YOUR PHONE\n"),
                    HeadingPart("near", accent = true),
                    HeadingPart(" THE TAG."),
                ),
                style = MaterialTheme.typography.displayMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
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
                PosterButton(
                    text = "Open NFC settings",
                    onClick = { openNfcSettings(context) },
                    height = 50.dp,
                )
            }
            Spacer(Modifier.weight(1f))
            Spacer(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Outline),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                "REGISTERING A TAG ONLY STORES ITS PUBLIC ID ON THIS PHONE. NOTHING IS WRITTEN TO THE STICKER.",
                style = MaterialTheme.typography.labelSmall,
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
        private const val EXTRA_TOKEN = "token"

        fun configureIntent(context: Context): Intent {
            val app = context.applicationContext as TapFocusApp
            return Intent(context, NfcScanActivity::class.java)
                .putExtra(EXTRA_MODE, MODE_CONFIGURE)
                .putExtra(EXTRA_TOKEN, app.configureToken)
        }

        /**
         * Only accepts a system NFC dispatch: action TECH_DISCOVERED, a real EXTRA_TAG, and (when
         * EXTRA_ID is also present) an EXTRA_ID that matches the tag's own ID. A plain forged
         * EXTRA_ID byte array without a matching tag is rejected. Android has no public API that
         * proves the intent came from the NFC service, so a crafted Parcelable Tag cannot be
         * fully excluded; see KNOWN_ISSUES.md.
         */
        private fun uidFromIntent(intent: Intent): String? {
            if (intent.action != NfcAdapter.ACTION_TECH_DISCOVERED) return null
            val tag = tagFromIntent(intent) ?: return null
            val id = tag.id ?: return null
            val extraId = intent.getByteArrayExtra(NfcAdapter.EXTRA_ID)
            if (extraId != null && !extraId.contentEquals(id)) return null
            return formatTagUid(id)
        }

        @Suppress("DEPRECATION")
        private fun tagFromIntent(intent: Intent): Tag? =
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
    }
}
