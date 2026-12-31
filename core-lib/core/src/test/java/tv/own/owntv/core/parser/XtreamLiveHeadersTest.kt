package tv.own.owntv.core.parser

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import tv.own.owntv.core.database.entity.SourceEntity
import tv.own.owntv.core.model.SourceType
import tv.own.owntv.core.network.HttpClient

/** DPTV Server's `http_headers` field on a live stream reaches the stored per-channel headers. */
class XtreamLiveHeadersTest {

    @Test
    fun `headers are read per channel and absent ones stay null`() {
        val json = """[
            {"stream_id":1,"name":"10","http_headers":{"User-Agent":"otg/1.5.1 (AppleTv)"}},
            {"stream_id":2,"name":"Seven"},
            {"stream_id":3,"name":"Nine","http_headers":null}
        ]"""
        val okHttp = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(json.toResponseBody()).build()
        }.build()
        val source = SourceEntity(
            profileId = 1, name = "s", type = SourceType.XTREAM, url = "http://server.test",
            username = "u", password = "p",
        )
        val read = mutableListOf<String?>()

        runBlocking {
            XtreamClient(HttpClient(okHttp)).streamLive(
                source,
                transform = { _, _, _, _, _, _, _, _, _, httpHeaders -> httpHeaders ?: "none" },
                onItem = { read += it },
            )
        }

        assertEquals(listOf("User-Agent: otg/1.5.1 (AppleTv)", "none", "none"), read)
    }
}
