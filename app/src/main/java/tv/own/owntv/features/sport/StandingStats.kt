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

    /** True when the stat headed [header] is left out of [sport]'s table. */
    fun hidden(sport: String, header: String): Boolean = sport == "cricket" && header in CricketHidden
}
