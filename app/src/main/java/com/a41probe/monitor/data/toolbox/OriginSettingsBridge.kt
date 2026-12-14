package com.a41probe.monitor.data.toolbox

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import com.a41probe.monitor.data.RootBridge
import com.a41probe.monitor.data.ShizukuBridge
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class ToolboxWriteChannel(val label: String) {
    DIRECT("已授权直写（global / secure）"),
    ROOT("Root（shell）"),
    SHIZUKU("Shizuku（shell）"),
    NONE("无写入权限"),
}

data class ToolboxChannelStatus(
    val direct: Boolean,
    val root: Boolean,
    val shizuku: Boolean,
) {
    val preferred: ToolboxWriteChannel = when {
        root -> ToolboxWriteChannel.ROOT
        shizuku -> ToolboxWriteChannel.SHIZUKU
        direct -> ToolboxWriteChannel.DIRECT
        else -> ToolboxWriteChannel.NONE
    }
    val shell: ToolboxWriteChannel?
        get() = when {
            root -> ToolboxWriteChannel.ROOT
            shizuku -> ToolboxWriteChannel.SHIZUKU
            else -> null
        }
    val available: Boolean get() = direct || root || shizuku

    fun canWrite(namespace: ToolboxNamespace): Boolean = when (namespace) {
        ToolboxNamespace.SYSTEM -> shell != null
        ToolboxNamespace.GLOBAL, ToolboxNamespace.SECURE -> direct || shell != null
    }
}

data class SettingsTransportResult(
    val ok: Boolean,
    val error: String? = null,
    val usedDirect: Boolean = false,
    val usedShell: Boolean = false,
)

/**
 * 读写 Settings 的底层适配器。不判断功能是否有效，只保证“整组值确实写进 Settings 并被原样回读”。
 * 业务事务、回滚和意图状态全部由 ToolboxController 的统一串行执行器负责。
 */
object OriginSettingsBridge {
    private const val SHELL_TIMEOUT_MS = 12_000L
    private val writeMutex = Mutex()

    fun channelStatus(ctx: Context): ToolboxChannelStatus {
        if (!ShizukuBridge.authorized) ShizukuBridge.refresh()
        val direct = ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED
        return ToolboxChannelStatus(direct = direct, root = RootBridge.available, shizuku = ShizukuBridge.authorized)
    }

    fun canHandle(ctx: Context, spec: ToolboxFeatureSpec): Boolean {
        if (spec.mechanism == ToolboxMechanism.RMS_VOTE) return VivoRmsClient.activeRate() != null
        val status = channelStatus(ctx)
        return spec.keys.all { status.canWrite(it.namespace) }
    }

    fun read(ctx: Context, key: ToolboxKey): String? {
        val direct = readDirect(ctx, key)
        if (direct != null) return direct
        return readPrivileged(key)
    }

    fun readDirect(ctx: Context, key: ToolboxKey): String? = try {
        when (key.namespace) {
            ToolboxNamespace.GLOBAL -> Settings.Global.getString(ctx.contentResolver, key.name)
            ToolboxNamespace.SYSTEM -> Settings.System.getString(ctx.contentResolver, key.name)
            ToolboxNamespace.SECURE -> Settings.Secure.getString(ctx.contentResolver, key.name)
        }
    } catch (_: Throwable) {
        null
    }

    private fun readPrivileged(key: ToolboxKey): String? {
        val cmd = "settings get ${key.namespace.ns} ${key.name}"
        val out = when {
            RootBridge.available -> RootBridge.exec("$cmd 2>/dev/null", timeoutMs = 3_000L)
            ShizukuBridge.authorized -> ShizukuBridge.exec("$cmd 2>/dev/null", timeoutMs = 3_000L)
            else -> null
        }
        return parseSettingsGet(out)
    }

    fun readValues(ctx: Context, keys: List<ToolboxKey>): Map<String, String?> =
        keys.associate { readKeyId(it) to read(ctx, it) }

    fun readValues(ctx: Context, feature: ToolboxFeature): Map<String, String?> =
        readValues(ctx, keysOf(feature))

    /** 写入一组目标值；null 表示删除。逐键回读，调用方再决定提交或回滚。 */
    suspend fun writeValues(
        ctx: Context,
        targets: Map<ToolboxKey, String?>,
        status: ToolboxChannelStatus = channelStatus(ctx),
    ): SettingsTransportResult = writeMutex.withLock {
        if (targets.isEmpty()) return@withLock SettingsTransportResult(true)
        val pending = LinkedHashMap<ToolboxKey, String?>()
        var directUsed = false
        var shellUsed = false

        // 1) global/secure 优先走已授权的 App 直写；system 永远不能走这里。
        targets.forEach { (key, value) ->
            if (key.namespace != ToolboxNamespace.SYSTEM && status.direct) {
                val put = try {
                    when (key.namespace) {
                        ToolboxNamespace.GLOBAL -> Settings.Global.putString(ctx.contentResolver, key.name, value)
                        ToolboxNamespace.SECURE -> Settings.Secure.putString(ctx.contentResolver, key.name, value)
                        ToolboxNamespace.SYSTEM -> false
                    }
                } catch (_: Throwable) {
                    false
                }
                if (put) {
                    directUsed = true
                    if (read(ctx, key) != value) pending[key] = value
                } else {
                    pending[key] = value
                }
            } else {
                pending[key] = value
            }
        }
        if (pending.isEmpty()) return@withLock SettingsTransportResult(true, usedDirect = directUsed)

        // 2) 其余（或直写未生效的）整组交给 shell 辅助器；system 只有 shell 能写。
        val shell = status.shell
            ?: return@withLock SettingsTransportResult(
                false,
                if (status.direct) "直写未生效，且 system 类参数需要 Root 或 Shizuku" else "需要 Root 或 Shizuku",
                directUsed,
            )
        if (!writeShell(ctx, shell, pending)) {
            return@withLock SettingsTransportResult(false, "特权写入命令失败或超时（$shell）", directUsed)
        }
        shellUsed = true
        val mismatch = pending.entries.firstOrNull { (key, expected) -> read(ctx, key) != expected }
        SettingsTransportResult(
            ok = mismatch == null,
            error = mismatch?.let { "回读不一致：${readKeyId(it.key)}" },
            usedDirect = directUsed,
            usedShell = shellUsed,
        )
    }

    private fun shellExec(channel: ToolboxWriteChannel, cmd: String): String? = when (channel) {
        ToolboxWriteChannel.ROOT -> RootBridge.exec(cmd, timeoutMs = SHELL_TIMEOUT_MS)
        ToolboxWriteChannel.SHIZUKU -> ShizukuBridge.exec(cmd, timeoutMs = SHELL_TIMEOUT_MS)
        else -> null
    }

    private fun writeShell(ctx: Context, channel: ToolboxWriteChannel, targets: Map<ToolboxKey, String?>): Boolean {
        val deletes = targets.filterValues { it == null }.keys
        if (deletes.isNotEmpty()) {
            val script = deletes.joinToString(" ; ") { deleteCommand(it) }
            if (shellExec(channel, script) == null) return false
        }
        val apk = ctx.applicationInfo.sourceDir
        val groups = targets.filterValues { it != null }.entries.groupBy { it.key.namespace }
        for ((namespace, entries) in groups) {
            val cmd = buildString {
                append("app_process -Djava.class.path=").append(apk)
                append(" /system/bin com.a41probe.monitor.data.toolbox.ToolboxShellWriter ")
                append(namespace.ns)
                entries.forEach { (key, value) -> append(' ').append(key.name).append(' ').append(shellQuote(value!!)) }
            }
            if (shellExec(channel, cmd) == null) return false
        }
        return true
    }

    private fun shellQuote(value: String): String =
        if (value.all { it.isLetterOrDigit() || it in "._:-," }) {
            value
        } else {
            "'" + value.replace("'", "'\\''") + "'"
        }

    fun adbGrantCommand(pkg: String): String =
        "adb shell pm grant $pkg android.permission.WRITE_SECURE_SETTINGS"
}
