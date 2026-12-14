package com.a41probe.monitor.data.toolbox

import android.os.IBinder
import android.os.Parcel

/**
 * 由 Shizuku/Root 以 shell 身份通过 app_process 运行的 RMS 投票辅助器。
 * 与参考实现 RmsVote 的 CLI 相同，只是把命令放进本 App 的 APK classpath，不额外分发 dex。
 *
 *   app_process -Djava.class.path=<base.apk> /system/bin \
 *     com.a41probe.monitor.data.toolbox.ToolboxRmsHelper vote <handle> <fps>
 *   ... release <handle>
 */
object ToolboxRmsHelper {
    @JvmStatic
    fun main(args: Array<String>) {
        try {
            val binder = Class.forName("android.os.ServiceManager")
                .getMethod("getService", String::class.java)
                .invoke(null, "rms") as? IBinder ?: error("rms service unavailable")
            when (args.firstOrNull()) {
                "vote" -> {
                    val handle = args[1].toLong()
                    val fps = args[2].toInt()
                    val data = Parcel.obtain()
                    try {
                        VivoRmsProtocol.encodeAcquireV2(AndroidParcelSink(data), handle, fps)
                        val ok = binder.transact(VivoRmsProtocol.TX_ACQUIRE_V2, data, null, IBinder.FLAG_ONEWAY)
                        if (!ok) error("transact returned false")
                    } finally {
                        data.recycle()
                    }
                    println("OK vote $handle $fps")
                }
                "release" -> {
                    val handle = args[1].toLong()
                    val data = Parcel.obtain()
                    try {
                        VivoRmsProtocol.encodeRelease(AndroidParcelSink(data), handle)
                        val ok = binder.transact(VivoRmsProtocol.TX_RELEASE, data, null, IBinder.FLAG_ONEWAY)
                        if (!ok) error("transact returned false")
                    } finally {
                        data.recycle()
                    }
                    println("OK release $handle")
                }
                else -> error("usage: vote <handle> <fps> | release <handle>")
            }
        } catch (t: Throwable) {
            System.err.println("FAILED: ${t.javaClass.simpleName}: ${t.message}")
            kotlin.system.exitProcess(2)
        }
    }
}
