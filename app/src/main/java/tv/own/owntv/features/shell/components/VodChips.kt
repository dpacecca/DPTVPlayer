package tv.own.owntv.features.shell.components

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.PaddingValues
import androidx.tv.material3.Text
import tv.own.owntv.ui.components.OwnTVIcon
import tv.own.owntv.ui.stage.StageButton
import tv.own.owntv.ui.stage.StageSurface
import tv.own.owntv.ui.theme.LocalStagePalette
import tv.own.owntv.ui.theme.StageColors
import tv.own.owntv.ui.theme.StageRadii
import tv.own.owntv.ui.theme.mpx
import tv.own.owntv.ui.theme.stageAccent
import tv.own.owntv.ui.theme.stageText

/** One chip of a [VodChipRow]: [selected] is the one chosen now; [dropdown] draws the ▾ of a chip that opens a second row. */
internal data class VodChip(
    val label: String,
    val selected: Boolean,
    val dropdown: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * The Movies / Series filter chips (the Discover row, and the row of services, genres or decades under
 * it). Stage controls: idle on the 6% control fill, the chosen one on the 13% segment fill, the focused
 * one FILLED in the accent. Coming into the row from below or above lands on the chosen chip, as a
 * segmented control does. A long row (every genre) scrolls with focus.
 *
 * [small] is the second row: one step down in height and type.
 */
@Composable
internal fun VodChipRow(
    chips: List<VodChip>,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    start: androidx.compose.ui.unit.Dp = 0.mpx,
    end: androidx.compose.ui.unit.Dp = 0.mpx,
    /** Lets the screen send focus to the chosen chip (▲ out of the toolbar below). */
    chosenFocus: FocusRequester? = null,
) {
    if (chips.isEmpty()) return
    val state = rememberLazyListState()
    val a = stageAccent
    val chosen = chips.indexOfFirst { it.selected }.coerceAtLeast(0)
    val requesters = remember(chips.size, chosenFocus, chosen) {
        List(chips.size) { i -> if (i == chosen && chosenFocus != null) chosenFocus else FocusRequester() }
    }
    // A row that opens with a far chip chosen (the 2000s of Decade) shows it.
    LaunchedEffect(chosen, chips.size) { if (chosen > 0) runCatching { state.animateScrollToItem(chosen) } }
    val height = if (small) 46.mpx else 52.mpx
    val radius = if (small) StageRadii.MenuItem else StageRadii.Tool
    val shape = RoundedCornerShape(radius)
    val segmentOn = LocalStagePalette.current.segmentOn
    LazyRow(
        state = state,
        modifier = modifier
            .focusProperties { onEnter = { runCatching { requesters[chosen].requestFocus() } } }
            .focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(if (small) 10.mpx else 12.mpx),
        contentPadding = PaddingValues(start = start, end = end),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(chips, key = { i, c -> "$i:${c.label}" }) { i, chip ->
            StageSurface(
                onClick = chip.onClick,
                radius = radius,
                modifier = Modifier.height(height).focusRequester(requesters[i]),
                idle = Modifier.background(if (chip.selected) segmentOn else StageColors.ControlFill, shape),
                contentAlignment = Alignment.Center,
            ) { focused ->
                val color = when {
                    focused -> a.onAccent
                    chip.selected -> StageColors.Text
                    else -> StageColors.Muted
                }
                Row(
                    Modifier.padding(horizontal = if (small) 20.mpx else 24.mpx),
                    horizontalArrangement = Arrangement.spacedBy(8.mpx),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        chip.label,
                        style = stageText(if (small) 17 else 19, 700),
                        color = color,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (chip.dropdown) OwnTVIcon(OwnTVIcon.CHEVRON_DOWN, color, Modifier.size(16.mpx))
                }
            }
        }
    }
}

/**
 * The hero's buttons: the first does what the title's watch state says (Play, Continue · 31 min left,
 * Play S2 E5), then [fromStart] when there is something to restart, More info, and My list. Stage
 * buttons: glass at rest, the accent when focused; the first one rests in the accent's tint.
 */
@Composable
internal fun VodHeroActions(
    primary: String,
    primaryTrailing: String?,
    onPrimary: () -> Unit,
    fromStart: String?,
    onFromStart: () -> Unit,
    info: String,
    onInfo: () -> Unit,
    list: String,
    inList: Boolean,
    onList: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.focusGroup(), horizontalArrangement = Arrangement.spacedBy(14.mpx), verticalAlignment = Alignment.CenterVertically) {
        StageButton(
            text = primary, onClick = onPrimary, icon = OwnTVIcon.PLAY, iconFilled = true,
            trailing = primaryTrailing, height = 56.mpx, textSize = 20, tinted = true,
        )
        if (fromStart != null) StageButton(text = fromStart, onClick = onFromStart, icon = OwnTVIcon.HISTORY, height = 56.mpx, textSize = 20)
        StageButton(text = info, onClick = onInfo, icon = OwnTVIcon.INFO, height = 56.mpx, textSize = 20)
        StageButton(text = list, onClick = onList, icon = if (inList) OwnTVIcon.CHECK else OwnTVIcon.ADD, height = 56.mpx, textSize = 20)
    }
}

/** The room the hero's buttons take under its text. */
internal val VodHeroActionsH = 76.mpx

/** "· 1 h 18 min left" / "· 31 min left" for [leftMs] of a film or episode still to watch. */
@Composable
internal fun vodTimeLeft(leftMs: Long): String {
    val minutes = (leftMs / 60_000L).toInt().coerceAtLeast(1)
    return if (minutes >= 60) androidx.compose.ui.res.stringResource(tv.own.owntv.R.string.vod_time_left_hm, minutes / 60, minutes % 60)
    else androidx.compose.ui.res.stringResource(tv.own.owntv.R.string.vod_time_left_m, minutes)
}

/**
 * The room the shell's clock and date take at the top right (64 from the edge, about 330 wide): the chip
 * rows stop short of it, so a long row of services scrolls under nothing instead of under the date.
 */
internal val VodClockRoomW get() = 400.mpx
