package tv.own.owntv.core.metadata

import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Home's Trending movies / Trending shows from TMDB (v2.4.0): URLs, parsing, country, feed and cache. */
class HomeTrendingTest {

    private val base = "https://api.example"

    // --- URLs ---

    @Test
    fun `on streaming asks discover for flatrate titles in the country by popularity`() {
        val url = TmdbProvider.buildHomeTrendingUrl(
            base, apiKey = "k", language = "en-AU", type = MetadataType.MOVIE,
            query = HomeTrendingQuery(HomeTrendingSource.STREAMING, "AU", englishOnly = false), page = 2,
        )
        assertTrue(url, url.startsWith("$base/3/discover/movie?page=2"))
        assertTrue(url, "&sort_by=popularity.desc" in url)
        assertTrue(url, "&watch_region=AU" in url)
        assertTrue(url, "&with_watch_monetization_types=flatrate" in url)
        assertFalse(url, "with_watch_providers" in url)
        assertFalse(url, "with_original_language" in url)
        assertTrue(url, url.endsWith("&language=en-AU&api_key=k"))
    }

    @Test
    fun `chosen services are joined with a pipe, English only asks for English originals`() {
        val url = TmdbProvider.buildHomeTrendingUrl(
            base, apiKey = null, language = "", type = MetadataType.TV,
            query = HomeTrendingQuery(HomeTrendingSource.STREAMING, "NZ", providerIds = setOf(337, 8), englishOnly = true), page = 1,
        )
        assertTrue(url, url.startsWith("$base/3/discover/tv?page=1"))
        assertTrue(url, "&with_watch_providers=8%7C337" in url)
        assertTrue(url, "&with_original_language=en" in url)
        assertFalse(url, "api_key" in url)
        assertFalse(url, "language=&" in url)
    }

    @Test
    fun `trending this week asks the weekly feed without discover filters`() {
        val url = TmdbProvider.buildHomeTrendingUrl(
            "$base/", apiKey = null, language = "", type = MetadataType.TV,
            query = HomeTrendingQuery(HomeTrendingSource.WEEKLY, "AU", providerIds = setOf(8), englishOnly = true), page = 3,
        )
        assertEquals("$base/3/trending/tv/week?page=3", url)
    }

    @Test
    fun `watch providers are asked per type and country`() {
        assertEquals(
            "$base/3/watch/providers/movie?watch_region=AU&api_key=k",
            TmdbProvider.buildWatchProvidersUrl(base, "k", "", MetadataType.MOVIE, "AU"),
        )
        assertEquals(
            "$base/3/watch/providers/tv?watch_region=GB&language=en-GB",
            TmdbProvider.buildWatchProvidersUrl(base, null, "en-GB", MetadataType.TV, "GB"),
        )
    }

    // --- Parsing ---

    @Test
    fun `discover and trending pages keep the original language`() {
        val body = page(1, 1, listOf(movie(1, "Alpha", "en"), movie(2, "Beta", "ko")))
        val parsed = TmdbTrendingParser.parsePage(MetadataType.MOVIE, 1, body)!!.candidates
        assertEquals(listOf("en", "ko"), parsed.map { it.originalLanguage })
        assertEquals(listOf(1, 2), parsed.map { it.trendingRank })
    }

    @Test
    fun `watch providers parse with the country's priority, dedupe and sort`() {
        val movies = TmdbWatchProviderParser.parse(
            providers(
                provider(8, "Netflix", 5, "AU" to 1),
                provider(337, "Disney Plus", 2),
                provider(0, "Broken", 1),
            ),
            "AU",
        )!!
        assertEquals(listOf(WatchProvider(8, "Netflix", 1), WatchProvider(337, "Disney Plus", 2)), movies)
        val tv = TmdbWatchProviderParser.parse(providers(provider(337, "Disney Plus", 4), provider(119, "Prime Video", 3)), "AU")!!
        val merged = TmdbWatchProviderParser.merge(listOf(movies, tv))
        assertEquals(listOf(8, 337, 119), merged.map { it.id })
        assertNull(TmdbWatchProviderParser.parse("[]", "AU"))
    }

    @Test
    fun `the picker keeps the top services only`() {
        val many = (1..40).map { WatchProvider(it, "P$it", it) }
        assertEquals(TmdbWatchProviderParser.PICKER_LIMIT, TmdbWatchProviderParser.merge(listOf(many)).size)
    }

    // --- Country and config ---

    @Test
    fun `the country is the stored one, else the device's, else AU`() {
        assertEquals("NZ", HomeTrendingCountry.resolve("nz", "DE"))
        assertEquals("DE", HomeTrendingCountry.resolve("", "DE"))
        assertEquals("AU", HomeTrendingCountry.resolve("", ""))
        assertEquals("AU", HomeTrendingCountry.resolve("XX", "419"))
        assertEquals(listOf("AU", "NZ"), HomeTrendingCountry.choices("JP").take(2))
        assertTrue("JP" in HomeTrendingCountry.choices("JP"))
        assertEquals(HomeTrendingCountry.CURATED, HomeTrendingCountry.choices("AU", "zz", null))
    }

    @Test
    fun `services only count on streaming`() {
        val config = HomeTrendingConfig(HomeTrendingSource.WEEKLY, country = "", providerIds = setOf(8), englishOnly = false)
        assertEquals(HomeTrendingQuery(HomeTrendingSource.WEEKLY, "US", emptySet(), false), config.query("US"))
        assertEquals(setOf(8), config.copy(source = HomeTrendingSource.STREAMING).query("US").providerIds)
        assertEquals(HomeTrendingSource.STREAMING, HomeTrendingSource.fromName("nonsense"))
    }

    // --- Feed ---

    private class FakeProvider(
        /** (type, page) → candidates, or null for a failure. */
        val pages: (MetadataType, HomeTrendingQuery, Int) -> TrendingFeedPage?,
    ) : MetadataProvider {
        val calls = ArrayList<Triple<MetadataType, HomeTrendingQuery, Int>>()
        var providerCalls = 0
        var genreCalls = 0
        override suspend fun genres(type: MetadataType): List<TmdbGenre>? {
            genreCalls++
            return listOf(TmdbGenre(1, "G1"))
        }
        override suspend fun homeTrendingPage(type: MetadataType, query: HomeTrendingQuery, page: Int): TrendingFeedPage? {
            calls += Triple(type, query, page)
            return pages(type, query, page)
        }
        override suspend fun watchProviders(type: MetadataType, region: String): List<WatchProvider>? {
            providerCalls++
            return listOf(WatchProvider(if (type == MetadataType.MOVIE) 8 else 9, "S$type", 1))
        }
        override suspend fun trendingPage(type: MetadataType, page: Int): TrendingFeedPage? = null
        override suspend fun searchMovie(title: String, year: Int?, includeAdult: Boolean): List<MetadataSearchResult>? = null
        override suspend fun searchTv(title: String, year: Int?, includeAdult: Boolean): List<MetadataSearchResult>? = null
        override suspend fun movieDetails(tmdbId: Int): MovieDetails? = null
        override suspend fun tvDetails(tmdbId: Int): MovieDetails? = null
        override suspend fun tvSeasonBundle(tvId: Int, seasons: List<Int>): List<SeasonEpisode>? = null
    }

    /** 20 titles per page, every [koreanEvery]th not English. */
    private fun feedPage(type: MetadataType, page: Int, totalPages: Int = 10, koreanEvery: Int = 0) = TrendingFeedPage(
        page = page,
        totalPages = totalPages,
        candidates = (1..20).map { i ->
            val rank = (page - 1) * 20 + i
            candidate(rank, type, if (koreanEvery > 0 && rank % koreanEvery == 0) "ko" else "en")
        },
    )

    private var clock = 0L

    private fun feed(
        provider: MetadataProvider,
        metadata: MetadataConfig = MetadataConfig(),
        trending: () -> HomeTrendingConfig = { HomeTrendingConfig() },
    ) = HomeTrendingFeed(provider, { metadata }, { trending() }, deviceCountry = { "AU" }, now = { clock })

    @Test
    fun `on streaming reads two pages and holds them for thirty minutes`() = runBlocking {
        val fake = FakeProvider { type, _, page -> feedPage(type, page) }
        val feed = feed(fake)
        assertEquals(40, feed.titles(MetadataType.MOVIE).size)
        assertEquals(listOf(1, 2), fake.calls.map { it.third })
        assertEquals(HomeTrendingQuery(HomeTrendingSource.STREAMING, "AU", emptySet(), true), fake.calls.first().second)
        clock += HomeTrendingFeed.CACHE_TTL_MS - 1
        feed.titles(MetadataType.MOVIE)
        assertEquals(2, fake.calls.size)
        clock += 1
        feed.titles(MetadataType.MOVIE)
        assertEquals(4, fake.calls.size)
    }

    @Test
    fun `a changed setting misses the cache`() = runBlocking {
        val fake = FakeProvider { type, _, page -> feedPage(type, page) }
        var config = HomeTrendingConfig()
        val feed = feed(fake, trending = { config })
        feed.titles(MetadataType.TV)
        config = config.copy(country = "NZ")
        feed.titles(MetadataType.TV)
        config = config.copy(providerIds = setOf(8))
        feed.titles(MetadataType.TV)
        config = config.copy(englishOnly = false)
        feed.titles(MetadataType.TV)
        config = config.copy(source = HomeTrendingSource.WEEKLY)
        feed.titles(MetadataType.TV)
        assertEquals(10, fake.calls.size)
        assertEquals(listOf("AU", "NZ", "NZ", "NZ", "NZ"), fake.calls.filter { it.third == 1 }.map { it.second.region })
    }

    @Test
    fun `trending this week with English only keeps English originals and reads up to four pages`() = runBlocking {
        // Every second title is Korean: four pages give 40 English ones.
        val fake = FakeProvider { type, _, page -> feedPage(type, page, koreanEvery = 2) }
        val feed = feed(fake, trending = { HomeTrendingConfig(source = HomeTrendingSource.WEEKLY) })
        val titles = feed.titles(MetadataType.MOVIE)
        assertEquals(40, titles.size)
        assertTrue(titles.all { it.originalLanguage == "en" })
        assertEquals(listOf(1, 2, 3, 4), fake.calls.map { it.third })
    }

    @Test
    fun `trending this week without the filter reads two pages and keeps every language`() = runBlocking {
        val fake = FakeProvider { type, _, page -> feedPage(type, page, koreanEvery = 2) }
        val feed = feed(fake, trending = { HomeTrendingConfig(source = HomeTrendingSource.WEEKLY, englishOnly = false) })
        val titles = feed.titles(MetadataType.MOVIE)
        assertEquals(40, titles.size)
        assertEquals(listOf(1, 2), fake.calls.map { it.third })
        assertTrue(titles.any { it.originalLanguage == "ko" })
    }

    @Test
    fun `English only stops reading once the row is full, and at the last page`() = runBlocking {
        val full = FakeProvider { type, _, page -> feedPage(type, page) }
        feed(full, trending = { HomeTrendingConfig(source = HomeTrendingSource.WEEKLY) }).titles(MetadataType.MOVIE)
        assertEquals(listOf(1, 2), full.calls.map { it.third })
        val short = FakeProvider { type, _, page -> feedPage(type, page, totalPages = 1) }
        feed(short).titles(MetadataType.MOVIE)
        assertEquals(listOf(1), short.calls.map { it.third })
    }

    @Test
    fun `metadata off asks nothing`() = runBlocking {
        val fake = FakeProvider { type, _, page -> feedPage(type, page) }
        val feed = feed(fake, metadata = MetadataConfig(mode = MetadataMode.PROVIDER))
        assertTrue(feed.titles(MetadataType.MOVIE).isEmpty())
        assertTrue(feed.watchProviders("AU").isEmpty())
        assertTrue(fake.calls.isEmpty())
        assertEquals(0, fake.providerCalls)
    }

    @Test
    fun `a failure is empty and not retried at once, a later page failing keeps the first`() = runBlocking {
        val dead = FakeProvider { _, _, _ -> null }
        val feed = feed(dead)
        assertTrue(feed.titles(MetadataType.MOVIE).isEmpty())
        assertTrue(feed.titles(MetadataType.MOVIE).isEmpty())
        assertEquals(1, dead.calls.size)
        clock += HomeTrendingFeed.FAILURE_TTL_MS
        feed.titles(MetadataType.MOVIE)
        assertEquals(2, dead.calls.size)

        val half = FakeProvider { type, _, page -> if (page == 1) feedPage(type, page) else null }
        assertEquals(20, feed(half).titles(MetadataType.TV).size)
    }

    @Test
    fun `watch providers merge both lists and are cached`() = runBlocking {
        val fake = FakeProvider { _, _, _ -> null }
        val feed = feed(fake)
        assertEquals(listOf(8, 9), feed.watchProviders("AU").map { it.id })
        feed.watchProviders("AU")
        assertEquals(2, fake.providerCalls)
    }

    // --- Row reads and new releases ---

    @Test
    fun `a carousel row reads two pages and is cached apart from the whole grid`() = runBlocking {
        val fake = FakeProvider { type, _, page -> feedPage(type, page) }
        val feed = feed(fake)
        assertEquals(40, feed.titlesOn(MetadataType.MOVIE, 8, pages = 2).size)
        assertEquals(listOf(1, 2), fake.calls.map { it.third })
        assertEquals(80, feed.titlesOn(MetadataType.MOVIE, 8).size)
        assertEquals(6, fake.calls.size)
        fake.calls.clear()
        feed.titlesOn(MetadataType.MOVIE, 8, pages = 2)
        feed.titlesOn(MetadataType.MOVIE, 8)
        assertTrue(fake.calls.isEmpty())
    }

    @Test
    fun `more pages than the cap, or none, are read as the cap or one`() = runBlocking {
        val fake = FakeProvider { type, _, page -> feedPage(type, page) }
        assertEquals(80, feed(fake).titlesOn(MetadataType.TV, 8, pages = 9).size)
        assertEquals(4, fake.calls.size)
        fake.calls.clear()
        assertEquals(20, feed(fake).titlesOn(MetadataType.TV, 9, pages = 0).size)
        assertEquals(1, fake.calls.size)
    }

    @Test
    fun `new releases ask for the last four months, ending today, without the streaming filters`() = runBlocking {
        val fake = FakeProvider { type, _, page -> feedPage(type, page) }
        val feed = HomeTrendingFeed(fake, { MetadataConfig() }, { HomeTrendingConfig() }, deviceCountry = { "AU" }, now = { clock }, today = { java.time.LocalDate.of(2026, 12, 18) })
        assertEquals(40, feed.titlesNew(MetadataType.TV, pages = 2).size)
        val query = fake.calls.first().second
        // A show is new when an episode aired in the last month.
        assertEquals("2026-11-18", query.releasedFrom)
        assertEquals("2026-12-18", query.releasedTo)
        assertFalse(query.streamingOnly)
        assertTrue(query.genreIds.isEmpty() && query.providerIds.isEmpty())
    }

    @Test
    fun `the release window is the date of a show's episodes and a film's primary release date`() {
        val query = HomeTrendingQuery(HomeTrendingSource.STREAMING, "AU", englishOnly = false, streamingOnly = false, releasedFrom = "2026-08-20", releasedTo = "2026-12-18")
        val tv = TmdbProvider.buildHomeTrendingUrl(base, null, "", MetadataType.TV, query, 1)
        assertTrue(tv, "&air_date.gte=2026-08-20&air_date.lte=2026-12-18" in tv)
        val film = TmdbProvider.buildHomeTrendingUrl(base, null, "", MetadataType.MOVIE, query, 1)
        assertTrue(film, "&primary_release_date.gte=2026-08-20&primary_release_date.lte=2026-12-18" in film)
        assertFalse(film, "watch_region" in film)
    }

    // --- Browsing one genre ---

    @Test
    fun `a genre asks discover for the genre without the streaming filters`() {
        val url = TmdbProvider.buildHomeTrendingUrl(
            base, apiKey = "k", language = "en-AU", type = MetadataType.TV,
            query = HomeTrendingQuery(HomeTrendingSource.STREAMING, "AU", englishOnly = false, genreIds = setOf(18), streamingOnly = false), page = 3,
        )
        assertTrue(url, url.startsWith("$base/3/discover/tv?page=3"))
        assertTrue(url, "&sort_by=popularity.desc" in url)
        assertTrue(url, "&with_genres=18" in url)
        assertFalse(url, "watch_region" in url)
        assertFalse(url, "with_watch_monetization_types" in url)
        assertFalse(url, "with_original_language" in url)
    }

    @Test
    fun `genres are joined with a pipe and combine with English only`() {
        val url = TmdbProvider.buildHomeTrendingUrl(
            base, apiKey = null, language = "", type = MetadataType.TV,
            query = HomeTrendingQuery(HomeTrendingSource.STREAMING, "AU", englishOnly = true, genreIds = setOf(80, 18), streamingOnly = false), page = 1,
        )
        assertTrue(url, "&with_genres=18%7C80" in url)
        assertTrue(url, "&with_original_language=en" in url)
    }

    @Test
    fun `Home's own request is unchanged by the genre fields`() {
        val url = TmdbProvider.buildHomeTrendingUrl(
            base, apiKey = null, language = "", type = MetadataType.MOVIE,
            query = HomeTrendingQuery(HomeTrendingSource.STREAMING, "AU"), page = 1,
        )
        assertTrue(url, "&watch_region=AU&with_watch_monetization_types=flatrate" in url)
        assertFalse(url, "with_genres" in url)
    }

    @Test
    fun `the genre list is one request per kind, in the metadata language`() {
        assertEquals("$base/3/genre/tv/list?language=en-AU&api_key=k", TmdbProvider.buildGenresUrl(base, "k", "en-AU", MetadataType.TV))
        assertEquals("$base/3/genre/movie/list?api_key=k", TmdbProvider.buildGenresUrl(base, "k", "", MetadataType.MOVIE))
        assertEquals("$base/3/genre/tv/list", TmdbProvider.buildGenresUrl(base, null, "", MetadataType.TV))
    }

    @Test
    fun `genres parse in TMDB's order and skip entries without an id or a name`() {
        val body = """{"genres":[{"id":10759,"name":"Action & Adventure"},{"id":16,"name":"Animation"},{"id":0,"name":"x"},{"id":35,"name":" "},{"id":18,"name":"Drama"}]}"""
        assertEquals(
            listOf(TmdbGenre(10759, "Action & Adventure"), TmdbGenre(16, "Animation"), TmdbGenre(18, "Drama")),
            TmdbGenreParser.parse(body),
        )
        assertNull(TmdbGenreParser.parse("not json"))
        assertNull(TmdbGenreParser.parse("""{"results":[]}"""))
    }

    @Test
    fun `one genre reads its own query, up to four pages, and is cached apart from a service`() = runBlocking {
        val fake = FakeProvider { type, _, page -> feedPage(type, page) }
        val feed = feed(fake)
        assertEquals(80, feed.titlesIn(MetadataType.TV, 18).size)
        assertEquals(
            HomeTrendingQuery(HomeTrendingSource.STREAMING, "AU", emptySet(), true, setOf(18), streamingOnly = false),
            fake.calls.first().second,
        )
        fake.calls.clear()
        feed.titlesIn(MetadataType.TV, 18)
        assertTrue(fake.calls.isEmpty())
        feed.titlesIn(MetadataType.TV, 80)
        feed.titlesOn(MetadataType.TV, 18)
        assertEquals(8, fake.calls.size)
    }

    @Test
    fun `the genre list is cached for thirty minutes and empty while metadata is off`() = runBlocking {
        val fake = FakeProvider { _, _, _ -> null }
        val feed = feed(fake)
        assertEquals(listOf(TmdbGenre(1, "G1")), feed.genres(MetadataType.TV))
        feed.genres(MetadataType.TV)
        assertEquals(1, fake.genreCalls)
        clock += HomeTrendingFeed.CACHE_TTL_MS
        feed.genres(MetadataType.TV)
        assertEquals(2, fake.genreCalls)
        assertTrue(feed(fake, metadata = MetadataConfig(mode = MetadataMode.PROVIDER)).genres(MetadataType.TV).isEmpty())
    }

    // --- Browsing one service ---

    @Test
    fun `one service reads up to four pages of its own query and keeps TMDB's order`() = runBlocking {
        val fake = FakeProvider { type, _, page -> feedPage(type, page) }
        val titles = feed(fake).titlesOn(MetadataType.MOVIE, 8)
        assertEquals(80, titles.size)
        assertEquals((1..80).toList(), titles.map { it.trendingRank })
        assertEquals(listOf(1, 2, 3, 4), fake.calls.map { it.third })
        assertEquals(HomeTrendingQuery(HomeTrendingSource.STREAMING, "AU", setOf(8), true), fake.calls.first().second)
    }

    @Test
    fun `one service stops at the last page and is cached for thirty minutes`() = runBlocking {
        val fake = FakeProvider { type, _, page -> feedPage(type, page, totalPages = 2) }
        val feed = feed(fake)
        assertEquals(40, feed.titlesOn(MetadataType.TV, 337).size)
        assertEquals(listOf(1, 2), fake.calls.map { it.third })
        clock += HomeTrendingFeed.CACHE_TTL_MS - 1
        feed.titlesOn(MetadataType.TV, 337)
        assertEquals(2, fake.calls.size)
        clock += 1
        feed.titlesOn(MetadataType.TV, 337)
        assertEquals(4, fake.calls.size)
    }

    @Test
    fun `each service and each kind is its own cache entry`() = runBlocking {
        val fake = FakeProvider { type, _, page -> feedPage(type, page, totalPages = 1) }
        val feed = feed(fake)
        feed.titlesOn(MetadataType.MOVIE, 8)
        feed.titlesOn(MetadataType.MOVIE, 337)
        feed.titlesOn(MetadataType.TV, 8)
        feed.titlesOn(MetadataType.MOVIE, 8)
        assertEquals(3, fake.calls.size)
    }

    @Test
    fun `browsing a service does not touch Home's cache or its two-page read`() = runBlocking {
        val fake = FakeProvider { type, _, page -> feedPage(type, page) }
        val feed = feed(fake, trending = { HomeTrendingConfig(providerIds = setOf(8)) })
        feed.titlesOn(MetadataType.MOVIE, 8)
        fake.calls.clear()
        assertEquals(40, feed.titles(MetadataType.MOVIE).size)
        assertEquals(listOf(1, 2), fake.calls.map { it.third })
    }

    @Test
    fun `a failing service is an empty list, remembered for five minutes`() = runBlocking {
        val fake = FakeProvider { _, _, _ -> null }
        val feed = feed(fake)
        assertTrue(feed.titlesOn(MetadataType.MOVIE, 8).isEmpty())
        feed.titlesOn(MetadataType.MOVIE, 8)
        assertEquals(1, fake.calls.size)
        clock += HomeTrendingFeed.FAILURE_TTL_MS
        feed.titlesOn(MetadataType.MOVIE, 8)
        assertEquals(2, fake.calls.size)
    }

    @Test
    fun `no service is asked while metadata is off`() = runBlocking {
        val fake = FakeProvider { type, _, page -> feedPage(type, page) }
        val titles = feed(fake, metadata = MetadataConfig(mode = MetadataMode.PROVIDER)).titlesOn(MetadataType.MOVIE, 8)
        assertTrue(titles.isEmpty())
        assertTrue(fake.calls.isEmpty())
    }

    @Test
    fun `the region is the stored country, else the device's`() = runBlocking {
        assertEquals("AU", feed(FakeProvider { _, _, _ -> null }).region())
        assertEquals("NZ", feed(FakeProvider { _, _, _ -> null }, trending = { HomeTrendingConfig(country = "NZ") }).region())
    }

    // --- Fixtures ---

    private fun candidate(rank: Int, type: MetadataType, lang: String) = TrendingCandidate(
        tmdbId = rank, type = type, localizedTitle = "T$rank", originalTitle = null, year = 2026, overview = null,
        posterPath = "/p$rank.jpg", backdropPath = null, rating = null, popularity = 0.0, trendingRank = rank,
        originalLanguage = lang,
    )

    private fun movie(id: Int, title: String, lang: String) =
        JSONObject().put("id", id).put("title", title).put("original_language", lang).put("release_date", "2026-01-01")

    private fun page(page: Int, totalPages: Int, items: List<JSONObject>) =
        JSONObject().put("page", page).put("total_pages", totalPages).put("results", JSONArray(items)).toString()

    private fun provider(id: Int, name: String, priority: Int, vararg regional: Pair<String, Int>) =
        JSONObject().put("provider_id", id).put("provider_name", name).put("display_priority", priority).apply {
            if (regional.isNotEmpty()) put("display_priorities", JSONObject().apply { regional.forEach { (k, v) -> put(k, v) } })
        }

    private fun providers(vararg items: JSONObject) = JSONObject().put("results", JSONArray(items.toList())).toString()
}
