package tv.own.owntv.features.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayedResolutionRulesTest {

    @Test
    fun `the newest reading wins unless a capped preview reads lower`() {
        assertEquals("1080p", PlayedResolutionRules.keep(null, "1080p", capped = false))
        // The provider really did drop the channel: full screen says so.
        assertEquals("720p", PlayedResolutionRules.keep("4K", "720p", capped = false))
        // A preview held to 720p says nothing about the channel.
        assertEquals("4K", PlayedResolutionRules.keep("4K", "720p", capped = true))
        assertEquals("1080p", PlayedResolutionRules.keep("720p", "1080p", capped = true))
    }

    @Test
    fun `a row that already says its resolution gets no second tag`() {
        assertEquals("1080p", PlayedResolutionRules.toShow("1080p", "Harbour News", emptyList()))
        assertNull(PlayedResolutionRules.toShow("1080p", "Harbour News [720p]", emptyList()))
        assertNull(PlayedResolutionRules.toShow("4K", "Harbour News (4K)", emptyList()))
        assertNull(PlayedResolutionRules.toShow("4K", "Harbour News", listOf("4K")))
        assertNull(PlayedResolutionRules.toShow(null, "Harbour News", emptyList()))
    }
}
