package com.fitrest.timer.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitrest.timer.ui.theme.AppShapes
import com.fitrest.timer.ui.theme.AppSizes
import com.fitrest.timer.ui.theme.AppSpacing
import com.fitrest.timer.ui.theme.AppText

/**
 * 两个首页共用的标题结构：标题 + 右侧设置按钮，下面独立一行说明。
 * 标题与说明都使用页面左右边距，设置按钮固定 48dp 触控区域。
 */
@Composable
fun AppPageHeader(
    title: String,
    subtitle: String,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                fontSize = AppText.pageTitle,
                lineHeight = AppText.pageTitleLineHeight,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.width(AppSpacing.compact))
            CircleIconButton(
                onClick = onOpenSettings,
                contentDescription = "设置",
                icon = Icons.Filled.Settings,
            )
        }
        Spacer(Modifier.height(AppSpacing.headerSubtitle))
        Text(
            text = subtitle,
            fontSize = AppText.pageSubtitle,
            lineHeight = AppText.pageSubtitleLineHeight,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(AppSpacing.headerToContent))
    }
}

/**
 * 二级页面共用的返回标题行。返回按钮与设置按钮使用同一种圆形图标底座。
 */
@Composable
fun AppSubHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleIconButton(
            onClick = onBack,
            contentDescription = "返回",
            icon = Icons.AutoMirrored.Filled.ArrowBack,
        )
        Spacer(Modifier.width(AppSpacing.item))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing?.invoke()
    }
}

/**
 * 带浅色底座的圆形图标按钮，触控区域固定 48dp，图标 24dp。
 * 水波纹由 FilledTonalIconButton 限制在圆形边界内。
 */
@Composable
fun CircleIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = modifier.size(AppSizes.iconTouch),
        enabled = enabled,
        shape = AppShapes.circle,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(AppSizes.icon),
        )
    }
}

/** 等宽 + 表格数字，倒计时变化时宽度稳定。 */
@Composable
fun CountdownText(
    text: String,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onBackground,
) {
    Text(
        text = text,
        modifier = modifier,
        style = TextStyle(
            fontFamily = FontFamily.Monospace,
            fontFeatureSettings = "tnum",
            fontSize = cappedSp(fontSize.value),
            lineHeight = cappedSp(lineHeight.value),
            fontWeight = FontWeight.Bold,
        ),
        color = color,
        maxLines = 1,
        textAlign = TextAlign.Center,
    )
}

/**
 * 超大字号在系统字体放大时限制在 1.3 倍以内，避免倒计时和时长被裁切；
 * 正文、标题和按钮仍然完整跟随系统字体缩放。
 */
@Composable
fun cappedSp(baseSp: Float, maxFontScale: Float = 1.3f): TextUnit {
    val fontScale = LocalDensity.current.fontScale
    val scale = if (fontScale > maxFontScale) maxFontScale / fontScale else 1f
    return (baseSp * scale).sp
}

/** 小状态标签，例如“提前结束”。 */
@Composable
fun StatusPill(
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = AppShapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** 设置页等处的分组标题。 */
@Composable
fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
    )
}
