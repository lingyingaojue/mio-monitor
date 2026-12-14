package com.a41probe.monitor.data.toolbox

/** 超分显式档位；与插帧默认配套值 `2:` 不同，显式档以 `:0` 结尾。 */
enum class SuperResolutionLevel(val level: Int, val label: String, val value: String) {
    HIGH(1, "高清", "1:0"),
    EXTREME(2, "极致", "2:0");

    companion object {
        fun fromLevel(level: Int): SuperResolutionLevel? = entries.firstOrNull { it.level == level }
    }
}

const val INTERPOLATION_SHARED_DEFAULT = "2:"

object SuperResolutionPolicy {
    /**
     * 共享键 secure.gamecube_super_resolution 的生效值。
     * 显式超分优先；其次插帧的默认配套值；两者都不要求时恢复最初基线。
     */
    fun effectiveValue(
        superDesired: Boolean,
        level: SuperResolutionLevel,
        interpolationDesired: Boolean,
        original: Pair<Boolean, String?>?,
    ): String? = when {
        superDesired -> level.value
        interpolationDesired -> INTERPOLATION_SHARED_DEFAULT
        else -> original?.takeIf { it.first }?.second
    }

    fun effectiveOwner(
        superDesired: Boolean,
        interpolationDesired: Boolean,
    ): SharedKeyOwner = when {
        superDesired -> SharedKeyOwner.SUPER_RESOLUTION
        interpolationDesired -> SharedKeyOwner.INTERPOLATION
        else -> SharedKeyOwner.NONE
    }

    fun describeCurrent(raw: String?): String = when (raw) {
        null -> "未设置（默认）"
        High.value -> "高清超分（1:0）"
        Extreme.value -> "极致超分（2:0）"
        INTERPOLATION_SHARED_DEFAULT -> "插帧配套（2:）"
        else -> raw
    }

    private val High get() = SuperResolutionLevel.HIGH
    private val Extreme get() = SuperResolutionLevel.EXTREME
}

enum class SharedKeyOwner { SUPER_RESOLUTION, INTERPOLATION, NONE }
