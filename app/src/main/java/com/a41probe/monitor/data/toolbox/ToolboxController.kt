package com.a41probe.monitor.data.toolbox

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * OriginOS 调校控制器（v3.5）：读取/写入/守护的唯一入口。
 * UI 订阅 [state]；所有写操作走 [OriginSettingsBridge]（自动选择写入通道 + 回读校验）。
 */
object ToolboxController {

    data class FeatureUi(
        val feature: ToolboxFeature,
        val desired: Boolean,
        val on: Boolean,
        val state: ToolboxFeatureState,
        val rawLine: String,
        val busy: Boolean = false,
        val error: String? = null,
        /** v4.1.2: 写入后实测到的系统刷新率（仅高刷锁定有值）。 */
        val observedHz: Float? = null,
        /** v4.1.2: 写进去了但系统没照做时的说明（例如系统仍是 60Hz）。 */
        val notApplied: Boolean = false,
    )

    data class UiState(
        val supported: Boolean = true,
        val channel: ToolboxChannelStatus = ToolboxChannelStatus(false, false, false),
        val features: List<FeatureUi> = ToolboxFeature.entries.map {
            FeatureUi(it, desired = false, on = false, state = ToolboxFeatureState.UNKNOWN, rawLine = "读取中…")
        },
        val currentRefreshHz: Float? = null,
        val interpolation: FrameInterpolationValue = FrameInterpolationValue(30, 120),
        val refreshTarget: Int = 144,
        val refreshTargets: List<Int> = REFRESH_TARGETS,
        val guardEnabled: Boolean = false,
        val acknowledged: Boolean = false,
        val busy: Boolean = false,
        val message: String? = null,
        val lastRefreshAt: Long = 0L,
        val backupsExist: Boolean = false,
        /** v4.1.2: 最近一次写高刷锁定后实测到的屏幕刷新率。 */
        val observedHz: Float? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /* ---------------- 读取 ---------------- */

    fun refresh(ctx: Context) {
        scope.launch { refreshNow(ctx) }
    }

    /** 仅刷新"设备与权限"卡片（机型/系统/实时刷新率/写入通道/高刷锁定外的通道状态），供页面每秒轮询。 */
    fun refreshDeviceInfo(ctx: Context) {
        scope.launch {
            val supported = isOriginTuningSupported()
            val channel = OriginSettingsBridge.channelStatus(ctx)
            _state.value = _state.value.copy(
                supported = supported,
                channel = channel,
                currentRefreshHz = currentRefreshHz(ctx),
                acknowledged = ToolboxConfig.acknowledged(),
            )
        }
    }

    private suspend fun refreshNow(ctx: Context, clearMessage: Boolean = true) {
        val supported = isOriginTuningSupported()
        val channel = OriginSettingsBridge.channelStatus(ctx)
        // v4.1.2: 高刷锁定的"当前实际值"每次刷新都重新读一次，
        // 这样被系统按回 60Hz 时页面会说实话，而不是沿用上次写入时的采样。
        val liveHz = currentModeHz(ctx)
        val features = ToolboxFeature.entries.map { feature ->
            val values = if (supported) OriginSettingsBridge.readValues(ctx, feature) else emptyMap()
            val observed = if (feature == ToolboxFeature.REFRESH_LOCK) {
                liveHz ?: _state.value.observedHz
            } else {
                null
            }
            buildFeatureUi(
                ctx, feature, values, busy = false, error = null, observedHz = observed,
            )
        }
        _state.value = _state.value.copy(
            supported = supported,
            channel = channel,
            features = features,
            currentRefreshHz = currentRefreshHz(ctx),
            interpolation = ToolboxConfig.interpolation(),
            refreshTarget = ToolboxConfig.refreshTarget(),
            guardEnabled = ToolboxConfig.guardEnabled(),
            acknowledged = ToolboxConfig.acknowledged(),
            busy = false,
            message = if (clearMessage) null else _state.value.message,
            lastRefreshAt = System.currentTimeMillis(),
            backupsExist = ToolboxFeature.entries.any { f -> keysOf(f).any { ToolboxConfig.hasBackup(it) } },
        )
    }

    private fun buildFeatureUi(
        ctx: Context,
        feature: ToolboxFeature,
        values: Map<String, String?>,
        busy: Boolean,
        error: String?,
        observedHz: Float? = null,
    ): FeatureUi {
        val on = resolveFeatureOn(feature, values)
        val state = when {
            values.isEmpty() -> ToolboxFeatureState.UNKNOWN
            on -> ToolboxFeatureState.ON
            values.values.all { it == null } -> ToolboxFeatureState.ABSENT
            else -> ToolboxFeatureState.OFF
        }
        // v4.1.2: 写进去了但系统没照做（仍停在 60Hz 一档）要说出来；
        // 144Hz 模式下静止画面会自适应跑 120Hz，这不算失败（见 isRefreshActuallyApplied）。
        val notApplied = feature == ToolboxFeature.REFRESH_LOCK && on &&
            observedHz != null && !isRefreshActuallyApplied(observedHz)
        return FeatureUi(
            feature = feature,
            desired = ToolboxConfig.featureEnabled(feature),
            on = on,
            state = state,
            rawLine = rawSummary(feature, values),
            busy = busy,
            error = error,
            observedHz = observedHz,
            notApplied = notApplied,
        )
    }

    private fun rawSummary(feature: ToolboxFeature, values: Map<String, String?>): String = when (feature) {
        ToolboxFeature.TOUCH_BOOST -> {
            val v = values["global.game_memc_request_touch_rate"]
            "当前值：${v ?: "未设置（默认）"}"
        }
        ToolboxFeature.FRAME_INTERPOLATION -> {
            val raw = values["system.gamecube_frame_interpolation"]
            val parsed = FrameInterpolationValue.parse(raw)
            when {
                raw == null -> "当前值：未设置（关闭）"
                parsed == null -> "当前值：$raw"
                parsed.enabled -> "当前值：${parsed.fromFps}→${parsed.toFps} 帧"
                else -> "当前值：关闭（$raw）"
            }
        }
        ToolboxFeature.REFRESH_LOCK -> {
            val vivoMode = values[readKeyId(VIVO_REFRESH_KEY)]
            if (vivoMode != null) {
                "系统刷新率设置：$vivoMode（vivo_screen_refresh_rate_mode）"
            } else {
                val min = values["system.min_refresh_rate"]
                val peak = values["system.peak_refresh_rate"]
                "min=${min ?: "默认"} / peak=${peak ?: "默认"}"
            }
        }
        ToolboxFeature.VISUAL_ENHANCE -> {
            val v = values["system.gamecube_hawkeye_effective"]
            "当前值：${v ?: "未设置（默认）"}"
        }
        ToolboxFeature.MONSTER_PLUS -> {
            val v = values["system.game_plus_mode_key"]
            "当前值：${v ?: "未设置（默认）"}"
        }
    }

    /* ---------------- 写操作 ---------------- */

    /**
     * v4.1.2: 「关闭/恢复」时要写的值。
     * vivo 的刷新率 key 不能删（删了系统刷新率设置会失去落点），要写回首次写入前的原值。
     */
    private fun offValues(feature: ToolboxFeature): Map<ToolboxKey, String?> =
        offValuesFor(feature) { ToolboxConfig.originalValue(it) }

    private fun originalValues(feature: ToolboxFeature): Map<ToolboxKey, String?> =
        originalValuesFor(feature) { ToolboxConfig.originalValue(it) }

    fun setFeature(ctx: Context, feature: ToolboxFeature, enable: Boolean) {
        scope.launch {
            _state.value = _state.value.copy(busy = true, message = null)
            val values: Map<ToolboxKey, String?> = if (enable) {
                valuesToWrite(feature, ToolboxConfig.interpolation(), ToolboxConfig.refreshTarget())
            } else {
                offValues(feature)
            }
            val outcome = OriginSettingsBridge.writeFeature(ctx, feature, values)
            if (outcome.ok) {
                ToolboxConfig.setFeatureEnabled(feature, enable)
            } else {
                ToolboxConfig.setFeatureEnabled(feature, false)
            }
            if (feature == ToolboxFeature.REFRESH_LOCK) {
                _state.value = _state.value.copy(
                    observedHz = if (enable) outcome.observedHz ?: _state.value.observedHz else null,
                )
            }
            refreshNow(ctx)
            _state.value = _state.value.copy(
                busy = false,
                message = if (outcome.ok) {
                    "${feature.title}已${if (enable) "开启" else "关闭"}"
                } else {
                    "失败：${outcome.error ?: "未知错误"}"
                },
            )
            syncGuardService(ctx)
            scheduleQuietRefresh(ctx)
        }
    }

    fun setInterpolation(ctx: Context, preset: InterpolationPreset) {
        scope.launch {
            ToolboxConfig.setInterpolation(preset)
            val feature = ToolboxFeature.FRAME_INTERPOLATION
            if (ToolboxConfig.featureEnabled(feature)) {
                setFeatureInternal(ctx, feature, enable = true, successPrefix = "插帧预设已更新为 ${preset.label}")
            } else {
                refreshNow(ctx)
                _state.value = _state.value.copy(message = "插帧预设已保存：${preset.label}（开启插帧后生效）")
            }
        }
    }

    fun setRefreshTarget(ctx: Context, hz: Int) {
        scope.launch {
            ToolboxConfig.setRefreshTarget(hz)
            val feature = ToolboxFeature.REFRESH_LOCK
            if (ToolboxConfig.featureEnabled(feature)) {
                setFeatureInternal(ctx, feature, enable = true, successPrefix = "刷新率目标已更新为 ${hz}Hz")
            } else {
                refreshNow(ctx)
                _state.value = _state.value.copy(message = "刷新率目标已保存：${hz}Hz（开启锁定后生效）")
            }
        }
    }

    private suspend fun setFeatureInternal(
        ctx: Context,
        feature: ToolboxFeature,
        enable: Boolean,
        successPrefix: String,
    ) {
        _state.value = _state.value.copy(busy = true, message = null)
        val values = if (enable) {
            valuesToWrite(feature, ToolboxConfig.interpolation(), ToolboxConfig.refreshTarget())
        } else {
            offValues(feature)
        }
        val outcome = OriginSettingsBridge.writeFeature(ctx, feature, values)
        refreshNow(ctx)
        _state.value = _state.value.copy(
            busy = false,
            message = if (outcome.ok) successPrefix else "失败：${outcome.error ?: "未知错误"}",
        )
    }

    /** 全部恢复默认（删除 key = 系统默认）；[toOriginal] 时优先恢复首次写入前备份的原始值。 */
    fun restoreAll(ctx: Context, toOriginal: Boolean) {
        scope.launch {
            _state.value = _state.value.copy(busy = true, message = null)
            var ok = true
            var lastError: String? = null
            ToolboxFeature.entries.forEach { feature ->
                val values: Map<ToolboxKey, String?> = if (toOriginal) {
                    originalValues(feature)
                } else {
                    offValues(feature)
                }
                val outcome = OriginSettingsBridge.writeFeature(ctx, feature, values)
                if (outcome.ok) {
                    // v4.1.2: 按每项自己的结果复位，不用累计标志（前面失败会漏掉后面成功的项）
                    ToolboxConfig.setFeatureEnabled(feature, false)
                    if (!toOriginal) ToolboxConfig.clearBackups(feature)
                } else {
                    ok = false
                    lastError = outcome.error
                }
            }
            refreshNow(ctx)
            _state.value = _state.value.copy(
                busy = false,
                message = if (ok) {
                    if (toOriginal) "已恢复首次写入前的原始值" else "已全部恢复系统默认"
                } else {
                    "恢复失败：${lastError ?: "未知错误"}"
                },
            )
            syncGuardService(ctx)
            scheduleQuietRefresh(ctx)
        }
    }

    fun setGuard(ctx: Context, enabled: Boolean) {
        ToolboxConfig.setGuardEnabled(enabled)
        _state.value = _state.value.copy(guardEnabled = enabled)
        syncGuardService(ctx)
    }

    fun clearMessage() {
        _state.value = _state.value.copy(message = null)
    }

    /** 应用回前台/开机/守护轮询时调用：对"应生效"的功能检查并重写被系统重置的 key。 */
    fun reapplyIfNeeded(ctx: Context) {
        if (ToolboxConfig.enabledFeatures().isEmpty()) return
        scope.launch { applyEnabledFeatures(ctx, notify = false) }
    }

    fun reapplyNow(ctx: Context) {
        scope.launch {
            applyEnabledFeatures(ctx, notify = true)
            _state.value = _state.value.copy(message = "已检查并重写被系统重置的项")
        }
    }

    suspend fun applyEnabledFeatures(ctx: Context, notify: Boolean) {
        val channel = OriginSettingsBridge.channelStatus(ctx)
        if (!channel.available) return
        ToolboxConfig.enabledFeatures().forEach { feature ->
            val values = OriginSettingsBridge.readValues(ctx, feature)
            if (!resolveFeatureOn(feature, values)) {
                val target = valuesToWrite(
                    feature,
                    ToolboxConfig.interpolation(),
                    ToolboxConfig.refreshTarget(),
                )
                OriginSettingsBridge.writeFeature(ctx, feature, target)
            }
        }
        if (notify) refreshNow(ctx)
    }

    /** 系统应用设置有延迟（尤其刷新率切换），写成功后 800ms 再静默刷新一次，保留提示消息。 */
    private fun scheduleQuietRefresh(ctx: Context) {
        scope.launch {
            delay(800)
            refreshNow(ctx, clearMessage = false)
        }
    }

    private fun syncGuardService(ctx: Context) {
        val shouldRun = ToolboxConfig.guardEnabled() && ToolboxConfig.enabledFeatures().isNotEmpty()
        if (shouldRun) ToolboxGuardService.start(ctx) else ToolboxGuardService.stop(ctx)
    }

    /* ---------------- 设备/显示信息 ---------------- */

    fun currentRefreshHz(ctx: Context): Float? = try {
        val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as? android.hardware.display.DisplayManager
        dm?.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.refreshRate
    } catch (_: Throwable) {
        null
    }

    /** v4.1.2: 当前显示模式（不是自适应瞬时值），用来判断高刷锁定有没有被系统按回去。 */
    private fun currentModeHz(ctx: Context): Float? = try {
        val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as? android.hardware.display.DisplayManager
        val display = dm?.getDisplay(android.view.Display.DEFAULT_DISPLAY)
        display?.mode?.refreshRate ?: display?.refreshRate
    } catch (_: Throwable) {
        null
    }
}
