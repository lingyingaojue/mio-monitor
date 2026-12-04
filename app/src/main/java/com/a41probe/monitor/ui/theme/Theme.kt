package com.a41probe.monitor.ui.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme as materialDarkColorScheme
import androidx.compose.material3.lightColorScheme as materialLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.a41probe.monitor.ui.components.GlassLevel
import com.a41probe.monitor.ui.glass.LocalMioGlassCapability
import com.a41probe.monitor.ui.glass.rememberGlassCapability
import com.a41probe.monitor.ui.glass.resolveGlassCapability
import ui.feice.mochi.theme.MochiColorScheme
import ui.feice.mochi.theme.MochiMaterials
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.darkColorScheme
import ui.feice.mochi.theme.lightColorScheme
import ui.feice.mochi.theme.mochiGlassMaterials

/** 数字用等宽字体保持仪器感；中文正文用系统字体。 */
val Mono = androidx.compose.ui.text.font.FontFamily.Monospace

/* ============================================================
 * Mio 4.0 主题：mochi-compose 设计系统
 *
 * Mochi 负责：语义配色、G2 连续曲率圆角、字阶、动效、材质与
 * 液态玻璃。Mio 只负责把原有配色预设映射到 MochiColorScheme，
 * 并把旧的 Ink 颜色快照继续绑定给图表等少量兼容代码。
 * ============================================================ */

fun liquidGlassSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

internal fun resolveLiquidGlassEnabled(level: GlassLevel, sdkInt: Int): Boolean =
    resolveGlassCapability(level, sdkInt).liquidControls

@Composable
fun MioTheme(
    palette: Palette = ThemeConfig.palette(),
    darkTheme: Boolean = ThemeConfig.isDark(),
    content: @Composable () -> Unit,
) {
    val resolved = remember(palette, darkTheme) { MioColors.from(palette, darkTheme) }
    val mochiColors = remember(palette, darkTheme) { palette.toMochiColorScheme(darkTheme) }
    val materialScheme = remember(palette, darkTheme) { palette.toMaterialScheme(darkTheme) }
    val capability = rememberGlassCapability()
    // 关闭 / 简版 → 纯色材质；开启 → Mochi 液态玻璃材质。
    // 具体透明度仍由 Mochi 的材质引擎控制，低版本由 Mochi 自动回退。
    val materials = remember(capability) {
        if (capability.enabled) mochiGlassMaterials() else MochiMaterials()
    }

    CompositionLocalProvider(LocalMioGlassCapability provides capability) {
        // 让旧图表/自定义绘制仍能读取 Mio 的配色快照
        remember(resolved) { Ink.bind(resolved); resolved }
        MochiTheme(
            colors = mochiColors,
            materials = materials,
        ) {
            // 少量尚未迁移的 Material3 基础原语（AlertDialog/TextField 等）仍需 Material 色。
            MaterialTheme(colorScheme = materialScheme, content = content)
        }
    }
}

/** 将 Mio 配色预设映射为 Mochi 语义色。 */
private fun Palette.toMochiColorScheme(dark: Boolean): MochiColorScheme {    val c = MioColors.from(this, dark)
    val accentContainer = lerp(c.accent, c.bg, 0.84f)
    val errorContainer = lerp(c.danger, c.card, 0.88f)
    val generated = if (dark) {
        darkColorScheme(keyColor = c.accent)
    } else {
        lightColorScheme(keyColor = c.accent)
    }
    return generated.copy(
        primary = c.accent,
        onPrimary = c.onAccent,
        primaryContainer = accentContainer,
        onPrimaryContainer = c.accent,
        secondary = c.panel,
        onSecondary = c.tx2,
        secondaryContainer = c.panel,
        onSecondaryContainer = c.tx2,
        tertiary = c.accent2,
        onTertiary = c.tx,
        tertiaryContainer = accentContainer,
        onTertiaryContainer = c.accent,
        background = c.bg,
        onBackground = c.tx,
        surface = c.card,
        onSurface = c.tx,
        surfaceVariant = c.panel,
        onSurfaceVariant = c.tx2,
        surfaceContainerLowest = c.bg,
        surfaceContainerLow = c.card,
        surfaceContainer = c.card,
        surfaceContainerHigh = c.panel,
        surfaceContainerHighest = c.panel,
        outline = c.stroke,
        outlineVariant = c.divider,
        error = c.danger,
        onError = Color.White,
        errorContainer = errorContainer,
        onErrorContainer = c.danger,
        scrim = Color.Black,
    )
}

/** 兼容少量尚未迁移的 Material3 基础组件。 */
private fun Palette.toMaterialScheme(dark: Boolean): ColorScheme {
    val c = MioColors.from(this, dark)
    val accentContainer = lerp(c.accent, c.bg, 0.84f)
    val errorContainer = lerp(c.danger, c.card, 0.88f)
    return if (dark) {
        materialDarkColorScheme(
            primary = c.accent,
            onPrimary = c.onAccent,
            primaryContainer = accentContainer,
            onPrimaryContainer = c.accent,
            secondary = c.panel,
            onSecondary = c.tx,
            secondaryContainer = c.panel,
            onSecondaryContainer = c.tx2,
            tertiary = c.accent2,
            onTertiary = c.onAccent,
            background = c.bg,
            onBackground = c.tx,
            surface = c.card,
            onSurface = c.tx,
            surfaceVariant = c.panel,
            onSurfaceVariant = c.tx2,
            surfaceContainer = c.card,
            surfaceContainerHigh = c.panel,
            surfaceContainerHighest = c.panel,
            surfaceContainerLow = c.card,
            surfaceContainerLowest = c.bg,
            outline = c.stroke,
            outlineVariant = c.divider,
            error = c.danger,
            onError = Color.White,
            errorContainer = errorContainer,
            onErrorContainer = c.danger,
            scrim = Color.Black,
        )
    } else {
        materialLightColorScheme(
            primary = c.accent,
            onPrimary = c.onAccent,
            primaryContainer = accentContainer,
            onPrimaryContainer = c.accent,
            secondary = c.panel,
            onSecondary = c.tx2,
            secondaryContainer = c.panel,
            onSecondaryContainer = c.tx2,
            tertiary = c.accent2,
            onTertiary = c.tx,
            background = c.bg,
            onBackground = c.tx,
            surface = c.card,
            onSurface = c.tx,
            surfaceVariant = c.panel,
            onSurfaceVariant = c.tx2,
            surfaceContainer = c.card,
            surfaceContainerHigh = c.panel,
            surfaceContainerHighest = c.panel,
            surfaceContainerLow = c.card,
            surfaceContainerLowest = c.bg,
            outline = c.stroke,
            outlineVariant = c.divider,
            error = c.danger,
            onError = Color.White,
            errorContainer = errorContainer,
            onErrorContainer = c.danger,
            scrim = Color.Black,
        )
    }
}