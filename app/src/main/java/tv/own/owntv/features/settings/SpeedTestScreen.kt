package tv.own.owntv.features.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.androidx.compose.koinViewModel
import tv.own.owntv.R
import tv.own.owntv.core.network.SpeedPhase
import tv.own.owntv.ui.components.OwnTVIcon
import java.text.NumberFormat

/** This screen's rows as Settings search finds them. */
internal val SPEED_TEST_SEARCH_ROWS: List<Int> = listOf(R.string.settings_speed_test_run, R.string.settings_speed_test_latency, R.string.settings_speed_test_download, R.string.settings_speed_test_upload)

/**
 * Network → Speed test: latency, download and upload of the connection this app uses (so a proxy or custom
 * DNS set in Settings counts), measured against Cloudflare's public speed-test servers.
 */
@Composable
fun SpeedTestScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val vm: SpeedTestViewModel = koinViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val rowsFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { rowsFocus.requestFocus() } }

    val about = stringResource(R.string.settings_speed_test_about)
    val notTested = stringResource(R.string.settings_speed_test_not_tested)
    // One decimal, in the language's own number format.
    val number = remember { NumberFormat.getNumberInstance().apply { minimumFractionDigits = 1; maximumFractionDigits = 1 } }
    val downloadText = state.result.downloadMbps?.let { stringResource(R.string.settings_speed_test_mbps, number.format(it)) } ?: notTested
    val uploadText = state.result.uploadMbps?.let { stringResource(R.string.settings_speed_test_mbps, number.format(it)) } ?: notTested
    val live = number.format(state.live ?: 0.0)
    val status: String = when {
        state.failed -> stringResource(R.string.settings_speed_test_failed)
        state.running && state.phase == SpeedPhase.DOWNLOAD -> stringResource(R.string.settings_speed_test_measuring_download, live)
        state.running && state.phase == SpeedPhase.UPLOAD -> stringResource(R.string.settings_speed_test_measuring_upload, live)
        state.running -> stringResource(R.string.settings_speed_test_measuring_latency)
        state.finished -> stringResource(R.string.settings_speed_test_done)
        else -> about
    }

    StageFullPage(
        parents = listOf(stringResource(R.string.settings_group_app)),
        title = stringResource(R.string.settings_speed_test),
        count = pluralStringResource(R.plurals.settings_setting_count, 5, 5),
        onBack = onBack,
        modifier = modifier,
        rowsFocus = rowsFocus,
    ) {
        val runTitle = stringResource(if (state.running) R.string.settings_speed_test_stop else R.string.settings_speed_test_run)
        StageSettingRow(
            icon = OwnTVIcon.REFRESH,
            title = runTitle,
            desc = status,
            value = null,
            onClick = { vm.toggle() },
            help = SettingHelp(runTitle, about, hints = settingHints(null, pinnable = false)),
        )
        val latencyTitle = stringResource(R.string.settings_speed_test_latency)
        val latency = state.result.pingMs?.let { ping ->
            state.result.jitterMs?.let { stringResource(R.string.settings_speed_test_latency_value, ping, it) }
                ?: stringResource(R.string.settings_speed_test_ping_value, ping)
        } ?: notTested
        StageSettingRow(
            icon = OwnTVIcon.CLOCK, title = latencyTitle, desc = stringResource(R.string.settings_speed_test_latency_desc),
            value = SettingValue.Action(latency), onClick = { vm.toggle() },
            help = SettingHelp(latencyTitle, stringResource(R.string.settings_speed_test_latency_desc), hints = settingHints(null, pinnable = false)),
        )
        val downTitle = stringResource(R.string.settings_speed_test_download)
        StageSettingRow(
            icon = OwnTVIcon.DOWNLOADS, title = downTitle, desc = stringResource(R.string.settings_speed_test_download_desc),
            value = SettingValue.Action(downloadText), onClick = { vm.toggle() },
            help = SettingHelp(downTitle, stringResource(R.string.settings_speed_test_download_desc), hints = settingHints(null, pinnable = false)),
        )
        val upTitle = stringResource(R.string.settings_speed_test_upload)
        StageSettingRow(
            icon = OwnTVIcon.TREND, title = upTitle, desc = stringResource(R.string.settings_speed_test_upload_desc),
            value = SettingValue.Action(uploadText), onClick = { vm.toggle() },
            help = SettingHelp(upTitle, stringResource(R.string.settings_speed_test_upload_desc), hints = settingHints(null, pinnable = false)),
        )
        val needTitle = stringResource(R.string.settings_speed_test_needs)
        StageSettingRow(
            icon = OwnTVIcon.INFO, title = needTitle, desc = stringResource(R.string.settings_speed_test_needs_desc),
            value = null, onClick = {},
            help = SettingHelp(needTitle, stringResource(R.string.settings_speed_test_needs_desc), hints = settingHints(null, pinnable = false)),
        )
    }
}
