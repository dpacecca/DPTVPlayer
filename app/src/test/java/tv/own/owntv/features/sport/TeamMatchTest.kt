package tv.own.owntv.features.sport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which table row is a fixture's team when the fixtures and the table come from different sources. */
class TeamMatchTest {

    private fun row(name: String, code: String) = StandingRow(rank = "1", teamName = name, teamAbbrev = code, logoUrl = null, stats = emptyList())

    private fun team(name: String, code: String) =
        SportTeam(id = name, name = name, abbreviation = code, logoUrl = null, colorHex = null, score = null, winner = false, homeAway = "home")

    private fun names(rows: List<StandingRow>) = rows.map { it.teamName }

    @Test
    fun `names that differ by a club prefix or a city still match`() {
        // (table row from ESPN, fixture team from Tribe), taken from the live feeds.
        val pairs = listOf(
            row("FC Augsburg", "FCA") to team("Augsburg", "AUG"),
            row("VfB Stuttgart", "VFB") to team("Stuttgart", "STU"),
            row("FC Cologne", "KOE") to team("Cologne", "COL"),
            row("TSG Hoffenheim", "TSG") to team("Hoffenheim", "HOF"),
            row("1. FC Union Berlin", "FCU") to team("Union Berlin", "UNI"),
            row("Brighton & Hove Albion", "BHA") to team("Brighton", "BRI"),
            row("Athletic Club", "ATH") to team("Athletic Bilbao", "BIL"),
            row("Deportivo", "DEP") to team("Deportivo La Coruna", "COR"),
            row("AS Roma", "ROMA") to team("Roma", "ROM"),
            row("Nice", "NICE") to team("OGC Nice", "NIC"),
            row("Le Havre AC", "HAC") to team("Le Havre", "HAV"),
            row("Sporting CP", "SCP") to team("Sporting Lisbon", "SPO"),
            row("Jacksonville Jaguars", "JAX") to team("Jaguars", "JAC"),
            row("Washington Commanders", "WSH") to team("Commanders", "WAS"),
            row("New York Knicks", "NY") to team("Knicks", "NYK"),
            row("Golden State Warriors", "GS") to team("Warriors", "GSW"),
        )
        for ((r, t) in pairs) assertEquals("${r.teamName} / ${t.name}", listOf(r), TeamMatch.bestRows(listOf(r), t))
    }

    @Test
    fun `accents, ampersands and case do not matter`() {
        assertTrue(TeamMatch.score("Borussia Mönchengladbach", "BMG", "Borussia Monchengladbach", "MGL") > 0)
        assertTrue(TeamMatch.score("Brighton & Hove Albion", "BHA", "Brighton and Hove Albion", "BRI") > 0)
        assertTrue(TeamMatch.score("ARSENAL", "ARS", "arsenal", "ARS") > 0)
    }

    @Test
    fun `a team that is only a word-subset of another is not highlighted when its own row exists`() {
        val rows = listOf(row("Paris Saint-Germain", "PSG"), row("Paris FC", "PAR"))
        assertEquals(listOf("Paris FC"), names(TeamMatch.bestRows(rows, team("Paris FC", "PAR"))))
        assertEquals(listOf("Paris Saint-Germain"), names(TeamMatch.bestRows(rows, team("Paris Saint-Germain", "PSG"))))
    }

    @Test
    fun `a shared code never beats the team's own name`() {
        // Tribe's code for Rayo Vallecano is VAL, which is Valencia's code in the table.
        val rows = listOf(row("Valencia", "VAL"), row("Rayo Vallecano", "RAY"))
        assertEquals(listOf("Rayo Vallecano"), names(TeamMatch.bestRows(rows, team("Rayo Vallecano", "VAL"))))
        // Tribe's code for Manchester United is MUN, which is Bayern Munich's code in the table.
        val league = listOf(row("Bayern Munich", "MUN"), row("Manchester United", "MAN"))
        assertEquals(listOf("Manchester United"), names(TeamMatch.bestRows(league, team("Manchester United", "MUN"))))
    }

    @Test
    fun `a matching code beats a lone shared word`() {
        // "Inter Milan" shares the word "milan" with "AC Milan", but its code INT is Internazionale's.
        val rows = listOf(row("AC Milan", "MIL"), row("Internazionale", "INT"))
        assertEquals(listOf("Internazionale"), names(TeamMatch.bestRows(rows, team("Inter Milan", "INT"))))
    }

    @Test
    fun `different teams with a common word do not match`() {
        assertEquals(0, TeamMatch.score("Real Madrid", "RMA", "Real Sociedad", "RSO"))
        assertEquals(0, TeamMatch.score("Manchester City", "MCI", "Manchester United", "MUN"))
        assertEquals(0, TeamMatch.score("Viking FK", "VFK", "Vikingur Reykjavik", "VIK"))
    }

    @Test
    fun `a team that is not in the table matches nothing`() {
        val rows = listOf(row("Arsenal", "ARS"), row("Chelsea", "CHE"))
        assertEquals(emptyList<StandingRow>(), TeamMatch.bestRows(rows, team("Celtic", "CEL")))
        assertEquals(emptyList<StandingRow>(), TeamMatch.bestRows(rows, null))
    }
}
