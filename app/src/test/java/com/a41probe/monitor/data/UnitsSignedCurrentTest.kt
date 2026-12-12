package com.a41probe.monitor.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** v4.1.4 电流符号换算单测：BatteryManager 兜底口径（充电正 / 放电负）。
 *  |raw| > 10_000 → µA÷1e6，否则 mA÷1e3；|A| > 12 视为脏数据 → null；0 保留 0.0。 */
class UnitsSignedCurrentTest {

    private val eps = 1e-9

    @Test
    fun positiveMicroAmpCharging() {
        assertEquals(0.126, Units.signedCurrentA(126_000)!!, eps)
    }

    @Test
    fun negativeMicroAmpDischarging() {
        assertEquals(-0.126, Units.signedCurrentA(-126_000)!!, eps)
    }

    @Test
    fun negativeMilliAmp() {
        assertEquals(-0.092, Units.signedCurrentA(-92)!!, eps)
    }

    @Test
    fun positiveMilliAmp() {
        assertEquals(1.5, Units.signedCurrentA(1_500)!!, eps)
    }

    @Test
    fun zeroKeepsZeroNotUnknown() {
        assertEquals(0.0, Units.signedCurrentA(0)!!, eps)
    }

    @Test
    fun outOfRangePositiveIsNull() {
        assertNull(Units.signedCurrentA(20_000_000))
    }

    @Test
    fun outOfRangeNegativeIsNull() {
        assertNull(Units.signedCurrentA(-20_000_000))
    }

    @Test
    fun nullInputIsNull() {
        assertNull(Units.signedCurrentA(null))
    }

    // ===== BatteryManager 固定 µA 口径：不做量级猜测 =====

    @Test
    fun bmSmallCurrentStaysMilliAmpNotAmps() {
        // 充满时 5 mA（-5000 µA）不能被当成 -5 A
        assertEquals(-0.005, Units.microCurrentA(-5_000)!!, eps)
    }

    @Test
    fun bmPositiveMicroAmp() {
        assertEquals(0.126, Units.microCurrentA(126_000)!!, eps)
    }

    @Test
    fun bmZeroKeepsZero() {
        assertEquals(0.0, Units.microCurrentA(0)!!, eps)
    }

    @Test
    fun bmOutOfRangeIsNull() {
        assertNull(Units.microCurrentA(20_000_000))
    }

    @Test
    fun bmNullIsNull() {
        assertNull(Units.microCurrentA(null))
    }
}
