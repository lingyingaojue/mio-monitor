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

/* ============================================================
 * v4.0：Mio 玻璃表面兼容层。
 *
 * 真正的液态玻璃 / 材质回退由 Mochi 的 MochiTheme.materials 决定；
 * 这里保留 Mio 旧调用的表面 API，用语义底色 + 高光边提供稳定的
 * 卡片/壳层容器。旧 Haze / Miuix Backdrop / Prismal 引擎已移除。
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
    val dark = Ink.bg.luminance() < 0.5f
    val alpha = when (role) {
        MioGlassRole.CARD -> 0.38f
        MioGlassRole.CHROME -> 0.72f
        MioGlassRole.DOCK -> 0.66f
        MioGlassRole.INDICATOR -> 0.22f
        MioGlassRole.SHEET -> 0.92f
    } * strength
    val fill = if (dark) Ink.panel else Ink.card
    val interaction = remember { MutableInteractionSource() }
    var surface = modifier
        .clip(shape)
        .background(fill.copy(alpha = (alpha * 1.15f).coerceIn(0f, 1f)))
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (dark) 0.16f else 0.65f),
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
    if (onClick != null) {
        surface = surface.clickable(
            interactionSource = interaction,
            indication = null,
            onClick = onClick,
        )
    }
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
