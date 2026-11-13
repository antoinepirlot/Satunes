package io.github.antoinepirlot.satunes.database.models.media.subsonic

import io.github.antoinepirlot.satunes.database.models.database.tables.PlaylistDB
import io.github.antoinepirlot.satunes.database.models.internet.ApiRequester
import io.github.antoinepirlot.satunes.database.models.media.Music
import io.github.antoinepirlot.satunes.database.models.media.Playlist

/**
 * @author Antoine Pirlot 24/12/2025
 */
class SubsonicPlaylist(
    override var id: Long? = null,
    override val subsonicId: String,
    title: String
) : SubsonicMedia, Playlist(
    id = null,
    title = title
) {

    private val _apiRequester: ApiRequester
        get() = ApiRequester.apiRequester

    override var downloadedMusics: Set<SubsonicMusic> = mutableSetOf()

    override fun addMusic(music: Music) {
        if (!music.isSubsonic()) throw IllegalArgumentException("Can't add non subsonic music into subsonic playlist")
        super.addMusic(music)
    }

    override fun getApiRequester(): ApiRequester = _apiRequester

    override fun toPlaylistDB(): PlaylistDB =
        PlaylistDB(id = id ?: 0, subsonicId = this.subsonicId, title = this.title)
}