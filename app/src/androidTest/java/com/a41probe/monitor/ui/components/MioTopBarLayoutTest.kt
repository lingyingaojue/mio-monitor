package com.a41probe.monitor.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 顶栏齿轮必须由布局约束定位，不能依赖某一台设备上调出来的像素位移。
 *
 * 用不同的逻辑宽度、像素密度和字体缩放渲染真实顶栏，检查按钮结束边距、徽章间距
 * 和图标同心；宽屏只允许身份区变宽，不允许齿轮被推离结束侧。
 */
@RunWith(AndroidJUnit4::class)
class MioTopBarLayoutTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private data class ViewportCase(
        val width: Dp,
        val density: Float,
        val fontScale: Float,
    ) {
        override fun toString(): String =
            "${width.value}dp, density=$density, fontScale=$fontScale"
    }

    private val cases = listOf(
        ViewportCase(320.dp, 2f, 1.3f),
        ViewportCase(320.dp, 3.5f, 1f),
        ViewportCase(360.dp, 3f, 1.3f),
        ViewportCase(411.dp, 2.625f, 1f),
        ViewportCase(411.dp, 3.5f, 1.3f),
        ViewportCase(600.dp, 2f, 1f),
        ViewportCase(600.dp, 2f, 1.3f),
    )

    private fun near(
        label: String,
        expected: Dp,
        actual: Dp,
        tolerance: Dp,
    ) {
        assertEquals(label, expected.value.toDouble(), actual.value.toDouble(), tolerance.value.toDouble() + 1e-3)
    }

    private fun verifyGeometry(case: ViewportCase) {
        val pixel = 1f / case.density
        val tolerance = pixel.dp
        val tag = case.toString()

        val root = composeRule.onNodeWithTag(MioTopBarRootTag).getUnclippedBoundsInRoot()
        val button = composeRule.onNodeWithTag(MioTopBarSettingsTag).getUnclippedBoundsInRoot()
        val icon = composeRule.onNodeWithContentDescription("设置", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val badges = composeRule.onNodeWithTag(MioTopBarBadgesTag).getUnclippedBoundsInRoot()

        near("$tag：顶栏宽度", case.width, root.right - root.left, tolerance)
        near("$tag：按钮宽度应为 44dp", 44.dp, button.right - button.left, tolerance)
        near("$tag：按钮高度应为 44dp", 44.dp, button.bottom - button.top, tolerance)
        assertTrue("$tag：按钮左缘越过顶栏\nroot=$root\nbutton=$button", button.left >= root.left - tolerance)
        assertTrue("$tag：按钮右缘越过顶栏\nroot=$root\nbutton=$button", button.right <= root.right + tolerance)
        near("$tag：按钮结束边距应为 12dp", root.right - 12.dp, button.right, tolerance)
        near("$tag：徽章与按钮的间距应为 8dp", button.left - 8.dp, badges.right, tolerance)
        assertTrue("$tag：徽章不应覆盖按钮\nbadges=$badges\nbutton=$button", badges.right <= button.left - 6.dp)

        near("$tag：图标宽度应为 21dp", 21.dp, icon.right - icon.left, tolerance)
        near("$tag：图标高度应为 21dp", 21.dp, icon.bottom - icon.top, tolerance)
        near(
            "$tag：图标与按钮的水平中心应重合",
            (button.left + button.right) / 2f,
            (icon.left + icon.right) / 2f,
            tolerance,
        )
        near(
            "$tag：图标与按钮的垂直中心应重合",
            (button.top + button.bottom) / 2f,
            (icon.top + icon.bottom) / 2f,
            tolerance,
        )
    }

    @Test
    fun gearStaysAnchoredAcrossViewports() {
        val viewport = mutableStateOf(cases.first())

        composeRule.setContent {
            val case = viewport.value
            CompositionLocalProvider(LocalDensity provides Density(case.density, case.fontScale)) {
                Box(
                    modifier = Modifier
                        .requiredWidth(case.width)
                        .background(Color.White),
                ) {
                    MioTopBar(
                        model = "V2463A-EXTRA-LONG-DEVICE-MODEL",
                        authorized = true,
                        serviceUp = true,
                        rootAvailable = false,
                        lastSuccessAt = System.currentTimeMillis() + 60_000L,
                        onStatusClick = {},
                        onSettingsClick = {},
                    )
                }
            }
        }

        cases.forEach { case ->
            composeRule.runOnIdle { viewport.value = case }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("实时").fetchSemanticsNode()
            verifyGeometry(case)
        }
    }

    @Test
    fun gearStillOpensSettings() {
        var clicks = 0
        val viewport = ViewportCase(320.dp, 2f, 1f)

        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(viewport.density, viewport.fontScale)) {
                Box(Modifier.requiredWidth(viewport.width).background(Color.White)) {
                    MioTopBar(
                        model = "V2463A",
                        authorized = true,
                        serviceUp = true,
                        rootAvailable = false,
                        lastSuccessAt = System.currentTimeMillis() + 60_000L,
                        onStatusClick = {},
                        onSettingsClick = { clicks += 1 },
                    )
                }
            }
        }

        composeRule.onNodeWithTag(MioTopBarSettingsTag).performClick()
        composeRule.runOnIdle {
            assertEquals("设置按钮的点击回调不应受布局调整影响", 1, clicks)
        }
    }
}
