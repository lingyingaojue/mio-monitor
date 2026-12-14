package com.a41probe.monitor.data.toolbox

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * OriginOS 调校的唯一状态机。
 *
 * 所有读写、守护、恢复、参数更新都进入同一个串行执行器。关闭意图在恢复动作之前持久化，
 * 因此 ContentObserver / 定时循环不可能在关闭途中把功能重新写回。
 */
object ToolboxController {

    data class FeatureUi(
        val feature: ToolboxFeature,
        val desired: Boolean,
        /** 系统当前是否完整处于目标值/RMS 请求是否归 Mio。 */
        val on: Boolean,
        val state: ToolboxFeatureState,
        val rawLine: String,
        val busy: Boolean = false,
        val error: String? = null,
        val observedHz: Float? = null,
        val notApplied: Boolean = false,
        val phase: ToolboxFeaturePhase = ToolboxFeaturePhase.OFF,
        val supported: Boolean = true,
        val supportReason: String? = null,
    )

    data class UiState(
        val supported: Boolean = true,
        val channel: ToolboxChannelStatus = ToolboxChannelStatus(false, false, false),
        val features: List<FeatureUi> = ToolboxFeature.entries.map {
            FeatureUi(it, false, false, ToolboxFeatureState.UNKNOWN, "读取中…", supported = false)
        },
        val currentRefreshHz: Float? = null,
        val interpolation: InterpolationPreset = INTERPOLATION_PRESETS[1],
        val interpolationPresets: List<InterpolationPreset> = INTERPOLATION_PRESETS,
        val superResolutionLevel: SuperResolutionLevel = SuperResolutionLevel.HIGH,
        val refreshTarget: Int = 144,
        val refreshTargets: List<Int> = REFRESH_TARGETS,
        val guardEnabled: Boolean = false,
        val acknowledged: Boolean = false,
        val busy: Boolean = false,
        val operatingFeature: ToolboxFeature? = null,
        val message: String? = null,
        val lastRefreshAt: Long = 0L,
        val backupsExist: Boolean = false,
        val observedHz: Float? = null,
        val rmsAvailable: Boolean = false,
        val rmsRate: Float? = null,
        val rmsReason: String? = null,
        val legacyPending: List<ToolboxFeature> = emptyList(),
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val commands = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val errors = mutableMapOf<ToolboxFeature, String>()
    private var migrationDone = false

    init {
        scope.launch {
            for (command in commands) {
                runCatching { command() }.onFailure { t ->
                    _state.value = _state.value.copy(
                        busy = false,
                        operatingFeature = null,
                        message = "内部错误：${t.message ?: t.javaClass.simpleName}",
                    )
                }
            }
        }
    }

    private suspend fun <T> submit(block: suspend () -> T): T {
        val deferred = CompletableDeferred<Result<T>>()
        commands.send { deferred.complete(runCatching { block() }) }
        return deferred.await().getOrThrow()
    }

    /* ---------------- 公共入口（全部串行） ---------------- */

    fun refresh(ctx: Context) {
        val app = ctx.applicationContext
        scope.launch { submit { refreshNow(app) } }
    }

    fun refreshDeviceInfo(ctx: Context) {
        val app = ctx.applicationContext
        scope.launch {
            submit {
                val status = OriginSettingsBridge.channelStatus(app)
                val probe = VivoRmsClient.probe(app)
                _state.value = _state.value.copy(
                    channel = status,
                    currentRefreshHz = currentRefreshHz(app),
                    rmsAvailable = probe.available,
                    rmsRate = probe.rateHz,
                    rmsReason = probe.reason,
                    acknowledged = ToolboxConfig.acknowledged(),
                    legacyPending = legacyPending(),
                )
            }
        }
    }

    /** App 进程启动/回到前台：恢复未完成事务、迁移旧版标记，再按已确认意图补偿。 */
    fun onAppForeground(ctx: Context) {
        val app = ctx.applicationContext
        ToolboxConfig.ensureInit(app)
        scope.launch {
            submit {
                ensureMigration(app)
                reconcileTransactions(app)
                reconcileDesired(app)
                refreshNow(app, clearMessage = false)
                syncGuardService(app)
            }
        }
    }

    fun setFeature(ctx: Context, feature: ToolboxFeature, enable: Boolean) {
        val app = ctx.applicationContext
        scope.launch { submit { setFeatureWork(app, feature, enable) } }
    }

    suspend fun setFeatureAwait(ctx: Context, feature: ToolboxFeature, enable: Boolean): String {
        val app = ctx.applicationContext
        return submit { setFeatureWork(app, feature, enable) }.message
    }

    fun setInterpolation(ctx: Context, preset: InterpolationPreset) {
        val app = ctx.applicationContext
        scope.launch { submit { setInterpolationWork(app, preset) } }
    }

    fun setRefreshTarget(ctx: Context, hz: Int) {
        val app = ctx.applicationContext
        scope.launch { submit { setRefreshTargetWork(app, hz) } }
    }

    fun setSuperResolution(ctx: Context, enabled: Boolean) {
        val app = ctx.applicationContext
        scope.launch { submit { setFeatureWork(app, ToolboxFeature.SUPER_RESOLUTION, enabled) } }
    }

    fun setSuperResolutionLevel(ctx: Context, level: SuperResolutionLevel) {
        val app = ctx.applicationContext
        scope.launch { submit { setSuperResolutionLevelWork(app, level) } }
    }

    suspend fun debugSetSuperResolutionLevel(ctx: Context, level: SuperResolutionLevel): String =
        submit { setSuperResolutionLevelWork(ctx.applicationContext, level) }

    /** 结束所有控制并恢复启用前快照。保留首次原始备份，不再提供会误删厂商键的“恢复默认”。 */
    fun restoreAll(ctx: Context) {
        val app = ctx.applicationContext
        scope.launch { submit { restoreAllWork(app) } }
    }

    suspend fun restoreAllAwait(ctx: Context): String {
        val app = ctx.applicationContext
        return submit { restoreAllWork(app) }
    }

    fun setGuard(ctx: Context, enabled: Boolean) {
        val app = ctx.applicationContext
        ToolboxConfig.setGuardEnabled(enabled)
        _state.value = _state.value.copy(guardEnabled = enabled)
        syncGuardService(app)
    }

    fun clearMessage() {
        _state.value = _state.value.copy(message = null)
    }

    fun reapplyIfNeeded(ctx: Context) {
        if (!ToolboxConfig.hasAnyDesiredOrLegacy()) return
        val app = ctx.applicationContext
        scope.launch { submit { reconcileDesired(app) } }
    }

    fun reapplyNow(ctx: Context) {
        val app = ctx.applicationContext
        scope.launch {
            submit {
                ensureMigration(app)
                reconcileTransactions(app)
                reconcileDesired(app, forceKeepApplied = true)
                refreshNow(app, clearMessage = false)
                _state.value = _state.value.copy(message = "已检查并补偿可保持的项目")
            }
        }
    }

    /** 守护服务只通过这里提交 reconcile；不会绕过串行队列直接写键。 */
    suspend fun applyEnabledFeatures(ctx: Context, notify: Boolean) {
        val app = ctx.applicationContext
        submit {
            ToolboxConfig.ensureInit(app)
            ensureMigration(app)
            reconcileTransactions(app)
            reconcileDesired(app)
            if (notify) refreshNow(app, clearMessage = false)
        }
    }

    suspend fun debugState(ctx: Context): String = submit {
        val app = ctx.applicationContext
        ensureMigration(app)
        refreshNow(app)
        val features = _state.value.features
        features.joinToString(";") { ui ->
            "${ui.feature.id}:desired=${ui.desired},on=${ui.on},phase=${ui.phase}"
        }
    }

    suspend fun debugSetInterpolation(ctx: Context, preset: InterpolationPreset): String =
        submit { setInterpolationWork(ctx.applicationContext, preset) }

    suspend fun debugSetRefresh(ctx: Context, hz: Int): String =
        submit { setRefreshTargetWork(ctx.applicationContext, hz) }

    suspend fun debugGuard(ctx: Context, on: Boolean): String {
        setGuard(ctx.applicationContext, on)
        return "guard=$on"
    }

    /* ---------------- 事务实现 ---------------- */

    private suspend fun setFeatureWork(ctx: Context, feature: ToolboxFeature, enable: Boolean): OperationResult {
        ToolboxConfig.ensureInit(ctx)
        ensureMigration(ctx)
        reconcileTransactions(ctx)
        _state.value = _state.value.copy(busy = true, operatingFeature = feature, message = null)
        val outcome = if (enable) {
            if (ToolboxConfig.featureEnabled(feature)) {
                reconcileDesired(ctx)
                OperationResult(true, "${feature.title}已处于开启请求，已检查实际状态")
            } else {
                enableFeature(ctx, feature)
            }
        } else {
            if (feature == ToolboxFeature.SUPER_RESOLUTION) disableSuperResolution(ctx) else disableFeature(ctx, feature)
        }
        if (outcome.ok) errors.remove(feature) else errors[feature] = outcome.message
        _state.value = _state.value.copy(busy = false, operatingFeature = null)
        refreshNow(ctx, clearMessage = true)
        _state.value = _state.value.copy(message = outcome.message)
        syncGuardService(ctx)
        scheduleQuietRefresh(ctx)
        return outcome
    }

    private suspend fun enableFeature(ctx: Context, feature: ToolboxFeature): OperationResult {
        val spec = currentSpec(feature)
        val status = OriginSettingsBridge.channelStatus(ctx)
        val support = supportInfo(ctx, spec, status, VivoRmsClient.probe(ctx))
        if (!support.ok) return OperationResult(false, "失败：${support.reason}")
        if (feature == ToolboxFeature.SUPER_RESOLUTION) {
            return enableSuperResolution(ctx, ToolboxConfig.superResolutionLevel())
        }
        val sharedBefore = if (feature == ToolboxFeature.FRAME_INTERPOLATION) {
            val actual = OriginSettingsBridge.read(ctx, SUPER_RESOLUTION_KEY)
            ToolboxConfig.captureSharedSuperOriginal(actual)
            actual
        } else {
            null
        }
        // 显式超分由仲裁器管理：Mio 已接管时允许插帧共存；检测到外部显式档位时不擅自覆盖。
        if (feature == ToolboxFeature.FRAME_INTERPOLATION) {
            val superRes = OriginSettingsBridge.read(ctx, SUPER_RESOLUTION_KEY)
            val explicitManaged = ToolboxConfig.featureEnabled(ToolboxFeature.SUPER_RESOLUTION) &&
                SuperResolutionLevel.entries.any { it.value == superRes }
            if (!superRes.isNullOrBlank() && superRes !in setOf("0:", "0:0", "2:") && !explicitManaged) {
                return OperationResult(false, "失败：检测到外部超分档位，请先开启“游戏超分”由 Mio 接管或恢复系统原值")
            }
        }

        val before = spec.managedKeys.associateWith { OriginSettingsBridge.read(ctx, it) }
        ToolboxConfig.saveSnapshot(feature, before, original = true)
        ToolboxConfig.setFeatureEnabled(feature, false)
        ToolboxConfig.setTransaction(feature, TX_ENABLE)
        var written = OriginSettingsBridge.writeValues(ctx, spec.onValues, status)
        var stable = written.ok && isStable(ctx, spec, spec.onValues)
        // GameCube/GameWatch 的监听可能在前一轮未稳定时回写；给短暂退避后重试整组，
        // 仍失败才回滚，避免一次瞬态竞态就误报“此功能无法启用”。
        var attempt = 0
        while (!stable && attempt < 2) {
            attempt++
            delay(350L)
            written = OriginSettingsBridge.writeValues(ctx, spec.onValues, OriginSettingsBridge.channelStatus(ctx))
            stable = written.ok && isStable(ctx, spec, spec.onValues)
        }
        val displayAccepted = feature != ToolboxFeature.REFRESH_LOCK ||
            refreshObserved(ctx, ToolboxConfig.refreshTarget())
        if (!stable || !displayAccepted) {
            val reason = if (!stable) written.error ?: "写入后立即被系统改回"
            else "系统未采用 ${ToolboxConfig.refreshTarget()}Hz（当前实测 ${currentRefreshHz(ctx)?.let { "%.0f".format(it) } ?: "未知"}Hz）"
            val restored = OriginSettingsBridge.writeValues(ctx, before, OriginSettingsBridge.channelStatus(ctx))
            if (restored.ok) {
                ToolboxConfig.clearSnapshot(feature)
                ToolboxConfig.clearOriginal(feature)
                ToolboxConfig.setTransaction(feature, null)
            }
            return OperationResult(false, "失败：$reason${if (restored.ok) "（已回滚）" else "（回滚待重试）"}")
        }
        if (feature == ToolboxFeature.FRAME_INTERPOLATION) {
            val sharedTarget = effectiveShared(ctx, interpolationOverride = true)
            if (!applySharedValue(ctx, sharedTarget)) {
                val restored = OriginSettingsBridge.writeValues(ctx, before, OriginSettingsBridge.channelStatus(ctx))
                OriginSettingsBridge.writeValues(
                    ctx, mapOf(SUPER_RESOLUTION_KEY to sharedBefore), OriginSettingsBridge.channelStatus(ctx),
                )
                if (restored.ok) {
                    ToolboxConfig.clearSnapshot(feature)
                    ToolboxConfig.clearOriginal(feature)
                    ToolboxConfig.setTransaction(feature, null)
                }
                return OperationResult(false, "失败：共享超分键未保持${if (restored.ok) "（已回滚）" else "（回滚待重试）"}")
            }
        }
        ToolboxConfig.setFeatureEnabled(feature, true)
        ToolboxConfig.setTransaction(feature, null)
        return if (feature == ToolboxFeature.REFRESH_LOCK) {
            val now = currentRefreshHz(ctx)?.let { "%.0f".format(it) } ?: "未知"
            OperationResult(true, "高刷模式已设置并保持（当前实测 ${now}Hz；系统仍可按场景自适应）")
        } else {
            OperationResult(true, "${feature.title}参数已写入并保持")
        }
    }

    private suspend fun disableFeature(ctx: Context, feature: ToolboxFeature): OperationResult {
        val spec = currentSpec(feature)
        // 关闭意图必须先落盘，且不受当前实际值是 on 还是已回默认影响。
        ToolboxConfig.setFeatureEnabled(feature, false)
        ToolboxConfig.setTransaction(feature, TX_DISABLE)
        val baseline = baselineFor(feature, spec)
            ?: return OperationResult(false, "失败：没有启用前快照，无法安全恢复；可结束全部控制重试")
        val result = OriginSettingsBridge.writeValues(ctx, baseline, OriginSettingsBridge.channelStatus(ctx))
        if (!result.ok) return OperationResult(false, "关闭未完成：${result.error ?: "恢复失败"}")
        // 给厂商观察者一个极短窗口，避免刚恢复又被旧回调覆盖。
        delay(STABILITY_DELAY_MS)
        val mismatch = spec.managedKeys.firstOrNull { OriginSettingsBridge.read(ctx, it) != baseline[it] }
        if (mismatch != null) {
            return OperationResult(false, "关闭未完成：${readKeyId(mismatch)} 尚未恢复到启用前值")
        }
        if (feature == ToolboxFeature.FRAME_INTERPOLATION) {
            val sharedTarget = effectiveShared(ctx)
            if (!applySharedValue(ctx, sharedTarget)) {
                return OperationResult(false, "关闭未完成：共享超分键尚未交给当前有效层或恢复基线")
            }
        }
        ToolboxConfig.setTransaction(feature, null)
        ToolboxConfig.clearSnapshot(feature)
        return OperationResult(true, "${feature.title}已关闭并恢复启用前值")
    }

    private suspend fun enableRms(ctx: Context, spec: ToolboxFeatureSpec): OperationResult {
        val target = ToolboxConfig.refreshTarget()
        if (target !in supportedRefreshTargets(ctx)) {
            return OperationResult(false, "失败：面板不支持 ${target}Hz 档位")
        }
        // 遵循参考实现的“先投新 handle，再撤旧 handle”，避免 release 与 acquire 乱序。
        val oldHandle = ToolboxConfig.rmsHandle()
        val handle = VivoRmsProtocol.nextHandle(oldHandle)
        ToolboxConfig.setFeatureEnabled(ToolboxFeature.REFRESH_LOCK, false)
        ToolboxConfig.setTransaction(ToolboxFeature.REFRESH_LOCK, TX_ENABLE)
        if (!VivoRmsClient.acquire(ctx, handle, target) || !awaitRmsApplied(ctx, target)) {
            val saw = VivoRmsClient.probe(ctx)
            VivoRmsClient.release(ctx, handle)
            if (oldHandle != null) VivoRmsClient.release(ctx, oldHandle)
            ToolboxConfig.setRmsHandle(null)
            ToolboxConfig.setTransaction(ToolboxFeature.REFRESH_LOCK, null)
            ToolboxConfig.setRmsVoteSupport(false)
            return OperationResult(
                false,
                "失败：RMS 未接受 ${target}Hz 投票（当前 ${saw.rateHz ?: "?"}Hz / ${saw.reason ?: "?"}）" +
                    (VivoRmsClient.lastError?.let { "（$it）" } ?: ""),
            )
        }
        if (oldHandle != null && oldHandle != handle) VivoRmsClient.release(ctx, oldHandle)
        ToolboxConfig.setRmsHandle(handle)
        ToolboxConfig.setRmsVoteSupport(true)
        ToolboxConfig.setFeatureEnabled(ToolboxFeature.REFRESH_LOCK, true)
        ToolboxConfig.setTransaction(ToolboxFeature.REFRESH_LOCK, null)
        return OperationResult(true, "高刷锁定已请求 ${target}Hz（RMS handle=$handle）")
    }

    private suspend fun disableRms(ctx: Context): OperationResult {
        val f = ToolboxFeature.REFRESH_LOCK
        ToolboxConfig.setFeatureEnabled(f, false)
        ToolboxConfig.setTransaction(f, TX_DISABLE)
        VivoRmsClient.releaseBoth(ctx)
        val released = awaitRmsReleased(ctx)
        if (!released) {
            return OperationResult(false, "关闭未完成：RMS 请求仍归 Mio，重试关闭即可")
        }
        ToolboxConfig.setRmsHandle(null)
        ToolboxConfig.setTransaction(f, null)
        val now = VivoRmsClient.activeRate()?.let { "%.0f".format(it) } ?: "未知"
        return OperationResult(true, "高刷锁定已释放（当前由系统/前台应用决定：$now Hz）")
    }

    private suspend fun setInterpolationWork(ctx: Context, preset: InterpolationPreset): String {
        ToolboxConfig.ensureInit(ctx)
        ensureMigration(ctx)
        reconcileTransactions(ctx)
        val feature = ToolboxFeature.FRAME_INTERPOLATION
        _state.value = _state.value.copy(busy = true, operatingFeature = feature, message = null)
        val message = if (ToolboxConfig.featureEnabled(feature)) {
            updateActiveInterpolation(ctx, preset)
        } else {
            ToolboxConfig.setInterpolation(preset)
            "插帧档位已保存：${preset.label}（开启后生效）"
        }
        _state.value = _state.value.copy(busy = false, operatingFeature = null)
        refreshNow(ctx)
        _state.value = _state.value.copy(message = message)
        scheduleQuietRefresh(ctx)
        return message
    }

    private suspend fun updateActiveInterpolation(ctx: Context, preset: InterpolationPreset): String {
        val feature = ToolboxFeature.FRAME_INTERPOLATION
        val old = ToolboxConfig.interpolation()
        val newSpec = featureSpec(feature, preset)
        val oldValues = featureSpec(feature, old).onValues
        if (!ToolboxConfig.snapshotExists(feature)) return "失败：缺少启用前快照，请先关闭再重开"
        ToolboxConfig.setTransaction(feature, TX_UPDATE)
        val written = OriginSettingsBridge.writeValues(ctx, newSpec.onValues, OriginSettingsBridge.channelStatus(ctx))
        if (written.ok && isStable(ctx, newSpec, newSpec.onValues)) {
            ToolboxConfig.setInterpolation(preset)
            ToolboxConfig.setTransaction(feature, null)
            return "插帧档位已更新为 ${preset.label}"
        }
        val restoredOld = OriginSettingsBridge.writeValues(ctx, oldValues, OriginSettingsBridge.channelStatus(ctx))
        if (restoredOld.ok) {
            ToolboxConfig.setTransaction(feature, null)
            return "失败：${written.error ?: "新档位未保持"}（已恢复原档位 ${old.label}）"
        }
        ToolboxConfig.setFeatureEnabled(feature, false)
        return "失败：新档位未保持且旧档位恢复失败；已撤销意图，请关闭重试"
    }

    private suspend fun setRefreshTargetWork(ctx: Context, hz: Int): String {
        ToolboxConfig.ensureInit(ctx)
        ensureMigration(ctx)
        reconcileTransactions(ctx)
        val feature = ToolboxFeature.REFRESH_LOCK
        if (hz !in supportedRefreshTargets(ctx)) return "失败：面板不支持 ${hz}Hz 档位"
        _state.value = _state.value.copy(busy = true, operatingFeature = feature, message = null)
        val message = if (!ToolboxConfig.featureEnabled(feature)) {
            ToolboxConfig.setRefreshTarget(hz)
            "高刷目标已保存：${hz}Hz（开启后生效）"
        } else {
            updateActiveRefresh(ctx, hz)
        }
        _state.value = _state.value.copy(busy = false, operatingFeature = null)
        refreshNow(ctx)
        _state.value = _state.value.copy(message = message)
        scheduleQuietRefresh(ctx)
        return message
    }

    private suspend fun updateActiveRefresh(ctx: Context, hz: Int): String {
        val f = ToolboxFeature.REFRESH_LOCK
        val old = ToolboxConfig.refreshTarget()
        val status = OriginSettingsBridge.channelStatus(ctx)
        ToolboxConfig.setTransaction(f, TX_UPDATE)
        val result = OriginSettingsBridge.writeValues(ctx, mapOf(VIVO_REFRESH_KEY to hz.toString()), status)
        delay(STABILITY_DELAY_MS)
        if (!result.ok || OriginSettingsBridge.read(ctx, VIVO_REFRESH_KEY) != hz.toString() || !refreshObserved(ctx, hz)) {
            // 恢复旧档位键；是否真正达到由上层诚实显示，不把失败的新档留作“已生效”。
            OriginSettingsBridge.writeValues(ctx, mapOf(VIVO_REFRESH_KEY to old.toString()), status)
            ToolboxConfig.setTransaction(f, null)
            return "失败：系统未采用 ${hz}Hz（当前实测 ${currentRefreshHz(ctx)?.let { "%.0f".format(it) } ?: "未知"}Hz），保持原目标 ${old}Hz"
        }
        ToolboxConfig.setRefreshTarget(hz)
        ToolboxConfig.setTransaction(f, null)
        return "高刷模式已更新为 ${hz}Hz（当前实测 ${currentRefreshHz(ctx)?.let { "%.0f".format(it) } ?: "未知"}Hz）"
    }

    /* ---------------- 超分与插帧共享键仲裁 ---------------- */

    private fun effectiveShared(
        ctx: Context,
        interpolationOverride: Boolean? = null,
        superOverride: Boolean? = null,
        levelOverride: SuperResolutionLevel? = null,
    ): String? = SuperResolutionPolicy.effectiveValue(
        superDesired = superOverride ?: ToolboxConfig.featureEnabled(ToolboxFeature.SUPER_RESOLUTION),
        level = levelOverride ?: ToolboxConfig.superResolutionLevel(),
        interpolationDesired = interpolationOverride ?: ToolboxConfig.featureEnabled(ToolboxFeature.FRAME_INTERPOLATION),
        original = ToolboxConfig.sharedSuperOriginal(),
    )

    private suspend fun applySharedValue(ctx: Context, target: String?): Boolean {
        val written = OriginSettingsBridge.writeValues(
            ctx, mapOf(SUPER_RESOLUTION_KEY to target), OriginSettingsBridge.channelStatus(ctx),
        )
        if (!written.ok) return false
        delay(STABILITY_DELAY_MS)
        return OriginSettingsBridge.read(ctx, SUPER_RESOLUTION_KEY) == target
    }

    private suspend fun enableSuperResolution(ctx: Context, level: SuperResolutionLevel): OperationResult {
        val f = ToolboxFeature.SUPER_RESOLUTION
        val actual = OriginSettingsBridge.read(ctx, SUPER_RESOLUTION_KEY)
        ToolboxConfig.captureSharedSuperOriginal(actual)
        ToolboxConfig.setFeatureEnabled(f, false)
        ToolboxConfig.setTransaction(f, TX_ENABLE)
        val target = effectiveShared(ctx, superOverride = true, levelOverride = level)
        if (!applySharedValue(ctx, target)) {
            applySharedValue(ctx, actual)
            ToolboxConfig.setTransaction(f, null)
            return OperationResult(false, "失败：固件未接受超分档位 ${level.label}（${level.value}）")
        }
        ToolboxConfig.setSuperResolutionLevel(level)
        ToolboxConfig.setFeatureEnabled(f, true)
        ToolboxConfig.setTransaction(f, null)
        return OperationResult(true, "游戏超分已设为${level.label}并保持")
    }

    private suspend fun disableSuperResolution(ctx: Context): OperationResult {
        val f = ToolboxFeature.SUPER_RESOLUTION
        ToolboxConfig.setFeatureEnabled(f, false)
        ToolboxConfig.setTransaction(f, TX_DISABLE)
        val target = effectiveShared(ctx)
        if (!applySharedValue(ctx, target)) {
            return OperationResult(false, "关闭未完成：共享超分键尚未交还给插帧层或恢复原值")
        }
        ToolboxConfig.setTransaction(f, null)
        return OperationResult(true, "游戏超分已关闭，共享超分键已恢复/交还给插帧层")
    }

    private suspend fun setSuperResolutionLevelWork(ctx: Context, level: SuperResolutionLevel): String {
        ToolboxConfig.ensureInit(ctx)
        ensureMigration(ctx)
        reconcileTransactions(ctx)
        val f = ToolboxFeature.SUPER_RESOLUTION
        _state.value = _state.value.copy(busy = true, operatingFeature = f, message = null)
        val message = if (!ToolboxConfig.featureEnabled(f)) {
            ToolboxConfig.setSuperResolutionLevel(level)
            "超分档位已保存：${level.label}（开启后生效）"
        } else {
            val old = ToolboxConfig.superResolutionLevel()
            ToolboxConfig.setTransaction(f, TX_UPDATE)
            val target = effectiveShared(ctx, superOverride = true, levelOverride = level)
            if (applySharedValue(ctx, target)) {
                ToolboxConfig.setSuperResolutionLevel(level)
                ToolboxConfig.setTransaction(f, null)
                "超分档位已更新为${level.label}"
            } else {
                applySharedValue(ctx, effectiveShared(ctx, superOverride = true, levelOverride = old))
                ToolboxConfig.setTransaction(f, null)
                "失败：固件未接受超分档位 ${level.label}，保持${old.label}"
            }
        }
        _state.value = _state.value.copy(busy = false, operatingFeature = null)
        refreshNow(ctx)
        _state.value = _state.value.copy(message = message)
        scheduleQuietRefresh(ctx)
        return message
    }

    private suspend fun restoreAllWork(ctx: Context): String {
        ToolboxConfig.ensureInit(ctx)
        ensureMigration(ctx)
        reconcileTransactions(ctx)
        _state.value = _state.value.copy(busy = true, message = null)
        var failed = 0
        // 先撤销全部意图，再释放/恢复，避免守护在恢复期间重新写入。
        ToolboxFeature.entries.forEach { ToolboxConfig.setFeatureEnabled(it, false) }
        // 清掉可能由旧版 RMS 遗留的投票；新实现不依赖 RMS。
        VivoRmsClient.releaseBoth(ctx)
        ToolboxConfig.setRmsHandle(null)
        ToolboxFeature.entries.forEach { feature ->
            val spec = currentSpec(feature)
            val baseline = baselineFor(feature, spec)
            if (baseline == null) {
                if (ToolboxConfig.transaction(feature) != null) failed++
                return@forEach
            }
            val result = OriginSettingsBridge.writeValues(ctx, baseline, OriginSettingsBridge.channelStatus(ctx))
            if (result.ok) {
                ToolboxConfig.clearSnapshot(feature)
                ToolboxConfig.setTransaction(feature, null)
                errors.remove(feature)
            } else {
                failed++
                errors[feature] = result.error ?: "恢复失败"
                ToolboxConfig.setTransaction(feature, TX_DISABLE)
            }
        }
        // 两个功能都撤销后，共享超分键只恢复一次最初基线（null 表示原本不存在）。
        ToolboxConfig.sharedSuperOriginal()?.let { original ->
            val sharedTarget = if (original.first) original.second else null
            if (!applySharedValue(ctx, sharedTarget)) {
                failed++
                errors[ToolboxFeature.SUPER_RESOLUTION] = "共享超分键尚未恢复"
            }
        }
        // 旧版遗留键也尽力恢复一次。
        ToolboxFeature.entries.filter { ToolboxConfig.legacyEnabled(it) }.forEach { legacyRestore(ctx, it) }
        _state.value = _state.value.copy(busy = false)
        refreshNow(ctx)
        val message = if (failed == 0) "已结束全部控制并恢复启用前状态" else "部分项目尚未恢复（$failed 项），可再次重试"
        _state.value = _state.value.copy(message = message)
        syncGuardService(ctx)
        scheduleQuietRefresh(ctx)
        return message
    }

    /* ---------------- 恢复、迁移与 reconcile ---------------- */

    private suspend fun reconcileTransactions(ctx: Context) {
        ToolboxFeature.entries.forEach { feature ->
            if (ToolboxConfig.transaction(feature) == null) return@forEach
            ToolboxConfig.setFeatureEnabled(feature, false)
            if (feature == ToolboxFeature.SUPER_RESOLUTION) {
                if (applySharedValue(ctx, effectiveShared(ctx))) {
                    ToolboxConfig.setTransaction(feature, null)
                } else {
                    errors[feature] = "未完成超分事务恢复待重试"
                }
                return@forEach
            }
            val spec = currentSpec(feature)
            val baseline = baselineFor(feature, spec)
            if (baseline != null) {
                val result = OriginSettingsBridge.writeValues(ctx, baseline, OriginSettingsBridge.channelStatus(ctx))
                if (result.ok) {
                    val sharedOk = feature != ToolboxFeature.FRAME_INTERPOLATION ||
                        applySharedValue(ctx, effectiveShared(ctx))
                    if (sharedOk) {
                        ToolboxConfig.clearSnapshot(feature)
                        ToolboxConfig.setTransaction(feature, null)
                    } else {
                        errors[feature] = "未完成事务恢复待重试：共享超分键"
                    }
                } else {
                    errors[feature] = "未完成事务恢复待重试：${result.error ?: "失败"}"
                }
            }
            // 中途事务一律回滚为关闭，绝不把半完成当成功；只处理本轮遇到的一项即可。
            if (ToolboxConfig.transaction(feature) == null) return@forEach
        }
    }

    private suspend fun reconcileDesired(ctx: Context, forceKeepApplied: Boolean = false) {
        val status = OriginSettingsBridge.channelStatus(ctx)
        val probe = VivoRmsClient.probe(ctx)
        ToolboxFeature.entries.forEach { feature ->
            if (!ToolboxConfig.featureEnabled(feature)) return@forEach
            val spec = currentSpec(feature)
            if (!supportInfo(ctx, spec, status, probe).ok) return@forEach
            if (spec.mechanism == ToolboxMechanism.RMS_VOTE) {
                val handle = ToolboxConfig.rmsHandle()
                val target = ToolboxConfig.refreshTarget()
                if (handle == null) {
                    val fresh = VivoRmsProtocol.nextHandle(null)
                    if (VivoRmsClient.acquire(ctx, fresh, target)) ToolboxConfig.setRmsHandle(fresh)
                } else if (!(probe.ours && rateMatches(probe.rateHz, target))) {
                    // 同一 handle 的重复 acquire 会被服务忽略；重启丢失后会重新建立。
                    VivoRmsClient.acquire(ctx, handle, target)
                }
            } else if (spec.keepApplied) {
                val values = OriginSettingsBridge.readValues(ctx, spec.keys)
                if (!isFeatureAppliedOnDevice(spec, values)) {
                    val result = OriginSettingsBridge.writeValues(ctx, spec.onValues, status)
                    if (!result.ok) errors[feature] = "重新应用失败：${result.error ?: "被系统拒绝"}"
                }
            }
        }
        val superDesired = ToolboxConfig.featureEnabled(ToolboxFeature.SUPER_RESOLUTION)
        val interpolationDesired = ToolboxConfig.featureEnabled(ToolboxFeature.FRAME_INTERPOLATION)
        if (SuperResolutionPolicy.effectiveOwner(superDesired, interpolationDesired) != SharedKeyOwner.NONE) {
            val target = effectiveShared(ctx)
            if (OriginSettingsBridge.read(ctx, SUPER_RESOLUTION_KEY) != target) {
                if (!applySharedValue(ctx, target)) {
                    errors[ToolboxFeature.SUPER_RESOLUTION] = "共享超分键被系统重置且重新应用失败"
                }
            }
        }
        if (forceKeepApplied) Unit
    }

    private suspend fun ensureMigration(ctx: Context) {
        ToolboxConfig.ensureInit(ctx)
        if (migrationDone) return
        migrationDone = true
        val version = ToolboxConfig.schemaVersion()
        if (version >= ToolboxConfig.SCHEMA_VERSION) return
        if (version < 2) {
            ToolboxFeature.entries.forEach { feature ->
                if (!ToolboxConfig.legacyEnabled(feature)) return@forEach
                legacyRestore(ctx, feature)
            }
        }
        if (version < 3) {
            // v2 的高刷由 RMS 投票驱动，本固件未采纳。升级到双后端方案后释放旧投票，
            // 旧 desired 不当作已生效，清掉相关快照让用户用新后端重新开启。
            if (ToolboxConfig.rmsHandle() != null || ToolboxConfig.rmsVoteSupport() == true) {
                VivoRmsClient.releaseBoth(ctx)
            }
            ToolboxConfig.setRmsHandle(null)
            ToolboxConfig.setRmsVoteSupport(null)
            if (ToolboxConfig.featureEnabled(ToolboxFeature.REFRESH_LOCK)) {
                ToolboxConfig.setFeatureEnabled(ToolboxFeature.REFRESH_LOCK, false)
                ToolboxConfig.clearSnapshot(ToolboxFeature.REFRESH_LOCK)
                ToolboxConfig.setTransaction(ToolboxFeature.REFRESH_LOCK, null)
                errors[ToolboxFeature.REFRESH_LOCK] = "旧版 RMS 控制已撤销，请用高刷模式重新开启"
            }
        }
        if (version < 4) {
            // 只搬移共享键的原始基线，不动当前已开启的插帧与其它调校。
            ToolboxConfig.migrateSharedSuperFromInterpolation()
        }
        ToolboxConfig.markSchemaCurrent()
    }

    /**
     * 旧版标记只做清理，绝不重新启用：实际值等于旧备份就直接清标记；
     * 确有偏离且有原值时恢复一次。失败保留 marker，下一次打开 App/手动恢复继续。
     */
    private suspend fun legacyRestore(ctx: Context, feature: ToolboxFeature): Boolean {
        val legacyKeys = legacyKeys(feature)
        val status = OriginSettingsBridge.channelStatus(ctx)
        val targets = LinkedHashMap<ToolboxKey, String?>()
        var needsWrite = false
        var complete = true
        legacyKeys.forEach { key ->
            val actual = OriginSettingsBridge.read(ctx, key)
            val backup = ToolboxConfig.legacyBackupOriginal(key)
            if (backup == null) {
                // 没有备份：旧功能多半从未成功写入；仅清标记，不乱删当前值。
                return@forEach
            }
            val original = if (backup.first) backup.second else null
            if (actual != original) {
                needsWrite = true
                targets[key] = original
                if (!status.canWrite(key.namespace)) complete = false
            }
        }
        if (!needsWrite) {
            ToolboxConfig.clearLegacyEnabled(feature)
            ToolboxConfig.clearLegacyBackup(feature)
            return true
        }
        if (!complete) return false
        val result = OriginSettingsBridge.writeValues(ctx, targets, status)
        if (result.ok) {
            ToolboxConfig.clearLegacyEnabled(feature)
            ToolboxConfig.clearLegacyBackup(feature)
            return true
        }
        return false
    }

    private fun legacyKeys(feature: ToolboxFeature): List<ToolboxKey> = when (feature) {
        ToolboxFeature.REFRESH_LOCK -> listOf(VIVO_REFRESH_KEY)
        ToolboxFeature.SUPER_RESOLUTION -> listOf(SUPER_RESOLUTION_KEY)
        ToolboxFeature.TOUCH_BOOST -> listOf(LEGACY_TOUCH_KEY)
        ToolboxFeature.FRAME_INTERPOLATION -> listOf(LEGACY_INTERPOLATION_KEY)
        ToolboxFeature.VISUAL_ENHANCE -> keysOf(feature)
        ToolboxFeature.MONSTER_PLUS -> keysOf(feature)
    }

    /* ---------------- 读取与 UI 投影 ---------------- */

    private fun currentSpec(feature: ToolboxFeature): ToolboxFeatureSpec =
        featureSpec(
            feature,
            ToolboxConfig.interpolation(),
            ToolboxConfig.refreshTarget(),
            ToolboxConfig.superResolutionLevel(),
        )

    private fun baselineFor(feature: ToolboxFeature, spec: ToolboxFeatureSpec): Map<ToolboxKey, String?>? {
        ToolboxConfig.snapshot(feature)?.let { return it }
        val legacy = LinkedHashMap<ToolboxKey, String?>()
        spec.managedKeys.forEach { key ->
            val backup = ToolboxConfig.legacyBackupOriginal(key) ?: return@forEach
            legacy[key] = if (backup.first) backup.second else null
        }
        return legacy.takeIf { it.size == spec.managedKeys.size }
    }

    private fun supportInfo(
        ctx: Context,
        spec: ToolboxFeatureSpec,
        status: ToolboxChannelStatus,
        probe: RmsProbe,
    ): Support {
        if (spec.mechanism == ToolboxMechanism.RMS_VOTE) {
            return when {
                !probe.available -> Support(false, "此固件没有可用的 vivo RMS 服务")
                ToolboxConfig.rmsVoteSupport() == false ->
                    Support(false, "RMS 可查询，但此固件不采用 App 发起的固定刷新率投票")
                else -> Support(true, null)
            }
        }
        if (OriginSettingsBridge.read(ctx, spec.requiredKey) == null) {
            return Support(false, "此固件未提供 ${readKeyId(spec.requiredKey)}")
        }
        if (!spec.keys.all { status.canWrite(it.namespace) }) {
            return Support(false, "需要已授权的 Shizuku / Root（system 参数）")
        }
        return Support(true, null)
    }

    private data class Support(val ok: Boolean, val reason: String?)

    private fun isStable(ctx: Context, spec: ToolboxFeatureSpec, expected: Map<ToolboxKey, String>): Boolean {
        val first = OriginSettingsBridge.readValues(ctx, spec.keys)
        if (spec.keys.any { normalizeSettingValue(first[readKeyId(it)]) != expected[it] }) return false
        Thread.sleep(STABILITY_DELAY_MS)
        val second = OriginSettingsBridge.readValues(ctx, spec.keys)
        return spec.keys.all { normalizeSettingValue(second[readKeyId(it)]) == expected[it] }
    }

    private suspend fun refreshNow(ctx: Context, clearMessage: Boolean = true) {
        ToolboxConfig.ensureInit(ctx)
        val supported = isOriginTuningSupported()
        val status = OriginSettingsBridge.channelStatus(ctx)
        val probe = VivoRmsClient.probe(ctx)
        val targets = supportedRefreshTargets(ctx)
        val configured = ToolboxConfig.refreshTarget().let { saved ->
            if (saved in targets) saved else targets.lastOrNull() ?: saved
        }
        val liveHz = currentModeHz(ctx)
        val operating = _state.value.operatingFeature
        val features = ToolboxFeature.entries.map { feature ->
            val spec = currentSpec(feature)
            val values = if (supported && spec.mechanism == ToolboxMechanism.SETTINGS) {
                OriginSettingsBridge.readValues(ctx, spec.keys)
            } else {
                emptyMap()
            }
            val support = if (!supported) Support(false, "非 vivo / iQOO OriginOS 设备")
            else supportInfo(ctx, spec, status, probe)
            buildFeatureUi(ctx, spec, values, status, probe, supported, support, operating)
        }
        _state.value = _state.value.copy(
            supported = supported,
            channel = status,
            features = features,
            currentRefreshHz = currentRefreshHz(ctx),
            interpolation = ToolboxConfig.interpolation(),
            interpolationPresets = INTERPOLATION_PRESETS.filter { it.targetFps in targets }.ifEmpty { INTERPOLATION_PRESETS },
            superResolutionLevel = ToolboxConfig.superResolutionLevel(),
            refreshTarget = configured,
            refreshTargets = targets,
            guardEnabled = ToolboxConfig.guardEnabled(),
            acknowledged = ToolboxConfig.acknowledged(),
            busy = operating != null,
            operatingFeature = operating,
            message = if (clearMessage) null else _state.value.message,
            lastRefreshAt = System.currentTimeMillis(),
            backupsExist = ToolboxFeature.entries.any { ToolboxConfig.snapshotExists(it) || ToolboxConfig.originalBackupExists(it) },
            observedHz = liveHz ?: _state.value.observedHz,
            rmsAvailable = probe.available,
            rmsRate = probe.rateHz,
            rmsReason = probe.reason,
            legacyPending = legacyPending(),
        )
    }

    private fun buildFeatureUi(
        ctx: Context,
        spec: ToolboxFeatureSpec,
        values: Map<String, String?>,
        status: ToolboxChannelStatus,
        probe: RmsProbe,
        deviceSupported: Boolean,
        support: Support,
        operating: ToolboxFeature?,
    ): FeatureUi {
        val feature = spec.feature
        val desired = ToolboxConfig.featureEnabled(feature)
        val applied = when {
            !deviceSupported || !support.ok -> false
            spec.mechanism == ToolboxMechanism.RMS_VOTE -> probe.ours && rateMatches(probe.rateHz, ToolboxConfig.refreshTarget())
            else -> isFeatureAppliedOnDevice(spec, values)
        }
        val phase = when {
            !deviceSupported || !support.ok -> ToolboxFeaturePhase.UNSUPPORTED
            operating == feature -> ToolboxFeaturePhase.APPLYING
            desired && applied -> ToolboxFeaturePhase.APPLIED
            desired -> ToolboxFeaturePhase.DRIFTED
            applied -> ToolboxFeaturePhase.RESIDUAL
            else -> ToolboxFeaturePhase.OFF
        }
        val rawLine = when (feature) {
            ToolboxFeature.REFRESH_LOCK -> {
                val now = currentRefreshHz(ctx)?.let { "%.0f".format(it) } ?: "未知"
                val mode = values["global.vivo_screen_refresh_rate_mode"] ?: "未设置"
                "模式值 $mode · 实测当前 ${now}Hz · 目标 ${ToolboxConfig.refreshTarget()}Hz（系统可按场景自适应）"
            }
            ToolboxFeature.TOUCH_BOOST -> "当前值：${values["system.vts_game_para_adjust"] ?: "未设置"}"
            ToolboxFeature.FRAME_INTERPOLATION -> {
                val raw = values["system.gamecube_frame_interpolation_for_sr"]
                val parsed = parseFrameInterpolation(raw)
                when {
                    raw == null -> "当前值：未设置"
                    parsed != null -> "当前值：${parsed.first}→${parsed.second} 帧"
                    else -> "当前值：$raw"
                }
            }
            ToolboxFeature.VISUAL_ENHANCE -> "当前值：${values["system.gamecube_hawkeye_effective"] ?: "未设置"}"
            ToolboxFeature.SUPER_RESOLUTION ->
                "共享键值：${SuperResolutionPolicy.describeCurrent(values["secure.gamecube_super_resolution"])}" +
                    " · 目标 ${ToolboxConfig.superResolutionLevel().label}（${ToolboxConfig.superResolutionLevel().value}）"
            ToolboxFeature.MONSTER_PLUS -> buildString {
                append("power_mode=").append(values["secure.system_property_power_mode_type"] ?: "–")
                append(" · game_plus=").append(values["system.game_plus_mode_key"] ?: "–")
                append(" · power_save(secure/system)=")
                append(values["secure.power_save_type"] ?: "–").append('/')
                append(values["system.power_save_type"] ?: "–")
            }
        }
        val notApplied = desired && !applied
        return FeatureUi(
            feature = feature,
            desired = desired,
            on = applied,
            state = when {
                applied -> ToolboxFeatureState.ON
                values.isEmpty() -> ToolboxFeatureState.ABSENT
                values.values.all { it == null } -> ToolboxFeatureState.ABSENT
                deviceSupported && support.ok -> ToolboxFeatureState.OFF
                else -> ToolboxFeatureState.UNKNOWN
            },
            rawLine = rawLine,
            busy = operating == feature,
            error = errors[feature],
            observedHz = if (feature == ToolboxFeature.REFRESH_LOCK) currentRefreshHz(ctx) ?: currentModeHz(ctx) else null,
            notApplied = notApplied,
            phase = phase,
            supported = deviceSupported && support.ok,
            supportReason = if (!deviceSupported) "仅支持 vivo / iQOO OriginOS" else support.reason,
        )
    }

    private fun legacyPending(): List<ToolboxFeature> =
        ToolboxFeature.entries.filter { ToolboxConfig.legacyEnabled(it) }

    /* ---------------- 设备/显示信息 ---------------- */

    private fun display(ctx: Context): Display? = try {
        val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        dm?.getDisplay(Display.DEFAULT_DISPLAY)
    } catch (_: Throwable) {
        null
    }

    fun currentRefreshHz(ctx: Context): Float? = try {
        display(ctx)?.refreshRate
    } catch (_: Throwable) {
        null
    }

    private fun currentModeHz(ctx: Context): Float? = try {
        val d = display(ctx)
        d?.mode?.refreshRate ?: d?.refreshRate
    } catch (_: Throwable) {
        null
    }

    fun supportedRefreshTargets(ctx: Context): List<Int> {
        val rates = try {
            display(ctx)?.supportedModes?.map { it.refreshRate } ?: emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
        return refreshTargetsForModes(rates).filter { it in 90..240 }.ifEmpty { REFRESH_TARGETS }
    }

    /** 只有连续采样确认实际渲染率已到目标，才允许提交高刷开启/改档；仅写键成功不算。 */
    private fun refreshObserved(ctx: Context, target: Int): Boolean {
        var hits = 0
        repeat(4) {
            val hz = currentRefreshHz(ctx)
            if (hz != null && kotlin.math.abs(hz - target) <= 1.5f) hits++
            if (it < 3) Thread.sleep(140L)
        }
        return hits >= 2
    }

    private suspend fun awaitRmsApplied(ctx: Context, target: Int): Boolean {
        return withTimeoutOrNull(2_400L) {
            var applied = false
            while (!applied) {
                val probe = VivoRmsClient.probe(ctx)
                // 必须同时看到目标速率与归 Mio 的 active reason；否则当前本来就停在 120Hz
                // 时会把无关的系统请求误判成投票成功。
                applied = rateMatches(probe.rateHz, target) && isOurRmsReason(probe.reason)
                if (!applied) delay(120L)
            }
            true
        } ?: false
    }

    private suspend fun awaitRmsReleased(ctx: Context): Boolean {
        return withTimeoutOrNull(2_400L) {
            var released = false
            while (!released) {
                released = !isOurRmsReason(VivoRmsClient.reason(ctx))
                if (!released) delay(120L)
            }
            true
        } ?: false
    }

    private fun scheduleQuietRefresh(ctx: Context) {
        scope.launch {
            delay(800)
            submit { refreshNow(ctx, clearMessage = false) }
        }
    }

    private fun syncGuardService(ctx: Context) {
        val shouldRun = ToolboxConfig.guardEnabled() && ToolboxConfig.enabledFeatures().isNotEmpty()
        if (shouldRun) ToolboxGuardService.start(ctx) else ToolboxGuardService.stop(ctx)
    }

    private data class OperationResult(val ok: Boolean, val message: String)

    private const val TX_ENABLE = "enable"
    private const val TX_DISABLE = "disable"
    private const val TX_UPDATE = "update"
    private const val STABILITY_DELAY_MS = 180L
}
