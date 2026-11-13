package io.github.antoinepirlot.satunes.database.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.antoinepirlot.android.utils.logger.Logger
import io.github.antoinepirlot.satunes.database.models.media.Music
import io.github.antoinepirlot.satunes.database.services.data.DataManager

object MigrationFrom6To7 : Migration(startVersion = 6, endVersion = 7) {
    private val _logger: Logger? = Logger.getLogger()

    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            db.execSQL("ALTER TABLE musics ADD COLUMN artwork_path TEXT NULL DEFAULT NULL;")
            DataManager.getMusicSet().forEach { music: Music ->
                db.execSQL(
                    "UPDATE musics" +
                            " SET artwork_path = NULL" +
                            " WHERE music_id = ?;", arrayOf(music.id.toString())
                )
            }
        } catch (e: Throwable) {
            _logger?.severe(e.message)
            throw e
        }
    }
}