package tv.own.owntv.core.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tv.own.owntv.core.database.entity.EpisodeEntity
import tv.own.owntv.core.database.entity.PlaybackProgressEntity
import tv.own.owntv.core.model.MediaType

/** The Movies / Series hero buttons: Play, Continue + Play from start, Play S?E? (the next one). */
class WatchActionsTest {

    private fun saved(itemId: Long, positionMs: Long, durationMs: Long, at: Long = 1, type: MediaType = MediaType.MOVIE) =
        PlaybackProgressEntity(profileId = 1, mediaType = type, itemId = itemId, positionMs = positionMs, durationMs = durationMs, updatedAt = at)

    private fun episode(id: Long, season: Int, number: Int) =
        EpisodeEntity(id = id, seriesId = 5, seasonNumber = season, episodeNumber = number, name = "S${season}E$number", streamUrl = "u$id")

    private fun progress(episodeId: Long, positionMs: Long, durationMs: Long = 3_000_000, at: Long) =
        saved(episodeId, positionMs, durationMs, at, MediaType.EPISODE)

    // --- Movies ---

    @Test
    fun `a film nobody started plays`() {
        assertEquals(MovieAction.Play, WatchActions.forMovie(null))
    }

    @Test
    fun `a film part-way continues, with what is left`() {
        val action = WatchActions.forMovie(saved(1, positionMs = 2_700_000, durationMs = 7_500_000)) as MovieAction.Continue
        assertEquals(4_800_000L, action.leftMs)
        assertEquals(0.36f, action.fraction, 0.001f)
    }

    @Test
    fun `a film only a few seconds in plays from the start`() {
        assertEquals(MovieAction.Play, WatchActions.forMovie(saved(1, positionMs = 9_999, durationMs = 7_500_000)))
        assertEquals(MovieAction.Continue(10_000, 7_500_000), WatchActions.forMovie(saved(1, positionMs = 10_000, durationMs = 7_500_000)))
    }

    @Test
    fun `a finished film plays again from the start`() {
        assertEquals(MovieAction.Play, WatchActions.forMovie(saved(1, positionMs = 7_125_000, durationMs = 7_500_000)))
        assertEquals(MovieAction.Play, WatchActions.forMovie(saved(1, positionMs = 7_500_000, durationMs = 7_500_000)))
        // Just under 95% still has a stretch left.
        assertEquals(MovieAction.Continue(7_124_999, 7_500_000), WatchActions.forMovie(saved(1, positionMs = 7_124_999, durationMs = 7_500_000)))
    }

    @Test
    fun `a film with no known length is never continued`() {
        assertEquals(MovieAction.Play, WatchActions.forMovie(saved(1, positionMs = 600_000, durationMs = 0)))
    }

    // --- Series ---

    private val show = listOf(episode(1, 1, 1), episode(2, 1, 2), episode(3, 2, 1), episode(4, 2, 2), episode(5, 2, 3))

    @Test
    fun `a show nobody started plays its first episode`() {
        assertEquals(EpisodeAction.Play(show[0]), WatchActions.forSeries(show, emptyList()))
        assertEquals(EpisodeAction.Play(show[0]), WatchActions.forSeries(show.reversed(), emptyList()))
    }

    @Test
    fun `an episode left part-way continues`() {
        val action = WatchActions.forSeries(show, listOf(progress(1, 3_000_000, at = 1), progress(4, 1_200_000, at = 9))) as EpisodeAction.Continue
        assertEquals(show[3], action.episode)
        assertEquals(1_800_000L, action.leftMs)
    }

    @Test
    fun `between episodes plays the next one`() {
        val action = WatchActions.forSeries(show, listOf(progress(1, 2_950_000, at = 1), progress(2, 2_900_000, at = 2)))
        assertEquals(EpisodeAction.Play(show[2]), action)
    }

    @Test
    fun `the next episode rolls into the next season`() {
        val action = WatchActions.forSeries(show, listOf(progress(1, 3_000_000, at = 1), progress(2, 3_000_000, at = 2)))
        assertEquals(show[2], action?.episode)
        assertEquals(EpisodeAction.Play(show[4]), WatchActions.forSeries(show, listOf(progress(4, 3_000_000, at = 5))))
    }

    @Test
    fun `an episode only a few seconds in does not count as started`() {
        assertEquals(EpisodeAction.Play(show[0]), WatchActions.forSeries(show, listOf(progress(1, 4_000, at = 3))))
    }

    @Test
    fun `finished episodes are skipped, whatever order they were watched in`() {
        // Watched 2 last, but 3 is already finished: the next one not finished is 4.
        val action = WatchActions.forSeries(show, listOf(progress(3, 3_000_000, at = 1), progress(2, 3_000_000, at = 2)))
        assertEquals(EpisodeAction.Play(show[3]), action)
    }

    @Test
    fun `at the end of the show the first episode not finished is offered`() {
        // The last episode was finished; episode 2 never was.
        val saved = listOf(progress(1, 3_000_000, at = 1), progress(3, 3_000_000, at = 2), progress(4, 3_000_000, at = 3), progress(5, 3_000_000, at = 4))
        assertEquals(EpisodeAction.Play(show[1]), WatchActions.forSeries(show, saved))
    }

    @Test
    fun `a show finished from end to end starts over`() {
        val saved = show.mapIndexed { i, e -> progress(e.id, 3_000_000, at = i.toLong()) }
        assertEquals(EpisodeAction.Play(show[0]), WatchActions.forSeries(show, saved))
    }

    @Test
    fun `specials follow the last season, they do not lead the show`() {
        val withSpecials = listOf(episode(10, 0, 1)) + show
        assertEquals(EpisodeAction.Play(show[0]), WatchActions.forSeries(withSpecials, emptyList()))
        assertEquals(EpisodeAction.Play(withSpecials[0]), WatchActions.forSeries(withSpecials, listOf(progress(5, 3_000_000, at = 1))))
    }

    @Test
    fun `progress of other items is ignored and an empty show has no action`() {
        assertEquals(EpisodeAction.Play(show[0]), WatchActions.forSeries(show, listOf(progress(99, 1_000_000, at = 5))))
        assertNull(WatchActions.forSeries(emptyList(), listOf(progress(1, 1_000_000, at = 1))))
    }
}
