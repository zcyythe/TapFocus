package com.tapfocus.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tapfocus.app.ui.theme.Lime
import com.tapfocus.app.ui.theme.LogoBlack
import com.tapfocus.app.ui.theme.LogoWhite
import com.tapfocus.app.ui.theme.Navy
import com.tapfocus.app.ui.theme.OnLime

@Composable
fun BlockScreen(
    appLabel: String,
    appIcon: ImageBitmap?,
    endLabel: String,
    onLeave: () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(LogoBlack)) {
        Canvas(Modifier.fillMaxSize()) {
            val gridColor = Color.White.copy(alpha = 0.055f)
            val step = size.width / 6f
            var x = step
            while (x < size.width) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1f)
                x += step
            }
            var y = step
            while (y < size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1f)
                y += step
            }
            drawRect(
                color = Lime.copy(alpha = 0.16f),
                topLeft = Offset(size.width * 0.66f, 0f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.34f, size.height * 0.30f),
            )
            drawRect(
                color = Lime.copy(alpha = 0.08f),
                topLeft = Offset(0f, size.height * 0.72f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.28f, size.height * 0.28f),
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 24.dp, vertical = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandMark(
                    size = 32.dp,
                    tint = OnLime,
                    background = Lime,
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        "TAPFOCUS / PAUSE",
                        style = MaterialTheme.typography.labelMedium,
                        color = LogoWhite,
                    )
                    Text(
                        "DO NOT DISTURB",
                        style = MaterialTheme.typography.labelSmall,
                        color = LogoWhite.copy(alpha = 0.62f),
                    )
                }
                Spacer(Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(0.dp),
                    color = Lime,
                    contentColor = OnLime,
                    tonalElevation = 0.dp,
                ) {
                    Text(
                        "FOCUS ON",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = OnLime,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(LogoWhite)
                    .border(1.dp, Lime, RoundedCornerShape(2.dp))
                    .padding(15.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (appIcon != null) {
                    Image(
                        bitmap = appIcon,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = OnLime,
                        modifier = Modifier.size(42.dp),
                    )
                }
            }
            Spacer(Modifier.height(22.dp))
            PosterHeading(
                parts = listOf(
                    HeadingPart("PAUSE "),
                    HeadingPart("here", accent = true),
                    HeadingPart("."),
                ),
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 66.sp,
                    lineHeight = 62.sp,
                ),
                color = LogoWhite,
                accentColor = Lime,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "$appLabel is paused while your focus session is on. Take a breath. Then choose what matters.",
                style = MaterialTheme.typography.bodyLarge,
                color = LogoWhite.copy(alpha = 0.78f),
            )
            Spacer(Modifier.height(22.dp))
            Surface(
                shape = RoundedCornerShape(2.dp),
                color = Navy,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                modifier = Modifier.fillMaxWidth(),
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(38.dp)
                            .background(Lime, RoundedCornerShape(2.dp))
                            .border(1.dp, Lime, RoundedCornerShape(2.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = OnLime,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "FOCUS SESSION",
                            style = MaterialTheme.typography.labelSmall,
                            color = LogoWhite.copy(alpha = 0.58f),
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = endLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = LogoWhite,
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = onLeave,
                modifier = Modifier.fillMaxWidth().height(60.dp),
                shape = RoundedCornerShape(2.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LogoWhite,
                    contentColor = OnLime,
                ),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
            ) {
                Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "GO TO HOME",
                    style = MaterialTheme.typography.labelLarge,
                    color = OnLime,
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "TAP YOUR NFC TAG TO END THE SESSION.",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
                color = LogoWhite.copy(alpha = 0.64f),
            )
        }
    }
}
