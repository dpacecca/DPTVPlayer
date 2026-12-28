package tv.own.owntv.gui

import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Runs one `.flow` file against the whole app: real Application, DI, database and Compose UI, driven
 * with remote-control keys on a 1080p TV screen. See docs/GUI-TESTING.md.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [36],
    qualifiers = "w960dp-h540dp-land-television-xhdpi-keyshidden-nokeys-dpad",
    shadows = [ShadowBestDatePattern::class],
)
class GuiFlowTest {

    @Test
    fun runFlow() {
        val flowFile = File(
            System.getProperty("gui.flow")
                ?: error("Pass the flow file with -Pgui.flow=<path> (see docs/GUI-TESTING.md)"),
        )
        val flow = Flow.parse(flowFile)
        val out = File(System.getProperty("gui.out"), flowFile.nameWithoutExtension).apply {
            deleteRecursively()
            mkdirs()
        }
        GuiFixtures(System.getProperty("gui.fixtures").orEmpty()).use { fixtures ->
            TvDriver(out, crashes).use { tv ->
                if (flow.seeded) tv.seed(fixtures)
                tv.launch()
                val failures = flow.run(tv)
                assertTrue(
                    "Flow ${flowFile.name} failed (log: ${File(out, "log.txt")}):\n" + failures.joinToString("\n"),
                    failures.isEmpty(),
                )
            }
        }
    }

    companion object {
        private val crashes = ConcurrentLinkedQueue<Throwable>()

        /**
         * Installed before the Application exists: the app's CrashRecorder chains to the handler it
         * finds, and with none it calls `exitProcess`, which kills the test JVM without a message.
         */
        @BeforeClass
        @JvmStatic
        fun recordCrashes() {
            Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                System.err.println("Uncaught on ${thread.name}: ${error.stackTraceToString()}")
                crashes.add(error)
            }
        }
    }
}
