package tv.own.owntv.core.migrate

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import java.io.File

/**
 * Moves what earlier versions stored under their old names to the current ones, so an update keeps
 * playlists, favourites and settings. Every step is a rename that does nothing once done.
 */
object LegacyNames {
    private val DATA_STORES = listOf(
        "audio_only", "client_id", "customizations", "epg_sources", "force_mpv", "local_auto_sync",
        "metadata_budget", "paired_devices", "pending_userdata", "portal_ceiling", "positions",
        "settings", "tmdb_overrides", "trending_schedule", "vod_engine",
    )
    private val PREFERENCES = listOf("audio_engine", "auto_start", "ime_calibration", "locale", "sync_state")

    const val DATABASE = "dptvplayer.db"
    private const val OLD_DATABASE = "owntv.db"

    /**
     * Call before anything opens a store: from Application.attachBaseContext, in every process.
     * Throws if the database cannot be moved, rather than let the app start with an empty library.
     */
    fun migrate(context: Context) {
        val data = File(context.applicationInfo.dataDir)
        moveFiles(File(data, "files/datastore"), File(data, "shared_prefs"), File(data, "databases"))
    }

    internal fun moveFiles(dataStoreDir: File, preferencesDir: File, databaseDir: File) {
        DATA_STORES.forEach {
            move(dataStoreDir, "owntv_$it.preferences_pb", "dptv_$it.preferences_pb")
        }
        PREFERENCES.forEach {
            move(preferencesDir, "owntv_$it.xml", "dptv_$it.xml")
            move(preferencesDir, "owntv_$it.xml.bak", "dptv_$it.xml.bak")
        }
        moveDatabase(databaseDir)
    }

    /** True when there is nothing left to move. An existing new file is never overwritten. */
    private fun move(dir: File, old: String, new: String): Boolean {
        val from = File(dir, old)
        val to = File(dir, new)
        if (!from.exists() || to.exists()) return true
        // Another process of this app may have moved it between the check and the rename.
        return from.renameTo(to) || to.exists()
    }

    private fun moveDatabase(dir: File) {
        if (!File(dir, OLD_DATABASE).exists() || File(dir, DATABASE).exists()) return
        // The journals first: they belong to the file, and a run cut short here carries on next time.
        listOf("-wal", "-journal").forEach {
            check(move(dir, OLD_DATABASE + it, DATABASE + it)) { "Could not move the database journal" }
        }
        check(move(dir, OLD_DATABASE, DATABASE)) { "Could not move the database" }
        File(dir, "$OLD_DATABASE-shm").delete()
    }

    /**
     * Creates [channel] in place of [oldId], keeping what the user chose for the old one. A channel's
     * id cannot be changed, only replaced.
     */
    fun replaceChannel(manager: NotificationManager, oldId: String, channel: NotificationChannel) {
        val old = manager.getNotificationChannel(oldId)
        if (old != null && manager.getNotificationChannel(channel.id) == null) {
            channel.importance = old.importance
            channel.setShowBadge(old.canShowBadge())
            channel.setSound(old.sound, old.audioAttributes)
            channel.enableLights(old.shouldShowLights())
            channel.lightColor = old.lightColor
            channel.vibrationPattern = old.vibrationPattern
            channel.enableVibration(old.shouldVibrate())
            channel.lockscreenVisibility = old.lockscreenVisibility
        }
        manager.createNotificationChannel(channel)
        // Refused while a foreground service still shows on it; the next call tries again.
        if (old != null) runCatching { manager.deleteNotificationChannel(oldId) }
    }
}
