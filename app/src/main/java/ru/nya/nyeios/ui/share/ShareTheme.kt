package ru.nya.nyeios.ui.share

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.nya.nyeios.R
import ru.nya.nyeios.ui.common.NierCheckbox
import ru.nya.nyeios.ui.theme.NierBg
import ru.nya.nyeios.ui.theme.NierBlue
import ru.nya.nyeios.ui.theme.NierBorderLight
import ru.nya.nyeios.ui.theme.NierDark
import ru.nya.nyeios.ui.theme.NierDarkSecondary
import ru.nya.nyeios.ui.theme.NierDim
import ru.nya.nyeios.ui.theme.NierGreen
import ru.nya.nyeios.ui.theme.NierPanel
import ru.nya.nyeios.ui.theme.NierPanelAlt
import ru.nya.nyeios.ui.theme.NierRed
import ru.nya.nyeios.ui.theme.NycCyan
import ru.nya.nyeios.ui.theme.NycMonoFamily
import ru.nya.nyeios.ui.theme.NycSansFamily
import ru.nya.nyeios.ui.theme.RajdhaniFamily
import ru.nya.nyeios.ui.theme.ShareTechMonoFamily
import ru.nya.nyeios.ui.theme.nycCard
import ru.nya.nyeios.ui.theme.nycWell

internal val ShareNycText = Color(0xFFDBE4F0)
internal val ShareNycBody = Color(0xFFB9C4D4)
internal val ShareNycMuted = Color(0xFF8794A7)
internal val ShareNycFaint = Color(0xFF5B6A7E)
internal val ShareNycGreen = Color(0xFF46E08C)
internal val ShareNycRed = Color(0xFFF26D6D)

internal data class ShareTokens(
    val modern: Boolean,
    val bg: Color,
    val card: Color,
    val border: Color,
    val text: Color,
    val secondary: Color,
    val muted: Color,
    val accent: Color,
    val positive: Color,
    val danger: Color,
    val bodyFont: FontFamily,
    val titleFont: FontFamily,
    val monoFont: FontFamily,
    val cardShape: Shape,
    val buttonShape: Shape,
    val chipShape: Shape
)

@Composable
internal fun shareTokens(modern: Boolean): ShareTokens = if (modern) {
    ShareTokens(
        modern = true,
        bg = Color(0xFF04060A),
        card = Color(0xFF131D2B),
        border = Color(150, 185, 235, alpha = 30),
        text = ShareNycText,
        secondary = ShareNycBody,
        muted = ShareNycMuted,
        accent = NycCyan,
        positive = ShareNycGreen,
        danger = ShareNycRed,
        bodyFont = NycSansFamily,
        titleFont = NycSansFamily,
        monoFont = NycMonoFamily,
        cardShape = RoundedCornerShape(15.dp),
        buttonShape = RoundedCornerShape(11.dp),
        chipShape = RoundedCornerShape(9.dp)
    )
} else {
    ShareTokens(
        modern = false,
        bg = NierBg,
        card = NierPanelAlt,
        border = NierBorderLight,
        text = NierDark,
        secondary = NierDarkSecondary,
        muted = NierDim,
        accent = NierBlue,
        positive = NierGreen,
        danger = NierRed,
        bodyFont = ShareTechMonoFamily,
        titleFont = RajdhaniFamily,
        monoFont = ShareTechMonoFamily,
        cardShape = RoundedCornerShape(0.dp),
        buttonShape = RoundedCornerShape(0.dp),
        chipShape = RoundedCornerShape(0.dp)
    )
}

@Composable
internal fun ShareSectionHeader(t: ShareTokens, title: String) {
    val shape = if (t.modern) RoundedCornerShape(9.dp) else t.cardShape
    val modifier = if (t.modern) {
        Modifier.fillMaxWidth().nycWell(9.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .background(NierDark)
            .border(1.dp, NierDark, shape)
    }
    Box(modifier = modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(
            text = title,
            color = if (t.modern) ShareNycMuted else NierBg,
            fontFamily = if (t.modern) t.monoFont else RajdhaniFamily,
            fontWeight = FontWeight.Bold,
            fontSize = if (t.modern) 8.5.sp else 11.sp,
            letterSpacing = if (t.modern) 1.5.sp else 1.2.sp
        )
    }
}

@Composable
internal fun ShareCard(
    t: ShareTokens,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val base = modifier.fillMaxWidth()
    val styled = if (t.modern) {
        base.nycCard(15.dp).padding(horizontal = 13.dp, vertical = 12.dp)
    } else {
        base
            .background(NierPanelAlt)
            .border(1.dp, NierBorderLight, t.cardShape)
            .padding(12.dp)
    }
    Column(
        modifier = styled,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

@Composable
internal fun ShareButton(
    text: String,
    t: ShareTokens,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val shape = t.buttonShape
    val base = modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(shape)
    val decorated = when {
        !enabled -> base
            .background(if (t.modern) Color(0xFF131E2E) else NierPanel)
            .border(1.dp, t.border, shape)
        primary -> base
            .background(if (t.modern) NycCyan.copy(alpha = 0.14f) else NierDark)
            .border(
                1.dp,
                if (t.modern) NycCyan.copy(alpha = 0.55f) else NierDark,
                shape
            )
        else -> base
            .background(if (t.modern) Color(0xFF131E2E) else NierPanel)
            .border(1.dp, if (t.modern) t.border else NierDark.copy(alpha = 0.65f), shape)
    }
    val textColor = when {
        !enabled -> t.muted
        primary -> if (t.modern) NycCyan else NierBg
        else -> t.text
    }
    Box(
        modifier = decorated
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = textColor,
            fontFamily = if (t.modern) t.bodyFont else RajdhaniFamily,
            fontWeight = FontWeight.Bold,
            fontSize = if (t.modern) 11.sp else 12.sp,
            letterSpacing = if (t.modern) 1.sp else 0.7.sp
        )
    }
}

@Composable
internal fun ShareCheckRow(
    title: String,
    desc: String,
    checked: Boolean,
    enabled: Boolean,
    t: ShareTokens,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(t.chipShape)
            .clickable(enabled = enabled) { onToggle() }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ShareCheckbox(checked = checked, enabled = enabled, t = t)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (enabled) t.text else t.muted,
                fontFamily = if (t.modern) t.bodyFont else t.titleFont,
                fontWeight = FontWeight.Bold,
                fontSize = if (t.modern) 13.sp else 14.sp
            )
            Text(
                text = desc,
                color = t.secondary,
                fontFamily = t.bodyFont,
                fontSize = if (t.modern) 11.sp else 11.5.sp,
                lineHeight = 15.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Composable
private fun ShareCheckbox(checked: Boolean, enabled: Boolean, t: ShareTokens) {
    if (t.modern) {
        val shape = RoundedCornerShape(6.dp)
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(22.dp)
                .clip(shape)
                .background(if (checked) NycCyan.copy(alpha = 0.16f) else Color(0xFF0A0F16))
                .border(1.dp, if (checked) NycCyan else t.border, shape),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = NycCyan,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    } else {
        NierCheckbox(
            checked = checked,
            color = if (enabled) NierDark else NierDim,
            size = 16.dp,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
internal fun ShareErrorBlock(
    error: ShareError,
    t: ShareTokens,
    modifier: Modifier = Modifier,
    retryAfterSeconds: Long? = null
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = stringResource(shareErrorRes(error)),
            color = t.danger,
            fontFamily = t.bodyFont,
            fontSize = 12.sp,
            lineHeight = 16.sp
        )
        if (error == ShareError.RATE_LIMITED || error == ShareError.OVERLOADED) {
            val seconds = retryAfterSeconds?.takeIf { it > 0 }
            if (seconds != null) {
                Text(
                    text = stringResource(R.string.share_retry_after_fmt, seconds.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()),
                    color = t.muted,
                    fontFamily = t.monoFont,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp
                )
            }
        }
    }
}

internal fun shareErrorRes(error: ShareError): Int = when (error) {
    ShareError.NETWORK -> R.string.share_error_network
    ShareError.RATE_LIMITED -> R.string.share_error_rate_limited
    ShareError.OVERLOADED -> R.string.share_error_overloaded
    ShareError.SERVER -> R.string.share_error_server
    ShareError.CONFLICT -> R.string.share_error_conflict
    ShareError.TOO_LARGE -> R.string.share_error_too_large
    ShareError.EMPTY_SELECTION -> R.string.share_error_empty_selection
    ShareError.INVALID_CODE -> R.string.share_error_invalid_code
    ShareError.NOT_FOUND -> R.string.share_error_not_found
    ShareError.INTERRUPTED -> R.string.share_error_interrupted
    ShareError.CORRUPTED -> R.string.share_error_corrupted
    ShareError.UNSUPPORTED -> R.string.share_error_unsupported
    ShareError.GROUP_MISMATCH -> R.string.share_error_group_mismatch
    ShareError.UNKNOWN -> R.string.share_error_unknown
}
