package com.tapfocus.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tapfocus.app.ui.theme.ArchivoFamily
import com.tapfocus.app.ui.theme.BarlowCondensedFamily
import com.tapfocus.app.ui.theme.Forest
import com.tapfocus.app.ui.theme.Ink
import com.tapfocus.app.ui.theme.InstrumentSerifFamily
import com.tapfocus.app.ui.theme.Lime
import com.tapfocus.app.ui.theme.Muted
import com.tapfocus.app.ui.theme.OnLime
import com.tapfocus.app.ui.theme.OnPrimaryContainer
import com.tapfocus.app.ui.theme.Outline
import com.tapfocus.app.ui.theme.Paper
import com.tapfocus.app.ui.theme.PrimaryContainer
import com.tapfocus.app.ui.theme.Sand
import com.tapfocus.app.ui.theme.CardColor

private val Sharp = RoundedCornerShape(2.dp)

data class HeadingPart(
    val text: String,
    val accent: Boolean = false,
    val color: Color? = null,
)

@Composable
fun BrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    tint: Color = Forest,
    background: Color = PrimaryContainer,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(Sharp)
            .background(background)
            .border(1.dp, tint.copy(alpha = 0.25f), Sharp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Nfc,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * 0.62f),
        )
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        style = MaterialTheme.typography.labelMedium,
        color = Muted,
    )
}

@Composable
fun IndexLabel(index: String, text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = index,
            style = MaterialTheme.typography.labelMedium,
            color = Forest,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "/ ${text.uppercase()}",
            style = MaterialTheme.typography.labelMedium,
            color = Muted,
        )
    }
}

@Composable
fun StatusBadge(text: String, positive: Boolean, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(0.dp),
        color = if (positive) PrimaryContainer else Sand,
        contentColor = if (positive) OnPrimaryContainer else Ink,
        border = BorderStroke(1.dp, if (positive) Forest.copy(alpha = 0.45f) else Outline),
    ) {
        Text(
            text = text.uppercase(),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
fun PosterHeading(
    parts: List<HeadingPart>,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.displayMedium,
    color: Color = Ink,
    accentColor: Color = Forest,
    textAlign: TextAlign? = null,
) {
    val text = buildAnnotatedString {
        parts.forEach { part ->
            if (part.accent) {
                withStyle(
                    SpanStyle(
                        fontFamily = InstrumentSerifFamily,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.W400,
                        letterSpacing = 0.sp,
                        color = part.color ?: accentColor,
                    ),
                ) {
                    append(part.text)
                }
            } else {
                withStyle(SpanStyle(color = part.color ?: color)) {
                    append(part.text.uppercase())
                }
            }
        }
    }
    Text(
        text = text,
        modifier = modifier,
        style = style.copy(color = color),
        color = color,
        textAlign = textAlign,
    )
}

@Composable
fun FlatCard(
    modifier: Modifier = Modifier,
    color: Color = CardColor,
    borderColor: Color = Outline,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = Sharp,
        color = color,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Box(Modifier.padding(contentPadding)) {
            content()
        }
    }
}

@Composable
fun PosterButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    containerColor: Color = Lime,
    contentColor: Color = OnLime,
    height: Dp = 52.dp,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(height),
        shape = Sharp,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = Sand,
            disabledContentColor = Muted,
        ),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun PosterOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    contentColor: Color = Ink,
    borderColor: Color = Ink,
    height: Dp = 48.dp,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(height),
        shape = Sharp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
        border = BorderStroke(1.dp, if (enabled) borderColor else Outline),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = contentColor,
            disabledContentColor = Muted,
        ),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun IndexTile(
    index: String,
    label: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    valueStyle: TextStyle = MaterialTheme.typography.headlineMedium,
    accent: Boolean = false,
    containerColor: Color = CardColor,
) {
    Surface(
        modifier = modifier,
        shape = Sharp,
        color = containerColor,
        border = BorderStroke(1.dp, Outline),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = index,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (accent) Forest else Muted,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = Muted,
                )
            }
            if (value != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = value,
                    style = valueStyle,
                    color = if (accent) Forest else Ink,
                )
            }
        }
    }
}

@Composable
fun MetaLine(text: String, modifier: Modifier = Modifier, color: Color = Muted) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall.copy(
            fontFamily = BarlowCondensedFamily,
            fontWeight = FontWeight.W700,
            letterSpacing = 2.2.sp,
        ),
        color = color,
    )
}

@Composable
fun IndexNumber(number: String, modifier: Modifier = Modifier, color: Color = Forest) {
    Text(
        text = number,
        modifier = modifier.width(30.dp),
        style = MaterialTheme.typography.labelLarge.copy(
            fontFamily = ArchivoFamily,
            fontWeight = FontWeight.W800,
            letterSpacing = (-0.2).sp,
        ),
        color = color,
    )
}
