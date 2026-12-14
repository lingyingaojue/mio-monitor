package com.a41probe.monitor.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.a41probe.monitor.ui.glass.DockBottomGap
import com.a41probe.monitor.ui.glass.DockHeight
import com.a41probe.monitor.ui.glass.DockHorizontalInset
import com.a41probe.monitor.ui.glass.DockTopGap
import com.a41probe.monitor.ui.glass.LocalMioChromeBackdrop
import com.a41probe.monitor.ui.glass.LocalMioGlass
import com.a41probe.monitor.ui.glass.MioGlassRole
import com.a41probe.monitor.ui.glass.MioGlassSurface
import com.a41probe.monitor.ui.glass.TopBarHeight
import com.a41probe.monitor.ui.glass.mioGlassGloss
import com.a41probe.monitor.ui.mochi.MioMochiAnchorPopover
import com.a41probe.monitor.ui.mochi.MioMochiIconButton
import com.a41probe.monitor.ui.mochi.MioMochiScope
import com.a41probe.monitor.ui.mochi.PrivPopoverPanel
import com.a41probe.monitor.ui.theme.Ink
import kotlinx.coroutines.delay
import ui.feice.mochi.basic.MochiAlign

/** 底部导航项：图标 + 文案（BiliPai 底部 dock 的 5 项结构） */
data class MioTabItem(val label: String, val icon: ImageVector)

/** 仪器测试用来定位顶栏根布局的语义标记。 */
internal const val MioTopBarRootTag = "mio-top-bar"

/** 仪器测试用来定位设置按钮的语义标记。 */
internal const val MioTopBarSettingsTag = "mio-top-bar-settings"

/** 仪器测试用来定位尾端徽章组的语义标记。 */
internal const val MioTopBarBadgesTag = "mio-top-bar-badges"

/**
 * 主 tab 顶栏（v3.1 真玻璃）：
 * 悬浮在内容之上，内容从状态栏下方穿过；滚动时模糊/着色逐渐增强（progress 0→1）。
 * 结构：品牌 + 机型 + 提权/新鲜度 chips + 设置齿轮。
 */
@Composable
fun MioTopBar(
    model: String,
    authorized: Boolean,
    serviceUp: Boolean,
    rootAvailable: Boolean,
    lastSuccessAt: Long,
    onStatusClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val host = LocalMioGlass.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000)
        }
    }
    val ageMs = if (lastSuccessAt > 0) (nowMs - lastSuccessAt).coerceAtLeast(0) else Long.MAX_VALUE
    val fresh = ageMs < 3000
    val animScale = rememberAnimatorScale()

    // v4.1.3：权限徽章 = mochi 弹出层（面板开关状态放在顶栏这一层，跨秒重组不丢）
    var privOpen by remember { mutableStateOf(false) }
    val privLabel = when {
        rootAvailable -> "Root"
        authorized -> "Shizuku"
        serviceUp -> "待授权"
        else -> "免提权"
    }
    val privDot = when {
        rootAvailable -> Ink.warn
        authorized -> Ink.ok
        serviceUp -> Ink.warn
        else -> Ink.off
    }
    // 原 PrivGuideSheet 主按钮的四种文案，迁到这里当「当前状态一句」
    val privStatus = when {
        rootAvailable -> "Root 已激活 · 全参数可读"
        authorized -> "Shizuku 已激活 · 前往设置查看"
        serviceUp -> "服务运行中 · 立即去授权"
        else -> "前往设置页发起授权"
    }

    MioGlassSurface(
        modifier = modifier.fillMaxWidth().height(statusTop + TopBarHeight),
        shape = RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp),
        role = MioGlassRole.CHROME,
        // 液态分支在 draw 阶段读进度，避免滚动时每个像素重组并重建 effect 链
        progressProvider = { host?.chromeProgress ?: 0f },
    ) {
        // 状态栏区域保护：玻璃之上再压一层向下渐隐的底色，确保状态栏图标可读
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(statusTop)
                .background(
                    Brush.verticalGradient(
                        0f to Ink.bg.copy(alpha = 0.55f),
                        1f to Color.Transparent,
                    ),
                ),
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .testTag(MioTopBarRootTag)
                .padding(top = statusTop, start = 16.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 身份区吃掉所有弹性空间；机车型号最多占满这里，放不下时省略，
            // 不再用未填满的 weight 或事后 offset 影响尾端操作的位置。
            Row(
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Mio 澪",
                    color = Ink.tx,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp,
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    model,
                    color = Ink.tx3,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            Row(
                modifier = Modifier.testTag(MioTopBarBadgesTag),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // v4.1.3：权限徽章 = 胶囊做锚点 + mochi 锚点式弹出层。
                // 注意：0.3.0 的 MochiPopoverBox 在展开时会连同 anchor 槽的内容一起隐藏，
                // 所以这里放「同尺寸的透明占位」给 mochi 定位，真正可见的胶囊画在上面一层，
                // 展开期间徽章始终可见、可再次点击收起。
                Box {
                    MioMochiAnchorPopover(
                        expanded = privOpen,
                        onExpandedChange = { privOpen = it },
                        align = MochiAlign.End,
                        panelContent = {
                            PrivPopoverPanel(
                                statusText = privStatus,
                                onGoSettings = {
                                    privOpen = false
                                    onStatusClick()
                                },
                            )
                        },
                    ) {
                        PrivBadgePill(
                            label = privLabel,
                            dot = privDot,
                            onClick = null,
                            invisible = true,
                        )
                    }
                    PrivBadgePill(
                        label = privLabel,
                        dot = privDot,
                        onClick = { privOpen = !privOpen },
                        invisible = false,
                    )
                }
                val stale = !fresh && ageMs != Long.MAX_VALUE && ageMs > 10_000
                val badgeAlpha = if (stale && animScale > 0f) {
                    val tr = rememberInfiniteTransition(label = "staleTop")
                    tr.animateFloat(
                        initialValue = 0.45f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            tween(durationMillis = 600),
                            RepeatMode.Reverse,
                        ),
                        label = "blinkTop",
                    ).value
                } else 1f
                DotBadge(
                    if (fresh) Ink.ok else Ink.warn,
                    when {
                        ageMs == Long.MAX_VALUE -> "启动中"
                        fresh -> "实时"
                        else -> "停更 ${ageMs / 1000}s"
                    },
                    alpha = badgeAlpha,
                )
            }
            Spacer(Modifier.width(8.dp))
            // 齿轮与徽章组成尾端操作区，由 Row 的正常布局流锚定在结束侧 12dp；
            // 不同屏宽只改变身份区的空白，不再依赖针对某台设备标定的位移。
            MioMochiScope {
                MioMochiIconButton(
                    onClick = onSettingsClick,
                    contentDescription = "设置",
                    modifier = Modifier.testTag(MioTopBarSettingsTag),
                    icon = Icons.Rounded.Settings,
                    tint = Ink.tx2,
                )
            }
        }
    }
}

/**
 * 底部导航栏（v3.4）：
 *
 *  - API 33+ 且玻璃完整档：**直接渲染 BiliPai 原版 FloatingBottomBar**（见 MioBiliPaiBottomBar，
 *    vendor 自 BiliPai v0.7.8：壳体玻璃 / 液态指示器 / 拖拽选择 / 重力高光全部为原码）；
 *  - 其它情况（API<33、简约/关闭档，或用户在设置里切回 Mio 简版）：Mio 简版 Haze 玻璃 dock。
 */
@Composable
fun MioBottomDock(
    items: List<MioTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val backdrop = LocalMioChromeBackdrop.current
    if (backdrop != null && BottomBarStyleConfig.current() == BottomBarStyle.BILIPAI) {
        MioBiliPaiBottomBar(
            items = items,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            modifier = modifier,
        )
        return
    }

    // ---- Mio 简版降级 dock（v3.2 Haze 材质）----
    val animScale = rememberAnimatorScale()
    val haptics = rememberHaptics()
    val pos by animateFloatAsState(
        targetValue = selectedIndex.coerceIn(0, items.lastIndex).toFloat(),
        animationSpec = tween(
            durationMillis = if (animScale > 0f) Motion.indicatorMs else 0,
            easing = Motion.easing,
        ),
        label = "dockIndicator",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                start = DockHorizontalInset,
                end = DockHorizontalInset,
                top = DockTopGap,
                bottom = DockBottomGap,
            ),
    ) {
        MioGlassSurface(
            modifier = Modifier.fillMaxWidth().height(DockHeight),
            shape = RoundedCornerShape(32.dp),
            role = MioGlassRole.DOCK,
        ) {
            Box(Modifier.fillMaxSize()) {
                // 选中胶囊：主题色半透明玻璃 + 高光边（降级路径不再叠第二层模糊/形变）
                val frac = 1f / items.size
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(frac)
                        .graphicsLayer { translationX = pos * size.width }
                        .padding(horizontal = 7.dp, vertical = 7.dp)
                        .clip(RoundedCornerShape(25.dp))
                        .background(Ink.accent.copy(alpha = 0.20f))
                        .mioGlassGloss(
                            RoundedCornerShape(25.dp),
                            lightAlpha = 0.32f,
                            sheenAlpha = 0.10f,
                        ),
                )
                Row(Modifier.fillMaxSize()) {
                    items.forEachIndexed { i, item ->
                        val active = i == selectedIndex
                        val interaction = remember { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        val itemScale by animateFloatAsState(
                            targetValue = if (pressed) 0.92f else 1f,
                            animationSpec = tween(
                                durationMillis = if (pressed) 90 else 170,
                                easing = Motion.easing,
                            ),
                            label = "dockItemScale",
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    scaleX = itemScale
                                    scaleY = itemScale
                                }
                                .clickable(
                                    interactionSource = interaction,
                                    indication = null,
                                ) {
                                    if (i != selectedIndex) haptics.tick()
                                    onSelect(i)
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    item.icon,
                                    contentDescription = null,
                                    tint = Color.Black.copy(alpha = if (active) 0.22f else 0.14f),
                                    modifier = Modifier
                                        .size(21.dp)
                                        .graphicsLayer { translationY = 0.7.dp.toPx() },
                                )
                                Icon(
                                    item.icon,
                                    contentDescription = item.label,
                                    tint = if (active) Ink.accent else Ink.tx2,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                item.label,
                                color = if (active) Ink.accent else Ink.tx2,
                                fontSize = 10.5.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                style = TextStyle(
                                    shadow = Shadow(
                                        color = Color.Black.copy(
                                            alpha = if (Ink.bg.luminance() < 0.5f) 0.45f else 0.18f,
                                        ),
                                        offset = Offset(0f, 1f),
                                        blurRadius = 2.5f,
                                    ),
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 顶栏权限胶囊：圆点 + 状态文字。
 *
 * [invisible] = true 的那份给 mochi 的锚点槽做定位用（0.3.0 的 MochiPopoverBox 展开时会隐藏
 * 锚点内容，所以可见的胶囊由调用点画在它上面一层）；[onClick] 为 null 时不接收点击。
 */
@Composable
private fun PrivBadgePill(
    label: String,
    dot: Color,
    onClick: (() -> Unit)?,
    invisible: Boolean,
) {
    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 30.dp)
            .then(if (invisible) Modifier.alpha(0f) else Modifier)
            .clip(CircleShape)
            .background(Ink.panel)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dot),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            color = Ink.tx,
            fontSize = 11.sp,
            maxLines = 1,
        )
    }
}
