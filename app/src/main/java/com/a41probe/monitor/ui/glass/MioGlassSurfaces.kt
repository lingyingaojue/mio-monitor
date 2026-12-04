package com.a41probe.monitor.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.a41probe.monitor.ui.theme.Ink
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.MochiGlassSurface
import ui.feice.mochi.theme.MochiGlass
import ui.feice.mochi.theme.MochiGlassDefaults
import ui.feice.mochi.theme.MochiTheme

/* ============================================================
 * v4.1：Mio 玻璃表面接入 mochi-compose 的真实材质。
 *
 * - CARD / CHROME / DOCK / SHEET / INDICATOR 分别映射到 Mochi 的
 *   Regular / bar / control / sheet 材质；
 * - MochiTheme.materials 为 null（玻璃关闭 / 低版本）时退回纯色表面；
 * - 旧调用签名保持不变，页面无需感知材质实现。
 * ============================================================ */

@Composable
fun MioGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape,
    role: MioGlassRole,
    strength: Float = 1f,
    progress: Float? = null,
    progressProvider: (() -> Float)? = null,
    sampling: MioGlassSampling? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val materials = MochiTheme.materials
    val material = when (role) {
        MioGlassRole.CARD -> if (materials.anyGlass) MochiGlassDefaults.Regular else null
        MioGlassRole.CHROME, MioGlassRole.DOCK -> materials.bar
        MioGlassRole.INDICATOR -> materials.control
        MioGlassRole.SHEET -> materials.sheet
    }
    val interaction = remember { MutableInteractionSource() }
    val clickableModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interaction,
            indication = null,
            onClick = onClick,
        )
    } else {
        Modifier
    }
    if (material != null) {
        MochiGlassSurface(
            modifier = modifier.then(clickableModifier),
            material = material,
            backdrop = LocalMochiBackdrop.current,
            cornerRadius = when (role) {
                MioGlassRole.CARD -> 16.dp
                MioGlassRole.CHROME -> 22.dp
                MioGlassRole.DOCK -> 32.dp
                MioGlassRole.INDICATOR -> 22.dp
                MioGlassRole.SHEET -> 32.dp
            },
            interactionSource = if (onClick != null) interaction else null,
            content = content,
        )
        return
    }

    // Mochi 玻璃关闭 / 无背板时的纯色回退。
    val dark = Ink.bg.luminance() < 0.5f
    val fill = if (dark) Ink.panel else Ink.card
    var surface = modifier
        .clip(shape)
        .background(fill.copy(alpha = 0.94f))
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (dark) 0.14f else 0.55f),
                    Color.White.copy(alpha = 0.02f),
                ),
            ),
            shape = shape,
        )
        .shadow(
            elevation = if (role == MioGlassRole.CARD) 6.dp else 10.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.16f),
            spotColor = Color.Black.copy(alpha = 0.20f),
        )
        .then(clickableModifier)
    Box(surface, content = content)
}

@Composable
fun MioGlassCircle(
    modifier: Modifier = Modifier,
    role: MioGlassRole = MioGlassRole.CHROME,
    size: Dp = 40.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    MioGlassSurface(
        modifier = modifier.size(size),
        shape = CircleShape,
        role = role,
        onClick = onClick,
        content = content,
    )
}

@Composable
fun MioGlassSheetSurface(
    modifier: Modifier = Modifier,
    shape: Shape,
    content: @Composable BoxScope.() -> Unit,
) {
    MioGlassSurface(
        modifier = modifier,
        shape = shape,
        role = MioGlassRole.SHEET,
        content = content,
    )
}

fun Modifier.mioGlassLensEdge(shape: Shape, alpha: Float): Modifier {
    if (alpha <= 0.001f) return this
    return this.border(
        width = 1.dp,
        color = Color.White.copy(alpha = alpha.coerceIn(0f, 1f)),
        shape = shape,
    )
}

fun Modifier.mioGlassSheen(alpha: Float): Modifier {
    if (alpha <= 0.001f) return this
    return this.drawWithContent {
        drawContent()
        drawRect(
            Brush.linearGradient(
                0f to Color.White.copy(alpha = alpha.coerceIn(0f, 1f)),
                0.45f to Color.Transparent,
                start = Offset(0f, 0f),
                end = Offset(size.width * 0.8f, size.height * 1.1f),
            ),
        )
    }
}

fun Modifier.mioGlassGloss(
    shape: Shape,
    lightAlpha: Float = 0.45f,
    sheenAlpha: Float = 0.10f,
): Modifier = this
    .border(
        width = 1.dp,
        brush = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = lightAlpha), Color.White.copy(alpha = 0.02f)),
        ),
        shape = shape,
    )
    .mioGlassSheen(sheenAlpha)

private fun Color.luminance(): Float =
    (0.2126f * red + 0.7152f * green + 0.0722f * blue)

@Suppress("unused")
private fun materialOrNull(m: MochiGlass?): MochiGlass? = m
