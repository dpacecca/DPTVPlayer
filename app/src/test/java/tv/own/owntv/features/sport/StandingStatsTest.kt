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
}
