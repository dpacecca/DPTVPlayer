package tv.own.owntv.gui

import android.view.KeyEvent
import java.io.File

/**
 * A flow file: one command per line, `#` starts a comment.
 *
 * ```
 * watched CNN         the profile last watched this channel (* = the first), so the guide starts with it playing
 * unseeded            start with no profile (first run); default is a seeded playlist and guide
 * down | down*5       up down left right ok back menu chup chdown, optionally repeated
 * hold ok             long press
 * wait 1500           let the app run for that many ms
 * await Some text     wait up to 30 s for the text to be on screen
 * expect Some text    fail if the text is not on screen
 * absent Some text    fail if the text is on screen
 * focus Some text     fail if the focused element does not contain the text
 * type some text      enter text into the focused field
 * shot name           screenshot, plus the focused element and any cut-off texts
 * texts               write every text on screen to the log
 * ```
 */
class Flow private constructor(val seeded: Boolean, val watched: String?, private val steps: List<Pair<Int, String>>) {

    /** Runs every step, so one failed expectation still leaves the later screenshots. */
    fun run(tv: TvDriver): List<String> {
        val failures = mutableListOf<String>()
        for ((line, step) in steps) {
            val verb = step.substringBefore(' ')
            val arg = step.substringAfter(' ', "").trim()
            val name = verb.substringBefore('*')
            val times = verb.substringAfter('*', "1").toInt()
            val key = KEYS[name]
            val problem: String? = when {
                key != null -> { repeat(times) { tv.press(key, name) }; null }
                verb == "hold" -> { tv.press(KEYS.getValue(arg), "hold $arg", hold = true); null }
                verb == "wait" -> { tv.pump(arg.toLong()); null }
                verb == "await" -> if (tv.await(arg)) null else "never appeared: $arg"
                verb == "expect" -> if (tv.isShown(arg)) null else "not on screen: $arg"
                verb == "absent" -> if (tv.isShown(arg)) "should not be on screen: $arg at ${tv.where(arg)}" else null
                verb == "focus" -> tv.focused().let { if (it.contains(arg, true)) null else "focus is '$it', not '$arg'" }
                verb == "type" -> if (tv.type(arg)) null else "nothing focused accepts text"
                verb == "shot" -> { tv.shot(arg); null }
                verb == "texts" -> { tv.logTexts(); null }
                else -> "unknown command: $step"
            }
            if (problem != null) {
                failures += "line $line: $problem"
                tv.log("FAIL line $line: $problem")
                tv.shot("fail-line-$line")
            }
        }
        tv.crashed().forEach { failures += "uncaught exception: $it" }
        return failures
    }

    companion object {
        private val KEYS = mapOf(
            "up" to KeyEvent.KEYCODE_DPAD_UP,
            "down" to KeyEvent.KEYCODE_DPAD_DOWN,
            "left" to KeyEvent.KEYCODE_DPAD_LEFT,
            "right" to KeyEvent.KEYCODE_DPAD_RIGHT,
            "ok" to KeyEvent.KEYCODE_DPAD_CENTER,
            "back" to KeyEvent.KEYCODE_BACK,
            "menu" to KeyEvent.KEYCODE_MENU,
            "chup" to KeyEvent.KEYCODE_CHANNEL_UP,
            "chdown" to KeyEvent.KEYCODE_CHANNEL_DOWN,
        )

        fun parse(file: File): Flow {
            val lines = file.readLines()
                .mapIndexed { i, raw -> i + 1 to raw.substringBefore('#').trim() }
                .filter { it.second.isNotEmpty() }
            return Flow(
                seeded = lines.none { it.second == "unseeded" },
                watched = lines.firstOrNull { it.second.startsWith("watched ") }?.second?.substringAfter(' '),
                steps = lines.filter { it.second != "unseeded" && !it.second.startsWith("watched ") },
            )
        }
    }
}
