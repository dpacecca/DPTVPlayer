package tv.own.owntv.core.storage

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AppFolderTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun `a new install uses the DPTVPlayer folder`() {
        val base = temp.newFolder()
        assertEquals("DPTVPlayer", StorageAccess.appFolder(base).name)
    }

    @Test
    fun `an install with files in the old folder keeps it`() {
        val base = temp.newFolder()
        base.resolve("OwnTV").apply { mkdirs() }.resolve("film.mp4").writeText("x")
        assertEquals("OwnTV", StorageAccess.appFolder(base).name)
    }
}
