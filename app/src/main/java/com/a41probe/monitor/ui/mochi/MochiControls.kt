package com.a41probe.monitor.ui.mochi

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.a41probe.monitor.ui.components.InterfaceTexture
import com.a41probe.monitor.ui.components.InterfaceTextureConfig
import com.a41probe.monitor.ui.theme.Ink
import com.a41probe.monitor.ui.theme.ThemeConfig
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiAlign
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonColors
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDropdownDefaults
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiPopoverBox
import ui.feice.mochi.basic.MochiPopoverButton
import ui.feice.mochi.basic.MochiPopoverDefaults
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSegmentedDefaults
import ui.feice.mochi.list.MochiListPickerRow
import ui.feice.mochi.utils.MochiHapticProfile

/* ============================================================
 * mochi 控件封装（v4.1.3 / v4.1.4）
 *
 *  - 颜色一律取自 Mio 的 Ink 令牌（容器 Ink.panel / 文字 Ink.tx / 选中 Ink.accent），
 *    这样纯色 mochi 控件压在 Mio 玻璃页面上，和周围元素是同一套色。
 *  - 分段控件 / 弹出层 / 选择列表自己挂 MioMochiScope；按钮不挂（用显式颜色），
 *    避免几十个按钮各挂一份主题、也避免 mochi 字色漏进玻璃页面。
 *  - 震动：mochi 的 behavior 传 MochiHapticProfile.Off，震动全由 Mio 的 MioHaptics 负责
 *    （例外：0.3.0 的 MochiListPickerRow 不暴露 behavior，下拉时会带一次 mochi 内建轻震）。
 *  - 图标：0.3.0 的 AAR 没有 mochi-icons 的 MochiLucideIcon，也不需要，直接用 Mio 现有的
 *    material-icons 矢量。
 * ============================================================ */

/** 图标按钮直径：mochi 顶栏按钮标准 44dp。 */
private val MochiIconButtonSize: Dp = 44.dp

/** 按钮内图标尺寸：与 Mio 原顶栏图标一致 21dp。 */
private val MochiIconGlyphSize: Dp = 21.dp

/** 分段控件高度（Mio 行内高度）。 */
private val MochiSegmentHeight: Dp = 36.dp

/** 通用按钮最小高度（≥44dp 热区）。 */
private val MioMochiButtonMinHeight: Dp = 44.dp

/** 胶囊圆角（足够大即视觉胶囊）。 */
private val MioMochiPillRadius: Dp = 999.dp

/** 弹出层面板宽度。 */
private val MochiPopoverPanelWidth: Dp = 300.dp

/* ---------------- 图标 ---------------- */

/** mochi 控件里的图标：material 矢量 + Mio 显式色号。 */
@Composable
fun MioMochiIcon(
    imageVector: ImageVector,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    tint: Color = Ink.tx2,
    size: Dp = MochiIconGlyphSize,
) {
    Icon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        tint = tint,
    )
}

/** 语义名版本（本轮只用 settings；其余留给后续轮次）。 */
@Composable
fun MioMochiIcon(
    name: String,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    tint: Color = Ink.tx2,
    size: Dp = MochiIconGlyphSize,
) {
    MioMochiIcon(mioMochiVector(name), contentDescription, modifier, tint, size)
}

/** 语义名 → material 矢量（未知名字回退齿轮）。 */
private fun mioMochiVector(name: String): ImageVector = when (name) {
    "settings", "gear", "cog" -> Icons.Rounded.Settings
    "tune", "sliders" -> Icons.Rounded.Tune
    else -> Icons.Rounded.Settings
}

/* ---------------- 图标按钮 ---------------- */

/**
 * mochi 图标按钮（圆形、实色填充、44dp）：按下放大 + 跟手偏移 + 拖出取消，都由
 * `MochiIconButton` 默认 behavior 提供。
 *
 * @param icon 图标矢量（顶栏齿轮、页面返回箭头等）
 * @param tint 图标颜色（默认 [Ink.tx2]，圆盘底色固定 [Ink.panel]）
 */
@Composable
fun MioMochiIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.Settings,
    tint: Color = Ink.tx2,
) {
    MochiIconButton(
        onClick = onClick,
        modifier = modifier,
        style = MochiButtonStyle.Filled,
        colors = mioMochiButtonColors(Ink.panel, tint),
        size = MochiIconButtonSize,
    ) {
        MioMochiIcon(icon, contentDescription = contentDescription, tint = tint)
    }
}

/* ---------------- 文字按钮 ---------------- */

/**
 * mochi 文字按钮（默认 Filled 实底）。
 *
 * @param containerColor 底色（默认 [Ink.accent]）
 * @param contentColor 文字/图标色（默认 [Ink.onAccent]）
 */
@Composable
fun MioMochiButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: MochiButtonStyle = MochiButtonStyle.Filled,
    containerColor: Color = Ink.accent,
    contentColor: Color = Ink.onAccent,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    MochiButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        style = style,
        colors = mioMochiButtonColors(containerColor, contentColor),
        content = content,
    )
}

/**
 * 通用胶囊文字按钮（v4.1.5，`ProbeButton` 的内部实现）：
 * `accent = true` → 主色实底 + onAccent 文字；`accent = false` → [Ink.panel] 浅底 + [Ink.accent] 文字。
 * 尺寸对齐原按钮：最小高 44dp、左右 16dp 内边距、胶囊圆角、15sp Medium；`modifier` 原样透传
 * （调用方传 `fillMaxWidth()` 的仍然是通栏）。
 *
 * 用显式颜色，不套 `MioMochiScope`：全工程 20 多个按钮不会各挂一份 mochi 主题。
 */
@Composable
fun MioMochiTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    enabled: Boolean = true,
) {
    val container = if (accent) Ink.accent else Ink.panel
    val content = if (accent) Ink.onAccent else Ink.accent
    MochiButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        style = MochiButtonStyle.Filled,
        colors = mioMochiButtonColors(container, content),
        cornerRadius = MioMochiPillRadius,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        minHeight = MioMochiButtonMinHeight,
    ) {
        Text(text, color = content, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * 对话框里的文字按钮（`AlertDialog` 的 confirmButton / dismissButton 槽位）：
 * `accent = true` 主色文字（确定），false 次要色文字（取消）；无底色，尺寸仍 ≥44dp。
 */
@Composable
fun MioMochiDialogTextButton(
    text: String,
    onClick: () -> Unit,
    accent: Boolean = true,
    enabled: Boolean = true,
) {
    val content = if (accent) Ink.accent else Ink.tx2
    MochiButton(
        onClick = onClick,
        enabled = enabled,
        style = MochiButtonStyle.Text,
        colors = mioMochiButtonColors(Color.Transparent, content),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        minHeight = MioMochiButtonMinHeight,
    ) {
        Text(text, color = content, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/* ---------------- 分段选择器 ---------------- */

/**
 * mochi 分段选择器（纯色材质、满宽等分）。
 *
 * [onHoldStart] / [onHoldEnd] 给「按住持续震」用：分段的按压在 Main 阶段就被消费，
 * 所以监听挂 `PointerEventPass.Initial`；下标由 [segmentIndexAt] 换算。
 * 监听挂在**分段控件本身**的 modifier 上（不是外层 Box）：控件满宽后 `size.width`
 * 就是整条轨道宽度、分段等分，换算和视觉一致。
 * 松手 / 取消 / 组合被取消（`finally`）都会调 [onHoldEnd]，不会漏停。
 */
@Composable
fun MioMochiSegmented(
    selectedIndex: Int,
    labels: List<String>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onHoldStart: ((Int) -> Unit)? = null,
    onHoldEnd: (() -> Unit)? = null,
) {
    val items: ImmutableList<String> = remember(labels) { labels.toImmutableList() }
    val holdStart by rememberUpdatedState(onHoldStart)
    val holdEnd by rememberUpdatedState(onHoldEnd)
    val count = labels.size
    val holdModifier = if (onHoldStart == null && onHoldEnd == null) {
        Modifier
    } else {
        // 记住这个 Modifier 实例：每次重组重建 pointerInput 会取消上一次的协程（按住会被打断）
        remember(count) {
            Modifier.pointerInput(count) {
                var held = -1
                try {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pressed = event.changes.firstOrNull { it.pressed }
                            if (pressed != null) {
                                val idx = segmentIndexAt(
                                    x = pressed.position.x,
                                    width = size.width.toFloat(),
                                    count = count,
                                )
                                if (idx != held) {
                                    if (held >= 0) holdEnd?.invoke()
                                    held = idx
                                    holdStart?.invoke(idx)
                                }
                            } else if (held >= 0) {
                                held = -1
                                holdEnd?.invoke()
                            }
                        }
                    }
                } finally {
                    // 组合被取消 / 手势被上层抢走：一定停震
                    if (held >= 0) holdEnd?.invoke()
                }
            }
        }
    }

    MioMochiScope {
        // v4.1.3-r17：按下/拖动时的高光颜色（库用 shadow 这个槽位画滑块辉光），按 HDR 规则取色
        val colors = MochiSegmentedDefaults.colors().copy(
            track = Ink.panel,
            thumb = Ink.card,
            selectedContent = Ink.accent,
            content = Ink.tx2,
            shadow = mioPressGlow(MochiSegmentedDefaults.colors().shadow),
        )
        val behavior = remember {
            MochiSegmentedDefaults.behavior(
                height = MochiSegmentHeight,
                hapticProfile = MochiHapticProfile.Off,
            )
        }
        MochiSegmentedControl(
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            items = items,
            // v4.1.4：四个分段统一满宽（0.3.0 给了固定宽度就等分），居中、左右边缘对齐
            modifier = modifier.fillMaxWidth().then(holdModifier),
            colors = colors,
            behavior = behavior,
        )
    }
}

/**
 * 分段设置行：标题 + 副标题 + mochi 分段选择器（设置页三处老「分段胶囊」的统一替代）。
 * 文字用 Mio 的 `Text` 显式给色号，不让 mochi 的 `LocalTextStyle` 漏出来。
 */
@Composable
fun MioMochiSegmentedRow(
    title: String,
    subtitle: String?,
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onHoldStart: ((Int) -> Unit)? = null,
    onHoldEnd: (() -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, color = Ink.tx, fontSize = 16.sp)
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = Ink.tx2, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.height(10.dp))
        MioMochiSegmented(
            selectedIndex = selectedIndex,
            labels = labels,
            onSelect = onSelect,
            onHoldStart = onHoldStart,
            onHoldEnd = onHoldEnd,
        )
        if (footer != null) {
            Spacer(Modifier.height(6.dp))
            footer()
        }
    }
}

/* ---------------- 选择列表行 ---------------- */

/**
 * mochi 选择列表行（行尾下拉、选项带勾）。
 *
 * 注意：0.3.0 的 `MochiListPickerRow` 不暴露 behavior，下拉时会带一次 mochi 内建轻震，
 * 与 Mio 自己的触感叠加（已知变化，见报告）。
 *
 * @param options 选项文案（顺序即下标）
 */
@Composable
fun MioMochiPickerRow(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val items: ImmutableList<String> = remember(options) { options.toImmutableList() }
    val safeIndex = if (options.isEmpty()) 0 else selectedIndex.coerceIn(0, options.lastIndex)
    Column(modifier.fillMaxWidth()) {
        MioMochiScope {
            MochiListPickerRow(
                title = title,
                options = items,
                selectedIndex = safeIndex,
                onSelect = onSelect,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle,
                color = Ink.tx2,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp),
            )
        }
    }
}

/* ---------------- 弹出层 ---------------- */

/**
 * mochi 弹出层：`buttonContent` 是触发按钮（整行或紧凑胶囊），`panelContent` 是长出来的面板内容。
 *
 * @param buttonColor 触发按钮底色（默认不透明 [Ink.card]）
 * @param buttonContentColor 触发按钮上的文字/图标色
 * @param buttonMinHeight 触发按钮最小高度（设置页行高 56dp、顶栏胶囊 30dp）
 * @param buttonPadding 触发按钮内边距
 * @param panelWidth 面板宽度
 * @param align 面板对齐方向（靠屏幕右侧的触发按钮传 [MochiAlign.End]，避免面板超出右边）
 * @param fillWidth 触发按钮是否铺满可用宽度（整行 true；紧凑胶囊 false）
 */
@Composable
fun MioMochiPopover(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    buttonColor: Color = Ink.card,
    buttonContentColor: Color = Ink.tx,
    buttonMinHeight: Dp = 56.dp,
    buttonPadding: PaddingValues = PaddingValues(),
    panelWidth: Dp = MochiPopoverPanelWidth,
    align: MochiAlign = MochiAlign.Start,
    fillWidth: Boolean = true,
    panelContent: @Composable ColumnScope.() -> Unit,
    buttonContent: @Composable RowScope.() -> Unit,
) {
    MioMochiScope {
        val colors = MochiDropdownDefaults.dropdownColors().copy(
            buttonColor = buttonColor,
            buttonContentColor = buttonContentColor,
            panelColor = Ink.card,
            panelContentColor = Ink.tx,
            selectedColor = Ink.accentSoft,
            selectedContentColor = Ink.accent,
            highlightColor = Ink.panel,
        )
        val behavior = remember(align) {
            MochiDropdownDefaults.behavior(
                hapticProfile = MochiHapticProfile.Off,
                align = align,
            )
        }
        MochiPopoverButton(
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            popover = { panelContent() },
            modifier = modifier.then(if (fillWidth) Modifier.fillMaxWidth() else Modifier),
            width = panelWidth,
            colors = colors,
            behavior = behavior,
            buttonPadding = buttonPadding,
            buttonMinHeight = buttonMinHeight,
            buttonContent = buttonContent,
        )
    }
}

/**
 * 锚点式弹出层（v4.1.3 修复「展开期间触发控件消失」）：
 * 用 `MochiPopoverBox` 而不是 `MochiPopoverButton` —— 锚点（`anchor`）是我们自己的普通控件，
 * 展开时**始终可见**、可以再次点击收起；面板放 `popover` 槽，靠右对齐、不覆盖锚点（`cover = false`）。
 */
@Composable
fun MioMochiAnchorPopover(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    panelWidth: Dp = MochiPopoverPanelWidth,
    align: MochiAlign = MochiAlign.End,
    panelContent: @Composable ColumnScope.() -> Unit,
    anchor: @Composable () -> Unit,
) {
    MioMochiScope {
        // anchor 用透明：0.3.0 的 MochiPopoverBox 会在浮层里按 anchor 颜色画一块覆盖锚点区域的底板，
        // 直接用 Ink.panel 会把调用点自己画的胶囊内容盖住；透明后锚点本体保持可见。
        val colors = MochiPopoverDefaults.colors(
            panel = Ink.card,
            content = Ink.tx,
            anchor = Color.Transparent,
        )
        MochiPopoverBox(
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            popover = { panelContent() },
            modifier = modifier,
            width = panelWidth,
            align = align,
            cover = false,
            colors = colors,
            anchor = anchor,
        )
    }
}

/* ---------------- 配色 ---------------- */

/**
 * 按住辉光的颜色（v4.1.3-r17）。
 *
 * HDR 关：原样返回（不影响现状）。
 * HDR 开：白偏强调色（深色模式用纯白），全透质感再提高不透明度；最后映射到 HDR 扩展色。
 * 只改「按住时那层光」的颜色，容器/文字/图标一律不动。
 */
@Composable
private fun mioPressGlow(base: Color): Color {
    if (!MioHdrConfig.on) return base
    val dark = ThemeConfig.isDark()
    val ultra = InterfaceTextureConfig.current() == InterfaceTexture.FULL_CLEAR
    val tint = if (dark) Color.White else lerp(Ink.accent, Color.White, 0.7f)
    val alpha = if (ultra) 0.55f else 0.38f
    return MioHdrGlow.map(tint.copy(alpha = alpha), on = true, dark = dark)
}

/** Filled 样式的按钮配色换成 Mio 令牌（容器 / 内容 / 禁用态都由调用点指定）。
 *
 * v4.1.3-r17：**只有 `glow`（按住时那层辉光）**按上一条规则取色；容器、文字、禁用态一律原样，
 * 保证不按的时候界面与之前逐像素一致。
 */
@Composable
private fun mioMochiButtonColors(container: Color, content: Color): MochiButtonColors {
    val base = MochiButtonDefaults.colors(MochiButtonStyle.Filled)
    val glow = mioPressGlow(base.glow)
    return remember(base, container, content, glow) {
        base.copy(
            container = container,
            content = content,
            glow = glow,
            disabledContainer = container.copy(alpha = 0.5f),
            disabledContent = content.copy(alpha = 0.38f),
        )
    }
}

/** 弹层/面板里的标题行（左标题右值），文字显式取 Mio 色号。 */
@Composable
fun MioMochiRowLabel(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, color = Ink.tx, fontSize = 16.sp)
        Spacer(Modifier.width(10.dp))
        Text(value, color = Ink.tx2, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * 普通设置行（与 [MioMochiSegmentedRow] 同款留白与字阶）：左标题 + 副标题，右槽位放控件。
 * 用于「只有右边值是 mochi 弹出层触发器」的行（界面动效）。
 */
@Composable
fun MioMochiSettingRow(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink.tx, fontSize = 16.sp)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = Ink.tx2, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
        Spacer(Modifier.width(10.dp))
        trailing()
    }
}
