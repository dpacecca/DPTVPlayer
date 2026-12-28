package tv.own.owntv.gui

import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

/**
 * Robolectric answers `getBestDateTimePattern` with the skeleton itself, which is not a pattern
 * (`ccc` crashes `SimpleDateFormat`). Java has the same CLDR lookup; it wants the fields in its order.
 */
@Implements(android.text.format.DateFormat::class)
class ShadowBestDatePattern {
    companion object {
        private const val ORDER = "GyQMwEdBhHjCmsvzO"

        /** Java resolves fewer templates than Android; the ones it refuses are plain times. */
        private fun timeOnly(template: String): String = when {
            'h' in template -> "h:mm a"
            'H' in template -> "HH:mm"
            else -> template
        }

        @Implementation
        @JvmStatic
        fun getBestDateTimePattern(locale: Locale, skeleton: String): String {
            val template = skeleton.replace('c', 'E').replace('L', 'M')
                .groupBy { it }
                .entries
                .sortedBy { ORDER.indexOf(it.key) }
                .joinToString("") { it.value.joinToString("") }
            return runCatching {
                DateTimeFormatterBuilder.getLocalizedDateTimePattern(template, IsoChronology.INSTANCE, locale)
            }.getOrElse { timeOnly(template) }
                // SimpleDateFormat here has no stand-alone day name (c), which CLDR answers for a lone "EEE".
                .replace('c', 'E')
        }
    }
}
