package com.a41probe.monitor.ui.mochi

import com.a41probe.monitor.ui.components.HapticLevel
import com.a41probe.monitor.ui.components.InterfaceTexture
import com.a41probe.monitor.ui.theme.ArtworkSize
import com.a41probe.monitor.ui.theme.Palettes
import com.a41probe.monitor.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * mochi 控件映射的纯 JVM 单测：枚举 ↔ 列表下标互转、未知 id / 越界回退。
 * 对应开发计划里的「单测：新增纯函数映射测试」。
 */
class MochiMappingTest {

    @Test
    fun modeIndexFollowsDeclarationOrder() {
        assertEquals(0, indexOfMode(ThemeMode.SYSTEM))
        assertEquals(1, indexOfMode(ThemeMode.LIGHT))
        assertEquals(2, indexOfMode(ThemeMode.DARK))
    }

    @Test
    fun modeIndexFromIdFallsBackToZero() {
        assertEquals(2, indexOfModeId("dark"))
        assertEquals(1, indexOfModeId("light"))
        assertEquals(0, indexOfModeId("system"))
        assertEquals("未知 id 回退跟随系统", 0, indexOfModeId("sepia"))
        assertEquals("null 回退跟随系统", 0, indexOfModeId(null))
    }

    @Test
    fun modeAtOutOfRangeFallsBackToSystem() {
        assertEquals(ThemeMode.SYSTEM, modeAt(0))
        assertEquals(ThemeMode.LIGHT, modeAt(1))
        assertEquals(ThemeMode.DARK, modeAt(2))
        assertEquals(ThemeMode.SYSTEM, modeAt(-1))
        assertEquals(ThemeMode.SYSTEM, modeAt(99))
    }

    @Test
    fun artworkIndexAndOutOfRange() {
        assertEquals(0, indexOfArtwork(ArtworkSize.OFF))
        assertEquals(1, indexOfArtwork(ArtworkSize.SMALL))
        assertEquals(2, indexOfArtwork(ArtworkSize.MEDIUM))
        assertEquals(3, indexOfArtwork(ArtworkSize.LARGE))
        assertEquals("越界回退中号", ArtworkSize.MEDIUM, artworkAt(99))
        assertEquals("负数回退中号", ArtworkSize.MEDIUM, artworkAt(-1))
        assertEquals(ArtworkSize.OFF, artworkAt(0))
        assertEquals(ArtworkSize.LARGE, artworkAt(3))
    }

    @Test
    fun hapticIndexAndOutOfRange() {
        assertEquals(0, indexOfHaptic(HapticLevel.LIGHT))
        assertEquals(1, indexOfHaptic(HapticLevel.MEDIUM))
        assertEquals(2, indexOfHaptic(HapticLevel.HEAVY))
        assertEquals("越界回退中档", HapticLevel.MEDIUM, hapticAt(42))
        assertEquals(HapticLevel.LIGHT, hapticAt(0))
    }

    @Test
    fun textureIndexAndOutOfRange() {
        assertEquals(0, indexOfTexture(InterfaceTexture.OFF))
        assertEquals(1, indexOfTexture(InterfaceTexture.MIO_SIMPLE))
        assertEquals(2, indexOfTexture(InterfaceTexture.FULL_CLEAR))
        assertEquals("越界回退全透", InterfaceTexture.FULL_CLEAR, textureAt(99))
        assertEquals("负数回退全透", InterfaceTexture.FULL_CLEAR, textureAt(-5))
        assertEquals(InterfaceTexture.OFF, textureAt(0))
    }

    @Test
    fun paletteIndexFallsBackToFirstForUnknownId() {
        val list = Palettes.ALL
        assertEquals(2, indexOfPalette("haze", list))
        assertEquals(0, indexOfPalette("azure", list))
        assertEquals("未知 id 回退首项", 0, indexOfPalette("no-such-palette", list))
        assertEquals("null 回退首项", 0, indexOfPalette(null, list))
        assertEquals("空列表回退 0", 0, indexOfPalette("haze", emptyList()))
    }

    @Test
    fun paletteAtClampsToFirstAndHandlesEmpty() {
        val list = Palettes.ALL
        assertEquals(list[0], paletteAt(0, list))
        assertEquals(list[list.lastIndex], paletteAt(list.lastIndex, list))
        assertEquals("越界回退首项", list[0], paletteAt(99, list))
        assertEquals("负数回退首项", list[0], paletteAt(-3, list))
        assertNull(paletteAt(0, emptyList()))
    }

    @Test
    fun schemeKeyColorUsesPaletteAccent() {
        assertEquals(Palettes.MINT.accent, schemeKeyColor(Palettes.MINT))
        assertEquals(Palettes.WISTERIA.accent, schemeKeyColor(Palettes.WISTERIA))
        for (p in Palettes.ALL) {
            assertEquals(p.accent, schemeKeyColor(p))
        }
    }

    /* ---------------- 分段控件：按住持续震的段下标换算 ---------------- */

    @Test
    fun segmentIndexMapsXToSegment() {
        // 3 段、宽 300px：每段 100px，左闭右开
        assertEquals(0, segmentIndexAt(0.1f, 300f, 3))
        assertEquals(0, segmentIndexAt(99.9f, 300f, 3))
        assertEquals(1, segmentIndexAt(100f, 300f, 3))
        assertEquals(1, segmentIndexAt(199.9f, 300f, 3))
        assertEquals(2, segmentIndexAt(200f, 300f, 3))
        assertEquals(2, segmentIndexAt(299.9f, 300f, 3))
    }

    @Test
    fun segmentIndexClampsOutOfRangeAndDegenerateInputs() {
        assertEquals("左侧越界钳到第 0 段", 0, segmentIndexAt(-20f, 300f, 3))
        assertEquals("右边界钳到最后一段", 2, segmentIndexAt(300f, 300f, 3))
        assertEquals("远超右边界钳到最后一段", 2, segmentIndexAt(9999f, 300f, 3))
        assertEquals("宽度为 0 回退 0", 0, segmentIndexAt(10f, 0f, 3))
        assertEquals("宽度为负回退 0", 0, segmentIndexAt(10f, -5f, 3))
        assertEquals("段数为 0 回退 0", 0, segmentIndexAt(10f, 300f, 0))
        assertEquals("坐标 NaN 回退 0", 0, segmentIndexAt(Float.NaN, 300f, 3))
        assertEquals("宽度 NaN 回退 0", 0, segmentIndexAt(10f, Float.NaN, 3))
        assertEquals("单段永远命中 0", 0, segmentIndexAt(199f, 300f, 1))
    }

    @Test
    fun segmentIndexHitsEverySegmentAtItsCenter() {
        // 配色预设 6 段（取 label 前两字：晴空/薄荷/雾天/暖奶/浅草/紫藤——「雾天青」不是「霁天」）
        val labels = Palettes.ALL.map { it.label.take(2) }
        assertEquals(
            listOf("晴空", "薄荷", "雾天", "暖奶", "浅草", "紫藤"),
            labels,
        )
        val width = 360f
        labels.indices.forEach { i ->
            val centerX = width / labels.size * (i + 0.5f)
            assertEquals("第 $i 段中心应命中第 $i 段", i, segmentIndexAt(centerX, width, labels.size))
        }
        // 4 段（角色立绘）与 3 段（触感强度 / 界面质感）同样成立
        for (count in intArrayOf(3, 4)) {
            for (i in 0 until count) {
                val centerX = width / count * (i + 0.5f)
                assertEquals("$count 段控件第 $i 段中心", i, segmentIndexAt(centerX, width, count))
            }
        }
    }
}
