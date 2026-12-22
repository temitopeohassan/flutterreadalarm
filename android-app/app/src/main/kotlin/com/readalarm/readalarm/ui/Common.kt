package com.readalarm.readalarm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readalarm.readalarm.model.BookInfo

object AppColors {
    val navy = Color(0xFF1C2A55)
    val orange = Color(0xFFEF7A3B)
    val orangeDark = Color(0xFFD9652A)
    val peach = Color(0xFFFDE8DA)
    val peachBorder = Color(0xFFF7D2BC)
    val cream = Color(0xFFFBF7F3)
    val surface = Color.White
    val border = Color(0xFFEDE4DC)
    val textPrimary = Color(0xFF1A2342)
    val textSecondary = Color(0xFF5B6275)
    val textMuted = Color(0xFFA7ABB7)
    val switchOff = Color(0xFFDADCE0)
    val navyText = Color(0xFFC9CFE3)
}

@Composable
fun ReadAlarmTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = AppColors.orange,
            secondary = AppColors.navy,
            surface = AppColors.surface,
            background = AppColors.cream,
            onSurface = AppColors.textPrimary,
            onBackground = AppColors.textPrimary,
        ),
        content = content,
    )
}

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    color: Color = AppColors.surface,
    padding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = modifier.fillMaxWidth().shadow(6.dp, shape, ambientColor = Color(0x14331A00), spotColor = Color(0x22331A00)),
        shape = shape,
        color = color,
    ) {
        Box(Modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(padding)) {
            content()
        }
    }
}

@Composable
fun PrimaryButton(label: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = AppColors.orange, disabledContainerColor = AppColors.switchOff),
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SectionTitle(text: String, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = AppColors.textPrimary)
        trailing?.invoke()
    }
}

@Composable
fun IconBadge(icon: ImageVector, size: Dp = 112.dp) {
    Box(Modifier.size(size).background(AppColors.peach, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(size * 0.46f), tint = AppColors.orange)
    }
}

@Composable
fun ProgressBar(value: Float, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    LinearProgressIndicator(
        progress = { value.coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth().height(height),
        color = AppColors.orange,
        trackColor = AppColors.peach,
        drawStopIndicator = {},
        gapSize = 0.dp,
    )
}

@Composable
fun PremiumChip() {
    Row(
        Modifier.background(AppColors.peach, RoundedCornerShape(20.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Lock, null, Modifier.size(12.dp), tint = AppColors.orangeDark)
        Spacer(Modifier.width(4.dp))
        Text("Premium", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = AppColors.orangeDark)
    }
}

@Composable
fun BookCover(book: BookInfo, width: Dp = 52.dp) {
    val colors = book.coverColors.map { Color(it) }.ifEmpty { listOf(AppColors.navy, AppColors.navy) }
    val light = colors.first().luminance() > 0.5f
    Box(
        Modifier.size(width, width * 1.42f)
            .shadow(3.dp, RoundedCornerShape(4.dp))
            .background(Brush.linearGradient(if (colors.size == 1) colors + colors else colors), RoundedCornerShape(4.dp))
            .padding(width * 0.1f),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            book.title,
            textAlign = TextAlign.Center,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            fontSize = (width.value * 0.15f).sp,
            lineHeight = (width.value * 0.17f).sp,
            fontWeight = FontWeight.SemiBold,
            color = if (light) AppColors.orangeDark else Color.White,
        )
    }
}

/** The navy bar at the top of each screen. */
@Composable
fun NavyHeader(
    title: String,
    titleSize: Int = 22,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Box(Modifier.fillMaxWidth().background(AppColors.navy).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(64.dp), contentAlignment = Alignment.Center) { leading?.invoke() }
            Text(
                title, Modifier.weight(1f), textAlign = TextAlign.Center, color = Color.White,
                fontSize = titleSize.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Box(Modifier.width(64.dp), contentAlignment = Alignment.Center) { trailing?.invoke() }
        }
    }
}

@Composable
fun BackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
    }
}

@Composable
fun AppSwitch(checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = AppColors.orange,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = AppColors.switchOff,
            uncheckedBorderColor = Color.Transparent,
            checkedBorderColor = Color.Transparent,
        ),
    )
}

/** A row of chips: one per option, [selected] highlighted. */
@Composable
fun ChoiceChip(label: String, selected: Boolean, modifier: Modifier = Modifier, locked: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier
            .background(if (selected) AppColors.orange else AppColors.surface, RoundedCornerShape(12.dp))
            .then(if (selected) Modifier else Modifier.background(Color.Transparent))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (locked) {
                Icon(Icons.Rounded.Lock, null, Modifier.size(13.dp), tint = if (selected) Color.White else AppColors.orangeDark)
                Spacer(Modifier.width(4.dp))
            }
            Text(
                label,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) Color.White else AppColors.textPrimary,
                fontSize = 15.sp,
            )
        }
    }
}

@Composable
fun RowScope.Gap(width: Dp) = Spacer(Modifier.width(width))

@Composable
fun VGap(height: Dp) = Spacer(Modifier.height(height))

@Composable
fun MutedText(text: String, modifier: Modifier = Modifier, size: Int = 12, center: Boolean = false) =
    Text(text, modifier, fontSize = size.sp, color = AppColors.textMuted, textAlign = if (center) TextAlign.Center else null)

@Composable
fun BodyText(text: String, modifier: Modifier = Modifier, size: Int = 15, center: Boolean = false, color: Color = AppColors.textSecondary) =
    Text(text, modifier, fontSize = size.sp, color = color, textAlign = if (center) TextAlign.Center else null, lineHeight = (size * 1.4).sp)

@Composable
fun Title(text: String, modifier: Modifier = Modifier, size: Int = 24, center: Boolean = true) =
    Text(
        text, modifier.fillMaxWidth(), fontSize = size.sp, fontWeight = FontWeight.Bold, color = AppColors.textPrimary,
        textAlign = if (center) TextAlign.Center else null,
    )

@Composable
fun Centered(content: @Composable () -> Unit) =
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { content() }
