package com.a41probe.monitor.toolbox

import com.a41probe.monitor.data.toolbox.INTERPOLATION_OFF_VALUE
import com.a41probe.monitor.data.toolbox.INTERPOLATION_PRESETS
import com.a41probe.monitor.data.toolbox.REFRESH_TARGETS
import com.a41probe.monitor.data.toolbox.ToolboxChannelStatus
import com.a41probe.monitor.data.toolbox.ToolboxFeature
import com.a41probe.monitor.data.toolbox.ToolboxKey
import com.a41probe.monitor.data.toolbox.ToolboxMechanism
import com.a41probe.monitor.data.toolbox.ToolboxNamespace
import com.a41probe.monitor.data.toolbox.featureSpec
import com.a41probe.monitor.data.toolbox.isFeatureAppliedOnDevice
import com.a41probe.monitor.data.toolbox.isOriginTuningSupported
import com.a41probe.monitor.data.toolbox.isValidKeyName
import com.a41probe.monitor.data.toolbox.isValidSettingValue
import com.a41probe.monitor.data.toolbox.migrateInterpolation
import com.a41probe.monitor.data.toolbox.normalizeSettingValue
import com.a41probe.monitor.data.toolbox.parseFrameInterpolation
import com.a41probe.monitor.data.toolbox.readKeyId
import com.a41probe.monitor.data.toolbox.refreshTargetsForModes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 新 OriginOS 规格表、值格式、迁移与通道能力的纯 JVM 测试。 */
class OriginSettingsTest {

    @Test
    fun specsAreCompleteAndUseRealVendorControlGroups() {
        ToolboxFeature.entries.forEach { feature ->
            val spec = featureSpec(feature)
            if (spec.mechanism == ToolboxMechanism.SETTINGS) {
                assert(spec.keys.isNotEmpty())
                assert(spec.keys.contains(spec.requiredKey))
                assert(spec.keys.all { it in spec.onValues })
            }
        }
        val refresh = featureSpec(ToolboxFeature.REFRESH_LOCK, refreshHz = 120)
        assertEquals(ToolboxMechanism.SETTINGS, refresh.mechanism)
        assertEquals(mapOf(ToolboxKey(ToolboxNamespace.GLOBAL, "vivo_screen_refresh_rate_mode") to "120"), refresh.onValues)
        assertEquals(
            mapOf(ToolboxKey(ToolboxNamespace.SYSTEM, "vts_game_para_adjust") to "0,5,5,5"),
            featureSpec(ToolboxFeature.TOUCH_BOOST).onValues,
        )
        val interp = featureSpec(ToolboxFeature.FRAME_INTERPOLATION, INTERPOLATION_PRESETS.first { it.targetFps == 144 })
        assertEquals(9, interp.keys.size)
        assertEquals("1:1::48:144", interp.onValues[interp.keys.first()])
        assert(ToolboxKey(ToolboxNamespace.SECURE, "gamecube_super_resolution") !in interp.keys)
        assertEquals("144", interp.onValues[ToolboxKey(ToolboxNamespace.SYSTEM, "gamewatch_game_target_fps")])
        assertEquals("1:0", featureSpec(ToolboxFeature.SUPER_RESOLUTION).onValues.values.first())
        assertEquals(
            "2:0",
            featureSpec(ToolboxFeature.SUPER_RESOLUTION, superResolutionLevel = com.a41probe.monitor.data.toolbox.SuperResolutionLevel.EXTREME)
                .onValues.values.first(),
        )
        val monster = featureSpec(ToolboxFeature.MONSTER_PLUS).onValues
        assertEquals(4, monster.size)
        assertEquals("5", monster[ToolboxKey(ToolboxNamespace.SECURE, "system_property_power_mode_type")])
        assertEquals("1", monster[ToolboxKey(ToolboxNamespace.SYSTEM, "game_plus_mode_key")])
        assertEquals("8", monster[ToolboxKey(ToolboxNamespace.SECURE, "power_save_type")])
        assertEquals("8", monster[ToolboxKey(ToolboxNamespace.SYSTEM, "power_save_type")])
    }

    @Test
    fun interpolationProfilesAndParsingMatchV2Format() {
        assertEquals(listOf(45 to 90, 60 to 120, 48 to 144), INTERPOLATION_PRESETS.map { it.fromFps to it.targetFps })
        INTERPOLATION_PRESETS.forEach {
            assertEquals("1:1::${it.fromFps}:${it.targetFps}", it.value)
            assertEquals(it.fromFps to it.targetFps, parseFrameInterpolation(it.value))
            assert(isValidSettingValue(it.value))
        }
        assertNull(parseFrameInterpolation(INTERPOLATION_OFF_VALUE))
        assertNull(parseFrameInterpolation("1:1::144:144"))
        assertNull(parseFrameInterpolation("1:1::garbage"))
        assertEquals(listOf(90, 120, 144), refreshTargetsForModes(listOf(144.0f, 120f, 90f, 60f, 48f)))
        assertEquals(REFRESH_TARGETS, refreshTargetsForModes(emptyList()))
    }

    @Test
    fun legacyInterpolationMigratesByTargetAndNeverReusesOldKey() {
        assertEquals(60 to 120, migrateInterpolation(30, 120)?.let { it.fromFps to it.targetFps })
        assertEquals(60 to 120, migrateInterpolation(60, 120)?.let { it.fromFps to it.targetFps })
        assertEquals(48 to 144, migrateInterpolation(30, 144)?.let { it.fromFps to it.targetFps })
        assertNull(migrateInterpolation(30, 75))
        val keys = featureSpec(ToolboxFeature.FRAME_INTERPOLATION).keys.map { it.name }
        assert("gamecube_frame_interpolation_for_sr" in keys)
        assert("gamecube_frame_interpolation" !in keys)
    }

    @Test
    fun touchUsesNormalizedVendorTupleNotAnyNonZeroValue() {
        val spec = featureSpec(ToolboxFeature.TOUCH_BOOST)
        val id = "system.vts_game_para_adjust"
        assertTrue(isFeatureAppliedOnDevice(spec, mapOf(id to "0,5,5,5")))
        assertTrue(isFeatureAppliedOnDevice(spec, mapOf(id to "0, 5, 5, 5 ")))
        assertFalse(isFeatureAppliedOnDevice(spec, mapOf(id to "0,3,3,3")))
        assertFalse(isFeatureAppliedOnDevice(spec, mapOf(id to "1")))
        assertEquals("0,5,5,5", normalizeSettingValue(" 0, 5, 5, 5 "))
    }

    @Test
    fun monsterAndVisualRequireWholeGroup() {
        val monster = featureSpec(ToolboxFeature.MONSTER_PLUS)
        val full = monster.onValues.mapKeys { readKeyId(it.key) }
        assertTrue(isFeatureAppliedOnDevice(monster, full))
        assertFalse(isFeatureAppliedOnDevice(monster, full - "secure.power_save_type"))
        assertFalse(isFeatureAppliedOnDevice(monster, full + ("secure.power_save_type" to "1")))

        val visual = featureSpec(ToolboxFeature.VISUAL_ENHANCE)
        assertTrue(isFeatureAppliedOnDevice(visual, mapOf("system.gamecube_hawkeye_effective" to "1")))
        assertFalse(isFeatureAppliedOnDevice(visual, mapOf("system.gamecube_hawkeye_effective" to "0")))
        assertFalse(isFeatureAppliedOnDevice(visual, emptyMap()))
    }

    @Test
    fun supportedKeysAndValuesRejectShellInjection() {
        assertFalse(isValidKeyName("vts_game_para_adjust; reboot"))
        assertFalse(isValidKeyName(""))
        assertFalse(isValidSettingValue("1; reboot"))
        assertFalse(isValidSettingValue(""))
        assertTrue(isValidKeyName("vts_game_para_adjust"))
        assertTrue(isValidSettingValue("0,5,5,5"))
        assertTrue(isValidSettingValue("1:1::48:144"))
        assertTrue(isValidSettingValue("2:"))
    }

    @Test
    fun permissionsAreDecidedPerNamespace() {
        val direct = ToolboxChannelStatus(direct = true, root = false, shizuku = false)
        assertTrue(direct.canWrite(ToolboxNamespace.GLOBAL))
        assertTrue(direct.canWrite(ToolboxNamespace.SECURE))
        assertFalse(direct.canWrite(ToolboxNamespace.SYSTEM))

        val shell = ToolboxChannelStatus(direct = false, root = false, shizuku = true)
        assertTrue(shell.canWrite(ToolboxNamespace.GLOBAL))
        assertTrue(shell.canWrite(ToolboxNamespace.SECURE))
        assertTrue(shell.canWrite(ToolboxNamespace.SYSTEM))

        val none = ToolboxChannelStatus(false, false, false)
        assertFalse(none.canWrite(ToolboxNamespace.GLOBAL))
    }

    @Test
    fun deviceGateDoesNotMistakeArbitraryPdDisplayIdForVivo() {
        assertTrue(isOriginTuningSupported("vivo", "vivo", "PD2463E_A_17.2.10.3.W10"))
        assertTrue(isOriginTuningSupported("iQOO", "vivo", ""))
        assertFalse(isOriginTuningSupported("samsung", "samsung", "UP1A.231005.007"))
        assertFalse(isOriginTuningSupported("Google", "google", "sdk_gphone64_x86_64"))
    }
}
