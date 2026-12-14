package com.a41probe.monitor.data.toolbox

import android.content.Context
import android.os.IBinder
import android.os.Parcel
import android.provider.Settings
import com.a41probe.monitor.data.RootBridge
import com.a41probe.monitor.data.ShizukuBridge
import kotlin.math.abs

/**
 * vivo RMS（com.vivo.rms.IRM）的原始 Parcel 协议。
 *
 * 协议顺序来自公开参考实现 vivo-HighRefresh-NoRoot（MIT）。RMS 不看调用 uid；
 * caller=0 表示由 system_server 持有投票，因此 App 进程退出后投票仍在。
 * 这里把字段编码抽成纯逻辑，便于在 JVM 单测锁定顺序；Android 适配层只负责 transact。
 */
object VivoRmsProtocol {
    const val TX_ACQUIRE_V2 = 31
    const val TX_RELEASE = 24
    const val TX_GET = 26

    const val HANDLE_A = 900001L
    const val HANDLE_B = 900002L
    const val FLAGS = 14
    const val PRIORITY = -1
    const val DISPLAY_ALL = -1
    const val CALLER_SYSTEM = 0
    const val SCENE = "FixRate"

    /** 两个 handle 轮换；同一 handle 重复 acquire 会被服务忽略，释放与投票也不能倒序。 */
    fun nextHandle(activeHandle: Long?): Long = if (activeHandle == HANDLE_B) HANDLE_A else HANDLE_B

    fun encodeAcquireV2(sink: ParcelSink, handle: Long, fps: Int) {
        sink.writeLong(handle)
        sink.writeString(SCENE)
        sink.writeString(RMS_REASON)
        sink.writeInt(DISPLAY_ALL) // reqDisplay
        sink.writeInt(0) // reqResolution
        sink.writeInt(fps)
        sink.writeInt(0) // reqDFps
        sink.writeInt(0) // reqConfigBits
        sink.writeInt(0) // reqStates
        sink.writeInt(PRIORITY) // FixRate scene 内低于 105000，保留 DC1P 模式选择
        sink.writeInt(0) // duration
        sink.writeInt(CALLER_SYSTEM)
        sink.writeInt(0) // client
        sink.writeInt(FLAGS)
        sink.writeInt(0) // arg1
        sink.writeInt(0) // arg2
    }

    fun encodeRelease(sink: ParcelSink, handle: Long) {
        sink.writeInt(CALLER_SYSTEM)
        sink.writeLong(handle)
    }
}

interface ParcelSink {
    fun writeInt(value: Int)
    fun writeLong(value: Long)
    fun writeString(value: String?)
}

internal class AndroidParcelSink(private val parcel: Parcel) : ParcelSink {
    override fun writeInt(value: Int) = parcel.writeInt(value)
    override fun writeLong(value: Long) = parcel.writeLong(value)
    override fun writeString(value: String?) = parcel.writeString(value)
}

data class RmsProbe(
    val available: Boolean,
    val rateHz: Float?,
    val reason: String?,
) {
    val ours: Boolean get() = isOurRmsReason(reason)
}

fun isOurRmsReason(reason: String?): Boolean =
    reason?.startsWith("$RMS_REASON|") == true || reason == RMS_REASON

fun rateMatches(observed: Float?, target: Int): Boolean =
    observed != null && abs(observed - target.toFloat()) <= 1.0f

/**
 * Android 侧 RMS 客户端。优先直接在 App 进程访问 Binder；少数固件若拦截隐藏 API，
 * 调用方会把不可用如实反馈为“此固件不支持”，不会退回写 vivo_screen_refresh_rate_mode 假装修好。
 */
object VivoRmsClient {
    @Volatile var lastError: String? = null
        private set
    fun binder(): IBinder? = try {
        Class.forName("android.os.ServiceManager")
            .getMethod("getService", String::class.java)
            .invoke(null, "rms") as? IBinder
    } catch (_: Throwable) {
        null
    }

    fun activeRate(): Float? {
        val b = binder() ?: return null
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            if (!b.transact(VivoRmsProtocol.TX_GET, data, reply, 0)) return null
            reply.readException()
            reply.readFloat().takeIf { it.isFinite() && it > 0f }
        } catch (_: Throwable) {
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    fun reason(ctx: Context): String? = try {
        Settings.Secure.getString(ctx.contentResolver, "vivo_rms_active_request_reason")
    } catch (_: Throwable) {
        null
    }

    fun probe(ctx: Context): RmsProbe {
        val rate = activeRate()
        return RmsProbe(available = rate != null, rateHz = rate, reason = reason(ctx))
    }

    /**
     * vivo 的部分 OriginOS 7 固件只采用 shell app_process 发出的原始 Parcel，App 进程里同字段
     * 的 oneway transact 会被静默忽略。因此有 Shizuku/Root 时优先走辅助器；没有特权时再尝试直连。
     */
    fun acquire(ctx: Context, handle: Long, fps: Int): Boolean {
        val helper = runHelper(ctx, "vote $handle $fps")
        if (helper != null) {
            lastError = if (helper.contains("OK vote")) null else helper.errorLine()
            return helper.contains("OK vote")
        }
        return acquireDirect(handle, fps)
    }

    private fun acquireDirect(handle: Long, fps: Int): Boolean {
        val b = binder() ?: run { lastError = "rms binder unavailable"; return false }
        val data = Parcel.obtain()
        return try {
            VivoRmsProtocol.encodeAcquireV2(AndroidParcelSink(data), handle, fps)
            val accepted = b.transact(VivoRmsProtocol.TX_ACQUIRE_V2, data, null, IBinder.FLAG_ONEWAY)
            lastError = if (accepted) null else "acquire transact returned false"
            accepted
        } catch (t: Throwable) {
            lastError = "${t.javaClass.simpleName}: ${t.message}"
            false
        } finally {
            data.recycle()
        }
    }

    fun release(ctx: Context, handle: Long): Boolean {
        val helper = runHelper(ctx, "release $handle")
        if (helper != null) return helper.contains("OK release") || helper.contains("FAILED")
        return releaseDirect(handle)
    }

    private fun releaseDirect(handle: Long): Boolean {
        val b = binder() ?: return false
        val data = Parcel.obtain()
        return try {
            VivoRmsProtocol.encodeRelease(AndroidParcelSink(data), handle)
            b.transact(VivoRmsProtocol.TX_RELEASE, data, null, IBinder.FLAG_ONEWAY)
        } catch (_: Throwable) {
            false
        } finally {
            data.recycle()
        }
    }

    fun releaseBoth(ctx: Context): Boolean =
        release(ctx, VivoRmsProtocol.HANDLE_A) and release(ctx, VivoRmsProtocol.HANDLE_B)

    private fun runHelper(ctx: Context, args: String): String? {
        val apk = ctx.applicationInfo.sourceDir
        val cmd = "app_process -Djava.class.path=$apk /system/bin " +
            "com.a41probe.monitor.data.toolbox.ToolboxRmsHelper $args"
        return when {
            RootBridge.available -> RootBridge.exec(cmd, timeoutMs = 6_000L)
            ShizukuBridge.authorized -> ShizukuBridge.exec(cmd, timeoutMs = 6_000L)
            else -> null
        }
    }

    private fun String.errorLine(): String =
        lineSequence().firstOrNull { it.contains("FAILED") || it.contains("Error") } ?: trim().take(180)
}
