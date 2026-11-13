/*
 * This file is part of Satunes.
 *
 * Satunes is free software: you can redistribute it and/or modify it under
 * the terms of the GNU General Public License as published by the Free Software Foundation,
 * either version 3 of the License, or (at your option) any later version.
 * Satunes is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
 * without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 * You should have received a copy of the GNU General Public License along with Satunes.
 * If not, see <https://www.gnu.org/licenses/>.
 *
 * *** INFORMATION ABOUT THE AUTHOR *****
 * The author of this file is Antoine Pirlot, the owner of this project.
 * You find this original project on Codeberg.
 *
 * My Codeberg link is: https://codeberg.org/antoinepirlot
 * This current project's link is: https://codeberg.org/antoinepirlot/Satunes
 */

package io.github.antoinepirlot.satunes.database.daos

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import io.github.antoinepirlot.satunes.database.models.database.tables.MusicDB

/**
 * @author Antoine Pirlot on 27/03/2024
 */

@Dao
internal interface MusicDAO {

    @Query("SELECT count(music_id) FROM musics")
    fun count(): Long

    @Query(value = "SELECT * FROM musics WHERE music_id = :musicId")
    fun get(musicId: Long): MusicDB?

    @Query(value = "SELECT * FROM musics WHERE subsonic_id = :subsonicId")
    fun get(subsonicId: String): MusicDB?

    @Query(value = "SELECT music_id FROM musics WHERE local_id = :localId")
    fun getMusicId(localId: Long): Long

    @Query(value = "SELECT music_id FROM musics WHERE subsonic_id = :subsonicId")
    fun getMusicId(subsonicId: String): Long

    @Query("SELECT * FROM musics WHERE local_id = :localId")
    fun getWithLocalId(localId: Long): MusicDB?

    @Query("SELECT * FROM musics WHERE subsonic_id = :subsonicId")
    fun getWithSubsonicId(subsonicId: String): MusicDB?

    @Query("SELECT * FROM musics")
    fun getAll(): List<MusicDB>

    @Insert
    fun insert(vararg musics: MusicDB)

    @Insert
    fun insert(music: MusicDB): Long

    @Update
    fun update(vararg musicDBs: MusicDB)

    @Query("UPDATE musics SET liked = 1 WHERE local_id = :localId")
    fun likeWithLocalId(localId: Long)

    @Query("UPDATE musics SET liked = 1 WHERE subsonic_id = :subsonicId")
    fun likeWithSubsonicId(subsonicId: String)

    @Query("UPDATE musics SET liked = 0 WHERE local_id = :localId")
    fun unlikeWithLocalId(localId: Long)

    @Query("UPDATE musics SET liked = 0 WHERE subsonic_id = :subsonicId")
    fun unlikeWithSubsonicId(subsonicId: String)

    @Query("UPDATE musics SET artwork_path = :artworkPath WHERE subsonic_id = :subsonicId")
    fun updateArtworkPath(subsonicId: String, artworkPath: String)

    @Delete
    fun delete(music: MusicDB)

    @Query("DELETE from musics WHERE music_id = :musicId")
    fun delete(musicId: Long)

    @Query("DELETE from musics WHERE local_id = :localId")
    fun deleteWithLocalId(localId: Long)

    @Query("DELETE from musics WHERE subsonic_id = :subsonicId")
    fun deleteWithSubsonicId(subsonicId: String)
}