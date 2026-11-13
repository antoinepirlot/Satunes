/*
 * This file is part of Satunes.
 *
 * Satunes is free software: you can redistribute it and/or modify it under
 * the terms of the GNU General Public License as published by the Free Software Foundation,
 * either version 3 of the License, or (at your option) any later version.
 *
 * Satunes is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
 * without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 * See the GNU General Public License for more details.
 * You should have received a copy of the GNU General Public License along with Satunes.
 *
 * If not, see <https://www.gnu.org/licenses/>.
 *
 * *** INFORMATION ABOUT THE AUTHOR *****
 * The author of this file is Antoine Pirlot, the owner of this project.
 * You find this original project on Codeberg.
 *
 * My Codeberg link is: https://codeberg.org/antoinepirlot
 * This current project's link is: https://codeberg.org/antoinepirlot/Satunes
 */

package io.github.antoinepirlot.satunes.database.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.antoinepirlot.android.utils.logger.Logger

/**
 * @author Antoine Pirlot on 22/09/2026
 */
internal object MigrationFrom5To6 : Migration(startVersion = 5, endVersion = 6) {
    private val _logger: Logger? = Logger.getLogger()

    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            // Create temp table to add UNIQUE to subsonic_id as ALTER doesn't allow to add it.
            db.execSQL(
                """
                    CREATE TABLE playlists_tmp (
                        playlist_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        subsonic_id TEXT UNIQUE DEFAULT NULL,
                        title TEXT NOT NULL
                    )
                """.trimIndent()
            )

            // Copy all original playlists table to playlists_tmp
            db.execSQL(
                """
                    INSERT INTO playlists_tmp (playlist_id, title)
                    SELECT playlist_id, title FROM playlists
                """.trimIndent()
            )

            // Drop the old playlists table
            db.execSQL("DROP TABLE playlists")

            // playlists_tmp -> playlists
            db.execSQL("ALTER TABLE playlists_tmp RENAME TO playlists")

            // Add index on subsonic_id and title to respect the unicity
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS 'index_playlists_subsonic_id_title' " +
                        "ON playlists ('subsonic_id', 'title')"
            )
        } catch (e: Throwable) {
            _logger?.severe(e.message)
            throw e
        }
    }
}