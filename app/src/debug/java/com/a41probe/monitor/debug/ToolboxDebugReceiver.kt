package com.a41probe.monitor.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.a41probe.monitor.data.RootBridge
import com.a41probe.monitor.data.ShizukuBridge
import com.a41probe.monitor.data.toolbox.INTERPOLATION_PRESETS
import com.a41probe.monitor.data.toolbox.ToolboxConfig
import com.a41probe.monitor.data.toolbox.ToolboxController
import com.a41probe.monitor.data.toolbox.ToolboxFeature
import com.a41probe.monitor.data.toolbox.SuperResolutionLevel
import kotlinx.coroutines.runBlocking
import java.io.File

/**
 * 仅 debug 包：把 ADB 自动化请求交给与界面完全相同的串行控制器，不再复制一套写入/恢复逻辑。
 *
 *   adb shell am broadcast -a com.a41probe.monitor.DEBUG_TOOLBOX \
 *     -n com.a41probe.monitor/.debug.ToolboxDebugReceiver --es action enable --es feature touch_boost
 */
class ToolboxDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        ToolboxConfig.ensureInit(context)
        val pending = goAsync()
        Thread {
            val result = runCatching { runBlocking { handle(context.applicationContext, intent) } }
                .getOrElse { "failed:${it.javaClass.simpleName}:${it.message}" }
            // vivo 会过滤第三方 logcat；异步结果落到应用私有文件，供 `run-as cat` 取回。
            runCatching { File(context.filesDir, "toolbox_debug.txt").writeText(result) }
            Log.i("ToolboxDebug", result)
            pending.finish()
        }.start()
    }

    private suspend fun handle(context: Context, intent: Intent): String {
        val action = intent.getStringExtra("action") ?: return "no action"
        if (action != "state") awaitPrivilegedChannel()
        return when (action) {
            "enable", "disable" -> {
                val id = intent.getStringExtra("feature")
                val feature = ToolboxFeature.entries.firstOrNull { it.id == id } ?: return "bad feature"
                val enable = action == "enable"
                "${feature.id}: " + ToolboxController.setFeatureAwait(context, feature, enable)
            }
            "restore" -> ToolboxController.restoreAllAwait(context)
            "setinterp" -> {
                val target = intent.getIntExtra("to", 120)
                val preset = INTERPOLATION_PRESETS.firstOrNull { it.targetFps == target } ?: return "bad target"
                ToolboxController.debugSetInterpolation(context, preset)
            }
            "setrefresh" -> ToolboxController.debugSetRefresh(context, intent.getIntExtra("hz", 144))
            "setsr" -> {
                val level = SuperResolutionLevel.fromLevel(intent.getIntExtra("level", 1)) ?: return "bad level"
                ToolboxController.debugSetSuperResolutionLevel(context, level)
            }
            "guard" -> ToolboxController.debugGuard(context, intent.getBooleanExtra("on", false))
            "state" -> ToolboxController.debugState(context)
            "reapply" -> {
                ToolboxController.applyEnabledFeatures(context, notify = false)
                "reapply done"
            }
            else -> "unknown action"
        }
    }

    private suspend fun awaitPrivilegedChannel() {
        val deadline = System.currentTimeMillis() + 3_000L
        while (System.currentTimeMillis() < deadline) {
            if (!ShizukuBridge.authorized) ShizukuBridge.refresh()
            if (ShizukuBridge.authorized || RootBridge.available) return
            Thread.sleep(200L)
        }
    }

    companion object {
        const val ACTION = "com.a41probe.monitor.DEBUG_TOOLBOX"
    }
}
