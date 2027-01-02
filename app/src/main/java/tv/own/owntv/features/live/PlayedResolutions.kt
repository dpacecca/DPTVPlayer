package tv.own.owntv.features.live

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tv.own.owntv.core.database.entity.ChannelEntity
import tv.own.owntv.core.model.MediaType
import tv.own.owntv.core.player.enginePinKey

/**
 * The resolution each live channel actually played at on this device, shown as a tag in the channel list
 * and the guide. Providers often say nothing, or say it wrong; DPTVServer only tags the channels its
 * admin has scanned. Keyed like the engine pins (playlist, type, the provider's id), so it survives syncs.
 */
internal class PlayedResolutions private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val _labels = MutableStateFlow(prefs.all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap())
    val labels: StateFlow<Map<String, String>> = _labels.asStateFlow()

    /** Remembers [label] for [key]; a key that is not a live channel's (a film, an archive) is ignored. */
    fun record(key: String?, label: String?, capped: Boolean) {
        if (key == null || label == null || !key.contains(LIVE_PART)) return
        val kept = PlayedResolutionRules.keep(_labels.value[key], label, capped)
        if (kept == _labels.value[key]) return
        prefs.edit().putString(key, kept).apply()
        _labels.value = _labels.value + (key to kept)
    }

    companion object {
        private const val FILE = "played_resolutions"
        private val LIVE_PART = ":${MediaType.LIVE.name}:"

        @Volatile private var instance: PlayedResolutions? = null

        fun get(context: Context): PlayedResolutions =
            instance ?: synchronized(this) { instance ?: PlayedResolutions(context.applicationContext).also { instance = it } }
    }
}

/** What is kept and what is shown, apart from Android so it can be checked on its own. */
internal object PlayedResolutionRules {
    /** Heights a capped preview may not pull a better reading down to (the preview's 720p limit). */
    private val CAPPED = setOf("720p", "480p")
    private val ORDER = listOf("480p", "720p", "1080p", "1440p", "4K")

    /** A resolution the name already states in brackets: DPTVServer's own tag, or the provider's. */
    private val NAMED = Regex("""[\[(](?:\d{3,4}[pi]|4K|UHD|FHD|HD|SD)[\])]""", RegexOption.IGNORE_CASE)

    /** The newest reading wins, except a [capped] preview reading lower than what full screen has shown. */
    fun keep(stored: String?, played: String, capped: Boolean): String =
        if (capped && stored != null && played in CAPPED && ORDER.indexOf(stored) > ORDER.indexOf(played)) stored else played

    /** [played] when the row does not already say it: not in the [name]'s brackets, not among its [tags]. */
    fun toShow(played: String?, name: String, tags: List<String>): String? =
        played?.takeIf { p -> !NAMED.containsMatchIn(name) && tags.none { it.equals(p, ignoreCase = true) } }
}

/** The tag a channel's row adds from the last time it played here; null when there is none to add. */
@Composable
internal fun playedResolutionTag(channel: ChannelEntity, tags: List<String> = emptyList()): String? {
    val labels by PlayedResolutions.get(LocalContext.current).labels.collectAsStateWithLifecycle()
    val key = enginePinKey(channel.sourceId, MediaType.LIVE.name, channel.remoteId) ?: return null
    return PlayedResolutionRules.toShow(labels[key], channel.name, tags)
}
