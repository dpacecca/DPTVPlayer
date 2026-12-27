package tv.own.owntv.core.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkipSegmentsTest {
    @Test
    fun `reads the server's segments and drops what it can't use`() {
        val answer = RemoteRecordings.parseSkipSegments(
            """{"status":"done","segments":[{"type":"pregame","startMs":0,"endMs":936000},
               {"type":"ad","startMs":1000,"endMs":1000},{"type":"replay","startMs":1,"endMs":2}]}""",
        )
        assertEquals(listOf(SkipSegment(SkipSegment.Kind.PREGAME, 0, 936000)), answer.segments)
        assertEquals(false, answer.pending)
    }

    @Test
    fun `still looking`() {
        assertTrue(RemoteRecordings.parseSkipSegments("""{"status":"processing","segments":[]}""").pending)
    }
}
