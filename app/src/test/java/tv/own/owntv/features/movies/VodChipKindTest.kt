package tv.own.owntv.features.movies

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tv.own.owntv.core.live.LiveKey

/** Which Movies / Series chip a selected key belongs to, and the keys of the Streaming Platform chip. */
class VodChipKindTest {

    @Test
    fun `a provider's category and All movies are the All chip`() {
        assertEquals(VodChipKind.ALL, chipKindOf(LiveKey.All, null))
        assertEquals(VodChipKind.ALL, chipKindOf(LiveKey.Folder(12), null))
        assertEquals(VodChipKind.ALL, chipKindOf(LiveKey.Custom("my-own-list"), null))
    }

    @Test
    fun `Discover and the two DPTVServer lists behind it are the Discover chip`() {
        assertEquals(VodChipKind.DISCOVER, chipKindOf(DiscoverKey, null))
        assertEquals(VodChipKind.DISCOVER, chipKindOf(smartKey("1:trending"), "trending"))
        assertEquals(VodChipKind.DISCOVER, chipKindOf(smartKey("1:new"), "new"))
    }

    @Test
    fun `the genre and decade groups and one genre or decade are their own chips`() {
        assertEquals(VodChipKind.GENRE, chipKindOf(smartKey(GenreGroup), null))
        assertEquals(VodChipKind.GENRE, chipKindOf(smartKey("1:genre:thriller"), "genre"))
        assertEquals(VodChipKind.DECADE, chipKindOf(smartKey(DecadeGroup), null))
        assertEquals(VodChipKind.DECADE, chipKindOf(smartKey("1:decade:2020"), "decade"))
    }

    @Test
    fun `a service is the Streaming Platform chip, and its key round-trips`() {
        assertEquals(VodChipKind.PLATFORM, chipKindOf(platformKey(8), PlatformKind))
        assertEquals(VodChipKind.PLATFORM, chipKindOf(platformKey(337), null))
        assertEquals(VodChipKind.PLATFORM, chipKindOf(smartKey(PlatformGroup), null))
        assertEquals(8, platformKey(8).platformId())
        assertEquals(337, platformKey(337).platformId())
    }

    @Test
    fun `only a service's key has a service id`() {
        assertNull(DiscoverKey.platformId())
        assertNull(LiveKey.All.platformId())
        assertNull(smartKey("platform:not-a-number").platformId())
        assertNull(smartKey(GenreGroup).platformId())
        assertNull(smartKey(PlatformGroup).platformId())
    }
}
