package com.a41probe.monitor.toolbox

import com.a41probe.monitor.data.toolbox.ParcelSink
import com.a41probe.monitor.data.toolbox.VivoRmsProtocol
import com.a41probe.monitor.data.toolbox.isOurRmsReason
import com.a41probe.monitor.data.toolbox.rateMatches
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** RMS 原始 Parcel 顺序与双 handle 策略的纯 JVM 测试。 */
class VivoRmsVoteTest {

    private class RecordingSink : ParcelSink {
        val events = mutableListOf<String>()
        override fun writeInt(value: Int) { events += "i:$value" }
        override fun writeLong(value: Long) { events += "l:$value" }
        override fun writeString(value: String?) { events += "s:$value" }
    }

    @Test
    fun acquireV2WritesProtocolFieldsInFrameworkOrder() {
        val handle = VivoRmsProtocol.HANDLE_B
        val sink = RecordingSink()
        VivoRmsProtocol.encodeAcquireV2(sink, handle, 144)
        assertEquals(
            listOf(
                "l:$handle",
                "s:${VivoRmsProtocol.SCENE}",
                "s:${com.a41probe.monitor.data.toolbox.RMS_REASON}",
                "i:${VivoRmsProtocol.DISPLAY_ALL}",
                "i:0",
                "i:144",
                "i:0",
                "i:0",
                "i:0",
                "i:${VivoRmsProtocol.PRIORITY}",
                "i:0",
                "i:${VivoRmsProtocol.CALLER_SYSTEM}",
                "i:0",
                "i:${VivoRmsProtocol.FLAGS}",
                "i:0",
                "i:0",
            ),
            sink.events,
        )
        assertEquals(16, sink.events.size)
        assertEquals(31, VivoRmsProtocol.TX_ACQUIRE_V2)
    }

    @Test
    fun releaseWritesCallerThenHandle() {
        val sink = RecordingSink()
        VivoRmsProtocol.encodeRelease(sink, VivoRmsProtocol.HANDLE_A)
        assertEquals(listOf("i:0", "l:${VivoRmsProtocol.HANDLE_A}"), sink.events)
        assertEquals(24, VivoRmsProtocol.TX_RELEASE)
        assertEquals(26, VivoRmsProtocol.TX_GET)
    }

    @Test
    fun handlesAlternateSoAcquireIsNeverSentTwiceToSameSlot() {
        assertEquals(VivoRmsProtocol.HANDLE_B, VivoRmsProtocol.nextHandle(null))
        assertEquals(VivoRmsProtocol.HANDLE_B, VivoRmsProtocol.nextHandle(VivoRmsProtocol.HANDLE_A))
        assertEquals(VivoRmsProtocol.HANDLE_A, VivoRmsProtocol.nextHandle(VivoRmsProtocol.HANDLE_B))
    }

    @Test
    fun ownershipAndRateToleranceDoNotTrustForeignRequests() {
        assertTrue(isOurRmsReason("VivoHz|144"))
        assertFalse(isOurRmsReason("touch|120"))
        assertFalse(isOurRmsReason(null))
        assertTrue(rateMatches(144.00002f, 144))
        assertTrue(rateMatches(120.00001f, 120))
        assertFalse(rateMatches(120.00001f, 144))
        assertFalse(rateMatches(null, 144))
    }
}
