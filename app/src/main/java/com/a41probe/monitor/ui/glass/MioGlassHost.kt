package com.a41probe.monitor.ui.glass

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.a41probe.monitor.ui.components.GlassLevel
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.mochiBackdropSource

/* ============================================================
 * v4.0：玻璃宿主由 Mochi 的材质系统接管。
 *
 * 保留 Mio 原有的 CompositionLocal 兼容层（滚动进度、能力、壳层
 * insets），但不再创建 Haze/Miuix Backdrop/Prismal 采样源，避免旧
 * 引擎与新设计系统同时运行；Mochi 的 MochiMaterials 负责真正的
 * 液态玻璃、顶栏边缘与低版本回退。
 * ============================================================ */

@Stable
class MioGlassHostState(
    val scrollFraction: MutableState<Float>,
) {
    val chromeProgress: Float
        get() = resolveChromeProgress(scrollFraction.value)
}

val LocalMioGlass = staticCompositionLocalOf<MioGlassHostState?> { null }

val LocalMioGlassCapability = staticCompositionLocalOf {
    resolveGlassCapability(GlassLevel.FULL, Build.VERSION.SDK_INT)
}

val LocalScrollFractionSink = staticCompositionLocalOf<MutableState<Float>?> { null }

val LocalMioChromeInsets = compositionLocalOf { MioChromeInsets.Zero }

@Composable
fun MioGlassHost(content: @Composable () -> Unit) {
    val scrollFraction = remember { mutableStateOf(0f) }
    val host = remember { MioGlassHostState(scrollFraction) }
    CompositionLocalProvider(
        LocalMioGlass provides host,
        LocalScrollFractionSink provides scrollFraction,
        content = content,
    )
}

/** 背景层：作为 Mochi 材质的采样源（角色立绘 + 环境光）。 */
@Composable
fun MioBackdropLayer(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val backdrop = LocalMochiBackdrop.current
    val m = if (backdrop != null) modifier.mochiBackdropSource(backdrop) else modifier
    Box(m, content = content)
}

/** 内容层占位：Mochi 的玻璃组件内部自行管理采样。 */
@Composable
fun MioChromeContent(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier, content = content)
}

@Composable
fun currentGlassCapability(): GlassCapability = LocalMioGlassCapability.current
