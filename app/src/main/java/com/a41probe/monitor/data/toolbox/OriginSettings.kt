package com.a41probe.monitor.data.toolbox

import android.os.Build

/**
 * OriginOS 调校的固定控制规格。
 *
 * 这里不拼任意 key/value：每个功能只允许触摸自己声明的厂商键，值来自下面固定的映射。
 * 设置类功能写入的是厂商 GameCube/GameWatch 等组件读取的参数；是否在游戏中产生效果仍取决于
 * 固件、前台游戏和硬件能力。高刷锁定不走 Settings，而是由 VivoRmsVote 直接向 RMS 投票。
 */
enum class ToolboxNamespace(val ns: String) {
    GLOBAL("global"),
    SYSTEM("system"),
    SECURE("secure"),
}

data class ToolboxKey(val namespace: ToolboxNamespace, val name: String)
data class ToolboxValue(val key: ToolboxKey, val value: String?)

enum class ToolboxFeatureState { ON, OFF, ABSENT, UNKNOWN }

enum class ToolboxMechanism { SETTINGS, RMS_VOTE }

enum class ToolboxFeaturePhase {
    OFF,
    APPLYING,
    APPLIED,
    DRIFTED,
    RESIDUAL,
    UNSUPPORTED,
}

/**
 * 一个功能就是一个小事务：要么整组参数写入并保持，要么全部恢复。
 *
 * [requiredKey] 是能力探针；[onValues] 必须覆盖 [keys] 中的每个键。[optionalKeys]
 * 在原本不存在时允许由厂商创建，关闭时仍按快照恢复（删除）。
 */
data class ToolboxFeatureSpec(
    val feature: ToolboxFeature,
    val mechanism: ToolboxMechanism,
    val keys: List<ToolboxKey>,
    val onValues: Map<ToolboxKey, String>,
    val requiredKey: ToolboxKey,
    val keepApplied: Boolean,
    val optionalKeys: Set<ToolboxKey> = emptySet(),
    /** 厂商会根据主键联动改写、但不直接写入的派生键；仍纳入快照与关闭恢复。 */
    val derivedKeys: List<ToolboxKey> = emptyList(),
) {
    val managedKeys: List<ToolboxKey> get() = keys + derivedKeys
}

enum class ToolboxFeature(
    val id: String,
    val title: String,
    val summary: String,
    val risk: String,
) {
    REFRESH_LOCK(
        id = "refresh_lock",
        title = "高刷模式",
        summary = "通过 vivo 屏幕刷新率模式提高面板刷新率；系统省电/温控策略仍可能自适应降档",
        risk = "高刷模式会增加耗电和发热，不保证所有场景持续固定最高档；关闭会恢复系统原刷新率设置。",
    ),
    TOUCH_BOOST(
        id = "touch_boost",
        title = "游戏触控增强",
        summary = "调整 GameCube/GameWatch 游戏场景的触控参数（vts_game_para_adjust）",
        risk = "仅影响厂商识别的游戏场景，提高触控响应的同时可能增加功耗与发热。",
    ),
    FRAME_INTERPOLATION(
        id = "frame_interpolation",
        title = "强开插帧",
        summary = "成组写入 GameCube 插帧/超分开关；不保证每个游戏或机型都启用 MEMC",
        risk = "插帧可能降低原生分辨率、增加发热；固件更新可能拒绝这些参数。仅建议游戏时开。",
    ),
    SUPER_RESOLUTION(
        id = "super_resolution",
        title = "游戏超分",
        summary = "用 vivo GameCube 超分档位提升游戏画面清晰度（高清 / 极致）",
        risk = "超分会增加 GPU/影像芯片负载、发热与耗电；实际提升取决于游戏与机型固件，不保证所有游戏生效。",
    ),
    VISUAL_ENHANCE(
        id = "visual_enhance",
        title = "游戏视效增强",
        summary = "写入 GameCube Hawkeye 游戏画面增强开关",
        risk = "仅影响厂商识别的游戏场景，可能改变画面色彩与对比度。",
    ),
    MONSTER_PLUS(
        id = "monster_plus",
        title = "Monster+ 模式",
        summary = "成组写入 vivo 性能调度参数；部分固件会在非游戏场景或立即恢复",
        risk = "性能调度更激进，发热和耗电明显增加；无官方散热条件时建议不要长时间使用。",
    ),
}

val VIVO_REFRESH_KEY: ToolboxKey = ToolboxKey(ToolboxNamespace.GLOBAL, "vivo_screen_refresh_rate_mode")
val LEGACY_TOUCH_KEY: ToolboxKey = ToolboxKey(ToolboxNamespace.GLOBAL, "game_memc_request_touch_rate")
val LEGACY_INTERPOLATION_KEY: ToolboxKey = ToolboxKey(ToolboxNamespace.SYSTEM, "gamecube_frame_interpolation")
val SUPER_RESOLUTION_KEY: ToolboxKey = ToolboxKey(ToolboxNamespace.SECURE, "gamecube_super_resolution")

private val TOUCH_PARAM = ToolboxKey(ToolboxNamespace.SYSTEM, "vts_game_para_adjust")
private val HAWKEYE = ToolboxKey(ToolboxNamespace.SYSTEM, "gamecube_hawkeye_effective")

private val INTERPOLATION_KEYS = listOf(
    ToolboxKey(ToolboxNamespace.SYSTEM, "gamecube_frame_interpolation_for_sr"),
    ToolboxKey(ToolboxNamespace.SYSTEM, "vivo_sr_status"),
    ToolboxKey(ToolboxNamespace.GLOBAL, "xpq_value_from_gamecube"),
    ToolboxKey(ToolboxNamespace.GLOBAL, "vsr_value_from_gamecube"),
    ToolboxKey(ToolboxNamespace.SYSTEM, "nova_memc_status"),
    ToolboxKey(ToolboxNamespace.SYSTEM, "vivo_fullscreen_flag"),
    ToolboxKey(ToolboxNamespace.SYSTEM, "memc_main_switch_setting"),
    ToolboxKey(ToolboxNamespace.SYSTEM, "gamewatch_game_target_fps"),
    ToolboxKey(ToolboxNamespace.SECURE, "gamecube_force_bypass_mode"),
)

private val MONSTER_KEYS = listOf(
    ToolboxKey(ToolboxNamespace.SECURE, "system_property_power_mode_type"),
    ToolboxKey(ToolboxNamespace.SYSTEM, "game_plus_mode_key"),
    ToolboxKey(ToolboxNamespace.SECURE, "power_save_type"),
    ToolboxKey(ToolboxNamespace.SYSTEM, "power_save_type"),
)

/** 当前固件使用的完整插帧配置：对应社区验证过的 90/120/144 三档。 */
data class InterpolationPreset(
    val fromFps: Int,
    val targetFps: Int,
) {
    val label: String get() = "$fromFps → $targetFps 帧"
    val value: String get() = "1:1::$fromFps:$targetFps"

    companion object {
        fun forTarget(hz: Int): InterpolationPreset? =
            INTERPOLATION_PRESETS.firstOrNull { it.targetFps == hz }
    }
}

val INTERPOLATION_PRESETS: List<InterpolationPreset> = listOf(
    InterpolationPreset(45, 90),
    InterpolationPreset(60, 120),
    InterpolationPreset(48, 144),
)

/** RMS 投票可选的逻辑高刷档位（实际还会按面板模式过滤）。 */
val REFRESH_TARGETS: List<Int> = listOf(90, 120, 144)

const val INTERPOLATION_OFF_VALUE = "0:-1:0:0:0"
const val SUPER_RESOLUTION_OFF_VALUES = "0:"
/** RMS 请求标签；沿用参考 App 已验证能被服务端展示的标签。 */
const val RMS_REASON = "VivoHz"

private fun interpolationValues(target: Int, from: Int): Map<ToolboxKey, String> = linkedMapOf(
    // secure.gamecube_super_resolution 是与独立超分共享的键，由 SuperResolutionPolicy 仲裁。
    INTERPOLATION_KEYS[1] to "2",
    INTERPOLATION_KEYS[2] to "1",
    INTERPOLATION_KEYS[3] to "1",
    INTERPOLATION_KEYS[4] to "1",
    INTERPOLATION_KEYS[5] to "1",
    INTERPOLATION_KEYS[6] to "1",
    INTERPOLATION_KEYS[7] to target.toString(),
    INTERPOLATION_KEYS[8] to "0",
    INTERPOLATION_KEYS[0] to "1:1::$from:$target",
)

val SUPER_RESOLUTION_LEVELS: List<SuperResolutionLevel> = SuperResolutionLevel.entries

fun featureSpec(
    feature: ToolboxFeature,
    interpolation: InterpolationPreset = INTERPOLATION_PRESETS[1],
    refreshHz: Int = 144,
    superResolutionLevel: SuperResolutionLevel = SuperResolutionLevel.HIGH,
): ToolboxFeatureSpec =
    when (feature) {
        ToolboxFeature.REFRESH_LOCK -> ToolboxFeatureSpec(
            feature = feature,
            mechanism = ToolboxMechanism.SETTINGS,
            keys = listOf(VIVO_REFRESH_KEY),
            onValues = mapOf(VIVO_REFRESH_KEY to refreshHz.toString()),
            requiredKey = VIVO_REFRESH_KEY,
            keepApplied = true,
        )
        ToolboxFeature.TOUCH_BOOST -> ToolboxFeatureSpec(
            feature = feature,
            mechanism = ToolboxMechanism.SETTINGS,
            keys = listOf(TOUCH_PARAM),
            onValues = mapOf(TOUCH_PARAM to "0,5,5,5"),
            requiredKey = TOUCH_PARAM,
            keepApplied = true,
            derivedKeys = listOf(LEGACY_TOUCH_KEY),
        )
        ToolboxFeature.FRAME_INTERPOLATION -> ToolboxFeatureSpec(
            feature = feature,
            mechanism = ToolboxMechanism.SETTINGS,
            keys = INTERPOLATION_KEYS,
            onValues = interpolationValues(interpolation.targetFps, interpolation.fromFps),
            requiredKey = INTERPOLATION_KEYS.first(),
            keepApplied = true,
            optionalKeys = setOf(
                INTERPOLATION_KEYS[5],
                INTERPOLATION_KEYS[6],
                INTERPOLATION_KEYS[8],
            ),
            derivedKeys = listOf(LEGACY_INTERPOLATION_KEY),
        )
        ToolboxFeature.SUPER_RESOLUTION -> ToolboxFeatureSpec(
            feature = feature,
            mechanism = ToolboxMechanism.SETTINGS,
            keys = listOf(SUPER_RESOLUTION_KEY),
            onValues = mapOf(SUPER_RESOLUTION_KEY to superResolutionLevel.value),
            requiredKey = SUPER_RESOLUTION_KEY,
            keepApplied = true,
        )
        ToolboxFeature.VISUAL_ENHANCE -> ToolboxFeatureSpec(
            feature = feature,
            mechanism = ToolboxMechanism.SETTINGS,
            keys = listOf(HAWKEYE),
            onValues = mapOf(HAWKEYE to "1"),
            requiredKey = HAWKEYE,
            keepApplied = true,
        )
        ToolboxFeature.MONSTER_PLUS -> ToolboxFeatureSpec(
            feature = feature,
            mechanism = ToolboxMechanism.SETTINGS,
            keys = MONSTER_KEYS,
            onValues = mapOf(
                MONSTER_KEYS[0] to "5",
                MONSTER_KEYS[1] to "1",
                MONSTER_KEYS[2] to "8",
                MONSTER_KEYS[3] to "8",
            ),
            requiredKey = MONSTER_KEYS[1],
            keepApplied = false,
        )
    }

fun keysOf(
    feature: ToolboxFeature,
    interpolation: InterpolationPreset = INTERPOLATION_PRESETS[1],
): List<ToolboxKey> = featureSpec(feature, interpolation).managedKeys

fun valuesToWrite(
    feature: ToolboxFeature,
    interpolation: InterpolationPreset = INTERPOLATION_PRESETS[1],
    refreshHz: Int = 144,
): Map<ToolboxKey, String> = featureSpec(feature, interpolation).onValues

fun readKeyId(key: ToolboxKey): String = "${key.namespace.ns}.${key.name}"

/** 触控值只接受固定目标；系统可能改写逗号两侧空白，比较时规范化。 */
fun normalizeSettingValue(value: String?): String? =
    value?.trim()?.replace(Regex("\\s*,\\s*"), ",")

fun isFeatureAppliedOnDevice(spec: ToolboxFeatureSpec, values: Map<String, String?>): Boolean =
    spec.mechanism == ToolboxMechanism.SETTINGS &&
        spec.keys.all { normalizeSettingValue(values[readKeyId(it)]) == spec.onValues[it] }

/** 判断旧的普通设置功能是否已处于目标值，用于迁移（不用于 RMS 活跃判定）。 */
fun resolveFeatureOn(feature: ToolboxFeature, values: Map<String, String?>): Boolean =
    feature != ToolboxFeature.REFRESH_LOCK &&
        isFeatureAppliedOnDevice(featureSpec(feature), values)

/** 解析旧插帧字符串；也接受当前 `_for_sr` 的空第三段格式。 */
fun parseFrameInterpolation(raw: String?): Pair<Int, Int>? {
    if (raw == null) return null
    val parts = raw.trim().split(':')
    if (parts.size != 5 || parts[0] != "1") return null
    val from = parts[3].toIntOrNull() ?: return null
    val to = parts[4].toIntOrNull() ?: return null
    if (from <= 0 || to <= from) return null
    return from to to
}

/** 旧配置（30/60/…→120/144）迁移到新社区档位；无法确定时返回 null，由 UI 重选。 */
fun migrateInterpolation(from: Int, to: Int): InterpolationPreset? =
    INTERPOLATION_PRESETS.firstOrNull { it.targetFps == to }

fun refreshTargetsForModes(refreshRates: List<Float>): List<Int> =
    refreshRates.map { kotlin.math.round(it).toInt() }
        .filter { it >= 90 }
        .distinct()
        .sorted()
        .ifEmpty { REFRESH_TARGETS }

/** 简单的旧式设置值校验，保留给调试/迁移与安全性单测。 */
fun isValidKeyName(name: String): Boolean =
    name.isNotEmpty() && name.length <= 64 && name.matches(Regex("[a-zA-Z0-9_.-]+"))

fun isValidSettingValue(value: String): Boolean =
    value.isNotEmpty() && value.length <= 128 && value.matches(Regex("[a-zA-Z0-9:._,+-]+"))

fun deleteCommand(key: ToolboxKey): String {
    require(isValidKeyName(key.name)) { "invalid key" }
    return "settings delete ${key.namespace.ns} ${key.name}"
}

fun parseSettingsGet(output: String?): String? {
    val v = output?.trim() ?: return null
    return v.takeIf { it.isNotEmpty() && it != "null" }
}

fun isOriginTuningSupported(
    manufacturer: String = Build.MANUFACTURER ?: "",
    brand: String = Build.BRAND ?: "",
    display: String = Build.DISPLAY ?: "",
): Boolean {
    val m = manufacturer.lowercase()
    val b = brand.lowercase()
    val d = display.lowercase()
    return m.contains("vivo") || b.contains("vivo") || b.contains("iqoo") ||
        d.startsWith("pd") || d.contains("vivo")
}

fun isMonsterPlusSupported(
    manufacturer: String = Build.MANUFACTURER ?: "",
    brand: String = Build.BRAND ?: "",
    display: String = Build.DISPLAY ?: "",
): Boolean = isOriginTuningSupported(manufacturer, brand, display)
