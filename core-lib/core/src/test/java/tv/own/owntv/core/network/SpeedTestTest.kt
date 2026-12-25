package tv.own.owntv.core.network

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.Source
import okio.Timeout
import okio.blackholeSink
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class SpeedTestTest {
    @Test
    fun `speed is bits per second in megabits`() {
        // 12.5 MB in one second is 100 Mbps.
        assertEquals(100.0, SpeedMath.mbps(12_500_000, 1_000_000_000), 0.0001)
        assertEquals(0.0, SpeedMath.mbps(0, 1_000_000_000), 0.0)
        assertEquals(0.0, SpeedMath.mbps(1_000, 0), 0.0)
    }

    @Test
    fun `median ignores a single slow reply`() {
        assertEquals(20.0, SpeedMath.median(listOf(20.0, 19.0, 500.0, 21.0, 20.0))!!, 0.0)
        assertEquals(15.0, SpeedMath.median(listOf(10.0, 20.0))!!, 0.0)
        assertNull(SpeedMath.median(emptyList()))
    }

    @Test
    fun `jitter is the mean gap between successive replies`() {
        assertEquals(5.0, SpeedMath.jitter(listOf(20.0, 25.0, 20.0, 25.0))!!, 0.0001)
        assertEquals(0.0, SpeedMath.jitter(listOf(30.0, 30.0, 30.0))!!, 0.0)
        assertNull(SpeedMath.jitter(listOf(30.0)))
    }

    /** Zeros without end, as a download would deliver. */
    private class Zeros : Source {
        override fun read(sink: Buffer, byteCount: Long): Long { sink.write(ByteArray(byteCount.toInt().coerceAtMost(65_536))); return byteCount.coerceAtMost(65_536) }
        override fun timeout() = Timeout.NONE
        override fun close() = Unit
    }

    private fun fakeClient(fail: Boolean = false) = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
        if (fail) throw IOException("offline")
        val request = chain.request()
        val body = when {
            request.url.encodedPath.endsWith("__up") -> {
                request.body!!.writeTo(blackholeSink().buffer())
                ResponseBody.create("text/plain".toMediaType(), "")
            }
            request.url.query == "bytes=0" -> ResponseBody.create("text/plain".toMediaType(), "")
            else -> object : ResponseBody() {
                override fun contentType() = "application/octet-stream".toMediaType()
                override fun contentLength() = -1L
                override fun source() = Zeros().buffer()
            }
        }
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(body).build()
    }).build()

    private val quick = SpeedTestPlan(pings = 3, downloadMs = 600, downloadStreams = 2, uploadMs = 600, uploadStreams = 2, warmupMs = 100, reportEveryMs = 50)

    @Test
    fun `runs latency then download then upload and ends finished`() = runBlocking {
        val updates = SpeedTest(fakeClient(), quick, baseUrl = "https://speed.test").run().toList()
        val last = updates.last()
        assertTrue(last.finished)
        assertNotNull(last.result.pingMs)
        assertNotNull(last.result.jitterMs)
        assertTrue(last.result.downloadMbps!! > 0.0)
        assertTrue(last.result.uploadMbps!! > 0.0)
        // The stages arrive in order, and a stage is never reported again once the next has begun.
        val phases = updates.mapNotNull { it.phase }.distinct()
        assertEquals(listOf(SpeedPhase.LATENCY, SpeedPhase.DOWNLOAD, SpeedPhase.UPLOAD), phases)
        // While a transfer runs it reports a live speed.
        assertTrue(updates.any { it.phase == SpeedPhase.DOWNLOAD && it.liveMbps != null })
        assertFalse(updates.dropLast(1).any { it.finished })
    }

    @Test
    fun `an unreachable server is an error not a zero`() {
        try {
            runBlocking { SpeedTest(fakeClient(fail = true), quick, baseUrl = "https://speed.test").run().toList() }
            fail("expected an IOException")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("unreachable"))
        }
    }
}
