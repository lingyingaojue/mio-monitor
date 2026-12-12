package com.a41probe.monitor.ui.mochi

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** HDR 辉光映射的纯函数测试（v4.1.3-r16）。 */
class MioHdrGlowTest {

    @Test
    fun offReturnsSameColor() {
        val c = Color(0xFF2B6A5A)
        assertEquals(c, MioHdrGlow.map(c, on = false, dark = false))
        assertEquals(c, MioHdrGlow.map(c, on = false, dark = true))
    }

    @Test
    fun transparentStaysTransparent() {
        val c = Color.Transparent
        assertEquals(c, MioHdrGlow.map(c, on = true, dark = false))
    }

    @Test
    fun gainsAreAboveOne() {
        // 库的 hdr(color, strength) 在 strength <= 1 时原样返回，所以增益必须 > 1
        assertTrue(MioHdrGlow.GAIN_LIGHT > 1f)
        assertTrue(MioHdrGlow.GAIN_DARK > MioHdrGlow.GAIN_LIGHT)
    }

    @Test
    fun onNeverCrashesAndKeepsAlphaOpaque() {
        // 反射可用时返回映射色，不可用时退回原色；两种都不应崩溃
        val c = Color(0xFFFFFFFF)
        val mapped = MioHdrGlow.map(c, on = true, dark = false)
        assertTrue(mapped.alpha > 0f)
    }
}
