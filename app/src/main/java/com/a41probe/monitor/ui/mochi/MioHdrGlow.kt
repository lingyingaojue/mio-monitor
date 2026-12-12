package com.a41probe.monitor.ui.mochi

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.a41probe.monitor.ui.theme.ThemeConfig

/**
 * 只给「按住时那层辉光」用的 HDR 映射（v4.1.3-r16）。
 *
 * 背景：0.3.0 的 `hdr(color, strength)` 在 `strength <= 1.0` 时直接原样返回，
 * 所以按钮的 `glow` 颜色必须自己映射到 HDR 扩展空间，按住时才会真正提亮；
 * 容器/文字/图标一律**不变**（不按的时候界面必须和原来一模一样）。
 *
 * 库函数在 Kotlin 侧不可见（元数据里是 internal），这里反射调用一次并缓存；
 * 失败就退回原色，绝不因此崩溃。
 */
object MioHdrGlow {
    /** 浅色模式的增益（>1 才生效）。 */
    const val GAIN_LIGHT = 1.8f

    /** 深色模式的增益（深色底更暗，需要更强的增益）。 */
    const val GAIN_DARK = 2.4f

    private val hdrFn: java.lang.reflect.Method? by lazy {
        runCatching {
            Class.forName("ui.feice.mochi.theme.MochiHdrKt")
                .getMethod("hdr-DxMtmZc", java.lang.Long.TYPE, java.lang.Float.TYPE)
        }.getOrNull()
    }

    /** 纯函数：关闭或透明色原样返回；开启时映射到 HDR 扩展色。 */
    fun map(color: Color, on: Boolean, dark: Boolean): Color {
        if (!on || color.alpha == 0f) return color
        val fn = hdrFn ?: return color
        val gain = if (dark) GAIN_DARK else GAIN_LIGHT
        return runCatching {
            Color((fn.invoke(null, color.value.toLong(), gain) as Long).toULong())
        }.getOrDefault(color)
    }
}

/** Compose 版本：按开关与当前明暗自动取值。 */
@Composable
fun mioGlow(color: Color): Color = MioHdrGlow.map(color, MioHdrConfig.on, ThemeConfig.isDark())
