package tv.own.owntv.core.customize

import org.junit.Assert.assertEquals
import org.junit.Test

/** The name rules behind a playlist's "Clean channel names". Names are neutral made-up examples. */
class ChannelNameCleanupTest {

    private val builtIn = ChannelNameCleanup.of(null)

    private fun clean(raw: String) = builtIn.clean(raw)

    @Test
    fun `country prefixes in every tagged form are removed`() {
        assertEquals("News One", clean("UK: News One"))
        assertEquals("News One", clean("UK| News One"))
        assertEquals("News One", clean("|UK| News One"))
        assertEquals("News One", clean("[US] News One"))
        assertEquals("News One", clean("(US) News One"))
        assertEquals("News One", clean("DE | News One"))
        assertEquals("News One", clean("FR:News One"))
    }

    @Test
    fun `event marks before a bar are not countries and stay`() {
        for (mark in listOf("NEXT", "Next", "Live", "LIVE", "End", "ENDED", "NFL", "UEFA")) {
            assertEquals("$mark | Reds vs. Blues", clean("$mark | Reds vs. Blues"))
        }
        assertEquals("Reds vs. Blues", clean("GB| Reds vs. Blues"))
    }

    @Test
    fun `sport, adult and country-language labels ending in a colon are removed`() {
        assertEquals("Club TV", clean("NBA: Club TV"))
        assertEquals("Harbour United", clean("L1: Harbour United"))
        assertEquals("Sports One [720p]", clean("CA EN: Sports One [720p]"))
        assertEquals("Late Night", clean("ADULT: Late Night"))
        assertEquals("F1-TV", clean("F1: F1-TV"))
    }

    @Test
    fun `channel label prefixes are removed`() {
        assertEquals("News One", clean("VIP: News One"))
        assertEquals("Kids", clean("TV: Kids"))
        assertEquals("Tonight", clean("NEWS: Tonight"))
        assertEquals("News One", clean("PRIME: News One"))
        assertEquals("News One", clean("NOW: News One"))
        assertEquals("Channel", clean("SPORTS: Channel"))
    }

    @Test
    fun `label words are only a prefix when they end in a colon`() {
        assertEquals("PRIME News One", clean("PRIME News One"))
        assertEquals("News One", clean("News One"))
        assertEquals("BBC News", clean("BBC News"))
        assertEquals("Sky Sports News", clean("Sky Sports News"))
        assertEquals("Nature TV", clean("Nature TV"))
        assertEquals("Kids Zone", clean("Kids Zone"))
        assertEquals("Sports Arena", clean("Sports: Sports Arena"))
        // Only at the start: a label mid-name is the name.
        assertEquals("Box VIP: Two", clean("Box VIP: Two"))
    }

    @Test
    fun `unknown plain labels stay as-is`() {
        assertEquals("CUSTOM: News One", clean("CUSTOM: News One"))
        assertEquals("US - News One", clean("US - News One"))
    }

    @Test
    fun `a dash inside a word is not a prefix`() {
        assertEquals("AB-TV Music", clean("AB-TV Music"))
        assertEquals("News One", clean("News One"))
    }

    @Test
    fun `bare quality tags are removed from the end, but bracketed tags are preserved`() {
        assertEquals("News One", clean("News One HD"))
        assertEquals("Planet Wild [4K]", clean("Planet Wild [4K]"))
        assertEquals("Planet Wild (UHD)", clean("Planet Wild (UHD)"))
        assertEquals("Sports Arena", clean("Sports Arena FHD HEVC"))
        assertEquals("Sports Arena", clean("Sports Arena - HD"))
        assertEquals("Movies Plus", clean("Movies Plus 1080p"))
        assertEquals("Channel 60", clean("Channel 60 FPS"))
        assertEquals("Stream [1080p]", clean("Stream [1080p]"))
    }

    @Test
    fun `FPS is removed from the end of a name, alone or with other quality tags`() {
        assertEquals("Sports Arena", clean("Sports Arena FPS"))
        assertEquals("Sky Sports 1", clean("Sky Sports 1 FPS"))
        assertEquals("Match Day", clean("Match Day - FPS"))
        assertEquals("CNN", clean("CNN HD FPS"))
        assertEquals("CNN", clean("CNN FPS HD"))
        assertEquals("channel 60", clean("channel 60 fps"))
        assertEquals("Match Day", clean("UK| Match Day 4K FPS"))
        // Not at the start, not inside a word or a number, not bracketed, not the whole name.
        assertEquals("FPS Zone", clean("FPS Zone"))
        assertEquals("Show 50FPS", clean("Show 50FPS"))
        assertEquals("Show [FPS]", clean("Show [FPS]"))
        assertEquals("FPS", clean("FPS"))
    }

    @Test
    fun `a label prefix and a trailing FPS come off together`() {
        assertEquals("TNT SPORTS 1", clean("VIP: TNT SPORTS 1 FPS"))
        assertEquals("TNT SPORTS 4", clean("VIP: TNT SPORTS 4 FPS"))
        assertEquals("SKY SPORTS PREMIER LEAGUE", clean("SKY SPORTS PREMIER LEAGUE"))
    }

    @Test
    fun `stacked label prefixes all come off`() {
        assertEquals("Show", clean("PRIME: NOW: VIP: Show"))
        assertEquals("Match Day", clean("NOW: Match Day FPS"))
    }

    @Test
    fun `the resolution tag DPTVServer appends is kept for every label it writes`() {
        for (label in listOf("2160p", "1440p", "1080p", "720p", "576p", "480p", "360p", "240p", "SD")) {
            assertEquals("CNN [$label]", clean("CNN [$label]"))
            assertEquals("News One [$label]", clean("UK| News One [$label]"))
            assertEquals("TNT SPORTS 1 [$label]", clean("VIP: TNT SPORTS 1 [$label]"))
        }
    }

    @Test
    fun `bare quality tags before the appended resolution tag are removed, the tag stays`() {
        assertEquals("TNT SPORTS 1 [1080p]", clean("VIP: TNT SPORTS 1 FPS [1080p]"))
        assertEquals("CNN [720p]", clean("CNN HD [720p]"))
        assertEquals("CNN [2160p]", clean("CNN HD FPS [2160p]"))
        assertEquals("Channel 60 [1080p]", clean("Channel 60 FPS [1080p]"))
        // Bracketed or in-word tags before it are still the name's own.
        assertEquals("Show [HD] [1080p]", clean("Show [HD] [1080p]"))
        assertEquals("NEWSHD [1080p]", clean("NEWSHD [1080p]"))
        assertEquals("4K Nature [1080p]", clean("4K Nature [1080p]"))
    }

    @Test
    fun `4K in the middle or at the start of a name is kept`() {
        assertEquals("4K Nature Channel", clean("4K Nature Channel"))
        assertEquals("Nature 4K Channel", clean("Nature 4K Channel"))
        assertEquals("Nature 4K Channel", clean("Nature 4K Channel HD"))
    }

    @Test
    fun `quality letters that are part of a word or bare numbers are kept`() {
        assertEquals("NEWSHD", clean("NEWSHD"))
        assertEquals("Channel 720", clean("Channel 720"))
        assertEquals("Radio SDX", clean("Radio SDX"))
    }

    @Test
    fun `prefix and quality together`() {
        assertEquals("News One", clean("UK| News One HD"))
        assertEquals("news one", clean("uk| news one hd"))
    }

    @Test
    fun `a name that is only a prefix or only a tag keeps the provider's spelling`() {
        assertEquals("UK:", clean("UK:"))
        assertEquals("DE| ", clean("DE| "))
        assertEquals("HD", clean("HD"))
        assertEquals("UK | HD", clean("UK | HD"))
    }

    @Test
    fun `non-Latin names are cleaned around, never inside`() {
        assertEquals("Первый канал", clean("Первый канал HD"))
        assertEquals("Первый канал", clean("Первый канал"))
        assertEquals("قناة الأخبار", clean("AR: قناة الأخبار"))
        assertEquals("中央电视台", clean("中央电视台 4K"))
        assertEquals("ΕΡΤ 1", clean("ΕΡΤ 1"))
        // A prefix in another script is not one of the tagged Latin forms, so it stays.
        assertEquals("ТВ: Новости", clean("ТВ: Новости"))
    }

    @Test
    fun `a name's own punctuation at the end is not trimmed`() {
        assertEquals("Fun Channel!", clean("Fun Channel!"))
        assertEquals("Channel 5.", clean("Channel 5."))
    }

    @Test
    fun `custom words are removed from either end as whole words`() {
        val custom = ChannelNameCleanup.of("VIP; Backup ;[X]")
        assertEquals("News One", custom.clean("VIP News One"))
        assertEquals("News One", custom.clean("VIP | News One"))
        assertEquals("News One", custom.clean("News One Backup"))
        assertEquals("News One", custom.clean("News One [X]"))
        assertEquals("News One", custom.clean("vip News One HD"))
        // Whole words only, and never the middle of a name.
        assertEquals("VIPER Movies", custom.clean("VIPER Movies"))
        assertEquals("News VIP One", custom.clean("News VIP One"))
    }

    @Test
    fun `blank custom text is the built-in rules`() {
        assertEquals("News One", ChannelNameCleanup.of("  ;  ").clean("UK: News One HD"))
        assertEquals("VIP News One", ChannelNameCleanup.of("").clean("VIP News One"))
    }
}

/** The same switch on film and series titles and on group names. Names are made-up examples. */
class LibraryNameCleanupTest {

    private val builtIn = ChannelNameCleanup.of(null)

    @Test
    fun `provider tags come off the start of a title and the rest stays`() {
        assertEquals("Campus Drivers (2026) (FR)", builtIn.cleanTitle("4K-AMZ - Campus Drivers (2026) (FR)"))
        assertEquals("Harbour Lights", builtIn.cleanTitle("EN| Harbour Lights"))
        assertEquals("Harbour Lights", builtIn.cleanTitle("|MULTI| 4K | Harbour Lights"))
        assertEquals("Harbour Lights (4K)", builtIn.cleanTitle("VIP: Harbour Lights (4K)"))
        assertEquals("Harbour Lights", builtIn.cleanTitle("4K-OSN+ - Harbour Lights"))
        assertEquals("Harbour Lights", builtIn.cleanTitle("D+ - VIP: Harbour Lights"))
        for (tag in listOf("TOP", "EN-TOP", "UNV", "NF-DO", "4K-A+", "DSC+", "NICK", "4K-MRVL", "SHWT", "XXX", "XXX-GAY")) {
            assertEquals("Harbour Lights (2026)", builtIn.cleanTitle("$tag - Harbour Lights (2026)"))
        }
        assertEquals("Harbour Lights (2026)", builtIn.cleanTitle("NF - Harbour Lights (2026) HEVC"))
    }

    @Test
    fun `a title's own words are not taken for a tag`() {
        for (title in listOf("IT: Chapter Two", "F1 - The Movie", "ALIEN - Romulus", "MAD MAX - Fury Road", "1917 - Behind the Lines", "LOL - Last Laugh", "Top Gun - Return", "Him | Her", "Now: Then", "Mission: Impossible", "NF -", "EN|")) {
            assertEquals(title, builtIn.cleanTitle(title))
        }
    }

    @Test
    fun `the user's words come off titles too`() {
        assertEquals("Harbour Lights", ChannelNameCleanup.of("ZZTV").cleanTitle("ZZTV - Harbour Lights"))
    }

    @Test
    fun `group names lose only VIP-style tags`() {
        assertEquals("Sport", builtIn.cleanGroup("VIP: Sport"))
        assertEquals("Movies", builtIn.cleanGroup("PRIME: NOW: Movies"))
        assertEquals("UK| Sky Max", builtIn.cleanGroup("UK| Sky Max"))
        assertEquals("SPORTS: Football", builtIn.cleanGroup("SPORTS: Football"))
        assertEquals("4K | Films", builtIn.cleanGroup("4K | Films"))
        assertEquals("Sport", ChannelNameCleanup.of("ZZTV").cleanGroup("ZZTV Sport"))
    }
}
