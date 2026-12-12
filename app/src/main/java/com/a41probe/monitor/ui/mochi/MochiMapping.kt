package com.a41probe.monitor.ui.mochi

import androidx.compose.ui.graphics.Color
import com.a41probe.monitor.ui.components.HapticLevel
import com.a41probe.monitor.ui.components.InterfaceTexture
import com.a41probe.monitor.ui.theme.ArtworkSize
import com.a41probe.monitor.ui.theme.Palette
import com.a41probe.monitor.ui.theme.ThemeMode

/* ============================================================
 * Mio ↔ mochi 控件映射（v4.1.3）
 *
 * 这里只放**纯 Kotlin 映射函数**：没有 Compose 调用、没有 Android 依赖，
 * 方便 JVM 单测覆盖，也方便后续轮次的设置页直接复用（选择列表/标签栏/分段控件
 * 都要「枚举 ↔ 下标」互转）。
 *
 * 约定：
 *  - `indexOfXxx(...)`：返回该值在对应选项列表里的下标；拿不到（未知 id 等）回退 0；
 *  - `xxxAt(index)`：返回下标对应的值；越界回退到该类「安全默认」（见各函数说明）。
 * ============================================================ */

/** 明暗模式在「跟随系统 / 浅色 / 深色」列表里的下标；未知值回退 0（跟随系统）。 */
fun indexOfMode(mode: ThemeMode): Int =
    ThemeMode.entries.indexOf(mode).let { if (it >= 0) it else 0 }

/** 持久化的明暗模式 id → 列表下标；未知 / null 回退 0（跟随系统）。 */
fun indexOfModeId(id: String?): Int = indexOfMode(ThemeMode.of(id))

/** 列表下标 → 明暗模式；越界回退 [ThemeMode.SYSTEM]（= 下标 0）。 */
fun modeAt(index: Int): ThemeMode =
    ThemeMode.entries.getOrElse(index) { ThemeMode.SYSTEM }

/** 角色立绘档位在「关闭 / 小 / 中 / 大」列表里的下标；未知值回退 0。 */
fun indexOfArtwork(size: ArtworkSize): Int =
    ArtworkSize.entries.indexOf(size).let { if (it >= 0) it else 0 }

/** 列表下标 → 立绘档位；越界回退 [ArtworkSize.MEDIUM]（不把立绘意外关掉）。 */
fun artworkAt(index: Int): ArtworkSize =
    ArtworkSize.entries.getOrElse(index) { ArtworkSize.MEDIUM }

/** 触感强度在「轻 / 中 / 重」列表里的下标；未知值回退 0。 */
fun indexOfHaptic(level: HapticLevel): Int =
    HapticLevel.entries.indexOf(level).let { if (it >= 0) it else 0 }

/** 列表下标 → 触感强度；越界回退 [HapticLevel.MEDIUM]（设置页默认档）。 */
fun hapticAt(index: Int): HapticLevel =
    HapticLevel.entries.getOrElse(index) { HapticLevel.MEDIUM }

/** 界面质感在「关闭 / Mio 简版 / 全透」列表里的下标；未知值回退 0。 */
fun indexOfTexture(texture: InterfaceTexture): Int =
    InterfaceTexture.entries.indexOf(texture).let { if (it >= 0) it else 0 }

/** 列表下标 → 界面质感；越界回退 [InterfaceTexture.FULL_CLEAR]（Mio 默认全透玻璃）。 */
fun textureAt(index: Int): InterfaceTexture =
    InterfaceTexture.entries.getOrElse(index) { InterfaceTexture.FULL_CLEAR }

/** 配色预设 id 在给定预设列表里的下标；未知 / null 回退 0（列表首项）。 */
fun indexOfPalette(id: String?, list: List<Palette>): Int {
    if (list.isEmpty()) return 0
    val found = list.indexOfFirst { it.id == id }
    return if (found >= 0) found else 0
}

/** 列表下标 → 配色预设；空列表或越界回退列表首项（空列表返回 null）。 */
fun paletteAt(index: Int, list: List<Palette>): Palette? =
    if (list.isEmpty()) null else list.getOrElse(index) { list.first() }

/** mochi 主题的种子色：取配色预设的强调色（mochi 自己由种子色派生全套 MD3 角色）。 */
fun schemeKeyColor(palette: Palette): Color = palette.accent

/**
 * 分段控件里「手指 x 坐标 → 段下标」的换算（按住持续震用）。
 *
 * 规则：把控件宽度等分成 [count] 段，左闭右开；宽度/段数为 0 或坐标非有限值时回退 0；
 * 超出右侧（x ≥ width）钳到最后一段，左侧同样钳到第 0 段。
 *
 * @param x 相对控件左边的 x（px）
 * @param width 控件宽度（px）
 * @param count 段数
 */
fun segmentIndexAt(x: Float, width: Float, count: Int): Int {
    if (count <= 0) return 0
    if (!width.isFinite() || width <= 0f) return 0
    if (!x.isFinite()) return 0
    if (x <= 0f) return 0
    if (x >= width) return count - 1
    val raw = (x / width * count).toInt()
    return raw.coerceIn(0, count - 1)
}
