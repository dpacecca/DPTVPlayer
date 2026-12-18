package tv.own.owntv.core.home

import tv.own.owntv.core.database.entity.MovieEntity
import tv.own.owntv.core.database.entity.SeriesEntity
import tv.own.owntv.core.metadata.HomeTrendingFeed
import tv.own.owntv.core.metadata.MetadataType
import tv.own.owntv.core.metadata.TmdbGenre
import tv.own.owntv.core.metadata.WatchProvider

/**
 * The Movies / Series "Streaming Platform" chip: the services TMDB lists for the user's country, and
 * what each one carries that the playlists have too. Titles come from [HomeTrendingFeed] (one service's
 * TMDB discover, cached 30 minutes) and are found in the profile's playlists by [TrendingHomeReader],
 * the matching Home's Trending rows use: TMDB id first, then title and year, in TMDB's popularity order.
 */
class PlatformBrowser(
    private val feed: HomeTrendingFeed,
    private val reader: TrendingHomeReader,
) {
    /** The services to pick from, in TMDB's display order; empty when metadata is off or TMDB fails. */
    suspend fun providers(): List<WatchProvider> = feed.watchProviders(feed.region())

    /** The films on [providerId] that [profileId]'s playlists have, most popular first. */
    suspend fun movies(profileId: Long, providerId: Int): List<TrendingPick<MovieEntity>> =
        reader.findMovies(profileId, feed.titlesOn(MetadataType.MOVIE, providerId))

    /** The shows on [providerId] that [profileId]'s playlists have, most popular first. */
    suspend fun shows(profileId: Long, providerId: Int): List<TrendingPick<SeriesEntity>> =
        reader.findShows(profileId, feed.titlesOn(MetadataType.TV, providerId))

    /** TMDB's genres for shows, in the metadata language: the Series "Genre" chip's second row. */
    suspend fun showGenres(): List<TmdbGenre> = feed.genres(MetadataType.TV)

    /** The shows of one TMDB genre that [profileId]'s playlists have, most popular first. */
    suspend fun showsInGenre(profileId: Long, genreId: Int): List<TrendingPick<SeriesEntity>> =
        reader.findShows(profileId, feed.titlesIn(MetadataType.TV, genreId))

    /** What is trending in shows (Home's Trending shows source and settings) that the playlists have: the Series "Discover" chip. */
    suspend fun trendingShows(profileId: Long): List<TrendingPick<SeriesEntity>> =
        reader.findShows(profileId, feed.titles(MetadataType.TV))
}
