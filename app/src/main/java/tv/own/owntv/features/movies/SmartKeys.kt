package tv.own.owntv.features.movies

import tv.own.owntv.core.live.LiveKey

/**
 * (DPTV v2.9.31) DPTVServer's movie categories in the Movies menu. They ride [LiveKey.Custom] with ids
 * no custom category can have ("dptv:smart:…"), so the menu, the selection and "remember last category"
 * carry them as they are; Movies draws them itself instead of asking the database for their titles.
 */
internal const val SmartKeyPrefix = "dptv:smart:"

/** Movies' landing: every movie category as a carousel. */
internal val DiscoverKey: LiveKey = LiveKey.Custom(SmartKeyPrefix + "discover")

internal fun smartKey(categoryId: String): LiveKey = LiveKey.Custom(SmartKeyPrefix + categoryId)

/** The movie category (or "discover") behind [this] key; null for any other key. */
internal fun LiveKey.smartId(): String? = (this as? LiveKey.Custom)?.id?.takeIf { it.startsWith(SmartKeyPrefix) }?.removePrefix(SmartKeyPrefix)

internal fun LiveKey.isSmart(): Boolean = smartId() != null

/** "Movies by Genre" and "Movies by Decade": one carousel per genre or decade. */
internal const val GenreGroup = "group:genre"
internal const val DecadeGroup = "group:decade"

/** The Streaming Platform chip: one category per service, id "platform:<TMDB service id>", kind "platform". */
internal const val PlatformPrefix = "platform:"

/** "Movies by Streaming Platform": one carousel per service, like the genre and decade groups. */
internal const val PlatformGroup = "group:platform"
internal const val PlatformKind = "platform"

/** The key of the films on the service [providerId]. */
internal fun platformKey(providerId: Int): LiveKey = smartKey(PlatformPrefix + providerId)

/** The service id behind [this] key, or null when it is not a service's key. */
internal fun LiveKey.platformId(): Int? = smartId()?.takeIf { it.startsWith(PlatformPrefix) }?.removePrefix(PlatformPrefix)?.toIntOrNull()

/** Which Movies / Series chip a selection belongs to. */
internal enum class VodChipKind { ALL, DISCOVER, PLATFORM, GENRE, DECADE }

/**
 * The chip chosen for [key], with [openKind] the kind of the category it opens ("genre", "decade",
 * "trending", "new", "platform"; null for none). A provider's category or "All movies" is [VodChipKind.ALL].
 */
internal fun chipKindOf(key: LiveKey, openKind: String?): VodChipKind {
    val id = key.smartId() ?: return VodChipKind.ALL
    return when {
        id == "discover" -> VodChipKind.DISCOVER
        id == GenreGroup || openKind == "genre" -> VodChipKind.GENRE
        id == DecadeGroup || openKind == "decade" -> VodChipKind.DECADE
        id == PlatformGroup || id.startsWith(PlatformPrefix) -> VodChipKind.PLATFORM
        else -> VodChipKind.DISCOVER
    }
}

/** The Streaming Platform group opens with this many services' rows, and adds this many each time its last rows come into view. */
internal const val PlatformRowsFirst = 4
internal const val PlatformRowsMore = 4
