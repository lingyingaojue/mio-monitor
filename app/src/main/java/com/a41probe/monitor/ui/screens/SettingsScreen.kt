package com.a41probe.monitor.ui.screens

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.a41probe.monitor.BuildConfig
import com.a41probe.monitor.data.MonitorViewModel
import com.a41probe.monitor.data.RootBridge
import com.a41probe.monitor.data.RootState
import com.a41probe.monitor.data.RootStatus
import com.a41probe.monitor.data.ShizukuBridge
import com.a41probe.monitor.data.ThermalReader
import com.a41probe.monitor.ui.components.DotBadge
import com.a41probe.monitor.ui.components.InterfaceTexture
import com.a41probe.monitor.ui.components.InterfaceTextureConfig
import com.a41probe.monitor.ui.components.HapticLevel
import com.a41probe.monitor.ui.components.MioCard
import com.a41probe.monitor.ui.components.MioChoiceRow
import com.a41probe.monitor.ui.components.MioHaptics
import com.a41probe.monitor.ui.components.MioInfoRow
import com.a41probe.monitor.ui.components.MioPageScaffold
import com.a41probe.monitor.ui.components.MioPreferenceGroup
import com.a41probe.monitor.ui.components.MioSectionHeader
import com.a41probe.monitor.ui.components.MioSettingRow
import com.a41probe.monitor.ui.components.MioSwitchRow
import com.a41probe.monitor.ui.components.ProbeButton
import com.a41probe.monitor.ui.components.ScrollAware
import com.a41probe.monitor.ui.components.rememberAnimatorScale
import com.a41probe.monitor.ui.components.rememberHaptics
import com.a41probe.monitor.ui.glass.LocalMioChromeInsets
import com.a41probe.monitor.ui.mochi.MioHdrConfig
import com.a41probe.monitor.ui.mochi.MioMochiButton
import com.a41probe.monitor.ui.mochi.MioMochiPickerRow
import com.a41probe.monitor.ui.mochi.MioMochiPopover
import com.a41probe.monitor.ui.mochi.MioMochiSettingRow
import com.a41probe.monitor.ui.mochi.MioMochiSegmentedRow
import com.a41probe.monitor.ui.mochi.indexOfHaptic
import com.a41probe.monitor.ui.mochi.indexOfPalette
import com.a41probe.monitor.ui.theme.Ink
import com.a41probe.monitor.ui.theme.Palette
import com.a41probe.monitor.ui.theme.Palettes
import com.a41probe.monitor.ui.theme.ArtworkSize
import com.a41probe.monitor.ui.theme.SpecialConfig
import com.a41probe.monitor.ui.theme.SpecialTheme
import com.a41probe.monitor.ui.theme.Specials
import com.a41probe.monitor.ui.theme.ThemeConfig
import com.a41probe.monitor.ui.theme.ThemeMode
import ui.feice.mochi.basic.MochiAlign
import ui.feice.mochi.theme.MochiHdr
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/* ============================================================
 * 设置页（BiliPai / Miuix 版）：固定返回条 + 分组偏好列表。
 * 业务行为与持久化键完全沿用旧实现：
 *  - ThemeConfig  : 明暗模式 / 配色预设 / 角色立绘四档大小
 *  - SpecialConfig: 角色预设（整组立绘 + 配色）
 *  - GlassConfig  : 界面质感三档（关闭 / Mio 简版 / 全透）
 *  - MioHaptics   : 触感强度（按住持续震、轻点选中）
 *  - CSV 导出、Shizuku/Root 提权通道、双模式入口、采样/数据/设备信息/关于
 * ============================================================ */

// v3.10：原液态玻璃/玻璃透明度/底部导航栏三组设置，收敛为「界面质感」三选一
private val HAPTIC_LEVELS = listOf(HapticLevel.LIGHT, HapticLevel.MEDIUM, HapticLevel.HEAVY)
private val HAPTIC_LABELS = listOf("轻", "中", "重")

// ---- v20.14: 设备信息全部运行时真读（不写死机型/SoC，兼容任意手机） ----
private fun readSoc(): String {
    if (Build.VERSION.SDK_INT >= 31) {
        val m = Build.SOC_MODEL
        val man = Build.SOC_MANUFACTURER
        if (!m.isNullOrBlank()) return if (!man.isNullOrBlank()) "$man $m" else m
    }
    return try {
        File("/proc/cpuinfo").readLines()
            .firstOrNull { it.startsWith("Hardware") || it.startsWith("Processor") }
            ?.substringAfter(":")?.trim()?.takeIf { it.isNotBlank() }
            ?: "未知 SoC（Build 未提供）"
    } catch (e: Exception) { "未知 SoC（Build 未提供）" }
}

private fun readKernel(): String {
    // v4.1.4: Android 16+ / OriginOS 7 对 App 拒读 /proc/version → System.getProperty("os.version") 回退
    val fromProc = try {
        File("/proc/version").readText()
            .substringAfter("Linux version ", "")
            .substringBefore(" ")
            .trim()
            .takeIf { it.isNotBlank() }
    } catch (e: Exception) { null }
    val version = fromProc ?: System.getProperty("os.version")?.trim()?.takeIf { it.isNotBlank() }
    // v4.1.4: 设备信息行是「名称 + 值」单行，完整版本串（…-gd489d4ad2a70-abogki…）会把名称挤没，
    // 这里只保留到内核次版本（去掉 -g<git hash> 段），仍是真实版本前缀，不编造。
    val short = version?.substringBefore("-g")?.let { if (it.length <= 28) it else it.take(27) + "…" }
    return if (short != null) "Linux $short" else "–"
}

private fun readMem(): String {
    return try {
        val kb = File("/proc/meminfo").readLines()
            .firstOrNull { it.startsWith("MemTotal") }
            ?.substringAfter(":")?.trim()?.substringBefore(" ")?.toLongOrNull() ?: return "–"
        String.format(Locale.US, "%.1f GB", kb / 1048576f)
    } catch (e: Exception) { "–" }
}

private fun readStorage(): String {
    return try {
        val st = StatFs(Environment.getDataDirectory().path)
        String.format(Locale.US, "%.1f GB", st.totalBytes / 1e9)
    } catch (e: Exception) { "–" }
}

private fun readScreen(ctx: Context): String {
    val dm = ctx.resources.displayMetrics
    return "${dm.widthPixels} × ${dm.heightPixels}"
}

@Volatile private var csvExporting = false   // P2-1: 连点导出防抖，避免并发写多份

/** 导出当前快照为 CSV（下载/Mio/时间戳.csv）并提示路径；写盘移出主线程
 *  v20.21 终审修复：BOM + 全字段引号转义 + RAW 补全（/proc/stat/governor/gpu freq raw/BM temp）
 *  + RENDERED 补全（CPU 占用/GPU 温度/外壳 skin/广播温度/传感器）+ 功率口径对齐 + 小数位对齐 UI */
private fun exportCsv(vm: MonitorViewModel, ctx: Context) {
    if (csvExporting) return
    csvExporting = true
    Thread {
      try {
        val s = vm.snapshot.value
        val sb = StringBuilder()
        val b = s.battery
        val f1 = Locale.US
        // P1-4: UTF-8 BOM，Excel 双击中文不乱码
        sb.append("\uFEFF")
        // P1-1: 统一 CSV 转义——所有字段双引号包裹，内部 " → ""
        fun csv(s: String): String = "\"" + s.replace("\"", "\"\"") + "\""
        // ===== META：导出信息 =====
        sb.append("# META\n")
        sb.append("key,value,unit\n")
        fun row(k: String, v: String, u: String = "") = sb.append("${csv(k)},${csv(v)},${csv(u)}\n")
        row("meta.exported_at", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date()))
        row("meta.exported_epoch_ms", System.currentTimeMillis().toString())
        val man = Build.MANUFACTURER ?: ""
        val model = Build.MODEL ?: ""
        // MODEL 在部分 ROM 已含厂商前缀（如 ZTE A2023H），避免拼成 "ZTE ZTE A2023H"
        val devName = if (model.startsWith(man, ignoreCase = true)) model else "$man $model"
        row("meta.device", devName)
        row("meta.app_version", BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")")

        // ===== RAW：读取到的原始数据（原始单位，零换算零过滤，含来源路径）=====
        // P1-2: 去掉说明行里的英文逗号，避免自成畸形行
        sb.append("# RAW - readings as read (raw unit / no conversion / no filter)\n")
        sb.append("key,value,raw_unit,source\n")
        fun raw(k: String, v: String, u: String, srcPath: String) = sb.append("${csv(k)},${csv(v)},${csv(u)},${csv(srcPath)}\n")
        // 电池节点原始值
        raw("battery.capacity", b.capacity?.toString() ?: "", "%", "/sys/class/power_supply/battery/capacity")
        raw("battery.voltage_now", b.voltageNowUv?.toString() ?: "", "uV", "/sys/class/power_supply/battery/voltage_now")
        raw("battery.current_now", b.currentNowUa?.toString() ?: "", "uA", "/sys/class/power_supply/battery/current_now")
        raw("battery.power_now", b.powerNowUw?.toString() ?: "", "uW", "/sys/class/power_supply/battery/power_now")
        raw("battery.temp", b.tempRaw?.toString() ?: "", "0.1C", "/sys/class/power_supply/battery/temp")
        // P1-7: BatteryManager 广播温度原始 int
        raw("battery.temp_bm", b.tempBmRaw?.toString() ?: "", "0.1C", "ACTION_BATTERY_CHANGED EXTRA_TEMPERATURE")
        raw("battery.charge_full", b.chargeFullUah?.toString() ?: "", "uAh", "/sys/class/power_supply/battery/charge_full")
        raw("battery.charge_full_design", b.chargeDesignUah?.toString() ?: "", "uAh", "/sys/class/power_supply/battery/charge_full_design")
        raw("battery.cycle_count", b.cycleCount?.toString() ?: "", "count", "/sys/class/power_supply/battery/cycle_count")
        raw("battery.status", b.status ?: "", "", "/sys/class/power_supply/battery/status")
        raw("battery.health", b.health ?: "", "", "/sys/class/power_supply/battery/health")
        raw("battery.technology", b.tech ?: "", "", "/sys/class/power_supply/battery/technology")
        raw("battery.charge_type", b.chargeType ?: "", "", "/sys/class/power_supply/battery/charge_type")
        // v0.23.0 P1: RAW 单位随归一化阈值动态标注（部分厂商节点为 mV/mA/MHz）
        fun voltUnit(raw: Long?): String = if (raw != null && raw > 100_000) "uV" else "mV"
        fun currUnit(raw: Long?): String = if (raw != null && raw > 10_000) "uA" else "mA"
        fun cpuUnit(raw: Int?): String = if (raw != null && raw > 100_000) "kHz" else "MHz"
        raw("charger.input_voltage_now", b.inputVoltUv?.toString() ?: "", voltUnit(b.inputVoltUv), "power_supply usb/ucsi/adapter")
        raw("charger.input_current_now", b.inputCurUa?.toString() ?: "", currUnit(b.inputCurUa), "power_supply usb/ucsi/adapter")
        // CPU 每核原始频率（单位随阈值判定：>100_000 kHz，否则 MHz）
        s.cores.forEach { c ->
            raw("cpu${c.index}.scaling_cur_freq", c.freqKHz?.toString() ?: "", cpuUnit(c.freqKHz), "/sys/devices/system/cpu/cpu${c.index}/cpufreq/scaling_cur_freq")
            raw("cpu${c.index}.scaling_max_freq", c.maxKHz?.toString() ?: "", cpuUnit(c.maxKHz), "/sys/devices/system/cpu/cpu${c.index}/cpufreq/scaling_max_freq")
        }
        // P1-6: governor 本帧原始值（从 Snapshot 取，不再现读 sysfs）
        s.governor?.let { raw("cpu.scaling_governor", it, "", "/sys/devices/system/cpu/cpu0/cpufreq/scaling_governor") }
        // GPU 原始
        raw("gpu.gpu_busy_percentage", s.gpu.busyPercent?.toString() ?: "", "%", "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage")
        // P1-5: GPU 频率原始值 + 命中节点
        s.gpu.freqRaw?.let { rv ->
            raw("gpu.freq_raw", rv.toString(), "Hz/kHz(见node)", s.gpu.freqNode ?: "")
        }
        // 热区全部原始 mC（不过滤不截断，一个不落）
        s.thermalAll.forEach { z ->
            raw("thermal.${z.name}", z.tempMC?.toString() ?: "", "mC", "/sys/class/thermal/thermal_zone${z.id}/temp")
        }
        // P0-3: /proc/stat 原始 jiffies 行（cpu 总行 + 每核行）
        s.procStat?.let { raw("proc_stat.cpu_total", it, "jiffies", "/proc/stat") }
        s.coreStat.forEachIndexed { i, line ->
            raw("proc_stat.cpu$i", line, "jiffies", "/proc/stat")
        }
        // loadavg / meminfo 原始
        raw("loadavg", s.loadStr ?: "", "", "/proc/loadavg")
        s.mem?.let { m ->
            raw("mem.MemTotal", m.totalKB.toString(), "kB", "/proc/meminfo")
            raw("mem.MemFree", m.freeKB.toString(), "kB", "/proc/meminfo")
            raw("mem.MemAvailable", m.availKB.toString(), "kB", "/proc/meminfo")
            raw("mem.Cached", m.cachedKB.toString(), "kB", "/proc/meminfo")
            raw("mem.SwapTotal", m.swapTotalKB.toString(), "kB", "/proc/meminfo")
            raw("mem.SwapFree", m.swapFreeKB.toString(), "kB", "/proc/meminfo")
        }

        // ===== RENDERED：UI 实际显示值（同换算同过滤，与屏幕一致），含页面归属 =====
        sb.append("# RENDERED - values shown on screen (same conversion/filter as UI)\n")
        sb.append("key,value,unit,page\n")
        fun ren(k: String, v: String, u: String, pg: String) = sb.append("${csv(k)},${csv(v)},${csv(u)},${csv(pg)}\n")
        // P1-10: 小数位全部对齐 UI 主显示（%.1f），健康度取整
        // 仪表盘 / 电池页
        ren("battery.capacity", b.capacity?.toString() ?: "", "%", "仪表盘/电池")
        // P0-2: 功率口径对齐 UI——电池侧 abs V×I（powerShown），不再用带符号的 powerCalcW
        ren("battery.power_battery", b.powerShown?.let { "%.1f".format(f1, it) } ?: "", "W", "仪表盘/电池")
        // P0-2: hero 展示值 = 充电器输入功率优先，缺省电池侧 V×I（逐字复刻电池屏 hero 大字）
        ren("battery.power_shown", (b.inputPowerW ?: b.powerShown)?.let { "%.1f".format(f1, it) } ?: "", "W", "电池")
        ren("battery.charge_mode", b.chargeMode, "", "电池")
        ren("battery.voltage", b.voltage?.let { "%.1f".format(f1, it) } ?: "", "V", "电池")
        ren("battery.current", b.currentDisplay?.let { "%.1f".format(f1, it) } ?: "", "A", "电池")
        ren("battery.temp", b.tempC?.let { "%.1f".format(f1, it) } ?: "", "C", "电池")
        // P1-7: 系统广播温度渲染值
        ren("battery.temp_bm", b.tempBmC?.let { "%.1f".format(f1, it) } ?: "", "C", "电池")
        // P1-10: 健康度 UI 显示整数（Dashboard %.0f / Battery roundToInt）
        ren("battery.health_percent", b.healthPercent?.let { "%.0f".format(f1, it) } ?: "", "%", "电池")
        ren("battery.charge_full", b.chargeFull?.toString() ?: "", "mAh", "电池")
        ren("battery.charge_design", b.chargeDesign?.toString() ?: "", "mAh", "电池")
        ren("battery.cycle", b.cycleCount?.toString() ?: "", "次", "电池")
        ren("charger.input_voltage", b.inputVoltV?.let { "%.1f".format(f1, it) } ?: "", "V", "电池")
        ren("charger.input_current", b.inputCurA?.let { "%.1f".format(f1, it) } ?: "", "A", "电池")
        ren("charger.input_power", b.inputPowerW?.let { "%.1f".format(f1, it) } ?: "", "W", "电池")
        // CPU 页
        // P0-1: CPU 总占用（仪表盘 hero + CPU 页大数字）
        ren("cpu.total_percent", s.cpuTotalPercent?.let { "%.0f".format(f1, it) } ?: "", "%", "仪表盘/CPU")
        s.cores.forEach { c ->
            ren("cpu${c.index}.freq", c.freqMHz?.toString() ?: "", "MHz", "CPU")
            ren("cpu${c.index}.max", c.maxMHz?.toString() ?: "", "MHz", "CPU")
        }
        // P0-1: 8 核分核占用（CPU 页整页卡片）
        s.corePercent.forEachIndexed { i, pct ->
            ren("cpu$i.usage", pct?.toString() ?: "", "%", "CPU")
        }
        // P1-6: governor 从 Snapshot 帧内值取，不再现读 sysfs
        s.governor?.let { ren("cpu.governor", it, "", "CPU") }
        // GPU 页
        ren("gpu.busy", s.gpu.busyPercent?.toString() ?: "", "%", "GPU")
        ren("gpu.freq", s.gpu.freqMHz?.toString() ?: "", "MHz", "GPU")
        // P1-8: GPU 核心 0/1 渲染温度（gpuss-0/gpuss-1）
        ren("gpu.temp0", s.gpu.temp0C?.let { "%.1f".format(f1, it) } ?: "", "C", "GPU")
        ren("gpu.temp1", s.gpu.temp1C?.let { "%.1f".format(f1, it) } ?: "", "C", "GPU")
        // 温度页（同 UI 过滤：最高结温 + 均值 + topN(8)）
        s.maxThermal?.let { z -> ren("thermal.junction_max", z.tempC?.let { x -> "%.1f".format(f1, x) } ?: "", "C", "温度") }
        ren("thermal.avg", s.thermalAvg?.let { "%.1f".format(f1, it) } ?: "", "C", "温度")
        // P1-9: 外壳侧 skin* 最高温（温度屏顶部专设行，铁律只取 skin*）
        s.thermalAll.filter { it.name.startsWith("skin") && it.tempC != null && it.tempC > 0 }
            .maxByOrNull { it.tempC!! }?.let { z ->
                ren("thermal.shell_max", z.tempC?.let { x -> "%.1f".format(f1, x) } ?: "", "C", "温度")
                ren("thermal.shell_name", z.name, "", "温度")
            }
        // tof-therm 46.9℃ 为恒定异常传感器（与 UI 同口径不纳入热区榜），topN 前剔除避免误导
        ThermalReader.topN(s.thermalAll.filter { it.name != "tof-therm" }, 8).forEach { z ->
            ren("thermal_top.${z.name}", z.tempC?.let { x -> "%.1f".format(f1, x) } ?: "", "C", "温度")
        }
        // 内存（P1-10: 小数位对齐 UI %.1f）
        s.mem?.let { m ->
            ren("mem.used_percent", m.usedPercent.toString(), "%", "内存")
            ren("mem.total", "%.1f".format(f1, m.totalGB), "GB", "内存")
            ren("mem.available", "%.1f".format(f1, m.availGB), "GB", "内存")
            ren("mem.swap_used", "%.1f".format(f1, m.swapUsedGB), "GB", "内存")
        }
        ren("loadavg", s.loadStr ?: "", "", "仪表盘")
        // P1-11: 传感器页实时值（加速度/陀螺/磁力 XYZ、光线 lux、距离 cm）
        // 该流仅传感器页可见时刷新，导出时为空属正常，留空即可
        // 主动一次性采样传感器（不依赖用户是否访问过传感器页），保证 RENDERED 覆盖传感器页全部数据
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensors = HashMap<Int, FloatArray>()
        val wantedTypes = listOf(1, 2, 4, 5, 8)   // accel / mag / gyro / light / proximity
        val sensorListeners = ArrayList<SensorEventListener>()
        for (stype in wantedTypes) {
            val sensor = sm.getDefaultSensor(stype) ?: continue
            val l = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) { sensors[stype] = e.values.copyOf() }
                override fun onAccuracyChanged(s: Sensor?, a: Int) {}
            }
            sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_UI)
            sensorListeners.add(l)
        }
        // 后台导出线程内短暂等待一帧（多数传感器 16~200ms 内回调），随后立即注销，不持续耗电
        Thread.sleep(350)
        sensorListeners.forEach { sm.unregisterListener(it) }
        // Sensor.TYPE_ACCELEROMETER = 1
        sensors[1]?.let { v ->
            ren("sensor.accel_x", "%.2f".format(f1, v[0]), "m/s²", "传感器")
            ren("sensor.accel_y", "%.2f".format(f1, v[1]), "m/s²", "传感器")
            ren("sensor.accel_z", "%.2f".format(f1, v[2]), "m/s²", "传感器")
        }
        // Sensor.TYPE_MAGNETIC_FIELD = 2
        sensors[2]?.let { v ->
            ren("sensor.mag_x", "%.2f".format(f1, v[0]), "uT", "传感器")
            ren("sensor.mag_y", "%.2f".format(f1, v[1]), "uT", "传感器")
            ren("sensor.mag_z", "%.2f".format(f1, v[2]), "uT", "传感器")
        }
        // Sensor.TYPE_GYROSCOPE = 4
        sensors[4]?.let { v ->
            ren("sensor.gyro_x", "%.3f".format(f1, v[0]), "rad/s", "传感器")
            ren("sensor.gyro_y", "%.3f".format(f1, v[1]), "rad/s", "传感器")
            ren("sensor.gyro_z", "%.3f".format(f1, v[2]), "rad/s", "传感器")
        }
        // Sensor.TYPE_LIGHT = 5
        sensors[5]?.let { v ->
            ren("sensor.light", "%.1f".format(f1, v[0]), "lux", "传感器")
        }
        // Sensor.TYPE_PROXIMITY = 8
        sensors[8]?.let { v ->
            ren("sensor.proximity", "%.1f".format(f1, v[0]), "cm", "传感器")
        }

        val name = "Mio-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".csv"
        // S3: Toast 切回主线程；S1(UX): 导出到公共「下载/Mio」目录——内部 files/ 用户找不到
        val msg = runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, "text/csv")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Mio")
                }
                val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("插入下载目录失败")
                // P2-3: 写盘中途失败 → 删掉已插入的 0 字节条目，不留脏记录
                try {
                    ctx.contentResolver.openOutputStream(uri)?.use { it.write(sb.toString().toByteArray()) }
                        ?: error("写入失败")
                } catch (t: Throwable) {
                    runCatching { ctx.contentResolver.delete(uri, null, null) }
                    throw t
                }
                // O21: 公共目录只保留最近 5 个导出
                ctx.contentResolver.query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Downloads._ID),
                    // P2-2: 追加 RELATIVE_PATH 限定，只清理本 App 导出目录，不误删其它位置同名文件
                    "${MediaStore.Downloads.DISPLAY_NAME} LIKE ? AND ${MediaStore.Downloads.RELATIVE_PATH} = ?",
                    arrayOf("Mio-%.csv", Environment.DIRECTORY_DOWNLOADS + "/Mio/"), null,
                )?.use { c ->
                    val ids = mutableListOf<Long>()
                    while (c.moveToNext()) ids.add(c.getLong(0))
                    ids.sortedDescending().drop(5).forEach { id ->
                        runCatching {
                            ctx.contentResolver.delete(
                                ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id),
                                null, null,
                            )
                        }
                    }
                }
                "已导出至 下载/Mio/$name"
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Mio")
                dir.mkdirs()
                File(dir, name).writeText(sb.toString())
                "已导出至 下载/Mio/$name"
            }
        }.getOrElse { "导出失败: ${it.message}" }
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
        }
      } finally { csvExporting = false }
    }.start()
}

/** 打开 Shizuku App（已安装则拉起，未安装给出下载提示）——UX(M27): 新用户知道去哪获得 Shizuku */
private fun launchShizuku(ctx: Context) {
    val pm = ctx.packageManager
    val intent = pm.getLaunchIntentForPackage("moe.shizuku.privileged.api")
        ?: pm.getLaunchIntentForPackage("moe.shizuku.privileged.api.delegate")
    if (intent != null) {
        runCatching { ctx.startActivity(intent) }
            .onFailure { Toast.makeText(ctx, "无法打开 Shizuku", Toast.LENGTH_SHORT).show() }
    } else if (ShizukuBridge.active) {
        // v20.9: 服务 ping 通则说明 Shizuku 已在运行（无线 adb 启动的服务也如此），
        // 不报"未安装"（包可见性查询可能因 <queries> 缺失/非标准包名而失败，但服务状态才是真相）
        Toast.makeText(ctx, "Shizuku 服务运行中", Toast.LENGTH_SHORT).show()
    } else {
        Toast.makeText(ctx, "未安装 Shizuku，可到酷安或官网下载", Toast.LENGTH_LONG).show()
    }
}

/** v3.14：Root 授权状态 → 设置页文案/颜色。 */
private fun rootStatusSummary(status: RootStatus): String = when (status.state) {
    RootState.ACTIVE -> status.detail ?: "Root 已激活 · 读写优先"
    RootState.MANAGER_ONLY -> status.detail
        ?: "检测到 ${status.managerLabel ?: "Root 管理器"}，但 su 当前不可用；请在管理器中授权"
    RootState.DENIED -> status.detail ?: "Root 授权被拒绝 · 点下方重试"
    RootState.NOT_FOUND -> "未检测到 Root 管理器或 su（无 Root 时用 Shizuku 解锁 S 档项）"
    RootState.UNKNOWN -> "Root 状态未知 · 点下方检测"
}

private fun rootStatusColor(status: RootStatus): Color = when (status.state) {
    RootState.ACTIVE -> Ink.warn
    RootState.MANAGER_ONLY -> Ink.warn
    RootState.DENIED -> Ink.danger
    else -> Ink.off
}

private fun rootStatusBadge(status: RootStatus): String = when (status.state) {
    RootState.ACTIVE -> "已激活"
    RootState.MANAGER_ONLY -> "待授权"
    RootState.DENIED -> "已拒绝"
    RootState.NOT_FOUND -> "未检测到"
    RootState.UNKNOWN -> "未检测"
}

/** 打开 KernelSU Next / KernelSU / Magisk / APatch 管理器；没有启动入口则打开应用详情。 */
private fun launchRootManager(ctx: Context, packageName: String) {
    val pm = ctx.packageManager
    val launch = pm.getLaunchIntentForPackage(packageName)
    if (launch != null) {
        runCatching { ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Toast.makeText(ctx, "无法打开 Root 管理器", Toast.LENGTH_SHORT).show() }
        return
    }
    val details = Intent(
        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        android.net.Uri.parse("package:$packageName"),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { ctx.startActivity(details) }
        .onFailure { Toast.makeText(ctx, "未找到 Root 管理器入口", Toast.LENGTH_SHORT).show() }
}

/** 设置：外观 · 提权通道 · 双模式 · 采样 · 数据 · 设备信息 · 关于（BiliPai 分组列表） */
@Composable
fun SettingsScreen(
    vm: MonitorViewModel,
    onOpenSensors: () -> Unit = {},
    onOpenAgent: () -> Unit = {},
    onOpenMonitor: () -> Unit = {},
    onShowOnboarding: () -> Unit = {},
    onOpenToolbox: () -> Unit = {},
    onOpenLicense: () -> Unit = {},
) {
    // v0.28.0: 设置页只需权限三态 → privFlow（低频流，整页不再每秒重组）
    val snap by vm.privFlow.collectAsState()
    val ctx = LocalContext.current
    val listState = rememberLazyListState()

    // 外观配置的本地镜像：写入持久化后立即反映到当前页
    var mode by remember { mutableStateOf(ThemeConfig.mode()) }
    // v4.1.3：界面动效改为 mochi 弹出层
    var showMotionPanel by remember { mutableStateOf(false) }
    // v4.1.3：mochi HDR 高光（默认关；根部 MioHdrHost 读 MioHdrConfig.on 即时生效）
    var hdrOn by remember { mutableStateOf(MioHdrConfig.on) }
    var palSel by remember { mutableStateOf<Palette>(ThemeConfig.palette()) }
    var artworkSize by remember { mutableStateOf(ThemeConfig.artworkSize()) }
    var textureMode by remember { mutableStateOf(InterfaceTextureConfig.current()) }
    var hapticSel by remember { mutableStateOf(MioHaptics.current()) }
    var rootBusy by remember { mutableStateOf(false) }
    var specSel by remember { mutableStateOf<SpecialTheme>(SpecialConfig.current()) }
    val haptics = rememberHaptics()
    val animScale = rememberAnimatorScale()
    // 「界面动效」的当前值文案（mochi 弹出层的按钮与面板都要用）
    val motionLabel = when {
        animScale <= 0f -> "已关闭"
        animScale == 1f -> "标准"
        else -> "×%.1f".format(animScale)
    }

    MioPageScaffold {
        val chrome = LocalMioChromeInsets.current

        Box(Modifier.fillMaxSize()) {
            ScrollAware(listState) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp, end = 16.dp,
                        top = 2.dp + chrome.top, bottom = 20.dp + chrome.bottom,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    /* ---------------- 外观 ---------------- */
                    item {
                        MioSectionHeader(
                            "外观",
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                        )
                    }
                    item {
                        MioPreferenceGroup {
                            // v4.1.3：明暗模式 → mochi 选择列表（行尾下拉，三项带勾）
                            MioMochiPickerRow(
                                title = "明暗模式",
                                options = ThemeMode.entries.map { it.label },
                                selectedIndex = mode.ordinal,
                                onSelect = { idx ->
                                    val m = ThemeMode.entries[idx]
                                    mode = m
                                    ThemeConfig.setMode(ctx, m)
                                },
                                subtitle = "跟随系统，或锁定浅色 / 深色",
                            )
                            // v4.1.3：配色预设 → mochi 分段选择器（标签取前两字，全名在下方小字）
                            MioMochiSegmentedRow(
                                title = "配色预设",
                                subtitle = "切换全局强调色与页面底色；温度红 / 橙 / 绿等语义色保持不变，避免影响数据判读",
                                labels = Palettes.ALL.map { it.label.take(2) },
                                selectedIndex = indexOfPalette(palSel.id, Palettes.ALL),
                                onSelect = { idx ->
                                    val p = Palettes.ALL[idx]
                                    palSel = p
                                    ThemeConfig.set(ctx, p)
                                },
                                footer = {
                                    Text(
                                        "当前：${palSel.label}",
                                        color = Ink.tx3,
                                        fontSize = 12.sp,
                                    )
                                },
                            )
                            MioMochiSegmentedRow(
                                title = "角色立绘",
                                subtitle = "关闭 / 小 / 中 / 大（只调大小，不换角色）",
                                labels = ArtworkSize.entries.map { it.label },
                                selectedIndex = artworkSize.ordinal
                                    .coerceIn(0, ArtworkSize.entries.lastIndex),
                                onSelect = { idx ->
                                    val s = ArtworkSize.entries[idx]
                                    artworkSize = s
                                    ThemeConfig.setArtworkSize(ctx, s)
                                },
                            )
                            val specials = Specials.all()
                            if (specials.size > 1) {
                                CharacterPicker(
                                    selected = specSel,
                                    specials = specials,
                                    onSelect = { sp ->
                                        specSel = sp
                                        SpecialConfig.set(ctx, sp)
                                        // 角色自带配色时一并套用；澪不绑定配色，保留当前配色预设
                                        sp.palette?.let { p ->
                                            palSel = p
                                            ThemeConfig.set(ctx, p)
                                        }
                                    },
                                )
                            }
                            // v4.1.3：触感强度 → mochi 分段选择器（保留按住持续震、松手停）
                            MioMochiSegmentedRow(
                                title = "触感强度",
                                subtitle = "按住「轻 / 中 / 重」任意一键可持续震动（松手即停），轻点选中该档",
                                labels = HAPTIC_LABELS,
                                selectedIndex = indexOfHaptic(hapticSel),
                                onSelect = { idx ->
                                    val level = HAPTIC_LEVELS[idx]
                                    hapticSel = level
                                    MioHaptics.set(ctx, level)
                                    haptics.press()
                                },
                                onHoldStart = { idx -> MioHaptics.startHold(ctx, HAPTIC_LEVELS[idx]) },
                                onHoldEnd = { MioHaptics.stopHold(ctx) },
                            )
                            // v4.1.4：界面动效 = 普通行 + 只有右侧「值」是 mochi 弹出层触发器（整行其余区域不可点）
                            MioMochiSettingRow(
                                title = "界面动效",
                                subtitle = "跟随系统「动画时长缩放」，不额外提供开关",
                            ) {
                                MioMochiPopover(
                                    expanded = showMotionPanel,
                                    onExpandedChange = { showMotionPanel = it },
                                    buttonMinHeight = 30.dp,
                                    buttonPadding = PaddingValues(horizontal = 10.dp),
                                    buttonColor = Ink.panel,
                                    fillWidth = false,
                                    align = MochiAlign.End,
                                    panelContent = {
                                        Column(Modifier.padding(16.dp)) {
                                            Text(
                                                "界面动效",
                                                color = Ink.tx,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                "跟随系统「动画时长缩放」，不额外提供开关",
                                                color = Ink.tx2,
                                                fontSize = 13.sp,
                                                lineHeight = 18.sp,
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                "当前：$motionLabel",
                                                color = Ink.tx3,
                                                fontSize = 12.sp,
                                            )
                                            Spacer(Modifier.height(14.dp))
                                            MioMochiButton(onClick = { showMotionPanel = false }) {
                                                Text(
                                                    "知道了",
                                                    color = Ink.onAccent,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Medium,
                                                )
                                            }
                                        }
                                    },
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            motionLabel,
                                            color = Ink.tx2,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            Icons.Rounded.UnfoldMore,
                                            contentDescription = "界面动效说明",
                                            tint = Ink.tx3,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                            // v4.1.3：mochi HDR 高光（本机不支持时置灰）
                            val hdrSupported = MochiHdr.supported
                            val hdrHeadroom = MochiHdr.headroom
                            MioSwitchRow(
                                title = "HDR 高光",
                                checked = hdrOn && hdrSupported,
                                enabled = hdrSupported,
                                onCheckedChange = { on ->
                                    hdrOn = on
                                    MioHdrConfig.set(ctx, on)
                                },
                                subtitle = if (hdrSupported) {
                                    "mochi 控件的高光按 HDR 亮度渲染（需要 Android 14+ 与 HDR 屏幕）" +
                                        " · 本机：支持（headroom " +
                                        "%.2f".format(hdrHeadroom) + "）"
                                } else {
                                    "本机/系统未报告支持"
                                },
                            )
                        }
                    }

                    /* ---------------- 界面质感 ---------------- */
                    item {
                        MioSectionHeader(
                            "界面质感",
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                        )
                    }
                    item {
                        MioPreferenceGroup {
                            // v4.1.3：界面质感 → mochi 分段选择器
                            MioMochiSegmentedRow(
                                title = "界面质感",
                                subtitle = "关闭 = 实色；Mio 简版 = 半透卡片 + 简版底栏；全透 = 全透玻璃卡片 + 液态底栏",
                                labels = InterfaceTexture.entries.map { it.label },
                                selectedIndex = textureMode.ordinal
                                    .coerceIn(0, InterfaceTexture.entries.lastIndex),
                                onSelect = { idx ->
                                    val t = InterfaceTexture.entries[idx]
                                    textureMode = t
                                    InterfaceTextureConfig.select(ctx, t)
                                },
                            )
                        }
                    }

                    /* ---------------- 提权通道 ---------------- */
                    item {
                        MioSectionHeader(
                            "提权通道",
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                        )
                    }
                    item {
                        MioPreferenceGroup {
                            StatusBadgeRow(
                                title = "Shizuku",
                                subtitle = when {
                                    snap.shizukuActive -> "API 已授权 · 服务 ping 通"
                                    ShizukuBridge.active -> "服务在 · 未授权（点下方一键授权）"
                                    else -> "服务未启动（请先在 Shizuku App 中启动）"
                                },
                                // S6: 三态：已授权(蓝) / 服务在未授权(黄) / 未启动(灰)
                                badgeColor = when {
                                    snap.shizukuActive -> Ink.accent
                                    ShizukuBridge.active -> Ink.warn
                                    else -> Ink.off
                                },
                                badgeText = when {
                                    snap.shizukuActive -> "已激活"
                                    ShizukuBridge.active -> "待授权"
                                    else -> "未启动"
                                },
                            )
                            val rootStatus = snap.rootStatus
                            StatusBadgeRow(
                                title = "Root",
                                subtitle = rootStatusSummary(rootStatus),
                                badgeColor = rootStatusColor(rootStatus),
                                badgeText = rootStatusBadge(rootStatus),
                            )
                            Column(
                                Modifier.fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                // v3.14: 显式 Root 授权——等待管理器弹窗，失败时打开管理器
                                val authScope = rememberCoroutineScope()
                                ProbeButton(
                                    text = if (rootBusy) "正在等待授权…" else "检测并授权",
                                    accent = !(rootStatus.isActive || snap.shizukuActive),
                                    onClick = {
                                        if (!rootBusy) {
                                            rootBusy = true
                                            authScope.launch {
                                                val st = vm.authorizeRoot()
                                                rootBusy = false
                                                if (st.isActive) {
                                                    Toast.makeText(
                                                        ctx,
                                                        "Root 已激活 · 读写通道优先",
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                    vm.refreshShizuku()
                                                } else {
                                                    Toast.makeText(
                                                        ctx,
                                                        st.detail ?: "未获得 Root",
                                                        Toast.LENGTH_LONG,
                                                    ).show()
                                                    st.managerPackage?.let { launchRootManager(ctx, it) }
                                                    val active = withContext(Dispatchers.IO) {
                                                        ShizukuBridge.refresh()
                                                    }
                                                    if (active) {
                                                        if (!ShizukuBridge.authorized) {
                                                            ShizukuBridge.requestPermission()
                                                        }
                                                        vm.refreshShizuku()
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                if (rootStatus.managerPackage != null) {
                                    Spacer(Modifier.height(8.dp))
                                    ProbeButton(
                                        text = "打开 ${rootStatus.managerLabel ?: "Root 管理器"}",
                                        onClick = {
                                            launchRootManager(ctx, rootStatus.managerPackage!!)
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                // UX(M27): 给新用户一条"获得 Shizuku"的明确路径
                                ProbeButton(
                                    text = "打开 Shizuku App",
                                    onClick = { launchShizuku(ctx) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }

                    /* ---------------- 局域网双模式 ---------------- */
                    item {
                        MioSectionHeader(
                            "局域网双模式",
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                        )
                    }
                    item {
                        MioPreferenceGroup {
                            MioChoiceRow(
                                title = "被监控模式",
                                subtitle = "本机作为服务端广播，允许其他设备查看",
                                value = "进入",
                                onClick = onOpenAgent,
                            )
                            MioChoiceRow(
                                title = "监控其他设备",
                                subtitle = "mDNS 自动发现同网段的被监控设备",
                                value = "进入",
                                onClick = onOpenMonitor,
                            )
                        }
                    }
                    item {
                        Text(
                            "两台手机装同一个 App：一台被监控、一台监控，自动发现、全自动连接。",
                            color = Ink.off, fontSize = 11.sp, lineHeight = 15.sp,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }

                    /* ---------------- 采样 ---------------- */
                    item {
                        MioSectionHeader(
                            "采样",
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                        )
                    }
                    item {
                        MioPreferenceGroup {
                            MioSettingRow(
                                title = "采样周期",
                                value = "1s（固定）",
                                subtitle = "前台实时刷新，后台自动降为 3s",
                            )
                            // v20.17(P1-11): 两个"规划中"占两行是噪音——折叠成一行，一眼扫过
                            MioSettingRow(
                                title = "24h 历史",
                                value = "规划中",
                                subtitle = "本地长周期记录",
                            )
                        }
                    }

                    /* ---------------- 数据 ---------------- */
                    item {
                        MioSectionHeader(
                            "数据",
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                        )
                    }
                    item {
                        MioPreferenceGroup {
                            MioChoiceRow(
                                title = "导出快照 CSV",
                                subtitle = "全部参数（写入 下载/Mio）",
                                value = "导出",
                                onClick = { exportCsv(vm, ctx) },
                            )
                            MioChoiceRow(
                                title = "传感器总览",
                                subtitle = "实时通道与全部传感器列表",
                                value = "查看",
                                onClick = onOpenSensors,
                            )
                            MioChoiceRow(
                                title = "使用引导",
                                subtitle = "重看首次启动的完整功能说明",
                                value = "重看",
                                onClick = onShowOnboarding,
                            )
                        }
                    }

                    /* ---------------- 设备信息 ---------------- */
                    item {
                        MioSectionHeader(
                            "设备信息",
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                        )
                    }
                    item {
                        // v20.21(P2-16): 读 /proc 移出组合——组合每秒重组，不再反复在主线程读文件
                        var soc by remember { mutableStateOf("–") }
                        var kernel by remember { mutableStateOf("–") }
                        var memInfo by remember { mutableStateOf("–") }
                        var storageInfo by remember { mutableStateOf("–") }
                        // v0.23.0: SoC 平台识别结果（PlatformDetector，进程级缓存）
                        var platformLine by remember { mutableStateOf("–") }
                        var boardPlatform by remember { mutableStateOf("–") }
                        LaunchedEffect(Unit) {
                            val r = withContext(Dispatchers.IO) {
                                listOf(readSoc(), readKernel(), readMem(), readStorage())
                            }
                            soc = r[0]; kernel = r[1]; memInfo = r[2]; storageInfo = r[3]
                            // 平台识别在 IO 线程执行（内部 getprop 可能起进程），结果恒定
                            val p = withContext(Dispatchers.IO) {
                                com.a41probe.monitor.data.PlatformDetector.get()
                            }
                            platformLine = p.displayLine
                            boardPlatform = p.boardPlatform ?: "–"
                        }
                        // v20.17(P1-11): 静态信息去绿点——色点语义留给"健康/异常"，设备信息不参与
                        MioCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                            MioInfoRow("品牌", "${Build.BRAND} · ${Build.MANUFACTURER}")
                            MioInfoRow("机型", Build.MODEL)
                            MioInfoRow("SoC", soc)
                            MioInfoRow("平台", platformLine)
                            MioInfoRow("Board Platform", boardPlatform)
                            MioInfoRow("系统", "Android ${Build.VERSION.RELEASE} · SDK ${Build.VERSION.SDK_INT}")
                            MioInfoRow("安全补丁", Build.VERSION.SECURITY_PATCH ?: "–")
                            MioInfoRow("内核", kernel)
                            MioInfoRow("内存", memInfo)
                            MioInfoRow("屏幕", readScreen(ctx))
                            MioInfoRow("存储", storageInfo)
                        }
                    }

                    /* ---------------- 实验功能（OriginOS 调校，v3.5） ---------------- */
                    item {
                        MioSectionHeader(
                            "实验功能",
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                        )
                    }
                    item {
                        MioPreferenceGroup {
                            MioChoiceRow(
                                title = "OriginOS 调校",
                                value = "默认关闭",
                                subtitle = "触控拉满 / 强开插帧 / 高刷锁定 / 视效增强；会写入系统设置，支持一键恢复",
                                onClick = onOpenToolbox,
                            )
                        }
                    }

                    /* ---------------- 关于 ---------------- */
                    item {
                        MioSectionHeader(
                            "关于",
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                        )
                    }
                    item {
                        MioCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                            MioInfoRow(
                                "App",
                                "v${BuildConfig.VERSION_NAME} · 监控只读 · 调校默认关闭",
                                stateColor = Ink.accent,
                                mono = false,
                            )
                            // v1.3.0: 当前角色（头像随角色预设变化；素材缺失则不画图只留文字）
                            val curSpec = SpecialConfig.current()
                            val curThumb = curSpec.thumbRes()
                            if (curThumb != 0) {
                                Spacer(Modifier.height(10.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Image(
                                        painter = painterResource(curThumb),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(34.dp).clip(CircleShape),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text("当前角色", color = Ink.tx3, fontSize = 11.sp)
                                        Text(
                                            curSpec.label,
                                            color = Ink.tx, fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item {
                        MioPreferenceGroup {
                            MioChoiceRow(
                                title = "开源许可",
                                value = "查看",
                                subtitle = "GPL-3.0 · 上游 MIT · 第三方组件与素材说明",
                                onClick = onOpenLicense,
                            )
                        }
                    }
                    item {
                        Text(
                            "纯只读 · 缺失项置灰，不显示伪造值",
                            color = Ink.off, fontSize = 10.5.sp,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                    item { Spacer(Modifier.height(4.dp)) }
                }
            }
        }
    }
}

/* ============================================================
 * 设置页局部组件（Miuix 行语言：16dp 左右内边距 + 标题/副标题两级）
 * ============================================================ */

/** 两行标题 + 右侧状态徽章（Shizuku / Root 行） */
@Composable
private fun StatusBadgeRow(
    title: String,
    subtitle: String,
    badgeColor: Color,
    badgeText: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title, color = Ink.tx, fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
            )
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = Ink.tx2, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(10.dp))
        DotBadge(badgeColor, badgeText)
    }
}

/** 角色预设：整组切换立绘与配色（素材缺失的角色不会出现在这里） */
@Composable
private fun CharacterPicker(
    selected: SpecialTheme,
    specials: List<SpecialTheme>,
    onSelect: (SpecialTheme) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("角色预设", color = Ink.tx, fontSize = 16.sp)
        Spacer(Modifier.height(2.dp))
        Text(
            "整组切换立绘与配色，与上面的配色预设相互独立——先挑角色，再用配色微调",
            color = Ink.tx2, fontSize = 12.sp, lineHeight = 16.sp,
        )
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            specials.forEach { sp ->
                val sel = sp.id == selected.id
                val tint = sp.palette?.accent ?: Ink.accent
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (sel) Ink.accentSoft else Ink.panel)
                        .then(
                            if (sel) Modifier.border(1.5.dp, tint, RoundedCornerShape(12.dp))
                            else Modifier
                        )
                        .clickable { onSelect(sp) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val th = sp.thumbRes()
                    if (th != 0) {
                        Image(
                            painter = painterResource(th),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(34.dp).clip(CircleShape),
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            sp.label, color = Ink.tx, fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(sp.subtitle, color = Ink.tx2, fontSize = 11.sp)
                    }
                    if (sel) {
                        Text(
                            "当前", color = tint, fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}
