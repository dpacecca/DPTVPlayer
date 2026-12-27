package tv.own.owntv.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import tv.own.owntv.R
import tv.own.owntv.core.recording.SkipSegment
import tv.own.owntv.ui.components.OwnTVButton
import tv.own.owntv.ui.components.OwnTVButtonStyle

/** An offer to skip the part of a recording that is playing. */
data class SkipPrompt(val kind: SkipSegment.Kind, val onSkip: () -> Unit, val onDismiss: () -> Unit)

/** The segment [positionMs] is in that is worth offering: not turned down, and with enough left to skip. */
fun skipAt(segments: List<SkipSegment>, positionMs: Long, dismissed: Set<SkipSegment>): SkipSegment? =
    segments.firstOrNull { positionMs >= it.startMs && positionMs < it.endMs - MIN_SKIP_MS && it !in dismissed }

private const val MIN_SKIP_MS = 5_000L

@Composable
internal fun SkipPromptCard(prompt: SkipPrompt, focus: FocusRequester, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OwnTVButton(
            stringResource(
                when (prompt.kind) {
                    SkipSegment.Kind.AD -> R.string.sport_skip_ads
                    SkipSegment.Kind.PREGAME -> R.string.sport_skip_pregame
                    SkipSegment.Kind.HALFTIME -> R.string.sport_skip_halftime
                },
            ),
            onClick = prompt.onSkip,
            modifier = Modifier.focusRequester(focus),
            style = OwnTVButtonStyle.PRIMARY,
        )
        OwnTVButton(
            stringResource(R.string.sport_skip_keep_watching),
            onClick = prompt.onDismiss,
            style = OwnTVButtonStyle.SECONDARY,
        )
    }
}
