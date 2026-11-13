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

package io.github.antoinepirlot.satunes.data.viewmodels

import androidx.lifecycle.ViewModel
import io.github.antoinepirlot.satunes.data.states.MediaSelectionUiState
import io.github.antoinepirlot.satunes.database.models.media.MediaImpl
import io.github.antoinepirlot.satunes.database.models.media.Music
import io.github.antoinepirlot.satunes.database.models.media.Playlist
import io.github.antoinepirlot.satunes.database.services.data.DataManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * @author Antoine Pirlot on 30/03/2024
 */
class MediaSelectionViewModel : ViewModel() {
    private val _uiState: MutableStateFlow<MediaSelectionUiState> = MutableStateFlow(
        MediaSelectionUiState()
    )

    /**
     * List of checked playlists to know where to add music from form
     */
    private var _checkedPlaylistWithMusics: MutableSet<Playlist> = mutableSetOf()
    private var _checkedMusics: MutableSet<Music> = mutableSetOf()

    /**
     * Use to know from where the selection is running.
     * If the user add multiple [Music] to a single [Playlist], then it must be a [Playlist]
     * If the user add a single [Music] to multiple [Playlist] then it must be a [Music]
     */
    private var _currentMediaImpl: MediaImpl? = null
        set(value) {
            when (value) {
                is Music -> {
                    val playlists: Collection<Playlist> = DataManager.getPlaylistSet()
                    for (playlist: Playlist in playlists)
                        if (playlist.contains(media = value))
                            this.addPlaylist(playlist = playlist)
                    this.addMusic(music = value)
                }

                is Playlist -> {
                    this._checkedMusics.addAll(elements = value.musicCollection)
                    this._checkedPlaylistWithMusics.add(element = value)
                }
            }
            field = value
        }

    val uiState: StateFlow<MediaSelectionUiState> = _uiState.asStateFlow()

    fun clearAll() {
        this.clearCheckedMusics()
        this.clearCheckedPlaylistWithMusics()
        this._currentMediaImpl = null
    }

    fun getCheckedPlaylistWithMusics(): Set<Playlist> {
        val list: Set<Playlist> =
            _checkedPlaylistWithMusics.toSet() //Do not forget to copy the set to avoid erasing outside view model
        clearCheckedPlaylistWithMusics()
        return list
    }

    fun addPlaylist(playlist: Playlist) {
        _checkedPlaylistWithMusics.add(playlist)
        this._checkedMusics.addAll(elements = playlist.musicCollection)
    }

    fun removePlaylist(playlist: Playlist) {
        _checkedPlaylistWithMusics.remove(playlist)
    }

    private fun clearCheckedPlaylistWithMusics() {
        _checkedPlaylistWithMusics = mutableSetOf()
    }

    fun getCheckedMusics(): Set<Music> {
        val list: Set<Music> = _checkedMusics.toSet() //Do not forget to copy the set to avoid erasing outside view model
        clearCheckedMusics()
        return list
    }

    fun addMusic(music: Music) {
        _checkedMusics.add(music)
    }

    fun removeMusic(music: Music) {
        _checkedMusics.remove(element = music)
    }

    private fun clearCheckedMusics() {
        _checkedMusics = mutableSetOf()
    }

    fun setShowPlaylistCreation(value: Boolean) {
        _uiState.update { currentState: MediaSelectionUiState ->
            currentState.copy(showPlaylistCreation = value)
        }
    }

    /**
     * Checks if the mediaImpl is selected. If it was already present in the [_currentMediaImpl]
     * then it add it to [_checkedMusics] or [_checkedPlaylistWithMusics].
     */
    fun isChecked(mediaImpl: MediaImpl): Boolean {
        return when (mediaImpl) {
            is Music -> this._checkedMusics.contains(element = mediaImpl)
            is Playlist -> this._checkedPlaylistWithMusics.contains(element = mediaImpl)
            else -> throw IllegalArgumentException("The media is not a music or playlist")
        }
    }

    fun setCurrentMediaImpl(mediaImpl: MediaImpl) {
        this._currentMediaImpl = mediaImpl
    }
}