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
 *  You should have received a copy of the GNU General Public License along with Satunes.
 *
 * If not, see <https://www.gnu.org/licenses/>.
 *
 * **** INFORMATION ABOUT THE AUTHOR *****
 * The author of this file is Antoine Pirlot, the owner of this project.
 * You find this original project on Codeberg.
 *
 * My Codeberg link is: https://codeberg.org/antoinepirlot
 * This current project's link is: https://codeberg.org/antoinepirlot/Satunes
 */

package io.github.antoinepirlot.satunes.data.viewmodels

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import io.github.antoinepirlot.android.utils.utils.runIOThread
import io.github.antoinepirlot.satunes.MainActivity
import io.github.antoinepirlot.satunes.data.states.SubsonicUiState
import io.github.antoinepirlot.satunes.database.models.User
import io.github.antoinepirlot.satunes.database.models.internet.ApiError
import io.github.antoinepirlot.satunes.database.models.media.Album
import io.github.antoinepirlot.satunes.database.models.media.Music
import io.github.antoinepirlot.satunes.database.models.media.subsonic.SubsonicAlbum
import io.github.antoinepirlot.satunes.database.models.media.subsonic.SubsonicArtist
import io.github.antoinepirlot.satunes.database.models.media.subsonic.SubsonicFolder
import io.github.antoinepirlot.satunes.database.models.media.subsonic.SubsonicGenre
import io.github.antoinepirlot.satunes.database.models.media.subsonic.SubsonicMedia
import io.github.antoinepirlot.satunes.database.models.media.subsonic.SubsonicMusic
import io.github.antoinepirlot.satunes.database.models.media.subsonic.SubsonicPlaylist
import io.github.antoinepirlot.satunes.database.services.data.DataManager
import io.github.antoinepirlot.satunes.database.services.settings.SettingsManager
import io.github.antoinepirlot.satunes.internet.subsonic.SubsonicApiRequester
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.reflect.KClass

/**
 * @author Antoine Pirlot 03/09/2025
 */
class SubsonicViewModel : ViewModel() {

    companion object {
        private const val DEFAULT_OFFSET: Long = 0
        private var _offset: Long = DEFAULT_OFFSET

        private var _user: User = SettingsManager.user
    }

    private val _uiState: MutableStateFlow<SubsonicUiState> =
        MutableStateFlow(value = SubsonicUiState())

    private val _apiRequester: SubsonicApiRequester
        get() = SubsonicApiRequester()

    private var _isDownloading: Boolean
        get() = _uiState.value.isDownloading
        set(value) {
            _uiState.update { currentState: SubsonicUiState ->
                currentState.copy(isDownloading = value)
            }
        }

    val uiState: StateFlow<SubsonicUiState> = _uiState.asStateFlow()

    var hasBeenUpdated: Boolean by mutableStateOf(false)
        private set

    var user: User = User(
        url = SettingsManager.user.url,
        username = SettingsManager.user.username,
        password = SettingsManager.user.password
    )

    var error: ApiError? by mutableStateOf(value = null)
        private set

    private var nbReq: Int = 0
        set(value) {
            if (value < 0) throw IllegalStateException("nbReq will be < 0. It is not allowed.")
            field = value
            if (field == 0)
                _uiState.update { currentState: SubsonicUiState ->
                    currentState.copy(isDownloading = false, isFetching = false)
                }
        }

    fun updateSubsonicUrl(url: String) {
        this.user.url = url
        this.hasBeenUpdated = true
    }

    fun updateSubsonicUsername(username: String) {
        this.user.username = username
        this.hasBeenUpdated = true
    }

    fun updateSubsonicPassword(password: String) {
        this.user.password = password
        this.hasBeenUpdated = true
    }

    fun reset() {
        _user = User(
            url = SettingsManager.user.url,
            username = SettingsManager.user.username,
            password = SettingsManager.user.password
        )
        this.hasBeenUpdated = false
    }

    /**
     * Start the request by increasing the number of requests and reset error.
     * It also update the status of the ui for isFetching or isDownloading depending the context given by [_isDownloading].
     */
    @Synchronized
    private fun initRequest() {
        this.nbReq++
        this.error = null

        if (_isDownloading && !_uiState.value.isDownloading)
            _uiState.update { currentState: SubsonicUiState -> currentState.copy(isDownloading = true) }
        else if (!_isDownloading && !_uiState.value.isFetching)
            _uiState.update { currentState: SubsonicUiState -> currentState.copy(isFetching = true) }
    }

    /**
     * Call it when you have finished your request as it will decrease the number of requests by one.
     */
    @Synchronized
    private fun finishRequest() {
        this.nbReq--
    }

    /**
     * Main behavior to request api.
     *
     * Give your function inside the [block] and then don't forget to call the onFinished function when all it's done
     * as it will call the function [finishRequest].
     *
     * @param block the function containing your behavior where the onFinished function is given.
     */
    private fun runApiRequest(block: suspend (onFinished: () -> Unit) -> Unit) {
        this.initRequest()
        runIOThread {
            block { this.finishRequest() }
        }
    }

    /**
     * Send ping to server to check if it is available and credentials corrects.
     */
    fun connect(onFinished: (Boolean) -> Unit) {
        val context: Context = MainActivity.instance.applicationContext
        runApiRequest {
            SettingsManager.updateSubsonicUrl(
                context = context,
                url = this@SubsonicViewModel.user.url,
            )
            SettingsManager.updateSubsonicUsername(
                context = context,
                username = this@SubsonicViewModel.user.username
            )
            SettingsManager.updateSubsonicPassword(
                context = context,
                password = this@SubsonicViewModel.user.password
            )
            this@SubsonicViewModel.hasBeenUpdated = false
            if (!user.isFilled()) {
                onFinished(false)
                return@runApiRequest
            }
            _apiRequester.ping(
                onSucceed = { onFinished(true) },
                onFinished = it,
                onError = { onFinished(false) }
            )
        }
    }

    /**
     * Get random song from API
     */
    fun getRandomSongs(onDataRetrieved: (Collection<SubsonicMusic>) -> Unit) {
        runApiRequest {
            _apiRequester.getRandomSongs(onDataRetrieved = onDataRetrieved, onFinished = it)
        }
    }

    /**
     * Search for media into the API.
     *
     * @param query the query to send to the API.
     */
    fun search(
        query: String,
        onFinished: () -> Unit,
        onDataRetrieved: (Collection<SubsonicMedia>) -> Unit
    ) {
        runApiRequest {
            _apiRequester.search(
                query = query,
                onFinished = {
                    onFinished.invoke()
                    it()
                },
                onDataRetrieved = onDataRetrieved
            )
        }
    }

    fun getAlbums(
        onDataRetrieved: (Collection<SubsonicAlbum>) -> Unit,
        resetOffset: Boolean = false
    ) {
        runApiRequest {
            if (resetOffset)
                _offset = DEFAULT_OFFSET
            _apiRequester.getAlbums(
                offset = _offset,
                onDataRetrieved = {
                    _offset += it.size
                    onDataRetrieved(it)
                },
                onFinished = it
            )
        }
    }

    fun getAlbum(
        albumId: String,
        onDataRetrieved: (media: SubsonicAlbum) -> Unit,
        onFinished: (() -> Unit)? = null
    ) {
        val album: SubsonicAlbum? = DataManager.getSubsonicAlbum(id = albumId)
        if (album != null)
            this.loadMedia(
                media = album,
                onDataRetrieved = { onDataRetrieved(it as SubsonicAlbum) },
                onFinished = onFinished,
            )
        else {
            runApiRequest {
                _apiRequester.getAlbum(
                    albumId = albumId,
                    onDataRetrieved = onDataRetrieved,
                    onError = { this@SubsonicViewModel.error = it },
                    onFinished = {
                        onFinished?.invoke()
                        it()
                    }
                )
            }
        }
    }

    /**
     * Load album's information and update it with the information from server.
     */
    fun loadMedia(
        media: SubsonicMedia,
        onDataRetrieved: (media: SubsonicMedia) -> Unit,
        onSucceed: (() -> Unit)? = null,
        onError: (() -> Unit)? = null,
        onFinished: (() -> Unit)? = null
    ) {
        this.loadMedia(
            mediaId = media.subsonicId,
            clazz = media::class,
            onDataRetrieved = onDataRetrieved,
            onSucceed = onSucceed,
            onError = onError,
            onFinished = onFinished
        )
    }

    fun <T : SubsonicMedia> loadMedia(
        mediaId: String,
        clazz: KClass<T>,
        onDataRetrieved: (media: SubsonicMedia) -> Unit,
        onSucceed: (() -> Unit)? = null,
        onError: (() -> Unit)? = null,
        onFinished: (() -> Unit)? = null
    ) {
        val onError: ((ApiError?) -> Unit)? =
            if (onError != null) {
                { this@SubsonicViewModel.error = it; onError() }
            } else {
                { this@SubsonicViewModel.error }
            }
        runApiRequest {
            when (clazz) {
                SubsonicAlbum::class ->
                    _apiRequester.getAlbum(
                        albumId = mediaId,
                        onDataRetrieved = { onDataRetrieved(it) },
                        onFinished = { onFinished?.invoke(); it() },
                        onError = onError
                    )

                SubsonicArtist::class ->
                    _apiRequester.getArtist(
                        artistId = mediaId,
                        onDataRetrieved = { onDataRetrieved(it) },
                        onFinished = { onFinished?.invoke(); it() },
                        onError = onError
                    )

                SubsonicFolder::class -> TODO("Not yet implemented")
                SubsonicGenre::class ->
                    _apiRequester.getGenre(
                        title = mediaId,
                        onDataRetrieved = { onDataRetrieved(it) },
                        onFinished = { onFinished?.invoke(); it() },
                        onError = onError
                    )

                SubsonicMusic::class -> _apiRequester.getSong(
                    musicId = mediaId,
                    onDataRetrieved = { onDataRetrieved(it!!) },
                    onSucceed = onSucceed,
                    onError = onError,
                    onFinished = { onFinished?.invoke(); it() }
                )

                SubsonicPlaylist::class ->
                    _apiRequester.getPlaylist(
                        id = mediaId,
                        onDataRetrieved = { /*DO NOTHING*/ },
                        onSucceed = onSucceed,
                        onError = onError,
                        onFinished = { onFinished?.invoke(); it() },
                    )

                else -> throw UnsupportedOperationException()
            }
        }
    }

    fun getArtistWithMusics(
        artistId: String,
        onDataRetrieved: (media: SubsonicArtist) -> Unit
    ) {
        this.loadMedia(
            mediaId = artistId,
            clazz = SubsonicArtist::class,
            onDataRetrieved = {
                this.loadMediaWithMusics(
                    media = it,
                    onDataRetrieved = { onDataRetrieved(it as SubsonicArtist) })
            }
        )
    }

    private fun loadMediaWithMusics(
        media: SubsonicMedia,
        onDataRetrieved: (media: SubsonicMedia) -> Unit
    ) {
        if (!media.isArtist() && !media.isGenre())
            throw UnsupportedOperationException("Can't load musics of media that is not artist or genre.")
        var queriesInProgress = 0
        val albums: Collection<Album> =
            (if (media.isArtist()) (media as SubsonicArtist).albumCollection
            else (media as SubsonicGenre).albumSortedSet)
        albums.forEach { album: Album ->
            if (album.isSubsonic()) {
                queriesInProgress++
                this.loadMedia(
                    mediaId = (album as SubsonicAlbum).subsonicId,
                    clazz = media::class,
                    onDataRetrieved = { media.addMusics(musics = it.musicCollection) },
                    onFinished = { queriesInProgress-- },
                )
            }
        }
        while (queriesInProgress > 0); //Empty body is normal you can ignore warning as it is an active waiting
        onDataRetrieved(media)
    }

    fun getArtists(
        onDataRetrieved: (Collection<SubsonicArtist>) -> Unit
    ) {
        runApiRequest {
            _apiRequester.getArtists(
                onDataRetrieved = onDataRetrieved,
                onFinished = it
            )
        }
    }

    /**
     * Get Genres from Subsonic API
     */
    fun getGenres(onDataRetrieved: (Collection<SubsonicGenre>) -> Unit) {
        runApiRequest {
            _apiRequester.getGenres(onDataRetrieved = onDataRetrieved, onFinished = it)
        }
    }

    /**
     * Download music(s) associated to the [media].
     *
     * @param media the [SubsonicMedia] to download.
     */
    fun download(
        context: Context,
        playbackViewModel: PlaybackViewModel,
        dataViewModel: DataViewModel,
        scope: CoroutineScope,
        snackbarHostState: SnackbarHostState,
        media: SubsonicMedia
    ) {
        this._isDownloading = true //it will be set to false if nbReq = 0 after the request
        this.loadMedia(
            media = media,
            onDataRetrieved = { /*DO NOTHING*/ },
            onFinished = {
                runApiRequest {
                    media.download(
                        context = context,
                        onDataRetrieved = {
                            playbackViewModel.updateMediaItems(media = media)
                            dataViewModel.addToDownloadPlaylist(
                                scope = scope,
                                snackbarHostState = snackbarHostState,
                                musics = if (media.isMusic()) listOf(media as SubsonicMusic)
                                else if (media.isFolder()) (media as SubsonicFolder).getAllSubsonicMusic()
                                else media.subsonicMusicCollection
                            )
                            if (media.isPlaylist())
                                dataViewModel.addDownloadedPlaylist(
                                    scope = scope,
                                    snackbarHostState = snackbarHostState,
                                    playlist = media as SubsonicPlaylist
                                )
                            else if (media.isPlaylist()) {
                                dataViewModel.addMusicsToPlaylist(
                                    scope = scope,
                                    snackbarHostState = snackbarHostState,
                                    musics = media.subsonicMusicCollection,
                                    playlist = media as SubsonicPlaylist
                                )
                            }
                        },
                        onFinished = it
                    )
                }
            }
        )
    }

    /**
     * Create playlist to the server.
     *
     * @param name the playlist's title
     */
    fun createPlaylist(
        name: String,
        onDataRetrieved: ((SubsonicPlaylist) -> Unit)?,
        onError: (() -> Unit)? = null
    ) {
        runApiRequest {
            _apiRequester.createPlaylist(
                title = name,
                onDataRetrieved = { onDataRetrieved?.invoke(it) },
                onFinished = it,
                onError = onError
            )
        }
    }

    /**
     * Get all playlists from the server. (Musics are included)
     * @param onDataRetrieved the function to invoke when data is received.
     * @param onError the function to invoke when an error has occurred.
     */
    fun getPlaylists(
        onDataRetrieved: ((Collection<SubsonicPlaylist>) -> Unit)?,
        onError: (() -> Unit)? = null
    ) {
        runApiRequest {
            _apiRequester.getPlaylists(
                onDataRetrieved = { onDataRetrieved?.invoke(it) },
                onFinished = it,
                onError = onError,
                onSucceed = null
            )
        }
    }

    fun updatePlaylistMusics(
        musics: Collection<SubsonicMusic>,
        playlist: SubsonicPlaylist,
        onError: (() -> Unit)? = null
    ) {
        runApiRequest {
            _apiRequester.updatePlaylist(
                playlistId = playlist.subsonicId,
                musicsToAdd = this.getMusicsToAdd(playlist = playlist, collection = musics),
                musicsIndexToRemove = this.getMusicsIndexToRemove(
                    playlist = playlist,
                    collection = musics
                ),
                onError = onError,
                onFinished = it,
            )
        }
    }

    private fun getMusicsToAdd(
        playlist: SubsonicPlaylist,
        collection: Collection<SubsonicMusic>
    ): Collection<SubsonicMusic> {
        val musicsToAdd: MutableCollection<SubsonicMusic> = mutableListOf()
        for (music: SubsonicMusic in collection)
            if (!playlist.contains(media = music)) musicsToAdd.add(element = music)
        return musicsToAdd
    }

    private fun getMusicsIndexToRemove(
        playlist: SubsonicPlaylist,
        collection: Collection<SubsonicMusic>
    ): Collection<Int> {
        val musicsIndexToRemove: MutableCollection<Int> = mutableListOf()
        playlist.musicCollection.forEachIndexed { index: Int, music: Music ->
            if (!collection.contains(element = music))
                musicsIndexToRemove.add(element = index)
        }
        return musicsIndexToRemove
    }

    @Suppress("UNCHECKED_CAST")
    fun addMusicToPlaylists(
        mediaImpl: SubsonicMedia,
        playlists: MutableList<SubsonicPlaylist>
    ) {
        playlists.forEach { playlist: SubsonicPlaylist ->
            if (mediaImpl.isMusic())
                this.updatePlaylistMusics(
                    musics = listOf(mediaImpl as SubsonicMusic),
                    playlist = playlist
                )
            else
                this.updatePlaylistMusics(
                    musics = mediaImpl.musicCollection as Collection<SubsonicMusic>,
                    playlist = playlist
                )
        }
    }

    fun removeMusicFromPlaylist(music: SubsonicMusic, playlist: SubsonicPlaylist) {
        runApiRequest {
            _apiRequester.updatePlaylist(
                playlistId = playlist.subsonicId,
                musicsIndexToRemove = listOf(playlist.indexOf(media = music)),
                onSucceed = { playlist.removeMusic(music = music) },
                onFinished = it
            )
        }
    }

    fun deletePlaylist(
        playlist: SubsonicPlaylist,
        onRemoved: (() -> Unit)? = null
    ) {
        runApiRequest {
            _apiRequester.deletePlaylist(
                playlistId = playlist.subsonicId,
                onSucceed = {
                    DataManager.removePlaylist(playlist = playlist)
                    onRemoved?.invoke()
                },
                onFinished = it
            )
        }
    }
}