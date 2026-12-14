package com.a41probe.monitor.ui.screens

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.a41probe.monitor.data.ShizukuBridge
import com.a41probe.monitor.data.toolbox.OriginSettingsBridge
import com.a41probe.monitor.data.toolbox.ToolboxConfig
import com.a41probe.monitor.data.toolbox.ToolboxController
import com.a41probe.monitor.data.toolbox.ToolboxFeature
import com.a41probe.monitor.data.toolbox.ToolboxFeaturePhase
import com.a41probe.monitor.data.toolbox.SUPER_RESOLUTION_LEVELS
import com.a41probe.monitor.ui.components.MioCard
import com.a41probe.monitor.ui.components.MioInfoRow
import com.a41probe.monitor.ui.components.MioPageScaffold
import com.a41probe.monitor.ui.mochi.MioMochiDialogTextButton
import com.a41probe.monitor.ui.mochi.MioMochiPickerRow
import com.a41probe.monitor.ui.components.MioPreferenceGroup
import com.a41probe.monitor.ui.components.MioSectionHeader
import com.a41probe.monitor.ui.components.MioSwitchRow
import com.a41probe.monitor.ui.components.ProbeButton
import com.a41probe.monitor.ui.components.ScrollAware
import com.a41probe.monitor.ui.glass.LocalMioChromeInsets
import com.a41probe.monitor.ui.glass.MioDialogBackdropBlur
import com.a41probe.monitor.ui.glass.MioDialogContainerAlpha
import com.a41probe.monitor.ui.theme.Ink

/**
 * OriginOS 实验调校页（v3.5）：
 * 把 ADB 实测可用的 4 项系统设置做成开关；默认全关、首次进入需确认风险。
 * 写入通道自动选择（ADB 直写 / Root / Shizuku），每次都回读校验。
 */
@Composable
fun ToolboxScreen(onBack: () -> Unit = {}) {
    val ctx = LocalContext.current
    val state by ToolboxController.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current

    var showAck by remember { mutableStateOf(false) }
    var pendingToggle by remember { mutableStateOf<ToolboxFeature?>(null) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    // 取消"开启"确认时重建开关，消除 Miuix 液态开关先动画、后回滚导致的视觉残留
    var switchResetTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        ToolboxConfig.ensureInit(ctx)
        ToolboxController.refresh(ctx)
        if (!ToolboxConfig.acknowledged()) showAck = true
    }
    // 从 Shizuku 授权页 / 系统设置返回时刷新设备与权限状态
    val lifecycleOwner = LocalLifecycleOwner.current
    val resumeScope = rememberCoroutineScope()
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ToolboxController.refresh(ctx)
                // MainActivity 的 Shizuku 探测在 ON_START 触发，稍后再读一次避免读到旧状态
                resumeScope.launch {
                    delay(700)
                    ToolboxController.refresh(ctx)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // 设备与权限卡片每秒刷新（实时刷新率会随系统调度变化）
    LaunchedEffect(Unit) {
        while (true) {
            ToolboxController.refreshDeviceInfo(ctx)
            delay(1_000)
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show()
            ToolboxController.clearMessage()
        }
    }

    val supported = state.supported
    MioPageScaffold {
        val chrome = LocalMioChromeInsets.current
        ScrollAware(listState) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp,
                    top = 2.dp + chrome.top,
                    bottom = 20.dp + chrome.bottom,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    MioSectionHeader("设备与权限")
                    // v4.1.3-r19：卡片内文字左右各收 6dp；「system 设置」改为实时提权方式
                    val rowInset = Modifier.padding(horizontal = 6.dp)
                    val privilegeText = when {
                        state.channel.root -> "Root（su 已授权）"
                        state.channel.shizuku -> "Shizuku（已授权）"
                        state.channel.direct -> "ADB 直写（仅 global）"
                        else -> "无（只读）"
                    }
                    MioPreferenceGroup {
                        MioInfoRow(
                            "机型",
                            "${Build.MANUFACTURER} ${Build.MODEL}",
                            modifier = rowInset,
                        )
                        MioInfoRow(
                            "系统",
                            "Android ${Build.VERSION.RELEASE} · ${Build.DISPLAY}",
                            modifier = rowInset,
                        )
                        MioInfoRow(
                            "实时刷新率",
                            state.currentRefreshHz?.let { "%.0f Hz（系统动态调度）".format(it) } ?: "未知",
                            modifier = rowInset,
                        )

                        MioInfoRow(
                            "写入通道",
                            if (state.channel.available) state.channel.preferred.label else "无（只读）",
                            modifier = rowInset,
                        )
                        MioInfoRow(
                            "提权方式",
                            privilegeText,
                            modifier = rowInset,
                        )
                        MioInfoRow(
                            "高刷模式",
                            state.features.firstOrNull { it.feature == ToolboxFeature.REFRESH_LOCK }?.rawLine ?: "读取中",
                            modifier = rowInset,
                        )
                        if (!state.channel.shizuku) {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
                                Text(
                                    "高刷锁定通过 vivo RMS 直接投票，不需要 Root。" +
                                        "触控、插帧、视效与 Monster+ 是 GameCube/GameWatch 的游戏场景参数，" +
                                        "高刷模式写入 vivo_screen_refresh_rate_mode 并按实际显示采样，" +
                                        "系统未采用会回滚；它属于高刷优先，不保证始终固定最高档。" +
                                        "其它设置需要已授权的 Shizuku 或 Root 写入 system/secure；" +
                                        "参数能被写入并保持，不等于每个游戏或固件都会采用。",
                                    color = Ink.tx2, fontSize = 12.sp, lineHeight = 17.sp,
                                )
                                Spacer(Modifier.height(6.dp))
                                val adbCmd = OriginSettingsBridge.adbGrantCommand(ctx.packageName)
                                ProbeButton(
                                    text = "复制 ADB 授权命令",
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        clipboard.setText(AnnotatedString(adbCmd))
                                        Toast.makeText(ctx, "已复制：$adbCmd", Toast.LENGTH_LONG).show()
                                    },
                                )
                                Spacer(Modifier.height(6.dp))
                                ProbeButton(
                                    text = "请求 Shizuku 授权",
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        ShizukuBridge.refresh()
                                        ShizukuBridge.requestPermission()
                                        ToolboxController.refresh(ctx)
                                    },
                                )
                            }
                        }
                    }
                }

                if (!supported) {
                    item {
                        MioSectionHeader("实验功能")
                        MioCard {
                            Text(
                                "当前设备不是 vivo / iQOO OriginOS，这些功能未验证，已保持只读。\n" +
                                    "调校页仅在 OriginOS 设备上开放写入。",
                                color = Ink.tx2, fontSize = 13.sp, lineHeight = 19.sp,
                            )
                        }
                    }
                }
                if (supported) {
                    item {
                        MioSectionHeader("实验功能（默认关闭）")
                    }
                ToolboxFeature.entries.forEach { feature ->
                    item {
                        FeatureGroup(
                            state = state,
                            feature = feature,
                            enabled = supported && !state.busy &&
                                state.features.firstOrNull { it.feature == feature }?.supported == true,
                            onToggle = { on ->
                                if (on) pendingToggle = feature
                                else ToolboxController.setFeature(ctx, feature, false)
                            },
                            resetTick = switchResetTick,
                        )
                    }
                }

                }

                item {
                    MioSectionHeader("功能守护")
                    MioPreferenceGroup {
                        MioSwitchRow(
                            title = "保持生效（前台守护）",
                            checked = state.guardEnabled,
                            enabled = supported && state.channel.available,
                            subtitle = "OriginOS 会定期清理这些 key。开启后前台服务每 5 秒检查并重写；" +
                                "可能被系统省电策略杀掉，打开 App 时会自动恢复。",
                            onCheckedChange = { ToolboxController.setGuard(ctx, it) },
                        )
                        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
                            ProbeButton(
                                text = "立即检查并重写",
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { ToolboxController.reapplyNow(ctx) },
                            )
                        }
                    }
                }

                item {
                    MioSectionHeader("恢复")
                    MioPreferenceGroup {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            ProbeButton(
                                text = "结束全部控制并恢复启用前状态",
                                accent = true,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    showRestoreDialog = true
                                },
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "会先撤销全部用户意图，再释放 Mio 的 RMS 投票并逐键恢复启用前快照（原本不存在则删除）。" +
                                    "旧版本遗留的已启用标记会按原始备份清理，不会被重新开启。",
                                color = Ink.off, fontSize = 11.5.sp, lineHeight = 16.sp,
                            )
                        }
                    }
                }

            }
        }
    }

    if (showAck) {
        GlassDialog(
            title = "实验功能说明",
            confirmText = "我已知晓，继续",
            onConfirm = {
                ToolboxConfig.setAcknowledged(true)
                showAck = false
            },
            onDismiss = {
                showAck = false
                onBack()
            },
        ) {
            Text(
                "此页功能会写入系统设置（global/system），修改触控采样、插帧、刷新率与画面增强。\n\n" +
                    "· 默认全部关闭，只有你手动开启才写入；\n" +
                    "· 每项均可关闭或一键恢复默认；\n" +
                    "· 插帧可能降低原生分辨率，锁高刷会增加耗电；\n" +
                    "· 仅在本机生效，不会同步或隐藏写入；\n" +
                    "· 卸载前请先恢复默认。",
                color = Ink.tx2, fontSize = 13.sp, lineHeight = 20.sp,
            )
        }
    }

    pendingToggle?.let { feature ->
        GlassDialog(
            title = "开启「${feature.title}」？",
            confirmText = "开启",
            onConfirm = {
                pendingToggle = null
                ToolboxController.setFeature(ctx, feature, true)
            },
            onDismiss = {
                pendingToggle = null
                switchResetTick++
            },
        ) {
            Text(feature.risk, color = Ink.tx2, fontSize = 13.sp, lineHeight = 20.sp)
        }
    }

    if (showRestoreDialog) {
        GlassDialog(
            title = "结束全部控制并恢复？",
            confirmText = "确认恢复",
            onConfirm = {
                showRestoreDialog = false
                ToolboxController.restoreAll(ctx)
            },
            onDismiss = { showRestoreDialog = false },
        ) {
            Text(
                "会撤销所有功能的控制意图，释放高刷 RMS 投票，并把仍由 Mio 修改的设置恢复到各自启用前状态。" +
                    "部分项目若暂时无写入权限会保留待恢复标记，可稍后再次执行。",
                color = Ink.tx2, fontSize = 13.sp, lineHeight = 20.sp,
            )
        }
    }
}

@Composable
private fun FeatureGroup(
    state: ToolboxController.UiState,
    feature: ToolboxFeature,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    resetTick: Int,
) {
    val ui = state.features.firstOrNull { it.feature == feature }
    // v4.1.3：刷新率目标的选择列表就地写回，需要 Context
    val ctx = LocalContext.current
    val statusText = when (ui?.phase) {
        ToolboxFeaturePhase.APPLYING -> "处理中…"
        ToolboxFeaturePhase.APPLIED ->
            if (feature == ToolboxFeature.REFRESH_LOCK) "高刷模式已设置；当前渲染率见上方实测"
            else "参数已写入并保持"
        ToolboxFeaturePhase.DRIFTED ->
            if (feature == ToolboxFeature.REFRESH_LOCK) "已请求开启，但系统模式值已被改回"
            else "已请求，但系统当前值不匹配（可能被固件重置）"
        ToolboxFeaturePhase.RESIDUAL -> "未请求控制，但检测到目标值仍在（残留）"
        ToolboxFeaturePhase.UNSUPPORTED -> ui?.supportReason ?: "此固件不支持"
        ToolboxFeaturePhase.OFF -> "未开启"
        null -> "读取中"
    }
    MioPreferenceGroup {
        // 取消确认后重建开关，避免液态开关停留在"开"的视觉状态
        key(resetTick) {
            MioSwitchRow(
                title = feature.title,
                // 开关表达“用户是否仍要求 App 控制”，不是被系统改来改去的实际值。
                checked = ui?.desired == true,
                enabled = enabled && ui?.busy != true,
                subtitle = "${feature.summary}\n${ui?.rawLine ?: ""} · $statusText" +
                    (ui?.supportReason?.takeIf { ui.phase == ToolboxFeaturePhase.UNSUPPORTED }?.let { "\n$it" } ?: ""),
                onCheckedChange = { onToggle(it) },
            )
        }
        when (feature) {
            ToolboxFeature.FRAME_INTERPOLATION -> {
                // v4.1.3：插帧预设改成 mochi 选择列表（开关本身不动）
                MioMochiPickerRow(
                    title = "插帧预设",
                    options = state.interpolationPresets.map { it.label },
                    selectedIndex = state.interpolationPresets.indexOfFirst {
                        it.fromFps == state.interpolation.fromFps &&
                            it.targetFps == state.interpolation.targetFps
                    }.coerceAtLeast(0),
                    onSelect = { idx ->
                        state.interpolationPresets.getOrNull(idx)?.let { preset ->
                            ToolboxController.setInterpolation(ctx, preset)
                        }
                    },
                    subtitle = "使用 GameCube 成组配置（45→90 / 60→120 / 48→144）；切换会整组重写并保留原档位失败回滚",
                )
            }
            ToolboxFeature.SUPER_RESOLUTION -> {
                MioMochiPickerRow(
                    title = "超分档位",
                    options = SUPER_RESOLUTION_LEVELS.map { it.label },
                    selectedIndex = SUPER_RESOLUTION_LEVELS.indexOf(state.superResolutionLevel).coerceAtLeast(0),
                    onSelect = { idx ->
                        SUPER_RESOLUTION_LEVELS.getOrNull(idx)?.let { level ->
                            ToolboxController.setSuperResolutionLevel(ctx, level)
                        }
                    },
                    subtitle = "高清=1:0，极致=2:0；与插帧同时开启时超分档位优先，关闭超分后插帧保留它的 2: 配套值",
                )
            }
            ToolboxFeature.REFRESH_LOCK -> {
                // v4.1.3：刷新率目标改成 mochi 选择列表（开关本身不动）
                MioMochiPickerRow(
                    title = "刷新率目标",
                    options = state.refreshTargets.map { "$it Hz" },
                    selectedIndex = state.refreshTargets
                        .indexOf(state.refreshTarget)
                        .coerceAtLeast(0),
                    onSelect = { idx ->
                        state.refreshTargets.getOrNull(idx)?.let { hz ->
                            ToolboxController.setRefreshTarget(ctx, hz)
                        }
                    },
                    subtitle = "通过 vivo 屏幕刷新率模式提高刷新率；写入后按实际显示采样，未采用会自动回滚，关闭恢复原值",
                )
            }
            else -> Unit
        }
    }
}


/**
 * 恢复确认框（GlassDialog）用；插帧预设与刷新率目标改 mochi 选择列表后不再有别的使用者。
 */
@Composable
private fun GlassDialog(
    title: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    body: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = Ink.glassFill.copy(alpha = MioDialogContainerAlpha),
        titleContentColor = Ink.tx,
        textContentColor = Ink.tx2,
        title = {
            MioDialogBackdropBlur()
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink.tx)
        },
        text = body,
        confirmButton = {
            // v4.1.3：对话框按钮换成 mochi 文字按钮（结构/顺序/回调不变）
            MioMochiDialogTextButton(text = confirmText, onClick = onConfirm, accent = true)
        },
        dismissButton = {
            MioMochiDialogTextButton(text = "取消", onClick = onDismiss, accent = false)
        },
    )
}
