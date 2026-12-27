package tv.own.owntv.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tv.own.owntv.core.recording.SkipSegment

class SkipPromptTest {
    private val ad = SkipSegment(SkipSegment.Kind.AD, 60_000, 180_000)

    @Test
    fun `offered inside the segment only`() {
        assertEquals(ad, skipAt(listOf(ad), 60_000, emptySet()))
        assertNull(skipAt(listOf(ad), 59_999, emptySet()))
        assertNull(skipAt(listOf(ad), 180_000, emptySet()))
    }

    @Test
    fun `not once turned down, nor with only seconds left`() {
        assertNull(skipAt(listOf(ad), 90_000, setOf(ad)))
        assertNull(skipAt(listOf(ad), 176_000, emptySet()))
    }
}
