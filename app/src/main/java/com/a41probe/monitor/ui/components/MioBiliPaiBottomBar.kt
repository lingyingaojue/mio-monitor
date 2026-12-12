package com.a41probe.monitor.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.a41probe.monitor.ui.glass.LocalMioChromeBackdrop
import com.a41probe.monitor.ui.theme.Ink
import com.android.purebilibili.feature.home.components.FloatingBottomBar
import com.android.purebilibili.feature.home.components.FloatingBottomBarColors
import com.android.purebilibili.feature.home.components.FloatingBottomBarItem
import com.android.purebilibili.feature.home.components.LiquidGlassTuning
import com.android.purebilibili.feature.home.components.FloatingBottomBarMode
import com.android.purebilibili.feature.home.components.LocalFloatingBottomBarContentColor
import com.android.purebilibili.feature.home.components.resolveLiquidGlassTuning

/**
 * Mio 3.4：底部导航栏直接使用 BiliPai 原版 `FloatingBottomBar`（vendor 自 BiliPai v0.7.8）。
 *
 * 本文件只做「Mio tab 状态 → BiliPai 组件参数」的映射，不是视觉实现：
 * 玻璃壳体、液态指示器、拖拽选择、按压回弹、重力高光、bloom/lens 全部来自 BiliPai 原码。
 * 背景采样复用 Mio 3.3 已录好的 `LocalMioChromeBackdrop`（Miuix Backdrop）。
 */
@Composable
fun MioBiliPaiBottomBar(
    items: List<MioTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val backdrop = LocalMioChromeBackdrop.current?.backdrop
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
    ) {
        FloatingBottomBar(
            selectedIndex = { selectedIndex },
            onSelected = onSelect,
            onReselected = {},
            backdrop = backdrop,
            tabsCount = items.size,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            mode = FloatingBottomBarMode.LiquidGlass,
            colors = FloatingBottomBarColors(
                // v4.1.3-r15：dock 的容器/指示器/选中态也走 HDR（HDR 关时原样）
                containerColor = Ink.panel,
                indicatorColor = Ink.accent,
                contentColor = Ink.tx2,
                activeContentColor = Ink.accent,
            ),
            shellHeight = 56.dp,
            indicatorHeight = 56.dp,
            contentHorizontalPadding = 12.dp,
            liquidGlassTuning = scaleBottomBarTuning(
                resolveLiquidGlassTuning(progress = 0.5f),
                GlassTransparencyConfig.current(),
            ),
        ) {
            items.forEachIndexed { index, item ->
                FloatingBottomBarItem(
                    onClick = { onSelect(index) },
                    selected = index == selectedIndex,
                    itemIndex = index,
                    iconCrossScaleEnabled = true,
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = LocalFloatingBottomBarContentColor.current,
                    )
                }
            }
        }
    }
}
/**
 * v3.6 全局玻璃透明度：只缩放 BiliPai 壳体的 surfaceAlpha / 白色叠加，
 * 可读性 scrim 与指示器 tint 保持原值，避免文字对比度下降。
 */
internal fun scaleBottomBarTuning(
    tuning: LiquidGlassTuning,
    level: GlassTransparency,
): LiquidGlassTuning = tuning.copy(
    // v3.7：BiliPai dock 用绝对目标值，低档已是 OriginOS 高级材质观感；
    // scrim / 指示器 tint 保持 vendored 值，保证文字与选中态可读。
    surfaceAlpha = when (level) {
        GlassTransparency.LOW -> 0.34f
        GlassTransparency.MEDIUM -> 0.26f
        GlassTransparency.HIGH -> 0.20f
        GlassTransparency.ULTRA -> 0.14f
    },
    whiteOverlayAlpha = when (level) {
        GlassTransparency.LOW -> 0.03f
        GlassTransparency.MEDIUM -> 0.02f
        GlassTransparency.HIGH -> 0.015f
        GlassTransparency.ULTRA -> 0.01f
    },
    // v3.8：BiliPai dock 壳体/指示器开色散（vendored 默认壳 0、指示器 0.5）
    shellChromaticAberrationAmount = 0.35f,
    indicatorChromaticAberrationAmount = 0.50f,
)