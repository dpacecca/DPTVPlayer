package tv.own.owntv.core.migrate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LegacyNamesTest {
    @get:Rule val temp = TemporaryFolder()

    private val stores by lazy { temp.newFolder("datastore") }
    private val prefs by lazy { temp.newFolder("shared_prefs") }
    private val databases by lazy { temp.newFolder("databases") }

    private fun File.put(name: String, text: String) = resolve(name).writeText(text)
    private fun File.get(name: String) = resolve(name).readText()
    private fun run() = LegacyNames.moveFiles(stores, prefs, databases)

    @Test
    fun `stores, preferences and the database keep their contents under the new names`() {
        stores.put("owntv_settings.preferences_pb", "settings")
        prefs.put("owntv_locale.xml", "locale")
        databases.put("owntv.db", "library")
        databases.put("owntv.db-wal", "recent")
        databases.put("owntv.db-shm", "index")

        run()

        assertEquals("settings", stores.get("dptv_settings.preferences_pb"))
        assertEquals("locale", prefs.get("dptv_locale.xml"))
        assertEquals("library", databases.get("dptvplayer.db"))
        assertEquals("recent", databases.get("dptvplayer.db-wal"))
        assertFalse(databases.resolve("owntv.db").exists())
        assertFalse(databases.resolve("owntv.db-shm").exists())
    }

    @Test
    fun `existing new files are never overwritten`() {
        stores.put("owntv_settings.preferences_pb", "old")
        stores.put("dptv_settings.preferences_pb", "new")
        databases.put("owntv.db", "old")
        databases.put("dptvplayer.db", "new")

        run()

        assertEquals("new", stores.get("dptv_settings.preferences_pb"))
        assertEquals("new", databases.get("dptvplayer.db"))
    }

    @Test
    fun `a move cut short after the journal carries on`() {
        databases.put("dptvplayer.db-wal", "recent")
        databases.put("owntv.db", "library")

        run()
        run()

        assertEquals("library", databases.get("dptvplayer.db"))
        assertEquals("recent", databases.get("dptvplayer.db-wal"))
    }
}
