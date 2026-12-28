package tv.own.owntv.gui

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream

/**
 * Serves the playlist and guide on loopback. With [dir] set it serves `playlist.m3u` and `guide.xml`
 * or `guide.xml.gz` from there (tools/gui-test/fetch_fixtures.py); otherwise a generated set, so the
 * flows run offline. Stream addresses are pointed at this server, which never answers them: a
 * channel stays in "loading", and no flow depends on a third party's video.
 */
class GuiFixtures(private val dir: String) : AutoCloseable {

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val pool = Executors.newCachedThreadPool { r -> Thread(r).apply { isDaemon = true } }
    private val base get() = "http://127.0.0.1:${server.address.port}"

    val name = if (dir.isBlank()) "Demo TV" else "Pluto US"
    val playlistUrl get() = "$base/playlist.m3u"
    val guideUrl get() = "$base/guide.xml"

    init {
        server.executor = pool
        serve("/playlist.m3u") { playlist().toByteArray() }
        serve("/guide.xml") { guide().toByteArray() }
        server.createContext("/stream/") { Thread.sleep(Long.MAX_VALUE) }
        server.start()
    }

    private fun serve(path: String, body: () -> ByteArray) {
        server.createContext(path) { exchange ->
            val bytes = body()
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
    }

    private fun playlist(): String {
        if (dir.isNotBlank()) {
            var n = 0
            return File(dir, "playlist.m3u").readLines().joinToString("\n") { line ->
                when {
                    // The guide is added by the harness, so the playlist's own link is dropped.
                    line.startsWith("#EXTM3U") -> "#EXTM3U"
                    line.startsWith("http") -> "$base/stream/${n++}.m3u8"
                    else -> line
                }
            }
        }
        return buildString {
            appendLine("#EXTM3U")
            DEMO.forEachIndexed { i, (group, channel) ->
                appendLine("#EXTINF:-1 tvg-id=\"demo$i\" group-title=\"$group\",$channel")
                appendLine("$base/stream/$i.m3u8")
            }
        }
    }

    private fun guide(): String {
        if (dir.isNotBlank()) {
            val plain = File(dir, "guide.xml")
            if (plain.isFile) return plain.readText()
            return GZIPInputStream(File(dir, "guide.xml.gz").inputStream()).bufferedReader().readText()
        }
        val format = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z")
        val from = ZonedDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.HOURS).minusHours(6)
        return buildString {
            appendLine("<?xml version=\"1.0\" encoding=\"UTF-8\"?><tv>")
            // Every seventh channel has no guide, as real playlists do.
            val guided = DEMO.indices.filter { it % 7 != 6 }
            guided.forEach { appendLine("<channel id=\"demo$it\"><display-name>${DEMO[it].second.xml()}</display-name></channel>") }
            guided.forEach { i ->
                var start = from.plusMinutes((i % 4) * 15L)
                var n = 0
                while (start.isBefore(from.plusHours(48))) {
                    val (title, minutes) = SHOWS[(i + n++) % SHOWS.size]
                    val stop = start.plusMinutes(minutes)
                    append("<programme start=\"${start.format(format)}\" stop=\"${stop.format(format)}\" channel=\"demo$i\">")
                    append("<title>${title.xml()}</title><desc>${DESCRIPTION.xml()}</desc></programme>\n")
                    start = stop
                }
            }
            appendLine("</tv>")
        }
    }

    private fun String.xml() = replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    override fun close() {
        server.stop(0)
        pool.shutdownNow()
    }

    private companion object {
        const val DESCRIPTION = "A long description so the info block has something to wrap: the crew " +
            "returns to the coast, an old rivalry comes back, and nobody is where they said they would be."

        val SHOWS = listOf(
            "Morning News" to 30L,
            "The Extraordinarily Long Programme Title That Cannot Possibly Fit In One Cell" to 60L,
            "Football Live" to 120L,
            "Cooking with Fire & Ice" to 30L,
            "Quiz" to 15L,
            "Feature Film: The Last Harbour" to 105L,
        )

        val DEMO: List<Pair<String, String>> =
            listOf("News", "Sports", "Movies", "Kids", "Entertainment", "Music & Concerts and Live Events")
                .flatMap { group -> (1..9).map { group to "$group Channel $it" } } +
                listOf(
                    "Sports" to "Sky Sports Main Event UHD",
                    "Sports" to "UK: TNT Sports 1 FHD",
                    "News" to "A Very Long Channel Name International News And Current Affairs HD",
                )
    }
}
