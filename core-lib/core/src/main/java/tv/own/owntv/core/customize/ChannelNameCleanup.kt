package tv.own.owntv.core.customize

import tv.own.owntv.core.catalog.withProviderCatalogMetadata
import tv.own.owntv.core.database.entity.CategoryEntity
import tv.own.owntv.core.database.entity.ChannelEntity
import tv.own.owntv.core.database.entity.MovieEntity
import tv.own.owntv.core.database.entity.SeriesEntity
import tv.own.owntv.core.database.entity.SourceEntity
import tv.own.owntv.core.live.ProviderTags
import java.util.concurrent.ConcurrentHashMap

/**
 * The per-playlist "Clean channel names" option ([SourceEntity.cleanChannelNames]).
 *
 * Applied at sync time, so every screen, search and the sort order see the clean name without a
 * per-row lookup. The provider's own name is kept in [ChannelEntity.providerName] whenever the
 * cleanup changed it: guide matching reads that one ([ChannelEntity.matchName]), so a cleaner
 * name never makes the guide worse. Nothing keyed on a channel moves either: the M3U stable key is
 * built from the raw entry name before this runs, and Xtream/Stalker key on the provider's id.
 * Turning the option off re-syncs the raw names, and the changed name re-upserts the row.
 *
 * The rules are deliberately narrower than the one-shot bulk "Auto cleanup" in Customize, because
 * these run unattended on every channel at every refresh:
 *  - a country/provider prefix: the one Live TV already hides ([ProviderTags]: `DE|`, and `UK:`
 *    only after a real country code), plus the other tagged forms `|UK|`, `[UK]` and `(UK)`. Only real
 *    country codes (and "EN") count, so the "NEXT |", "Live |" and "End |" that providers put on
 *    event channels stay. Also removes a channel label prefix that
 *    ends in a colon (`VIP:`, `PRIME:`, `NOW:`, `TV:`, `NEWS:`, etc.), only at the start of a name
 *    and only with the colon: `BBC News` and `PRIME News One` are names, not labels;
 *  - bare quality tags at the END of a name (`CNN HD`, `CNN - FHD`), never in the middle
 *    (`4K Nature Channel` keeps its 4K), and never bare numbers (`Channel 720`);
 *    bracketed resolution tags like `CNN [1080p]` or `Nature (4K)` are preserved;
 *  - the user's own words, `;`-separated, removed from either end as whole words.
 * A name that would come out blank (a name that is only a prefix) stays as the provider wrote it.
 *
 * The same switch tidies the library, more carefully, because a film's title is the provider's words:
 *  - **film and series titles** ([cleanTitle]) lose provider tags at the start ("EN| ", "|MULTI| ",
 *    "4K-AMZ - ", "VIP: ") and the user's words; the year, language and quality in brackets stay, and a
 *    title like "IT: Chapter Two" or "F1 - The Movie" is left alone;
 *  - **group names** ([cleanGroup]) lose only "VIP:"-style tags and the user's words: a country prefix
 *    sorts the group list, and "SPORTS:" or "KIDS:" say what is in it.
 * A film's year, language, quality and matching key are read from the provider's name before it is cleaned.
 */
class ChannelNameCleanup private constructor(
    private val rules: List<RenameRules.Rule>,
    private val custom: List<RenameRules.Rule>,
) {

    /** The cleaned name, or [raw] untouched when no rule applies or the result would be blank. */
    fun clean(raw: String): String {
        // ProviderTags for the "UK:" form only: its bar form takes any short word, and "NFL |" is not a country.
        val unprefixed = if (COLON_COUNTRY.containsMatchIn(raw)) ProviderTags.withoutCountryPrefix(raw) else raw
        val cleaned = RenameRules.applyRaw(unprefixed, rules, OPTIONS).trim()
        return if (cleaned.isEmpty() || cleaned == raw.trim()) raw else cleaned
    }

    /** A film or series title without the provider's tags at the start; [raw] when nothing would change or be left. */
    fun cleanTitle(raw: String): String = peel(raw, listOf(TITLE_PIPE_TAG, TITLE_LABEL, TITLE_DASH_TAG, TITLE_CODEC_END))

    /** A group (category) name without "VIP:"-style tags; [raw] when nothing would change or be left. */
    fun cleanGroup(raw: String): String = peel(raw, listOf(GROUP_LABEL))

    /** The user's words and [patterns], again and again until nothing more comes off (stacked tags). */
    private fun peel(raw: String, patterns: List<Regex>): String {
        var name = raw
        do {
            val before = name
            name = RenameRules.applyRaw(name, custom, OPTIONS).trim()
            for (pattern in patterns) name = name.replaceFirst(pattern, "").trim()
        } while (name != before && name.isNotEmpty())
        return if (name.isEmpty() || name == raw.trim()) raw else name
    }

    /** [movie] with a clean title; its catalogue details come from the provider's name. */
    fun applyTo(movie: MovieEntity): MovieEntity {
        val cleaned = cleanTitle(movie.name)
        return if (cleaned == movie.name) movie else movie.withProviderCatalogMetadata().copy(name = cleaned)
    }

    /** [show] with a clean title; its catalogue details come from the provider's name. */
    fun applyTo(show: SeriesEntity): SeriesEntity {
        val cleaned = cleanTitle(show.name)
        return if (cleaned == show.name) show else show.withProviderCatalogMetadata().copy(name = cleaned)
    }

    /** [channel] with its display name cleaned and the provider's name kept for guide matching. */
    fun applyTo(channel: ChannelEntity): ChannelEntity {
        val cleaned = clean(channel.name)
        return if (cleaned == channel.name) channel else channel.copy(name = cleaned, providerName = channel.name)
    }

    companion object {
        /** Edge separators a removed tag leaves behind: "UK | CNN" must not become "| CNN". */
        private const val SEPARATORS = "[\\s|:\\-–—·]*"

        /** Channel label words that are removed when written as a prefix ending in a colon ("VIP:", "NOW:"). */
        private const val CHANNEL_LABEL_PREFIXES =
            "VIP|PRIME|NOW|TV|CABLE|SPORTS|NEWS|ENTERTAINMENT|MUSIC|KIDS|MOVIES|ADULT|NBA|NFL|NHL|F1|CHAMP|L1|L2|RK|RWS|DSTV|" +
                "(?:CA|US|UK)\\s+(?:EN|FR|ES)"

        /** What stands for a country at the front of a name: the ISO codes, the ones providers add, and "EN". */
        private val COUNTRY_CODES: String =
            (java.util.Locale.getISOCountries().toList() + listOf("UK", "EN", "USA", "CAN", "AUS", "GER", "FRA", "ITA", "ESP"))
                .joinToString("|")

        private val COLON_COUNTRY = Regex("""^[A-Z]{2}:""")

        /** "UK|", "|UK|", "[UK]" and "(UK)"; see the class KDoc. */
        private val COUNTRY_PREFIX_PATTERN =
            "^(?:\\|?(?:$COUNTRY_CODES)\\s*\\||\\[(?:$COUNTRY_CODES)]|\\((?:$COUNTRY_CODES)\\))$SEPARATORS"

        /**
         * A channel label prefix: one of the words above, at the very start, with its colon ("VIP: ",
         * "PRIME:"), repeated if several are stacked ("VIP: NOW: "). Both the `^` and the colon matter: rules run as a global replace, and the same
         * words are ordinary names elsewhere ("BBC News", "Nature TV", "NEWS One" without a colon).
         */
        private const val CHANNEL_LABEL_PATTERN = "^(?:(?:$CHANNEL_LABEL_PREFIXES)\\s*:$SEPARATORS)+"

        /** Resolution and codec tags. Bare numbers are left out: "Channel 720" is a name. */
        private const val QUALITY_TOKENS = "4K|8K|UHD|FHD|QHD|HD|SD|HDR|HEVC|H265|H264|2160P|1080P|1080I|720P|576P|480P|FPS"

        /** A bracketed tag at the very end ("[1080p]", "(4K)"): DPTVServer appends its detected resolution that way. */
        private const val TRAILING_BRACKET_TAG = "[\\[(][^\\[\\]()]*[\\])]"

        /**
         * Bare quality tags at the end ("CNN FHD HEVC"), or just before a trailing bracketed tag
         * ("TNT SPORTS 1 FPS [1080p]"): the bare tags go, the bracketed one is kept and shown.
         * The lookbehind keeps a tag from being cut out of a word: "NEWSHD" stays, "NEWS HD" loses its HD.
         */
        private const val QUALITY_SUFFIX_PATTERN =
            "(?:$SEPARATORS(?<![\\p{L}\\p{N}])(?![\\[(])(?:$QUALITY_TOKENS))+" +
                "(?:$SEPARATORS$|(?=$SEPARATORS$TRAILING_BRACKET_TAG$SEPARATORS$))"

        // Titles are matched case-sensitively: providers write their tags in capitals, titles do not.
        private val TITLE_PIPE_TAG = Regex("""^\s*\|?\s*[A-Z0-9+]{1,8}\s*\|\s*""")
        private val TITLE_LABEL = Regex("""^\s*(?:VIP|PRIME|NOW|TV|CABLE|4K)\s*:\s*""")

        /** What providers put before " - ": quality, service and language tags, joined by "-" ("4K-AMZ"). */
        private const val DASH_TOKENS =
            "4K|4M|8K|UHD|FHD|HD|SD|3D|VIP|MULTI|TOP|AMZ|NF|NETFLIX|D\\+|DSNP|DISNEY\\+|OSN\\+?|ATVP|ATV\\+|APTV\\+|A\\+|" +
                "HBO|HMAX|MAX|PCOK|HULU|PRMT|PARAMOUNT\\+|P\\+|SKY|CRNCH|DSC\\+|NICK|SHWT|MRVL|UNV|DO|XXX|GAY|" +
                "EN|ENG|FR|DE|ES|PT|NL|PL|TR|AR|IN|SC"
        private val TITLE_DASH_TAG = Regex("^\\s*(?:$DASH_TOKENS)(?:-(?:$DASH_TOKENS))*\\s+-\\s+")
        /** A codec some providers put after a film's title. */
        private val TITLE_CODEC_END = Regex("""\s+HEVC$""")
        private val GROUP_LABEL = Regex("""^\s*(?:VIP|PRIME|NOW|TV|CABLE)\s*:[\s|:\-–—·]*""", RegexOption.IGNORE_CASE)

        /** Matching is case-insensitive; leftovers are handled by the patterns themselves, so the
         *  engine's edge trim (which would also eat a name's own trailing "." or "-") stays off. */
        private val OPTIONS = RenameRules.Options(trimLeftovers = false, ignoreCase = true)

        /** One compiled cleanup per distinct custom text; a sync builds every channel through it. */
        private const val CACHE_MAX = 32
        private val cache = ConcurrentHashMap<String, ChannelNameCleanup>()

        /** The cleanup [source] asked for, or null when its "Clean channel names" is off. */
        fun forSource(source: SourceEntity): ChannelNameCleanup? =
            if (source.cleanChannelNames) of(source.channelNameStrip) else null

        /** The cleanup with the built-in rules plus [customText] (`;`-separated words to remove). */
        fun of(customText: String?): ChannelNameCleanup {
            val key = customText?.trim().orEmpty()
            if (cache.size > CACHE_MAX) cache.clear()
            return cache.getOrPut(key) {
                val custom = customRules(key)
                ChannelNameCleanup(custom + builtInRules(), custom)
            }
        }

        /** Sync-time wrapper: [channel] cleaned per [source]'s option, or unchanged when it is off. */
        fun apply(source: SourceEntity, channel: ChannelEntity): ChannelEntity =
            forSource(source)?.applyTo(channel) ?: channel

        /** The same for a film, a series and a group. */
        fun apply(source: SourceEntity, movie: MovieEntity): MovieEntity = forSource(source)?.applyTo(movie) ?: movie

        fun apply(source: SourceEntity, show: SeriesEntity): SeriesEntity = forSource(source)?.applyTo(show) ?: show

        fun apply(source: SourceEntity, group: CategoryEntity): CategoryEntity =
            forSource(source)?.let { group.copy(name = it.cleanGroup(group.name)) } ?: group

        private fun builtInRules() = listOf(
            remove(COUNTRY_PREFIX_PATTERN),
            remove(CHANNEL_LABEL_PATTERN),
            remove(QUALITY_SUFFIX_PATTERN),
        )

        private fun customRules(customText: String): List<RenameRules.Rule> {
            val words = customText.split(RenameRules.SEPARATOR)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("|") { Regex.escape(it) }
            return if (words.isEmpty()) emptyList() else listOf(
                remove("^$SEPARATORS(?:$words)(?![\\p{L}\\p{N}])$SEPARATORS"),
                remove("$SEPARATORS(?<![\\p{L}\\p{N}])(?:$words)$SEPARATORS$"),
            )
        }

        private fun remove(pattern: String) =
            RenameRules.Rule(RenameRules.Action.REMOVE, RenameRules.Placement.PREFIX, pattern = pattern)
    }
}
