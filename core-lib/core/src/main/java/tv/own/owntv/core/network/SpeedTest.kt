package tv.own.owntv.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/** The stages of a speed test, in the order they run. */
enum class SpeedPhase { LATENCY, DOWNLOAD, UPLOAD }

/** What has been measured so far; a stage not reached yet is null. */
data class SpeedTestResult(
    val pingMs: Int? = null,
    val jitterMs: Int? = null,
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null,
)

/**
 * One progress report: the stage running ([phase]), the results so far, and while a transfer stage runs the
 * speed right now ([liveMbps]). [finished] is true on the last report.
 */
data class SpeedTestUpdate(
    val phase: SpeedPhase?,
    val result: SpeedTestResult,
    val liveMbps: Double? = null,
    val finished: Boolean = false,
)

/** How long and how wide each stage runs. The defaults suit a home connection; tests shorten them. */
data class SpeedTestPlan(
    val pings: Int = 8,
    val downloadMs: Long = 8_000,
    val downloadStreams: Int = 4,
    val uploadMs: Long = 6_000,
    val uploadStreams: Int = 3,
    /** The start of a transfer is slow (TCP ramp-up); it is shown live but left out of the result. */
    val warmupMs: Long = 1_000,
    val reportEveryMs: Long = 250,
)

/** The arithmetic of a speed test, apart from the network so it can be checked on its own. */
object SpeedMath {
    /** [bytes] moved in [nanos] as megabits per second (decimal, as ISPs and speed tests quote it). */
    fun mbps(bytes: Long, nanos: Long): Double =
        if (nanos <= 0L || bytes <= 0L) 0.0 else bytes * 8.0 / (nanos / 1e9) / 1e6

    /** The middle sample, which a single slow reply cannot move the way an average is moved. */
    fun median(samples: List<Double>): Double? {
        if (samples.isEmpty()) return null
        val s = samples.sorted()
        val mid = s.size / 2
        return if (s.size % 2 == 1) s[mid] else (s[mid - 1] + s[mid]) / 2.0
    }

    /** How much the delay varies from one reply to the next: the mean gap between successive samples. */
    fun jitter(samples: List<Double>): Double? {
        if (samples.size < 2) return null
        return samples.zipWithNext { a, b -> kotlin.math.abs(b - a) }.average()
    }
}

/**
 * A speed test of the connection this app uses: latency, download and upload against Cloudflare's public
 * speed-test servers. It runs on the app's own HTTP client, so a proxy or custom DNS set in Settings applies
 * to it exactly as it does to playlists and streams, and the result is the speed the app itself gets.
 */
class SpeedTest(
    private val client: OkHttpClient,
    private val plan: SpeedTestPlan = SpeedTestPlan(),
    private val baseUrl: String = BASE_URL,
    private val nanoTime: () -> Long = System::nanoTime,
) {
    /** Runs the whole test, reporting as it goes. Throws [IOException] when the servers cannot be reached; cancel the collector to stop. */
    fun run(): Flow<SpeedTestUpdate> = channelFlow {
        val http = client.newBuilder()
            .callTimeout(0, TimeUnit.MILLISECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
        var result = SpeedTestResult()
        send(SpeedTestUpdate(SpeedPhase.LATENCY, result))

        val pings = measurePings(http)
        if (pings.isEmpty()) throw IOException("speed test server unreachable")
        result = result.copy(
            pingMs = SpeedMath.median(pings)?.let { Math.round(it).toInt() },
            jitterMs = SpeedMath.jitter(pings)?.let { Math.round(it).toInt() },
        )
        send(SpeedTestUpdate(SpeedPhase.LATENCY, result))

        val down = transfer(SpeedPhase.DOWNLOAD, plan.downloadStreams, plan.downloadMs, result) { bytes -> download(http, bytes) }
        result = result.copy(downloadMbps = down)
        send(SpeedTestUpdate(SpeedPhase.DOWNLOAD, result))

        val up = transfer(SpeedPhase.UPLOAD, plan.uploadStreams, plan.uploadMs, result) { bytes -> upload(http, bytes) }
        result = result.copy(uploadMbps = up)
        send(SpeedTestUpdate(null, result, finished = true))
    }.flowOn(Dispatchers.IO)

    /** Round-trip times (ms) of small requests on a kept-open connection; the first, which pays for the handshake, is not counted. */
    private suspend fun measurePings(http: OkHttpClient): List<Double> {
        val times = ArrayList<Double>()
        repeat(plan.pings + 1) { i ->
            currentCoroutineContext().ensureActive()
            val request = Request.Builder().url("$baseUrl/__down?bytes=0").header("Cache-Control", "no-cache").build()
            val start = nanoTime()
            val ok = runCatching { http.newCall(request).execute().use { it.isSuccessful } }.getOrDefault(false)
            val ms = (nanoTime() - start) / 1e6
            if (ok && i > 0) times += ms
        }
        return times
    }

    /**
     * Runs [streams] workers at once for [durationMs], counting the bytes they move, and returns the speed
     * after the warm-up. Reports the live speed as it goes.
     */
    private suspend fun ProducerScope<SpeedTestUpdate>.transfer(
        phase: SpeedPhase,
        streams: Int,
        durationMs: Long,
        so: SpeedTestResult,
        worker: suspend (AtomicLong) -> Unit,
    ): Double {
        val bytes = AtomicLong()
        val failures = AtomicInteger()
        val start = nanoTime()
        var baseBytes = -1L
        var baseTime = 0L
        coroutineScope {
            val jobs = List(streams) {
                launch {
                    try { worker(bytes) } catch (e: IOException) { if (isActive) failures.incrementAndGet() }
                }
            }
            while (true) {
                delay(plan.reportEveryMs)
                val now = nanoTime()
                val elapsedMs = (now - start) / 1_000_000
                if (baseBytes < 0 && elapsedMs >= plan.warmupMs) { baseBytes = bytes.get(); baseTime = now }
                val live = if (baseBytes >= 0) SpeedMath.mbps(bytes.get() - baseBytes, now - baseTime) else SpeedMath.mbps(bytes.get(), now - start)
                send(SpeedTestUpdate(phase, so, live))
                if (elapsedMs >= durationMs || jobs.all { !it.isActive }) break
            }
            jobs.forEach { it.cancel() }
        }
        val end = nanoTime()
        if (bytes.get() == 0L) throw IOException("no data moved (${failures.get()} failed)")
        return if (baseBytes >= 0) SpeedMath.mbps(bytes.get() - baseBytes, end - baseTime) else SpeedMath.mbps(bytes.get(), end - start)
    }

    private suspend fun download(http: OkHttpClient, bytes: AtomicLong) {
        val buffer = ByteArray(64 * 1024)
        while (currentCoroutineContext().isActive) {
            val call = http.newCall(Request.Builder().url("$baseUrl/__down?bytes=$DOWNLOAD_CHUNK").header("Cache-Control", "no-cache").build())
            withCancelOf(call) {
                call.execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                    val source = response.body.source()
                    // A cancelled call stops the loop at once, whether or not its socket reports it.
                    while (!call.isCanceled()) {
                        val n = source.read(buffer)
                        if (n < 0) break
                        bytes.addAndGet(n.toLong())
                    }
                }
            }
        }
    }

    private suspend fun upload(http: OkHttpClient, bytes: AtomicLong) {
        while (currentCoroutineContext().isActive) {
            val call = http.newCall(Request.Builder().url("$baseUrl/__up").post(CountingBody(UPLOAD_CHUNK, bytes)).build())
            withCancelOf(call) { call.execute().use { response -> if (!response.isSuccessful) throw IOException("HTTP ${response.code}") } }
        }
    }

    /**
     * Runs [block] (a blocking call on [call]) and cancels the call as soon as the coroutine is cancelled,
     * which a blocking read would not notice by itself: a watcher beside it waits for the cancellation.
     */
    private suspend fun withCancelOf(call: Call, block: () -> Unit) = coroutineScope {
        val watcher = launch { try { awaitCancellation() } finally { call.cancel() } }
        try { block() } finally { watcher.cancel() }
    }

    /** A body of [size] zero bytes that adds what it hands to the socket to [counter] as it goes. */
    private class CountingBody(private val size: Long, private val counter: AtomicLong) : RequestBody() {
        override fun contentType() = "application/octet-stream".toMediaType()
        override fun contentLength() = size
        override fun writeTo(sink: BufferedSink) {
            val chunk = ByteArray(64 * 1024)
            var left = size
            while (left > 0) {
                val n = minOf(left, chunk.size.toLong()).toInt()
                sink.write(chunk, 0, n)
                counter.addAndGet(n.toLong())
                left -= n
            }
        }
    }

    companion object {
        const val BASE_URL = "https://speed.cloudflare.com"
        private const val DOWNLOAD_CHUNK = 25_000_000L
        private const val UPLOAD_CHUNK = 10_000_000L
    }
}
