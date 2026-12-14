package com.a41probe.monitor.data.toolbox

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf

/**
 * 调校意图与事务日志。
 *
 * v2 把“用户希望 App 控制什么”(desired) 与系统实际值彻底分开：
 *  - desired_<feature>：用户意图，关闭前必须先持久化为 false；
 *  - snapshot:<feature>:<ns.key>：本次启用前快照（含原本不存在）；
 *  - original:<feature>:<ns.key>：首次修改前原始值，不随普通关闭清除；
 *  - tx:<feature>：未完成事务，进程重启后据此回滚/继续关闭；
 *  - rms_handle：当前归属 Mio 的 RMS 投票 handle。
 *
 * 旧版 enabled_* / backup:* 保留只读给迁移使用，不再作为新控制路径。
 */
object ToolboxConfig {
    private const val PREFS = "mio_toolbox"
    private const val KEY_ACK = "acknowledged"
    private const val KEY_GUARD = "guard_enabled"
    private const val KEY_INTERP_FROM = "interp_from"
    private const val KEY_INTERP_TO = "interp_to"
    private const val KEY_REFRESH = "refresh_target"
    private const val KEY_SCHEMA = "schema_version"
    private const val KEY_RMS_HANDLE = "rms_handle"
    private const val KEY_RMS_SUPPORT = "rms_vote_supported"
    private const val KEY_SR_LEVEL = "super_res_level"
    private const val KEY_SHARED_SR_ORIGINAL = "shared_original:" + "secure.gamecube_super_resolution"
    private const val PREFIX_LEGACY_ENABLED = "enabled_"
    private const val PREFIX_DESIRED = "desired_"
    private const val PREFIX_LEGACY_BACKUP = "backup:"
    private const val PREFIX_SNAPSHOT = "snapshot:"
    private const val PREFIX_ORIGINAL = "original:"
    private const val PREFIX_TX = "tx:"
    private const val ABSENT = "__absent__"
    const val SCHEMA_VERSION = 4

    private var prefsRef: SharedPreferences? = null
    private val ackState = mutableStateOf(false)

    fun init(ctx: Context) {
        prefsRef = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        ackState.value = prefsRef?.getBoolean(KEY_ACK, false) ?: false
    }

    fun ensureInit(ctx: Context) {
        if (prefsRef == null) init(ctx)
    }

    private fun prefs(): SharedPreferences? {
        val p = prefsRef ?: return null
        return p
    }

    fun acknowledged(): Boolean = ackState.value

    fun setAcknowledged(value: Boolean) {
        ackState.value = value
        prefs()?.edit()?.putBoolean(KEY_ACK, value)?.apply()
    }

    fun schemaVersion(): Int = prefs()?.getInt(KEY_SCHEMA, 1) ?: SCHEMA_VERSION
    fun markSchemaCurrent() {
        prefs()?.edit()?.putInt(KEY_SCHEMA, SCHEMA_VERSION)?.commit()
    }

    /* ---------------- 用户意图 ---------------- */

    fun featureEnabled(feature: ToolboxFeature): Boolean =
        prefs()?.getBoolean(PREFIX_DESIRED + feature.id, false) ?: false

    fun setFeatureEnabled(feature: ToolboxFeature, enabled: Boolean): Boolean {
        val ok = prefs()?.edit()?.putBoolean(PREFIX_DESIRED + feature.id, enabled)?.commit() ?: false
        // 即使磁盘写入失败，也同步清掉旧版标记，避免迁移后旧值把功能重新拉起来。
        if (!enabled) prefs()?.edit()?.remove(PREFIX_LEGACY_ENABLED + feature.id)?.apply()
        return ok
    }

    fun enabledFeatures(): List<ToolboxFeature> = ToolboxFeature.entries.filter { featureEnabled(it) }

    fun legacyEnabled(feature: ToolboxFeature): Boolean =
        prefs()?.getBoolean(PREFIX_LEGACY_ENABLED + feature.id, false) ?: false

    fun clearLegacyEnabled(feature: ToolboxFeature) {
        prefs()?.edit()?.remove(PREFIX_LEGACY_ENABLED + feature.id)?.apply()
    }

    fun hasAnyDesiredOrLegacy(): Boolean =
        ToolboxFeature.entries.any { featureEnabled(it) || legacyEnabled(it) || transaction(it) != null }

    /* ---------------- 插帧/高刷参数 ---------------- */

    fun interpolation(): InterpolationPreset {
        val p = prefs() ?: return INTERPOLATION_PRESETS[1]
        val from = p.getInt(KEY_INTERP_FROM, 60)
        val to = p.getInt(KEY_INTERP_TO, 120)
        return INTERPOLATION_PRESETS.firstOrNull { it.fromFps == from && it.targetFps == to }
            ?: normalizeLegacyInterpolationPreset(to)
    }

    /**
     * 旧版默认 30→120，甚至允许 30→144；新固件方案只有 45→90 / 60→120 / 48→144。
     * 旧值按目标档位迁移，从不会继续写旧的 gamecube_frame_interpolation 单键。
     */
    fun normalizeLegacyInterpolationPreset(target: Int): InterpolationPreset =
        InterpolationPreset.forTarget(target) ?: INTERPOLATION_PRESETS[1]

    fun setInterpolation(preset: InterpolationPreset) {
        prefs()?.edit()
            ?.putInt(KEY_INTERP_FROM, preset.fromFps)
            ?.putInt(KEY_INTERP_TO, preset.targetFps)
            ?.apply()
    }

    fun superResolutionLevel(): SuperResolutionLevel =
        SuperResolutionLevel.fromLevel(prefs()?.getInt(KEY_SR_LEVEL, 1) ?: 1) ?: SuperResolutionLevel.HIGH

    fun setSuperResolutionLevel(level: SuperResolutionLevel) {
        prefs()?.edit()?.putInt(KEY_SR_LEVEL, level.level)?.apply()
    }

    /** 共享键首次被任何功能改动前的原值；Pair 第二项 null 表示原本不存在。 */
    fun sharedSuperOriginal(): Pair<Boolean, String?>? {
        val raw = prefs()?.getString(KEY_SHARED_SR_ORIGINAL, null) ?: return null
        return if (raw == ABSENT) false to null else true to raw
    }

    fun captureSharedSuperOriginal(value: String?) {
        val p = prefs() ?: return
        if (!p.contains(KEY_SHARED_SR_ORIGINAL)) {
            p.edit().putString(KEY_SHARED_SR_ORIGINAL, value ?: ABSENT).commit()
        }
    }

    /** v3→v4：把旧插帧对共享键的 original/snapshot 记录迁入仲裁器。 */
    fun migrateSharedSuperFromInterpolation() {
        val p = prefs() ?: return
        val e = p.edit()
        val legacyOriginal = PREFIX_ORIGINAL + ToolboxFeature.FRAME_INTERPOLATION.id + ":" + readKeyId(SUPER_RESOLUTION_KEY)
        if (!p.contains(KEY_SHARED_SR_ORIGINAL) && p.contains(legacyOriginal)) {
            e.putString(KEY_SHARED_SR_ORIGINAL, p.getString(legacyOriginal, ABSENT))
        }
        e.remove(legacyOriginal)
        e.remove(PREFIX_SNAPSHOT + ToolboxFeature.FRAME_INTERPOLATION.id + ":" + readKeyId(SUPER_RESOLUTION_KEY))
        e.commit()
    }

    fun refreshTarget(): Int {
        val v = prefs()?.getInt(KEY_REFRESH, 144) ?: 144
        return if (v > 0) v else 144
    }

    fun setRefreshTarget(hz: Int) {
        if (hz !in REFRESH_TARGETS && hz !in 90..240) return
        prefs()?.edit()?.putInt(KEY_REFRESH, hz)?.apply()
    }

    fun guardEnabled(): Boolean = prefs()?.getBoolean(KEY_GUARD, false) ?: false

    fun setGuardEnabled(value: Boolean) {
        prefs()?.edit()?.putBoolean(KEY_GUARD, value)?.apply()
    }

    /* ---------------- 快照与事务 ---------------- */

    fun saveSnapshot(
        feature: ToolboxFeature,
        values: Map<ToolboxKey, String?>,
        original: Boolean = false,
    ) {
        val p = prefs() ?: return
        val e = p.edit()
        values.forEach { (key, value) ->
            // 本次启用快照必须写；original 只在首次触碰时保存，之后不覆盖。
            e.putString(PREFIX_SNAPSHOT + feature.id + ":" + readKeyId(key), value ?: ABSENT)
            if (!p.contains(PREFIX_ORIGINAL + feature.id + ":" + readKeyId(key))) {
                e.putString(PREFIX_ORIGINAL + feature.id + ":" + readKeyId(key), value ?: ABSENT)
            }
        }
        e.commit()
    }

    private fun snapshotMap(prefix: String, feature: ToolboxFeature): Map<ToolboxKey, String?>? {
        val p = prefs() ?: return null
        val out = LinkedHashMap<ToolboxKey, String?>()
        keysOf(feature).forEach { key ->
            val id = prefix + feature.id + ":" + readKeyId(key)
            if (p.contains(id)) {
                val raw = p.getString(id, null)
                out[key] = if (raw == ABSENT) null else raw
            }
        }
        return out.takeIf { it.isNotEmpty() }
    }

    fun snapshot(feature: ToolboxFeature): Map<ToolboxKey, String?>? = snapshotMap(PREFIX_SNAPSHOT, feature)
    fun original(feature: ToolboxFeature): Map<ToolboxKey, String?>? = snapshotMap(PREFIX_ORIGINAL, feature)

    fun snapshotExists(feature: ToolboxFeature): Boolean = snapshot(feature) != null
    fun originalBackupExists(feature: ToolboxFeature): Boolean = original(feature) != null

    fun clearSnapshot(feature: ToolboxFeature) {
        val p = prefs() ?: return
        val e = p.edit()
        keysOf(feature).forEach { e.remove(PREFIX_SNAPSHOT + feature.id + ":" + readKeyId(it)) }
        e.apply()
    }

    /** 普通关闭只清本次快照；original 用于全局首次原始恢复，不能一起清。 */
    fun clearOriginal(feature: ToolboxFeature) {
        val p = prefs() ?: return
        val e = p.edit()
        keysOf(feature).forEach { e.remove(PREFIX_ORIGINAL + feature.id + ":" + readKeyId(it)) }
        e.apply()
    }

    fun transaction(feature: ToolboxFeature): String? = prefs()?.getString(PREFIX_TX + feature.id, null)
    fun setTransaction(feature: ToolboxFeature, phase: String?) {
        val e = prefs()?.edit() ?: return
        if (phase == null) e.remove(PREFIX_TX + feature.id) else e.putString(PREFIX_TX + feature.id, phase)
        e.commit()
    }

    fun rmsHandle(): Long? = prefs()?.getLong(KEY_RMS_HANDLE, 0L)?.takeIf { it > 0L }
    fun setRmsHandle(handle: Long?) {
        val e = prefs()?.edit() ?: return
        if (handle == null || handle <= 0L) e.remove(KEY_RMS_HANDLE) else e.putLong(KEY_RMS_HANDLE, handle)
        e.commit()
    }

    /** null=尚未探测；true=本固件采纳过投票；false=可查询但投票被服务忽略。 */
    fun rmsVoteSupport(): Boolean? {
        val raw = prefs()?.getInt(KEY_RMS_SUPPORT, -1) ?: -1
        return when (raw) { 1 -> true; 0 -> false; else -> null }
    }

    fun setRmsVoteSupport(supported: Boolean?) {
        val e = prefs()?.edit() ?: return
        if (supported == null) e.remove(KEY_RMS_SUPPORT) else e.putInt(KEY_RMS_SUPPORT, if (supported) 1 else 0)
        e.commit()
    }

    /* ---------------- 旧版备份：只读迁移 ---------------- */

    fun legacyBackupOriginal(key: ToolboxKey): Pair<Boolean, String?>? {
        val raw = prefs()?.getString(PREFIX_LEGACY_BACKUP + readKeyId(key), null) ?: return null
        return if (raw == ABSENT) false to null else true to raw
    }

    fun clearLegacyBackup(feature: ToolboxFeature) {
        val e = prefs()?.edit() ?: return
        keysOf(feature).forEach { e.remove(PREFIX_LEGACY_BACKUP + readKeyId(it)) }
        // 旧刷新方案写过的 vivo/AOSP key 不在新 RMS 规格中；迁移完成后一并清理。
        e.remove(PREFIX_LEGACY_BACKUP + readKeyId(VIVO_REFRESH_KEY))
        e.remove(PREFIX_LEGACY_BACKUP + "system.min_refresh_rate")
        e.remove(PREFIX_LEGACY_BACKUP + "system.peak_refresh_rate")
        e.remove(PREFIX_LEGACY_BACKUP + readKeyId(LEGACY_TOUCH_KEY))
        e.remove(PREFIX_LEGACY_BACKUP + readKeyId(LEGACY_INTERPOLATION_KEY))
        e.apply()
    }

    /** 旧版恢复入口的兼容读取，不再用于新事务。 */
    fun hasBackup(key: ToolboxKey): Boolean = legacyBackupOriginal(key) != null
}
