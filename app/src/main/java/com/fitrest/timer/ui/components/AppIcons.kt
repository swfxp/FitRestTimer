package com.fitrest.timer.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Material 的 history 图标。material-icons-core 没有该图标，
 * 这里用标准 24dp 路径本地定义，避免引入体积较大的 extended 图标包。
 */
val HistoryIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "History",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(13f, 3f)
            curveTo(8.03f, 3f, 4f, 7.03f, 4f, 12f)
            lineTo(1f, 12f)
            lineTo(4.89f, 15.89f)
            lineTo(4.96f, 16.03f)
            lineTo(9f, 12f)
            lineTo(6f, 12f)
            curveTo(6f, 8.13f, 9.13f, 5f, 13f, 5f)
            reflectiveCurveTo(20f, 8.13f, 20f, 12f)
            reflectiveCurveTo(16.87f, 19f, 13f, 19f)
            curveTo(11.07f, 19f, 9.32f, 18.21f, 8.06f, 16.94f)
            lineTo(6.64f, 18.36f)
            curveTo(8.27f, 19.99f, 10.51f, 21f, 13f, 21f)
            curveTo(17.97f, 21f, 22f, 16.97f, 22f, 12f)
            reflectiveCurveTo(17.97f, 3f, 13f, 3f)
            close()
            moveTo(12f, 8f)
            lineTo(12f, 13f)
            lineTo(16.28f, 15.54f)
            lineTo(17f, 14.33f)
            lineTo(13.5f, 12.25f)
            lineTo(13.5f, 8f)
            close()
        }
    }.build()
}
