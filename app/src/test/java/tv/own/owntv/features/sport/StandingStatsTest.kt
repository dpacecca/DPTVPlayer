package tv.own.owntv.features.sport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which ESPN standings columns are left out of a table. */
class StandingStatsTest {

    @Test
    fun `a cricket table drops the rank, runs-for, runs-against and total columns`() {
        for (header in listOf("R", "FOR", "Against", "Total")) assertTrue(header, StandingStats.hidden("cricket", header))
    }

    @Test
    fun `a cricket table keeps what a cricket table reads`() {
        for (header in listOf("M", "W", "L", "N/R", "PT", "T", "NRR")) assertFalse(header, StandingStats.hidden("cricket", header))
    }

    @Test
    fun `other sports keep every column`() {
        for (sport in listOf("soccer", "football", "basketball", "baseball")) {
            for (header in listOf("R", "FOR", "Against", "Total", "W")) assertFalse("$sport $header", StandingStats.hidden(sport, header))
        }
    }

    @Test
    fun `the cricket columns of Big Bash League leave seven`() {
        val espn = listOf("R", "M", "W", "L", "N/R", "PT", "T", "NRR", "FOR", "Against", "Total")
        assertEquals(listOf("M", "W", "L", "N/R", "PT", "T", "NRR"), espn.filterNot { StandingStats.hidden("cricket", it) })
    }

    @Test
    fun `a hockey table leads with games, wins and losses whatever order ESPN sends`() {
        val espn = listOf(
            "otLosses", "differential", "gamesBehind", "gamesPlayed", "losses", "playoffSeed", "pointDifferential",
            "points", "pointsAgainst", "pointsFor", "streak", "wins",
        )
        assertEquals(
            listOf("gamesPlayed", "wins", "losses", "otLosses", "pointsFor", "pointsAgainst", "pointDifferential", "points"),
            StandingStats.order("hockey", espn).map { espn[it] },
        )
    }

    @Test
    fun `a sport without an order, or a table it does not fit, keeps the source's columns`() {
        assertEquals(listOf(0, 1, 2), StandingStats.order("cricket", listOf("a", "b", "c")))
        assertEquals(listOf(0, 1, 2), StandingStats.order("hockey", listOf("wins", "x", "y")))
    }
}
