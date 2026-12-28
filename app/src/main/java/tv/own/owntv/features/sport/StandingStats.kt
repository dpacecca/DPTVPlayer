package tv.own.owntv.features.sport

/**
 * Which of ESPN's standings columns a table does not show. ESPN's cricket table carries a rank column
 * ("R", the row's own number again), the runs for and against ("FOR", "Against") and a blank "Total";
 * the table is eight columns wide, and what is left (M W L N/R PT T NRR) is what a cricket table reads.
 *
 * Pure (no Android), so it is unit-tested.
 */
internal object StandingStats {
    private val CricketHidden = setOf("R", "FOR", "Against", "Total")

    private val Rugby = listOf(
        "gamesPlayed", "gamesWon", "gamesDrawn", "gamesLost", "pointsFor", "pointsAgainst", "pointsDifference", "points",
    )

    /** ESPN's stat names in the order a table reads; it sends them in no useful order, and only eight fit. */
    private val Columns = mapOf(
        "hockey" to listOf(
            "gamesPlayed", "wins", "losses", "otLosses", "pointsFor", "pointsAgainst", "pointDifferential", "points",
        ),
        "basketball" to listOf(
            "wins", "losses", "winPercent", "gamesBehind", "avgPointsFor", "avgPointsAgainst", "differential", "streak",
        ),
        "football" to listOf(
            "wins", "losses", "ties", "winPercent", "pointsFor", "pointsAgainst", "pointDifferential", "streak",
        ),
        "baseball" to listOf(
            "wins", "losses", "winPercent", "gamesBehind", "pointsFor", "pointsAgainst", "pointDifferential", "streak",
        ),
        "soccer" to listOf(
            "gamesPlayed", "wins", "ties", "losses", "pointsFor", "pointsAgainst", "pointDifferential", "points",
        ),
        "rugby" to Rugby,
        "rugby-league" to Rugby,
    )

    /**
     * The positions of [names] in the order [sport]'s table shows them. A sport without an order, or a table
     * that has too few of its stats, keeps every column as the source sent it.
     */
    fun order(sport: String, names: List<String>): List<Int> {
        val wanted = Columns[sport].orEmpty().map { names.indexOf(it) }.filter { it >= 0 }
        return if (wanted.size >= MinKnown) wanted else names.indices.toList()
    }

    private const val MinKnown = 4

    /** True when the stat headed [header] is left out of [sport]'s table. */
    fun hidden(sport: String, header: String): Boolean = sport == "cricket" && header in CricketHidden
}
