package tv.own.owntv.features.sport

import androidx.annotation.StringRes
import java.util.Locale
import tv.own.owntv.R

/**
 * A broadcast language a user channel can be in, inferred from the two-letter country tag a provider
 * puts at the start of the name ("DE: SKY SPORT…", "UK| SKY SPORTS…", "SG: HUB PREMIER 1").
 *
 * A provider's country tag is not the audio language 1:1 — Germany/Austria/Switzerland all carry
 * German, the UK/US/Singapore all carry English — which is why several countries map to one
 * [SportLanguage] (see [SportLanguages.CountryLanguages]).
 */
enum class SportLanguage(@StringRes val labelRes: Int) {
    GERMAN(R.string.sport_language_german),
    ENGLISH(R.string.sport_language_english),
    SPANISH(R.string.sport_language_spanish),
    PORTUGUESE(R.string.sport_language_portuguese),
    FRENCH(R.string.sport_language_french),
    // v2.2.0: the other feeds providers carry, so they can be shown or hidden by name.
    ITALIAN(R.string.sport_language_italian),
    DUTCH(R.string.sport_language_dutch),
    POLISH(R.string.sport_language_polish),
    TURKISH(R.string.sport_language_turkish),
    ARABIC(R.string.sport_language_arabic),
    GREEK(R.string.sport_language_greek),
    ALBANIAN(R.string.sport_language_albanian),
    BALKAN(R.string.sport_language_balkan),
    RUSSIAN(R.string.sport_language_russian),
    ROMANIAN(R.string.sport_language_romanian),
}

/**
 * Pure, stateless helpers that turn a provider's channel-name country tag into a [SportLanguage] and
 * filter the Sports-Hub channel matches by the viewer's preferred languages.
 *
 * The tag is the leading two-letter code followed by a separator — "DE:", "DE|", "UK |", "FR/". A
 * name with no such tag is left alone; with a filter active, a tag naming any other language is
 * dropped, so a German-only viewer no longer sees the Italian, Albanian or Serbian feeds of the
 * same match. The user picks the languages once (see `SportsPrefs` / the Sport settings).
 *
 * Like [SportNameMatch], everything here is dependency-free and unit-testable without Android.
 */
object SportLanguages {

    /** Display order in the picker and in the "Language: …" label. */
    val order: List<SportLanguage> = listOf(
        SportLanguage.GERMAN,
        SportLanguage.ENGLISH,
        SportLanguage.SPANISH,
        SportLanguage.PORTUGUESE,
        SportLanguage.FRENCH,
        SportLanguage.ITALIAN,
        SportLanguage.DUTCH,
        SportLanguage.POLISH,
        SportLanguage.TURKISH,
        SportLanguage.ARABIC,
        SportLanguage.GREEK,
        SportLanguage.ALBANIAN,
        SportLanguage.BALKAN,
        SportLanguage.RUSSIAN,
        SportLanguage.ROMANIAN,
    )

    /** The language code of each language a viewer's app can be set to. */
    private val ByLocale = mapOf(
        "de" to SportLanguage.GERMAN, "en" to SportLanguage.ENGLISH, "es" to SportLanguage.SPANISH,
        "pt" to SportLanguage.PORTUGUESE, "fr" to SportLanguage.FRENCH, "it" to SportLanguage.ITALIAN,
        "nl" to SportLanguage.DUTCH, "pl" to SportLanguage.POLISH, "tr" to SportLanguage.TURKISH,
        "ar" to SportLanguage.ARABIC, "el" to SportLanguage.GREEK, "sq" to SportLanguage.ALBANIAN,
        "sr" to SportLanguage.BALKAN, "hr" to SportLanguage.BALKAN, "bs" to SportLanguage.BALKAN,
        "ru" to SportLanguage.RUSSIAN, "ro" to SportLanguage.ROMANIAN,
    )

    /**
     * The first-run filter: the language of [locale], or no filter when the list has none for it.
     * An empty set means "all languages".
     */
    fun defaultFor(locale: Locale = Locale.getDefault()): Set<SportLanguage> = setOfNotNull(ByLocale[locale.language])

    /**
     * The country tag at the start of [channelName], upper-cased, or null when there is none. Only a
     * two-letter code immediately followed by a separator counts ([CountryTag]).
     */
    fun countryCodeOf(channelName: String): String? =
        CountryTag.find(channelName)?.groupValues?.get(1)?.uppercase(Locale.ROOT)

    /** The [SportLanguage] a country tag stands for, or null when the tag is not a known country. */
    fun languageOfCountry(countryCode: String): SportLanguage? =
        CountryLanguages[countryCode.uppercase(Locale.ROOT)]

    /** Convenience: the language of a channel name, or null when it has no recognisable tag. */
    fun languageOfChannel(channelName: String): SportLanguage? =
        countryCodeOf(channelName)?.let(::languageOfCountry)

    /**
     * The channels to show for the chosen [languages]. A country tag at the start of the provider's
     * name says what language a feed is in; channels of a chosen language come first. A channel with
     * no mark at all ("SKY SPORT 1") says nothing about its language, so it stays, after them. One
     * with another country's tag, or a mark that is no country ("VIP:", "8K:"), is dropped: those are
     * foreign feeds often enough that they must not take the places. If nothing would be left, the
     * full list is returned, so the pane is never empty.
     *
     * Exact per-event channels ([ChannelMatch.isExact] — the name itself carries both sides, e.g. a
     * tennis PPV named for the duel) always survive: they are the event itself, not a
     * foreign-language feed of it.
     */
    fun filter(
        matches: List<ChannelMatch>,
        languages: Set<SportLanguage>,
        hidden: Set<SportLanguage> = emptySet(),
    ): List<ChannelMatch> {
        // Hidden languages (v2.2.0) go first and for good: no exact-event exception, and no
        // never-empty fallback brings them back.
        val visible = if (hidden.isEmpty()) matches else matches.filter { languageOfChannel(it.providerName) !in hidden }
        if (languages.isEmpty()) return visible
        // Channels that say they are in a chosen language come first, then those that say nothing.
        val (chosen, rest) = visible.partition { it.isExact || keeps(it.providerName, languages) }
        val kept = chosen + rest.filter { !isMarked(it.providerName) }
        return kept.ifEmpty { visible }
    }

    private fun keeps(channelName: String, languages: Set<SportLanguage>): Boolean {
        val code = countryCodeOf(channelName) ?: return false
        val language = languageOfCountry(code) ?: return false
        return language in languages
    }

    /** Whether the name opens with a provider's mark, a country's or another ("VIP:", "8K|"). */
    private fun isMarked(channelName: String): Boolean = Mark.containsMatchIn(channelName)

    private val Mark = Regex("""^\s*[A-Za-z0-9+]{2,5}\s*[:|/]""")

    /** "DE:", "DE|", "UK |", "FR/" — a two-letter code and a separator at the very start. */
    private val CountryTag = Regex("""^\s*([A-Za-z]{2})\s*[:|/]\s*""")

    /**
     * Country tag → language. Codes follow IPTV convention rather than strict ISO: providers write
     * "UK" where ISO says "GB", and Singapore ("SG") is an English feed. Extend this map — not the
     * enum — when a new country turns up; a code that is not here is a language the app cannot place,
     * and its channels are dropped while a filter is active (see [filter]).
     */
    private val CountryLanguages: Map<String, SportLanguage> = mapOf(
        // German
        "DE" to SportLanguage.GERMAN,
        "AT" to SportLanguage.GERMAN,
        "CH" to SportLanguage.GERMAN,
        // English
        "UK" to SportLanguage.ENGLISH,
        "GB" to SportLanguage.ENGLISH,
        "US" to SportLanguage.ENGLISH,
        "SG" to SportLanguage.ENGLISH,
        "IE" to SportLanguage.ENGLISH,
        "AU" to SportLanguage.ENGLISH,
        "NZ" to SportLanguage.ENGLISH,
        "CA" to SportLanguage.ENGLISH,
        "ZA" to SportLanguage.ENGLISH,
        // Spanish
        "ES" to SportLanguage.SPANISH,
        "MX" to SportLanguage.SPANISH,
        "AR" to SportLanguage.SPANISH,
        "CO" to SportLanguage.SPANISH,
        "CL" to SportLanguage.SPANISH,
        "PE" to SportLanguage.SPANISH,
        "VE" to SportLanguage.SPANISH,
        "UY" to SportLanguage.SPANISH,
        // Portuguese
        "PT" to SportLanguage.PORTUGUESE,
        "BR" to SportLanguage.PORTUGUESE,
        // French
        "FR" to SportLanguage.FRENCH,
        "BE" to SportLanguage.FRENCH,
        // Italian
        "IT" to SportLanguage.ITALIAN,
        "SM" to SportLanguage.ITALIAN,
        // Dutch
        "NL" to SportLanguage.DUTCH,
        // Polish
        "PL" to SportLanguage.POLISH,
        // Turkish
        "TR" to SportLanguage.TURKISH,
        // Arabic ("AR" stays Argentina, above)
        "SA" to SportLanguage.ARABIC,
        "AE" to SportLanguage.ARABIC,
        "QA" to SportLanguage.ARABIC,
        "KW" to SportLanguage.ARABIC,
        "BH" to SportLanguage.ARABIC,
        "OM" to SportLanguage.ARABIC,
        "JO" to SportLanguage.ARABIC,
        "LB" to SportLanguage.ARABIC,
        "IQ" to SportLanguage.ARABIC,
        "EG" to SportLanguage.ARABIC,
        "MA" to SportLanguage.ARABIC,
        "DZ" to SportLanguage.ARABIC,
        "TN" to SportLanguage.ARABIC,
        // Greek
        "GR" to SportLanguage.GREEK,
        "CY" to SportLanguage.GREEK,
        // Albanian
        "AL" to SportLanguage.ALBANIAN,
        "XK" to SportLanguage.ALBANIAN,
        // Serbian, Croatian, Bosnian, Slovenian, Montenegrin, Macedonian
        "RS" to SportLanguage.BALKAN,
        "HR" to SportLanguage.BALKAN,
        "BA" to SportLanguage.BALKAN,
        "SI" to SportLanguage.BALKAN,
        "ME" to SportLanguage.BALKAN,
        "MK" to SportLanguage.BALKAN,
        "YU" to SportLanguage.BALKAN,
        // Russian
        "RU" to SportLanguage.RUSSIAN,
        "BY" to SportLanguage.RUSSIAN,
        // Romanian
        "RO" to SportLanguage.ROMANIAN,
        "MD" to SportLanguage.ROMANIAN,
    )
}
