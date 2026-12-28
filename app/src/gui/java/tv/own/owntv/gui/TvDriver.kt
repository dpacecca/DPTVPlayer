package tv.own.owntv.gui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetworkCapabilities
import tv.own.owntv.MainActivity
import tv.own.owntv.core.database.dao.ChannelDao
import tv.own.owntv.core.database.dao.HistoryDao
import tv.own.owntv.core.database.dao.SourceDao
import tv.own.owntv.core.database.entity.WatchHistoryEntity
import tv.own.owntv.core.model.MediaType
import tv.own.owntv.core.epg.EpgSourceStore
import tv.own.owntv.core.repository.EpgRepository
import tv.own.owntv.core.settings.SettingsRepository
import tv.own.owntv.core.setup.SourceImporter
import java.io.File
import java.net.URI
import java.time.Duration
import java.util.Locale

/**
 * The remote control and the eyes of a flow: sends key events to the focused window, reads the
 * Compose semantics tree to say what is focused and what is on screen, and takes screenshots.
 */
class TvDriver(
    private val out: File,
    private val crashes: Collection<Throwable>,
) : AutoCloseable {

    private val logFile = File(out, "log.txt")
    private var activity: org.robolectric.android.controller.ActivityController<MainActivity>? = null
    private var shots = 0

    fun log(line: String) = logFile.appendText(line + "\n")

    fun crashed(): List<String> = crashes.map { it.toString() }

    // --- setup -----------------------------------------------------------------------------------

    /** A profile with the fixture playlist and guide, imported by the app's own code. */
    fun seed(fixtures: GuiFixtures, watched: String?) {
        goOnline()
        val koin = GlobalContext.get()
        val settings = koin.get<SettingsRepository>()
        blocking("seed") {
            // The app's own HTTP client ignores the JVM's proxy, so hand it the environment's one.
            // Logos and Sports need it; the fixtures are on loopback, which the app never proxies.
            System.getenv("HTTPS_PROXY")?.let(URI::create)?.takeIf { it.port > 0 }?.let {
                settings.saveProxy(true, it.host, it.port, "", "")
            }
            val importer = koin.get<SourceImporter>()
            val profile = importer.createProfile("Tester", 0, false, null)
            importer.m3u(name = fixtures.name, url = fixtures.playlistUrl)
            val state = importer.state.value
            check(state is SourceImporter.ImportState.Success) { "Playlist import failed: $state" }
            settings.setActiveProfile(profile)
            val guide = koin.get<EpgSourceStore>().add("${fixtures.name} guide", fixtures.guideUrl)
            val programmes = koin.get<EpgRepository>().refreshUrl(guide.id, guide.url, null)
            if (watched != null) {
                val sources = koin.get<SourceDao>().getAllOnce().map { it.id }
                val channels = koin.get<ChannelDao>()
                // "*" is whatever the playlist lists first, so a flow works with any fixtures.
                val channel = checkNotNull(
                    if (watched == "*") channels.snapshotAll(sources, 1).firstOrNull()
                    else sources.firstNotNullOfOrNull { channels.findByName(it, watched) },
                ) { "No channel named $watched to mark as watched" }
                koin.get<HistoryDao>().record(
                    WatchHistoryEntity(profileId = profile, mediaType = MediaType.LIVE, itemId = channel.id),
                )
            }
            log("seeded: ${state.counts} and $programmes guide programmes from ${fixtures.name}")
        }
    }

    /** Robolectric's network is never "validated", which the app reads as being offline. */
    private fun goOnline() {
        val manager = RuntimeEnvironment.getApplication().getSystemService(ConnectivityManager::class.java)
        val capabilities = ShadowNetworkCapabilities.newInstance()
        shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        shadowOf(manager).setNetworkCapabilities(manager.activeNetwork, capabilities)
    }

    fun launch() {
        goOnline()
        // A television is never in touch mode, and the app behaves differently when it is (a search
        // field that can be tapped takes focus as a text field, and initial focus requests can fail).
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        activity = Robolectric.buildActivity(MainActivity::class.java).setup().visible()
        pump(5_000)
    }

    private fun blocking(what: String, block: suspend () -> Unit) {
        val job = GlobalScope.async(Dispatchers.Default) { block() }
        val deadline = System.currentTimeMillis() + 120_000
        while (!job.isCompleted) {
            check(System.currentTimeMillis() < deadline) { "$what did not finish in 120 s" }
            pump(100)
        }
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        job.getCompletionExceptionOrNull()?.let { throw it }
    }

    // --- time and keys ---------------------------------------------------------------------------

    /**
     * Advances the app's clock by [ms]. The real sleep in each slice gives the database and network
     * threads, which do not follow the test clock, a chance to answer.
     */
    fun pump(ms: Long) {
        val looper = shadowOf(Looper.getMainLooper())
        var left = ms
        while (left > 0) {
            looper.idleFor(Duration.ofMillis(minOf(left, STEP_MS)))
            drawFrame()
            Thread.sleep(REAL_SLEEP_MS)
            left -= STEP_MS
        }
    }

    /**
     * A television draws every frame; Robolectric only draws when asked. Compose settles positions
     * while drawing (the guide's rows and the video box depend on it), so without this the screen
     * stays half-updated until the next screenshot.
     */
    private fun drawFrame() {
        if (activity == null) return
        windows().forEach { window ->
            window.viewTreeObserver.dispatchOnPreDraw()
            if (window.width > 0 && window.height > 0) window.draw(frame)
        }
    }

    private val frame = Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888))

    fun press(code: Int, label: String, hold: Boolean = false) {
        val before = focused()
        val down = SystemClock.uptimeMillis()
        send(KeyEvent(down, down, KeyEvent.ACTION_DOWN, code, 0))
        if (hold) {
            pump(600)
            send(KeyEvent(down, SystemClock.uptimeMillis(), KeyEvent.ACTION_DOWN, code, 1, 0, -1, 0, KeyEvent.FLAG_LONG_PRESS))
            pump(100)
        }
        send(KeyEvent(down, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, code, 0))
        pump(SETTLE_MS)
        val after = focused()
        log("$label -> $after" + if (after == before) "   (focus unchanged)" else "")
    }

    private fun send(event: KeyEvent) {
        val windows = windows()
        val target = windows.lastOrNull { it.hasWindowFocus() } ?: windows.last()
        target.dispatchKeyEvent(event)
    }

    // --- reading the screen ----------------------------------------------------------------------

    /** Every window the app has open (activity, dialogs, popups), oldest first. */
    private fun windows(): List<View> {
        val global = Class.forName("android.view.WindowManagerGlobal")
        val instance = global.getMethod("getInstance").invoke(null)
        val field = global.getDeclaredField("mViews").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        return (field.get(instance) as List<View>).toList()
    }

    private fun composeRoots(view: View): List<RootForTest> = when {
        view is RootForTest -> listOf(view)
        view is ViewGroup -> (0 until view.childCount).flatMap { composeRoots(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun nodes(merged: Boolean): List<SemanticsNode> = windows()
        .flatMap(::composeRoots)
        .flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = merged) }

    private fun SemanticsNode.words(): List<String> =
        config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            listOfNotNull(config.getOrNull(SemanticsProperties.EditableText)?.text)

    private fun SemanticsNode.subtreeWords(): List<String> = words() + children.flatMap { it.subtreeWords() }

    /** A panel parked beyond the screen's edge is still composed, so size alone does not make it visible. */
    private fun SemanticsNode.onScreen(): Boolean = boundsInRoot.run {
        width > 0f && height > 0f && right > 0f && bottom > 0f && left < 1920f && top < 1080f
    }

    private fun focusedNode(): SemanticsNode? = nodes(merged = false)
        .lastOrNull { it.config.getOrNull(SemanticsProperties.Focused) == true }

    /** What the remote is on: its texts and position, or a marker when nothing has focus. */
    fun focused(): String {
        val node = focusedNode() ?: return "NO FOCUS"
        val b = node.boundsInRoot
        var words = node.subtreeWords().filter { it.isNotBlank() }
        // The guide's cells and some rows draw their label beside the focus target, not inside it.
        if (words.isEmpty()) {
            words = nodes(merged = false).filter { b.contains(it.boundsInRoot.center) }.flatMap { it.words() }
                .filter { it.isNotBlank() }
        }
        val label = words.joinToString(" | ").take(140)
        return "[$label] @${b.left.toInt()},${b.top.toInt()} ${b.width.toInt()}x${b.height.toInt()}"
    }

    private fun texts(): List<String> = nodes(merged = false).filter { it.onScreen() }.flatMap { it.words() }

    fun isShown(text: String): Boolean = texts().any { it.contains(text, ignoreCase = true) }

    /** Where each node showing [text] is, for a failed expectation. */
    fun where(text: String): String = nodes(merged = false).filter { it.onScreen() }
        .filter { node -> node.words().any { it.contains(text, ignoreCase = true) } }
        .joinToString { "'${it.words().first()}' ${it.boundsInRoot}" }

    fun await(text: String): Boolean {
        repeat(150) {
            if (isShown(text)) return true
            pump(200)
        }
        return false
    }

    fun type(text: String): Boolean {
        val node = focusedNode() ?: return false
        val set = node.config.getOrNull(SemanticsActions.SetText)?.action ?: return false
        set(AnnotatedString(text))
        pump(SETTLE_MS)
        log("type '$text' -> ${focused()}")
        return true
    }

    /** Texts the layout had to cut off, which a viewer on a sofa cannot read in full. */
    private fun cutOff(): List<String> = nodes(merged = false).filter { it.onScreen() }.mapNotNull { node ->
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        val layout = layouts.firstOrNull() ?: return@mapNotNull null
        val cut = (0 until layout.lineCount).any(layout::isLineEllipsized)
        node.words().firstOrNull().takeIf { cut }
    }

    fun logTexts() = log("texts: " + texts().filter { it.isNotBlank() }.joinToString(" | "))

    @OptIn(ExperimentalRoborazziApi::class)
    fun shot(name: String) {
        // Locale.ROOT: the app can switch the process to a language with its own digits.
        val file = File(out, "%02d-%s.png".format(Locale.ROOT, ++shots, name))
        captureScreenRoboImage(file.path)
        log("shot ${file.name}  focus=${focused()}")
        cutOff().distinct().takeIf { it.isNotEmpty() }?.let { log("  cut off: " + it.joinToString(" | ")) }
    }

    override fun close() {
        runCatching { activity?.pause()?.stop()?.destroy() }
        runCatching { stopKoin() }
    }

    private companion object {
        const val STEP_MS = 50L
        const val REAL_SLEEP_MS = 5L
        const val SETTLE_MS = 700L
    }
}
