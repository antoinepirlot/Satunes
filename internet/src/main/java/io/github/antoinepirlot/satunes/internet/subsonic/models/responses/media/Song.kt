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

package io.github.antoinepirlot.satunes.internet.subsonic.models.responses.media

import androidx.core.net.toUri
import io.github.antoinepirlot.satunes.database.models.media.subsonic.SubsonicGenre
import io.github.antoinepirlot.satunes.database.models.media.subsonic.SubsonicMusic
import io.github.antoinepirlot.satunes.database.services.data.DataManager
import io.github.antoinepirlot.satunes.internet.subsonic.SubsonicApiRequester
import io.github.antoinepirlot.satunes.internet.subsonic.models.responses.media.utils.getOrCreateFolder
import io.github.antoinepirlot.satunes.internet.subsonic.models.responses.media.utils.getOrCreateSubsonicAlbum
import io.github.antoinepirlot.satunes.internet.subsonic.models.responses.media.utils.getOrCreateSubsonicArtist
import io.github.antoinepirlot.satunes.internet.subsonic.models.responses.media.utils.getOrCreateSubsonicGenre
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * @author Antoine Pirlot 11/12/2025
 */
@Serializable
internal data class Song constructor(
    @SerialName(value = "id") val id: String,
    @SerialName(value = "isDir") val idDir: Boolean? = null,
    @SerialName(value = "title") val title: String,
    @SerialName(value = "album") val albumTitle: String,
    @SerialName(value = "artist") val artistTitle: String,
    @SerialName(value = "track") val track: Int? = null,
    @SerialName(value = "discNumber") val discNumber: Int? = null,
    @SerialName(value = "contentType") val contentTypeMime: String? = null,
    @SerialName(value = "suffix") val fileExtension: String? = null,
    @SerialName(value = "path") val path: String,
    @SerialName(value = "duration") val durationSeconds: Long,
    /**
     * The like attribute of music. If it is not in the response, it means false otherwise true.
     */
    @SerialName(value = "starred") val starred: String? = null,
    @SerialName(value = "created") val addedDate: String, //TODO 2025-11-27T12:43:55.000Z like that
    @SerialName(value = "albumId") val albumId: String,
    @SerialName(value = "artistId") val artistId: String,
    @SerialName(value = "type") val type: String? = null,
    @SerialName(value = "coverArt") val coverArtId: String? = null,
    @SerialName(value = "bitrate") val bitrate: Int? = null,
    @SerialName(value = "size") val size: Int = 0,
    @SerialName(value = "year") val year: Int? = null,
    @SerialName(value = "genres") val genres: Collection<Genre>
) : SubsonicData {
    /**
     * Convert this object [Song] to [SubsonicMusic] object
     */
    override fun toSubsonicMedia(subsonicApiRequester: SubsonicApiRequester): SubsonicMusic {
        val url: String = subsonicApiRequester.getCommandUrl(
            command = "stream",
            parameters = arrayOf("id=$id")
        )
        //Do not add this in getOrCreateSubsonicGenre as songs param as it will create a indefinite loop
        val genre: SubsonicGenre =
            getOrCreateSubsonicGenre(title = if (genres.isEmpty()) null else genres.first().getRightTitle())
        return DataManager.getSubsonicMusic(id = id) ?: DataManager.addMusic(
            music = SubsonicMusic(
                subsonicId = this.id,
                title = this.title,
                displayName = this.path.split("/").last(),
                absolutePath = this.path,
                durationMs = this.durationSeconds * 1000,
                size = this.size,
                cdTrackNumber = this.track,
                isLiked = this.starred != null,
                addedDateMs = 0,//TODO,
                folder = getOrCreateFolder(),
                artist = getOrCreateSubsonicArtist(id = this.artistId, title = this.artistTitle),
                album = getOrCreateSubsonicAlbum(
                    id = this.albumId,
                    title = this.albumTitle,
                    coverArtId = coverArtId,
                    artistId = this.artistId,
                    artistTitle = this.artistTitle
                ), //Must be after artist, otherwise album is not added in artist
                genre = genre,
                uri = url.toUri(),
                apiRequester = subsonicApiRequester
            )
        )
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as Song

        return id == other.id
    }

    override fun hashCode(): Int {
        return id.hashCode()
    }
}