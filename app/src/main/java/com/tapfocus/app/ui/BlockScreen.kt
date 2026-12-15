package com.tapfocus.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import com.tapfocus.app.ui.theme.Amber
import com.tapfocus.app.ui.theme.Cream
import com.tapfocus.app.ui.theme.DeepForest
import com.tapfocus.app.ui.theme.Ink

@Composable
fun BlockScreen(
    appLabel: String,
    appIcon: ImageBitmap?,
    endLabel: String,
    onLeave: () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(DeepForest)) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                color = Color(0xFF6FA382).copy(alpha = 0.10f),
                radius = size.minDimension * 0.72f,
                center = Offset(size.width * 1.02f, size.height * 0.16f),
            )
            drawCircle(
                color = Color(0xFF6FA382).copy(alpha = 0.06f),
                radius = size.minDimension * 0.58f,
                center = Offset(size.width * -0.05f, size.height * 0.86f),
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 28.dp, vertical = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandMark(
                    size = 32.dp,
                    tint = Cream,
                    background = Color.White.copy(alpha = 0.10f),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "TAPFOCUS",
                    style = MaterialTheme.typography.labelMedium,
                    color = Cream.copy(alpha = 0.72f),
                    letterSpacing = 2.sp,
                )
                Spacer(Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.10f),
                ) {
                    Text(
                        "FOCUS ON",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = Amber,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(Cream)
                    .padding(16.dp),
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
                        tint = Ink,
                        modifier = Modifier.size(42.dp),
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(
                text = "Pause here.",
                style = MaterialTheme.typography.displayMedium.copy(fontSize = 48.sp, lineHeight = 52.sp),
                color = Cream,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "$appLabel is paused while your focus session is on. Take a breath. Then choose what matters.",
                style = MaterialTheme.typography.bodyLarge,
                color = Cream.copy(alpha = 0.76f),
            )
            Spacer(Modifier.height(22.dp))
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White.copy(alpha = 0.07f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = Amber,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "FOCUS SESSION",
                            style = MaterialTheme.typography.labelSmall,
                            color = Cream.copy(alpha = 0.55f),
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            endLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = Cream,
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = onLeave,
                modifier = Modifier.fillMaxWidth().height(60.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Cream, contentColor = Ink),
            ) {
                Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text("Go to Home", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "Tap your NFC tag to end the session.",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                color = Cream.copy(alpha = 0.62f),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
