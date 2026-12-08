package app.focuszone.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.focuszone.core.FocusMode
import app.focuszone.ui.theme.FocusBlue
import app.focuszone.ui.theme.FocusBlueBright
import app.focuszone.ui.theme.FocusBorder
import app.focuszone.ui.theme.FocusBorderStrong
import app.focuszone.ui.theme.FocusCyan
import app.focuszone.ui.theme.FocusGreen
import app.focuszone.ui.theme.FocusSurface
import app.focuszone.ui.theme.FocusText
import app.focuszone.ui.theme.FocusTextFaint
import app.focuszone.ui.theme.FocusTextMuted

@Composable
fun FocusBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x332F6BFF), Color.Transparent),
                    center = Offset(size.width * 0.15f, size.height * 0.02f),
                    radius = size.width * 1.05f,
                ),
                radius = size.width * 1.05f,
                center = Offset(size.width * 0.15f, size.height * 0.02f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x1F5EE7FF), Color.Transparent),
                    center = Offset(size.width * 0.92f, size.height * 0.55f),
                    radius = size.width * 0.8f,
                ),
                radius = size.width * 0.8f,
                center = Offset(size.width * 0.92f, size.height * 0.55f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x143E1BFF), Color.Transparent),
                    center = Offset(size.width * 0.4f, size.height * 1.02f),
                    radius = size.width * 0.9f,
                ),
                radius = size.width * 0.9f,
                center = Offset(size.width * 0.4f, size.height * 1.02f),
            )
        }
        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Int = 24,
    highlighted: Boolean = false,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        if (highlighted) Color(0x262F6BFF) else Color(0x14FFFFFF),
                        if (highlighted) Color(0x10131A2B) else Color(0x0AFFFFFF),
                    ),
                ),
            )
            .border(
                width = 1.dp,
                color = if (highlighted) Color(0x66386FFF) else FocusBorder,
                shape = RoundedCornerShape(cornerRadius.dp),
            ),
    ) {
        content()
    }
}

@Composable
fun ScreenHeader(
    eyebrow: String,
    title: String,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = FocusText,
                )
            }
            Spacer(Modifier.width(4.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = eyebrow.uppercase(),
                color = FocusBlueBright,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.8.sp,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = FocusText,
            )
        }
        trailing?.invoke()
    }
}

@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text.uppercase(),
            color = FocusTextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp,
            modifier = Modifier.weight(1f),
        )
        action?.invoke()
    }
}

@Composable
fun PrimaryAction(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    container: Color = FocusBlue,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (enabled) {
                    Brush.horizontalGradient(listOf(container, container.copy(alpha = 0.82f)))
                } else {
                    Brush.horizontalGradient(listOf(Color(0xFF232A3A), Color(0xFF1A202D)))
                },
            )
            .border(
                1.dp,
                if (enabled) Color(0x66A8C4FF) else FocusBorder,
                RoundedCornerShape(18.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = text,
            color = if (enabled) Color.White else FocusTextFaint,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun SecondaryAction(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, FocusBorderStrong, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = FocusTextMuted, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = FocusTextMuted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun DurationChips(
    selectedMinutes: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = listOf(15, 25, 45, 60, 90)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { minutes ->
            val selected = minutes == selectedMinutes
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) Color(0x332F6BFF) else Color(0x0FFFFFFF))
                    .border(
                        1.dp,
                        if (selected) Color(0x99386FFF) else FocusBorder,
                        RoundedCornerShape(14.dp),
                    )
                    .clickable { onSelect(minutes) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "$minutes",
                    color = if (selected) FocusText else FocusTextMuted,
                    fontSize = 15.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
fun ModeCard(
    mode: FocusMode,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = when (mode) {
        FocusMode.GENTLE -> FocusGreen
        FocusMode.STANDARD -> FocusBlue
        FocusMode.STRICT -> Color(0xFFFF7A5C)
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) accent.copy(alpha = 0.12f) else Color(0x0AFFFFFF))
            .border(
                1.dp,
                if (selected) accent.copy(alpha = 0.7f) else FocusBorder,
                RoundedCornerShape(18.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (selected) accent else FocusTextFaint),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = mode.title,
                color = if (selected) FocusText else FocusTextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = when (mode) {
                FocusMode.GENTLE -> "Unlimited chances"
                FocusMode.STANDARD -> "2 chances"
                FocusMode.STRICT -> "1 chance · app guard"
            },
            color = FocusTextFaint,
            fontSize = 11.sp,
            lineHeight = 15.sp,
        )
    }
}

@Composable
fun ChanceDots(
    chanceLimit: Int,
    chancesUsed: Int,
    unlimited: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (unlimited) {
        Text(
            text = "Unlimited chances",
            color = FocusGreen,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = modifier,
        )
        return
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(chanceLimit.coerceAtLeast(0)) { index ->
            val remaining = index >= chancesUsed
            Box(
                Modifier
                    .size(if (remaining) 9.dp else 7.dp)
                    .clip(CircleShape)
                    .background(if (remaining) FocusBlue else FocusTextFaint.copy(alpha = 0.45f)),
            )
        }
    }
}

@Composable
fun MetricCard(
    label: String,
    value: String,
    sub: String? = null,
    accent: Color = FocusText,
    modifier: Modifier = Modifier,
) {
    GlassCard(modifier = modifier, cornerRadius = 18) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = label.uppercase(),
                color = FocusTextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = value,
                color = accent,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
            )
            if (sub != null) {
                Spacer(Modifier.height(2.dp))
                Text(text = sub, color = FocusTextFaint, fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun InfoPill(
    text: String,
    icon: ImageVector? = null,
    tint: Color = FocusCyan,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(100))
            .background(tint.copy(alpha = 0.10f))
            .border(1.dp, tint.copy(alpha = 0.22f), RoundedCornerShape(100))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = tint,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(Color(0x142F6BFF)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = FocusBlue, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            color = FocusText,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = body,
            color = FocusTextMuted,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun RowDivider(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(FocusBorder),
    )
}

@Composable
fun TimerRing(
    progress: Float,
    primary: Color = FocusBlueBright,
    track: Color = Color(0x14FFFFFF),
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 12.dp.toPx()
            val inset = stroke / 2
            drawArc(
                color = track,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = stroke,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                ),
            )
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(primary.copy(alpha = 0.55f), primary, Color.White.copy(alpha = 0.9f), primary),
                ),
                startAngle = -90f,
                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = stroke,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                ),
            )
        }
        content()
    }
}


@Composable
fun ScreenContainer(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(FocusSurface),
    ) { content() }
}
