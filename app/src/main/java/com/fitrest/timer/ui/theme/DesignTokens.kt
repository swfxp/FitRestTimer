package com.fitrest.timer.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 全应用统一的形状、间距和尺寸。
 * 页面只引用这里的语义名称，避免同一类组件在不同页面使用不同圆角。
 */
object AppShapes {
    /** 小标签、小型方形图标底座。 */
    val small = RoundedCornerShape(8.dp)

    /** 输入框、紧凑的普通按钮。 */
    val input = RoundedCornerShape(12.dp)

    /** 计划卡片、训练记录卡片、设置分组。 */
    val card = RoundedCornerShape(20.dp)

    /** 大型休息预设卡片、核心信息卡片、确认弹窗。 */
    val largeCard = RoundedCornerShape(28.dp)
    val dialog = RoundedCornerShape(28.dp)

    /** 底部弹出面板：仅顶部两角。 */
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    /** 胶囊按钮：圆角随实际高度变化。 */
    val pill = CircleShape

    /** 带底色的独立图标按钮。 */
    val circle = CircleShape
}

object AppSpacing {
    val pageHorizontal = 20.dp
    val pageVertical = 16.dp
    val cardGap = 16.dp
    val cardPadding = 20.dp
    val largeCardPadding = 24.dp

    /** 标题与说明文字之间。 */
    val headerSubtitle = 8.dp

    /** 首页说明文字与内容区之间。 */
    val headerToContent = 24.dp

    /** 标题与内容、组内元素之间。 */
    val titleToContent = 12.dp
    val compact = 8.dp
    val item = 12.dp

    /** 内容分组之间。 */
    val section = 24.dp
    val sectionLarge = 32.dp
}

object AppSizes {
    val icon = 24.dp
    val iconTouch = 48.dp
    val primaryButton = 56.dp
    val primaryButtonLarge = 64.dp
    val secondaryButton = 48.dp
    val minTouch = 48.dp
}

object AppText {
    val pageTitle = 30.sp
    val pageTitleLineHeight = 36.sp
    val pageSubtitle = 15.sp
    val pageSubtitleLineHeight = 22.sp
}
