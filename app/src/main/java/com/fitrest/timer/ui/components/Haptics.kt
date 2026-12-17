package com.fitrest.timer.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView

/** 按键触感类型：主操作短按键感；加时/刻度轻一档。 */
enum class HapticKind {
    KeyPress,
    Tick,
}

/** 由根组合提供，设置页开关变化后立即作用于所有按键。 */
val LocalKeyHapticsEnabled = staticCompositionLocalOf { true }

/**
 * 观察按钮自身的按压交互：收到一次有效 PressInteraction.Press 时触发一次系统触感。
 * - 业务 onClick 仍由按钮自己处理，滑出取消不会启动/加时；
 * - 只在按下时触发，松手不补震，按住不连震；
 * - 关闭应用内按键触感或系统触感时均不震动；
 * - 不拦截手势，保留无障碍点击。
 */
@Composable
fun rememberHapticInteractionSource(kind: HapticKind): MutableInteractionSource {
    val enabled = LocalKeyHapticsEnabled.current
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }

    LaunchedEffect(interactionSource, enabled, view, kind) {
        if (!enabled) return@LaunchedEffect
        interactionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Press) {
                performHaptic(view, kind)
            }
        }
    }
    return interactionSource
}

private fun performHaptic(view: View, kind: HapticKind) {
    when (kind) {
        HapticKind.KeyPress -> {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }

        HapticKind.Tick -> {
            val performed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
            } else {
                false
            }
            if (!performed) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }
}
