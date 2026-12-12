package com.a41probe.monitor.ui.mochi

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import ui.feice.mochi.theme.MochiHdr

/**
 * mochi「HDR 高光」开关的持久化 + 进程内状态（v4.1.3）。
 *
 * - 键写在 Mio 主题的 prefs（`mio_theme.xml`）里：`hdr_enabled`，默认关；
 * - 它只影响 mochi 控件的 HDR 高光（[MochiHdr]），**不动** Mio 的玻璃材质、也不写任何系统 HDR 设置；
 * - 内部用 Compose 状态保存，设置页切换后 [MioMochiScope] 里的 `key(MioHdrConfig.on)` 会重建
 *   mochi 子树，让库重新申请一次窗口 HDR（解决「关掉再开失效」）。
 *
 * **v4.1.3-r12**：`MochiHdr.enabled/strength` 在 [set] / [init] 里**同步写入**（不等组合、不等 LaunchedEffect），
 * 保证随后被重建的 `MochiTheme` 在组合时读到的已经是新值。
 */
object MioHdrConfig {
    private const val PREFS = "mio_theme"
    private const val KEY_ENABLED = "hdr_enabled"

    /** HDR 高光强度（0..1，1.0 是库允许的最大提亮）。 */
    private const val HDR_STRENGTH = 1.0f

    /** 进程内状态：设置页写入、[MioMochiScope] 的 key 读取。 */
    private val state = mutableStateOf(false)

    /** 当前是否开启（Compose 可观察）。 */
    val on: Boolean get() = state.value

    /** 从持久化读取初始值并同步给 mochi；进程启动时调用一次（组合之前）。 */
    fun init(ctx: Context) {
        val saved = runCatching {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)
        }.getOrDefault(false)
        state.value = saved
        applyToMochi(saved)
    }

    /** 当前值（持久化 + 进程内状态一致）。 */
    fun enabled(ctx: Context): Boolean = on

    /** 写入开关：先同步给 mochi（立即生效），再更新 Compose 状态触发 mochi 子树重建，最后落盘。 */
    fun set(ctx: Context, on: Boolean) {
        applyToMochi(on)
        state.value = on
        runCatching {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ENABLED, on).apply()
        }
    }

    private fun applyToMochi(on: Boolean) {
        MochiHdr.enabled = on
        if (on) MochiHdr.strength = HDR_STRENGTH
    }
}
