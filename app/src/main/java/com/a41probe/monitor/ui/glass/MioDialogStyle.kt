package com.a41probe.monitor.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 弹层容器统一不透明度（旧 BiliPai 弹窗视觉的兼容常量）。 */
const val MioDialogContainerAlpha = 0.92f

/** 底部弹层最小可读填充（旧弹层可读性策略的兼容常量）。 */
const val MioSheetMinFillAlpha = 0.72f

/**
 * 对话框/底部弹层背后的窗口模糊入口。
 * v4.0 起由 Mochi 材质与系统窗口层负责；保留调用点以兼容旧页面。
 */
@Composable
fun MioWindowBlurBehindEffect(enabled: Boolean, radius: Dp = 24.dp) {
    // Mochi 主题在根节点统一管理材质与系统栏；不需要旧 BiliPai 窗口特效。
}

@Composable
fun MioDialogBackdropBlur() {
    // 兼容旧弹层调用；Mochi 的 MochiDialog/MochiSheet 自带材质。
}
