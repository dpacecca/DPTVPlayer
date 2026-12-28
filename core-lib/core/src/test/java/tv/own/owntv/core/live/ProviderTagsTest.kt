package tv.own.owntv.core.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProviderTagsTest {

    @Test
    fun prefixAndSuperscriptTagAreSplitOff() =
        assertEquals(ProviderName("Sky Cinema Premieren", listOf("HD"), "DE"), ProviderTags.parse("DE| Sky Cinema Premieren ᴴᴰ"))

    @Test
    fun theResolutionTagDptvServerAppendsStaysInTheName() {
        for (label in listOf("2160p", "1440p", "1080p", "720p", "576p", "480p", "360p", "240p", "SD")) {
            assertEquals(ProviderName("CNN [$label]", emptyList(), null), ProviderTags.parse("CNN [$label]"))
            assertEquals(ProviderName("Sky Sports 1 [$label]", emptyList(), "UK"), ProviderTags.parse("UK| Sky Sports 1 [$label]"))
        }
    }

    @Test
    fun aJoinerBeforeDptvServersOwnTagStillGoesWithTheTagsItStoodOn() {
        // The real-world case: a provider name ending in two superscript tags joined by "&", with
        // DPTV-Server's own resolution tag appended afterward - the "&" must not get stranded
        // between the (now-removed) provider tags and the (untouched) DPTV-Server tag.
        val parsed = ProviderTags.parse("VIP: SKY SPORTS MAIN EVENT ⁴ᵏ & ³⁸⁴⁰ᴾ [2160p]")
        assertEquals("VIP: SKY SPORTS MAIN EVENT [2160p]", parsed.name)
        assertNull(parsed.country)
    }

    @Test
    fun spaceBeforeTheBarIsAllowed() = assertEquals("DE", ProviderTags.parse("DE | Prime ᴿᴬᵂ").country)

    @Test
    fun eachRunIsOneTag() =
        assertEquals(listOf("HD", "DOLBY"), ProviderTags.parse("WOW Entertainment ᴴᴰ ᴰᴼᴸᴮʸ").tags)

    @Test
    fun lowerCaseModifierLettersFoldToCapitals() = assertEquals(listOf("RAW"), ProviderTags.parse("Joyn ʳᵃʷ").tags)

    @Test
    fun superscriptDigitsMakeA4kTag() = assertEquals(listOf("4K"), ProviderTags.parse("General ⁴ᴷ").tags)

    @Test
    fun repeatedTagIsKeptOnce() = assertEquals(listOf("HD"), ProviderTags.parse("Sky ᴴᴰ Cinema ᴴᴰ").tags)

    @Test
    fun plainNameIsUntouched() = assertEquals(ProviderName("Sky Cinema", emptyList(), null), ProviderTags.parse("Sky Cinema"))

    @Test
    fun barInsideTheNameIsNotAPrefix() = assertNull(ProviderTags.parse("Sky | Cinema").country)

    @Test
    fun tagOnlyNameKeepsTheProviderSpelling() = assertEquals("DE| ᴴᴰ", ProviderTags.parse("DE| ᴴᴰ").name)

    @Test
    fun groupLabelKeepsTheCountryUnlessTheHeadingShowsIt() {
        val uk = ProviderTags.parse("UK| Sky Max ᴴᴰ")
        assertEquals("UK| Sky Max", ProviderTags.groupLabel(uk, headingCountry = null))
        assertEquals("Sky Max", ProviderTags.groupLabel(uk, headingCountry = "UK"))
        assertEquals("UK| Sky Max", ProviderTags.groupLabel(uk, headingCountry = "DE"))
        assertEquals("Sky Max", ProviderTags.groupLabel(ProviderTags.parse("Sky Max"), headingCountry = null))
    }

    @Test
    fun sharedCountryWhenAllAgree() = assertEquals(
        "DE",
        ProviderTags.sharedCountry(listOf(ProviderTags.parse("DE| A"), ProviderTags.parse("DE| B"))),
    )

    @Test
    fun noSharedCountryWhenOneDiffers() = assertNull(
        ProviderTags.sharedCountry(listOf(ProviderTags.parse("DE| A"), ProviderTags.parse("UK| B"))),
    )

    @Test
    fun noSharedCountryWhenOneHasNone() = assertNull(
        ProviderTags.sharedCountry(listOf(ProviderTags.parse("DE| A"), ProviderTags.parse("B"))),
    )

    @Test
    fun colonPrefixIsACountryOnlyForARealCode() {
        assertEquals("UK", ProviderTags.parse("UK: PREMIER LEAGUE+ 1").country)
        assertEquals("PREMIER LEAGUE+ 1", ProviderTags.parse("UK: PREMIER LEAGUE+ 1").name)
        assertEquals("IT", ProviderTags.parse("IT: DAZN 1").country)
        // Labels a provider ends with a colon are not countries.
        assertNull(ProviderTags.parse("TV: DAZN LALIGA 2").country)
        assertNull(ProviderTags.parse("VIP: KOMBAT SPORT").country)
        assertNull(ProviderTags.parse("PRIME: 3SAT").country)
        assertEquals("TV: DAZN LALIGA 2", ProviderTags.parse("TV: DAZN LALIGA 2").name)
    }

    @Test
    fun aJoinerLeftBetweenTagsGoesWithThem() {
        val parsed = ProviderTags.parse("UK: SKY SPORTS MAIN EVENT ⁴ᵏ & ³⁸⁴⁰ᴾ")
        assertEquals("SKY SPORTS MAIN EVENT", parsed.name)
        assertEquals("UK", parsed.country)
        assertEquals("BBC One", ProviderTags.parse("ᴴᴰ / BBC One").name)
        assertEquals("Sky Max", ProviderTags.parse("DE| Sky Max ᴴᴰ - ʳᵃʷ").name)
    }

    @Test
    fun aJoinerThatIsPartOfTheNameStays() {
        assertEquals("Sky Sports+", ProviderTags.parse("Sky Sports+ ᴴᴰ").name)
        assertEquals("Sky Sports Racing & More", ProviderTags.parse("Sky Sports Racing & More").name)
        assertEquals("E4 +1", ProviderTags.parse("E4 +1 ᴴᴰ").name)
    }

    @Test
    fun plainTextQualityAtTheEndIsATag() {
        assertEquals(ProviderName("Sky Sports 1", listOf("HD"), "UK"), ProviderTags.parse("UK: Sky Sports 1 HD"))
        assertEquals(listOf("4K"), ProviderTags.parse("BBC One [4K]").tags)
        assertEquals("BBC One", ProviderTags.parse("BBC One (UHD)").name)
        assertEquals("Sky Sports Main Event", ProviderTags.parse("Sky Sports Main Event 4K & FHD").name)
        assertEquals("SKY SPORTS F1", ProviderTags.parse("UK: SKY SPORTS F1 ᴿᴬᵂ HD").name)
    }

    @Test
    fun bareRawAtTheEndIsATagLikeItsSuperscriptForm() {
        // The while loop peels trailing quality words from the right, so the rightmost one (RAW)
        // is collected first.
        assertEquals(ProviderName("Sky Sports Main Event", listOf("RAW", "HD"), null),
            ProviderTags.parse("Sky Sports Main Event HD & RAW"))
        assertEquals(listOf("RAW"), ProviderTags.parse("General (RAW)").tags)
    }

    @Test
    fun theResolutionTagDptvServerAppendsStillStaysNextToARawTag() {
        // RAW joining the trailing-quality list must not start eating DPTV-Server's own bracket tag.
        assertEquals(ProviderName("CNN [1080p]", emptyList(), null), ProviderTags.parse("CNN [1080p]"))
        assertEquals(ProviderName("CNN [SD]", emptyList(), null), ProviderTags.parse("CNN [SD]"))
    }

    @Test
    fun qualityWordsInsideOrAloneStay() {
        assertEquals("HD Plus Info", ProviderTags.parse("HD Plus Info").name)
        assertEquals("SKYHD", ProviderTags.parse("SKYHD").name)
        assertEquals("HD", ProviderTags.parse("HD").name)
    }
}
