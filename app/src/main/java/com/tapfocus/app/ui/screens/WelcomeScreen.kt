package com.tapfocus.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tapfocus.app.ui.BrandMark
import com.tapfocus.app.ui.FlatCard
import com.tapfocus.app.ui.HeadingPart
import com.tapfocus.app.ui.MetaLine
import com.tapfocus.app.ui.PosterButton
import com.tapfocus.app.ui.PosterHeading
import com.tapfocus.app.ui.theme.ArchivoFamily
import com.tapfocus.app.ui.theme.Forest
import com.tapfocus.app.ui.theme.Ink
import com.tapfocus.app.ui.theme.Muted
import com.tapfocus.app.ui.theme.Outline
import com.tapfocus.app.ui.theme.Paper

@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Paper)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandMark(size = 34.dp)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    "TAPFOCUS / 001",
                    style = MaterialTheme.typography.labelMedium,
                    color = Ink,
                )
                MetaLine("OFFLINE FOCUS AID")
            }
            Spacer(Modifier.weight(1f))
            Text(
                "NO ACCOUNT",
                style = MaterialTheme.typography.labelSmall,
                color = Forest,
            )
        }
        Spacer(Modifier.height(38.dp))
        Text(
            text = "TAP",
            style = MaterialTheme.typography.displayLarge.copy(
                fontFamily = ArchivoFamily,
                fontSize = 96.sp,
                lineHeight = 78.sp,
                letterSpacing = (-4).sp,
                fontWeight = FontWeight.W900,
            ),
            color = Ink,
        )
        PosterHeading(
            parts = listOf(HeadingPart("focus", accent = true)),
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = 102.sp,
                lineHeight = 88.sp,
            ),
            accentColor = Forest,
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(4.dp))
            MetaLine("ONE TAG. ONE SESSION. ONE CLEAR MIND.")
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = "Turn a small sticker into a physical switch for your attention. One tap starts a focus session. Distracting apps meet a quiet pause screen. Another tap sets you free.",
            style = MaterialTheme.typography.bodyLarge,
            color = Muted,
        )
        Spacer(Modifier.height(28.dp))
        FlatCard(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            borderColor = Outline,
        ) {
            Column {
                WelcomeStep(
                    number = "01",
                    title = "Register a tag",
                    text = "Stick an NFC tag where you will see it: your desk, a notebook, or your water bottle.",
                )
                StepRule()
                WelcomeStep(
                    number = "02",
                    title = "Choose your distractions",
                    text = "Pick the apps that pull you away. They wait behind a pause screen only during a session.",
                )
                StepRule()
                WelcomeStep(
                    number = "03",
                    title = "Tap to start. Tap to stop.",
                    text = "One tap begins focus. The same tag ends it. No accounts, no timers, no extra steps.",
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        PosterButton(
            text = "Set up TapFocus",
            onClick = onStart,
            icon = Icons.Rounded.ArrowForward,
            height = 58.dp,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = "No account. No cloud. Everything stays on this phone.",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
        )
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun WelcomeStep(number: String, title: String, text: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(
            text = number,
            modifier = Modifier.width(34.dp),
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = ArchivoFamily,
                fontWeight = FontWeight.W800,
                letterSpacing = (-0.5).sp,
            ),
            color = Forest,
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = Ink,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
            )
        }
    }
}

@Composable
private fun StepRule() {
    Spacer(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Outline.copy(alpha = 0.7f)),
    )
}
