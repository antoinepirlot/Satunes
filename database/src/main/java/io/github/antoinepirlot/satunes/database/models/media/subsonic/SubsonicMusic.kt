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

package io.github.antoinepirlot.satunes.database.models.media.subsonic

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.net.toUri
import io.github.antoinepirlot.android.utils.logger.Logger
import io.github.antoinepirlot.android.utils.utils.runIOThread
import io.github.antoinepirlot.satunes.database.models.DownloadStatus
import io.github.antoinepirlot.satunes.database.models.database.tables.MusicDB
import io.github.antoinepirlot.satunes.database.models.internet.ApiRequester
import io.github.antoinepirlot.satunes.database.models.media.Album
import io.github.antoinepirlot.satunes.database.models.media.Artist
import io.github.antoinepirlot.satunes.database.models.media.Folder
import io.github.antoinepirlot.satunes.database.models.media.Genre
import io.github.antoinepirlot.satunes.database.models.media.Music
import io.github.antoinepirlot.satunes.database.models.media.Playlist
import io.github.antoinepirlot.satunes.database.services.database.DatabaseManager
import io.github.antoinepirlot.satunes.database.utils.createFile
import io.github.antoinepirlot.satunes.database.utils.removeFile
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

/**
 * @author Antoine Pirlot 11/12/2025
 */
class SubsonicMusic(
    /**
     * [id] can be different from [subsonicId] because [id] is considered as local id if the music is both online or on device.
     * Device will be used instead of subsonic.
     */
    override val subsonicId: String,
    id: Long? = null,
    title: String,
    displayName: String,
    absolutePath: String,
    override var durationMs: Long,
    override var size: Int,
    cdTrackNumber: Int? = null,
    isLiked: Boolean = false,
    addedDateMs: Long,
    folder: Folder,
    artist: Artist,
    album: Album,
    genre: Genre,
    uri: Uri? = null,
    apiRequester: ApiRequester
) : SubsonicMedia, Music(
    id = id,
    title = title,
    displayName = displayName,
    absolutePath = absolutePath,
    durationMs = durationMs,
    size = size,
    cdTrackNumber = cdTrackNumber,
    isLiked = isLiked,
    addedDateMs = addedDateMs,
    folder = folder,
    artist = artist,
    album = album,
    genre = genre,
    uri = uri,
) {
    private val _logger: Logger? = Logger.getLogger()

    private val _apiRequester: ApiRequester = apiRequester

    var artworkPath: String? = DatabaseManager.getInstance().getArtworkPath(this.subsonicId)
        set(value) {
            DatabaseManager.getInstance().updateArtworkPath(subsonicId = this.subsonicId, artworkPath = value!!)
            field = value
        }

    override var downloadStatus: DownloadStatus
        get() = super.downloadStatus
        set(value) {
            super.downloadStatus = value
            if (value == DownloadStatus.DOWNLOADED) {
                //TODO folder
                (this.artist as SubsonicArtist).addDownloadedMusic(music = this)
                (this.album as SubsonicAlbum).addDownloadedMusic(music = this)
                (this.genre as SubsonicGenre).addDownloadedMusic(music = this)
                for (playlist: Playlist in this.playlists)
                    if (playlist.isSubsonic())
                        (playlist as SubsonicPlaylist).addDownloadedMusic(music = this)
            } else if (value == DownloadStatus.NOT_DOWNLOADED) {
                (this.artist as SubsonicArtist).removeDownloadedMusic(music = this)
                (this.album as SubsonicAlbum).removeDownloadedMusic(music = this)
                (this.genre as SubsonicGenre).removeDownloadedMusic(music = this)
                for (playlist: Playlist in this.playlists)
                    if (playlist.isSubsonic())
                        (playlist as SubsonicPlaylist).removeDownloadedMusic(music = this)
            }
        }

    override val downloadedMusics: Set<SubsonicMusic> = setOf()

    override var uri: Uri
        get() = if (this.isDownloaded()) this.absolutePath.toUri() else super.uri
        set(value) {
            super.uri = value
        }

    override suspend fun like() {
        this._apiRequester.star(subsonicId = this.subsonicId, onSucceed = { runBlocking { super.like() } })
    }

    override suspend fun unlike() {
        this._apiRequester.unstar(subsonicId = this.subsonicId, onSucceed = { runBlocking { super.unlike() } })
    }


    /**
     * Update this [SubsonicMusic] with the new [SubsonicMusic] if both [id] are identical
     * If [id] != [subsonicId] it means it is the local music. No update made and no error thrown.
     *
     * @param new the most updated [SubsonicMusic] matching this one.
     */
    fun update(new: SubsonicMusic) {
        this.id ?: return //It is the local music matching the server one. No update
        if (new.id != this.id)
            throw IllegalArgumentException("These musics doesn't have the same id. Old id is: ${this.id} and the new id is: $id")
        this.title = new.title
        this.absolutePath = new.absolutePath
        this.durationMs = new.durationMs
        this.size = new.size
        this.cdTrackNumber = new.cdTrackNumber
        this.addedDate = new.addedDate
        this.folder = new.folder
        this.artist = new.artist
        this.album = new.album
        this.genre = new.genre
        this.uri = new.uri
    }

    override fun getAlbumArtwork(): Bitmap {
        val artworkPath: String? = this.artworkPath
        val bitmap: Bitmap? =
            if (this.artwork != null)
                this.artwork
            else if (artworkPath == null)
                this.album.getAlbumArtwork()
            else {
                val file = File(artworkPath)
                if (file.exists())
                    BitmapFactory.decodeFile(file.absolutePath)
                else
                    null
            }
        return bitmap?.applyShape() ?: this.album.getAlbumArtwork().applyShape()
    }

    /**
     * Fetch artwork from network and stores it into [artwork]
     */
    override fun loadArtwork(onDataRetrieved: (artwork: ImageBitmap?) -> Unit) {
        if (artwork != null)
            onDataRetrieved(this.getAlbumArtwork().asImageBitmap())
        else if (this.artworkPath != null)
            onDataRetrieved(this.getAlbumArtwork().asImageBitmap())
        else
            _apiRequester.getCoverArt(
                mediaId = this.subsonicId,
                onDataRetrieved = {
                    if (it != null)
                        this.artwork = it
                    onDataRetrieved((it ?: this.getAlbumArtwork()).asImageBitmap())
                }
            )
    }

    internal fun markAsDownloaded() {
        this.downloadStatus = DownloadStatus.DOWNLOADED
    }

    override fun getApiRequester(): ApiRequester = _apiRequester

    override fun removeDownload() {
        if (!this.isDownloaded()) return
        val musicFile = File(this.absolutePath)
        try {
            downloadStatus = if (removeFile(file = musicFile)) {
                runIOThread {
                    DatabaseManager.getInstance().removeFromDownloads(music = this)
                    if (this.artworkPath != null)
                        removeFile(file = File(this.artworkPath!!))
                }
                DownloadStatus.NOT_DOWNLOADED
            } else DownloadStatus.ERROR
        } catch (e: Exception) {
            _logger?.warning(e.message)
        }
    }

    private fun updateDownloadStatus(downloadStatus: DownloadStatus) {
        this.downloadStatus = downloadStatus
    }

    override suspend fun download(context: Context, onDataRetrieved: () -> Unit, onFinished: (() -> Unit)) {
        super.download(context = context, onDataRetrieved = onDataRetrieved, onFinished = onFinished)
        this.getApiRequester().download(
            musicId = this.subsonicId,
            onError = { this.updateDownloadStatus(downloadStatus = DownloadStatus.ERROR) },
            onDataRetrieved = {
                this.store(context = context, data = it)
                onDataRetrieved()
            },
            onFinished = onFinished
        )
        this.getApiRequester().getCoverArt(
            mediaId = this.subsonicId,
            onDataRetrieved = { this.storeCoverArt(context = context, artwork = it) }
        )
    }

    /**
     * Store the cover art to load it when downloaded.
     */
    private fun storeCoverArt(context: Context, artwork: Bitmap?) {
        if (artwork == null) return
        try {
            val folderPath: String =
                SubsonicMedia.getPicturesStorage(context = context) + '/' + this.artist.title + '/' + this.album.title
            var file = File(folderPath)
            file.mkdirs()
            this.artworkPath = "${folderPath}/${this.title}"
            file = File(this.artworkPath!!)
            FileOutputStream(file).use { out ->
                artwork.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } catch (e: Exception) {
            this._logger?.warning(e.stackTraceToString())
        }
    }

    override fun addDownloadedMusic(music: SubsonicMusic) {
        throw UnsupportedOperationException()
    }

    override fun removeDownloadedMusic(music: SubsonicMusic) {
        throw UnsupportedOperationException()
    }

    /**
     * Stores the downloaded music into the storage.
     */
    private fun store(context: Context, data: InputStream): Boolean {
        val absolutePath: String = SubsonicMedia.getDownloadStorage(context = context) + "/${this.relativePath}"

        try {
            val file: File = createFile(path = absolutePath)
            val output = FileOutputStream(file)
            try {
                val buffer = ByteArray(size = 2024)
                var bytesRead: Int = data.read(buffer)
                while (bytesRead != -1) {
                    output.write(buffer, 0, bytesRead)
                    bytesRead = data.read(buffer)
                }
                this.absolutePath = absolutePath
                DatabaseManager.getInstance().insertMusics(this)
                this.updateDownloadStatus(downloadStatus = DownloadStatus.DOWNLOADED)
                return true
            } catch (e: Exception) {
                throw e
            } finally {
                output.close()
            }
        } catch (e: Exception) {
            this.updateDownloadStatus(downloadStatus = DownloadStatus.ERROR)
            _logger?.warning(e.message)
        } finally {
            data.close()
        }
        return false
    }

    override fun toMusicDB(): MusicDB {
        val music: MusicDB = MusicDB(
            subsonicId = this.subsonicId,
            absolutePath = this.absolutePath,
        )
        music.liked = this.isLiked
        music.artworkPath = this.artworkPath
        return music
    }

    override fun equals(other: Any?): Boolean {
        return if (this.javaClass == other?.javaClass) this.subsonicId == (other as SubsonicMusic).subsonicId
        else super.equals(other)
    }

    override fun hashCode(): Int {
        return 31 * super.hashCode() + this.subsonicId.hashCode()
    }

    /**
     * Refresh data of this music
     */
    override fun fetchAllData() {
        TODO()
    }
}