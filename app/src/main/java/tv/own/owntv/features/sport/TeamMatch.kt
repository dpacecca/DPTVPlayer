package tv.own.owntv.features.sport

import java.text.Normalizer

/**
 * Which row of a league table is a fixture's team. A league's fixtures and its table can come from
 * different sources (Tribe fixtures, ESPN tables) that spell a team differently: "VfB Stuttgart" and
 * "Stuttgart", "Brighton & Hove Albion" and "Brighton", "Jacksonville Jaguars" and "Jaguars". Matching
 * by exact name or code alone missed about one row in eight.
 *
 * A pair is scored, strongest first, and only the best-scoring rows of a table count: a weaker match
 * must never highlight a second team ("Paris FC" is also a word-subset of "Paris Saint-Germain",
 * and two teams can share a code).
 *
 * Pure (no Android), so it is unit-tested.
 */
internal object TeamMatch {
    private const val Exact = 5
    private const val SameWords = 4
    private const val SameCode = 3
    private const val SubsetOfWords = 2

    /** Club-type words that carry no identity ("FC", "AS", "VfB", "OGC"), left out when comparing names. */
    private val Noise = setOf(
        "fc", "cf", "afc", "ac", "as", "ssc", "sc", "sv", "fsv", "fk", "vfb", "vfl", "tsg", "ogc",
        "rc", "rcd", "ud", "cd", "ca", "cp", "us", "ss", "club", "calcio", "the", "1", "de", "la", "le",
    )

    private val Accents = Regex("\\p{Mn}+")
    private val Words = Regex("[a-z0-9]+")

    /** The identifying words of a team name: lower case, no accents, "&" as "and", club-type words dropped. */
    fun words(name: String): Set<String> {
        val plain = Accents.replace(Normalizer.normalize(name, Normalizer.Form.NFD), "")
            .lowercase()
            .replace("&", " and ")
        val all = Words.findAll(plain).map { it.value }.toList()
        val kept = all.filter { it !in Noise }
        return (kept.ifEmpty { all }).toSet()
    }

    /** How well a table row (name, code) is the team (name, code): 0 when it is not. */
    fun score(rowName: String, rowCode: String, teamName: String, teamCode: String): Int {
        if (rowName.equals(teamName, ignoreCase = true)) return Exact
        val a = words(rowName)
        val b = words(teamName)
        if (a.isEmpty() || b.isEmpty()) return 0
        if (a == b) return SameWords
        if (rowCode.isNotBlank() && rowCode == teamCode) return SameCode
        return if (a.containsAll(b) || b.containsAll(a)) SubsetOfWords else 0
    }

    /** The rows of [rows] that are [team]: those with the best score, none when nothing matches. */
    fun bestRows(rows: List<StandingRow>, team: SportTeam?): List<StandingRow> {
        if (team == null) return emptyList()
        val scored = rows.map { it to score(it.teamName, it.teamAbbrev, team.name, team.abbreviation) }
        val top = scored.maxOfOrNull { it.second } ?: 0
        return if (top == 0) emptyList() else scored.filter { it.second == top }.map { it.first }
    }
}
