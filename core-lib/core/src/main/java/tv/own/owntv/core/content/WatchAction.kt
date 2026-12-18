package tv.own.owntv.core.content

import tv.own.owntv.core.database.entity.EpisodeEntity
import tv.own.owntv.core.database.entity.PlaybackProgressEntity

/**
 * What the hero's first button does for a film: play it, or continue it (and offer "Play from start").
 * [leftMs] is the time still to watch, for "Continue · 1 h 18 min left".
 */
sealed interface MovieAction {
    data object Play : MovieAction
    data class Continue(val positionMs: Long, val durationMs: Long) : MovieAction {
        val leftMs: Long get() = (durationMs - positionMs).coerceAtLeast(0)
        val fraction: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    }
}

/**
 * What the hero's first button does for a show: [Continue] the episode left part-way (with "Play from
 * start" for that episode), or [Play] one — the first, or the next one not yet watched.
 */
sealed interface EpisodeAction {
    val episode: EpisodeEntity

    data class Play(override val episode: EpisodeEntity) : EpisodeAction
    data class Continue(override val episode: EpisodeEntity, val positionMs: Long, val durationMs: Long) : EpisodeAction {
        val leftMs: Long get() = (durationMs - positionMs).coerceAtLeast(0)
        val fraction: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    }
}

/**
 * The watch-state rules behind the Movies and Series hero buttons. The same thresholds as Home's
 * "Continue watching" (see `LauncherRecommendationPlanner`): started once 10 s in, finished at 95%.
 * Pure, so it is unit-tested.
 */
object WatchActions {
    const val START_MS = 10_000L
    const val COMPLETE_FRACTION = 0.95f

    fun isCompleted(positionMs: Long, durationMs: Long): Boolean =
        durationMs > 0 && positionMs >= (durationMs * COMPLETE_FRACTION).toLong()

    private fun isStarted(positionMs: Long, durationMs: Long): Boolean =
        positionMs >= START_MS && durationMs > 0 && !isCompleted(positionMs, durationMs)

    /** A film with no saved progress, a few seconds of it, or a finished one plays from the start. */
    fun forMovie(progress: PlaybackProgressEntity?): MovieAction =
        if (progress != null && isStarted(progress.positionMs, progress.durationMs)) {
            MovieAction.Continue(progress.positionMs, progress.durationMs)
        } else MovieAction.Play

    /**
     * The action for a show, from its [episodes] (any order) and the saved [progress] of those episodes
     * (rows of other episodes are ignored).
     *  - The episode watched last is part-way through: continue it; barely begun, play it again.
     *  - Else (it was finished) play the first episode, in watching order ([EpisodeOrder]), after the one watched last that
     *    is not finished; at the end of the show, or when nothing was watched, the first one not finished;
     *    when every episode is finished, the first one again.
     * Null only for a show with no episodes.
     */
    fun forSeries(episodes: List<EpisodeEntity>, progress: Collection<PlaybackProgressEntity>): EpisodeAction? {
        if (episodes.isEmpty()) return null
        val ordered = episodes.sortedWith(EpisodeOrder.episodes)
        val byEpisode = progress.associateBy { it.itemId }
        val finished = { e: EpisodeEntity -> byEpisode[e.id]?.let { isCompleted(it.positionMs, it.durationMs) } == true }

        val last = ordered.mapNotNull { e -> byEpisode[e.id]?.let { e to it } }.maxByOrNull { it.second.updatedAt }
        if (last != null) {
            val (episode, saved) = last
            if (isStarted(saved.positionMs, saved.durationMs)) return EpisodeAction.Continue(episode, saved.positionMs, saved.durationMs)
            // Barely begun is not watched: play that episode again. Only a finished one moves on.
            if (!finished(episode)) return EpisodeAction.Play(episode)
            val after = ordered.drop(ordered.indexOf(episode) + 1).firstOrNull { !finished(it) }
            if (after != null) return EpisodeAction.Play(after)
        }
        return EpisodeAction.Play(ordered.firstOrNull { !finished(it) } ?: ordered.first())
    }
}
