package com.a41probe.monitor.toolbox

import com.a41probe.monitor.data.toolbox.INTERPOLATION_SHARED_DEFAULT
import com.a41probe.monitor.data.toolbox.SharedKeyOwner
import com.a41probe.monitor.data.toolbox.SuperResolutionLevel
import com.a41probe.monitor.data.toolbox.SuperResolutionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SuperResolutionPolicyTest {
    private val originalAbsent = false to null
    private val originalValue = true to "0:"

    @Test
    fun explicitLevelsWinAndInterpolationKeepsDefault() {
        assertEquals("1:0", SuperResolutionPolicy.effectiveValue(true, SuperResolutionLevel.HIGH, false, originalValue))
        assertEquals("2:0", SuperResolutionPolicy.effectiveValue(true, SuperResolutionLevel.EXTREME, true, originalValue))
        assertEquals("2:", SuperResolutionPolicy.effectiveValue(false, SuperResolutionLevel.HIGH, true, originalValue))
        assertEquals("2:", INTERPOLATION_SHARED_DEFAULT)
        assertEquals(SharedKeyOwner.SUPER_RESOLUTION, SuperResolutionPolicy.effectiveOwner(true, true))
        assertEquals(SharedKeyOwner.INTERPOLATION, SuperResolutionPolicy.effectiveOwner(false, true))
        assertEquals(SharedKeyOwner.NONE, SuperResolutionPolicy.effectiveOwner(false, false))
    }

    @Test
    fun turningBothOffRestoresOriginalIncludingAbsent() {
        assertNull(SuperResolutionPolicy.effectiveValue(false, SuperResolutionLevel.EXTREME, false, originalAbsent))
        assertEquals("0:", SuperResolutionPolicy.effectiveValue(false, SuperResolutionLevel.HIGH, false, originalValue))
        assertNull(SuperResolutionPolicy.effectiveValue(false, SuperResolutionLevel.HIGH, false, null))
    }

    @Test
    fun transitionsNeverLetClosedLayerOverrideActiveLayer() {
        // 插帧开着：超分开高清，再关超分应回到插帧的 2:，而不是原始基线。
        var superOn = true
        var interpOn = true
        assertEquals("1:0", SuperResolutionPolicy.effectiveValue(superOn, SuperResolutionLevel.HIGH, interpOn, originalValue))
        superOn = false
        assertEquals("2:", SuperResolutionPolicy.effectiveValue(superOn, SuperResolutionLevel.HIGH, interpOn, originalValue))
        interpOn = false
        assertEquals("0:", SuperResolutionPolicy.effectiveValue(superOn, SuperResolutionLevel.HIGH, interpOn, originalValue))

        // 超分先开再开插帧：插帧不能覆盖显式档；先关插帧，超分仍保持。
        superOn = true
        interpOn = true
        assertEquals("2:0", SuperResolutionPolicy.effectiveValue(superOn, SuperResolutionLevel.EXTREME, interpOn, originalAbsent))
        interpOn = false
        assertEquals("2:0", SuperResolutionPolicy.effectiveValue(superOn, SuperResolutionLevel.EXTREME, interpOn, originalAbsent))
        superOn = false
        assertNull(SuperResolutionPolicy.effectiveValue(superOn, SuperResolutionLevel.EXTREME, interpOn, originalAbsent))
    }

    @Test
    fun currentValueLabelsDoNotConfuseExtremeWithInterpolationDefault() {
        assertEquals("极致超分（2:0）", SuperResolutionPolicy.describeCurrent("2:0"))
        assertEquals("插帧配套（2:）", SuperResolutionPolicy.describeCurrent("2:"))
        assertEquals("高清超分（1:0）", SuperResolutionPolicy.describeCurrent("1:0"))
    }
}
