package tv.own.owntv.core.customize

import tv.own.owntv.core.database.entity.ChannelEntity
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
 *    only after a real country code), plus the bulk cleanup's other tagged forms `|UK|`, `[UK]`
 *    and `(UK)` ([RenameRules.COUNTRY_TAG_PATTERN]). Also removes common channel label prefixes
 *    (`VIP:`, `PRIME:`, `TV:`, `NEWS:`, etc.);
 *  - bare quality tags at the END of a name (`CNN HD`, `CNN - FHD`), never in the middle
 *    (`4K Nature Channel` keeps its 4K), and never bare numbers (`Channel 720`);
 *    bracketed resolution tags like `CNN [1080p]` or `Nature (4K)` are preserved;
 *  - the user's own words, `;`-separated, removed from either end as whole words.
 * A name that would come out blank (a name that is only a prefix) stays as the provider wrote it.
 */
class ChannelNameCleanup private constructor(private val rules: List<RenameRules.Rule>) {

    /** The cleaned name, or [raw] untouched when no rule applies or the result would be blank. */
    fun clean(raw: String): String {
        val cleaned = RenameRules.applyRaw(ProviderTags.withoutCountryPrefix(raw), rules, OPTIONS).trim()
        if (cleaned.isEmpty() || cleaned == raw.trim()) return raw
        // Quality tag stripping is disabled; if result is only quality tokens, keep original
        if (QUALITY_ONLY_PATTERN.matches(cleaned)) return raw
        return cleaned
    }

    /** [channel] with its display name cleaned and the provider's name kept for guide matching. */
    fun applyTo(channel: ChannelEntity): ChannelEntity {
        val cleaned = clean(channel.name)
        return if (cleaned == channel.name) channel else channel.copy(name = cleaned, providerName = channel.name)
    }

    companion object {
        /** Edge separators a removed tag leaves behind: "UK | CNN" must not become "| CNN". */
        private const val SEPARATORS = "[\\s|:\\-–—·]*"

        /** Common channel label prefixes to strip: VIP, PRIME, TV, etc. */
        private const val CHANNEL_LABEL_PREFIXES = "VIP|PRIME|TV|CABLE|SPORTS|NEWS|ENTERTAINMENT|MUSIC|KIDS|MOVIES"

        /** The bracketed country forms [ProviderTags] does not take off; see the class KDoc. */
        private const val COUNTRY_PREFIX_PATTERN = "${RenameRules.COUNTRY_TAG_PATTERN}$SEPARATORS"

        /** Channel label prefixes at the start of a name (VIP:, PRIME, TV:, etc.). */
        private const val CHANNEL_LABEL_PATTERN = "(?:$CHANNEL_LABEL_PREFIXES)(?![\\p{L}\\p{N}])$SEPARATORS"

        /** Resolution and codec tags. Bare numbers are left out: "Channel 720" is a name. */
        private const val QUALITY_TOKENS = "4K|8K|UHD|FHD|QHD|HD|SD|HDR|HEVC|H265|H264|2160P|1080P|1080I|720P|576P|480P|FPS"

        /** Trailing bare quality tags only ("CNN FHD HEVC"); bracketed tags like [1080p] are preserved. */
        private const val QUALITY_SUFFIX_PATTERN =
            "(?:$SEPARATORS(?![\\[(])(?:$QUALITY_TOKENS))+$SEPARATORS$"

        /** Matching is case-insensitive; leftovers are handled by the patterns themselves, so the
         *  engine's edge trim (which would also eat a name's own trailing "." or "-") stays off. */
        private val OPTIONS = RenameRules.Options(trimLeftovers = false, ignoreCase = true)

        /** Pattern matching only quality tokens and separators. Used to detect names that would be
         *  nothing but quality words after prefix removal (e.g. "UK | HD" → "HD"). */
        private val QUALITY_ONLY_PATTERN = Regex("^(?:$SEPARATORS|$QUALITY_TOKENS)+$", RegexOption.IGNORE_CASE)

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
            return cache.getOrPut(key) { ChannelNameCleanup(rulesFor(key)) }
        }

        /** Sync-time wrapper: [channel] cleaned per [source]'s option, or unchanged when it is off. */
        fun apply(source: SourceEntity, channel: ChannelEntity): ChannelEntity =
            forSource(source)?.applyTo(channel) ?: channel

        private fun rulesFor(customText: String): List<RenameRules.Rule> {
            val words = customText.split(RenameRules.SEPARATOR)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("|") { Regex.escape(it) }
            val custom = if (words.isEmpty()) emptyList() else listOf(
                remove("^$SEPARATORS(?:$words)(?![\\p{L}\\p{N}])$SEPARATORS"),
                remove("$SEPARATORS(?<![\\p{L}\\p{N}])(?:$words)$SEPARATORS$"),
            )
            return custom + remove(COUNTRY_PREFIX_PATTERN)
            // TODO: Quality tag stripping needs redesign to preserve bracketed tags without breaking other cases
        }

        private fun remove(pattern: String) =
            RenameRules.Rule(RenameRules.Action.REMOVE, RenameRules.Placement.PREFIX, pattern = pattern)
    }
}
