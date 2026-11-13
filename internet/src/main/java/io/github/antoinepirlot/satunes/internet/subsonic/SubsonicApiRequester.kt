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

package io.github.antoinepirlot.satunes.internet.subsonic

import android.graphics.Bitmap
import io.github.antoinepirlot.android.utils.logger.Logger
import io.github.antoinepirlot.android.utils.utils.getContext
import io.github.antoinepirlot.satunes.database.models.User
import io.github.antoinepirlot.satunes.database.models.internet.ApiError
import io.github.antoinepirlot.satunes.database.models.internet.ApiRequester
import io.github.antoinepirlot.satunes.database.models.media.subsonic.SubsonicAlbum
import io.github.antoinepirlot.satunes.database.models.media.subsonic.SubsonicArtist
import io.github.antoinepirlot.satunes.database.models.media.subsonic.SubsonicGenre
import io.github.antoinepirlot.satunes.database.models.media.subsonic.SubsonicMedia
import io.github.antoinepirlot.satunes.database.models.media.subsonic.SubsonicMusic
import io.github.antoinepirlot.satunes.database.models.media.subsonic.SubsonicPlaylist
import io.github.antoinepirlot.satunes.database.services.settings.SettingsManager
import io.github.antoinepirlot.satunes.internet.InternetManager
import io.github.antoinepirlot.satunes.internet.SubsonicCall
import io.github.antoinepirlot.satunes.internet.subsonic.models.ApiType
import io.github.antoinepirlot.satunes.internet.subsonic.models.callbacks.Callback
import io.github.antoinepirlot.satunes.internet.subsonic.models.callbacks.DeletePlaylistCallback
import io.github.antoinepirlot.satunes.internet.subsonic.models.callbacks.DownloadCallback
import io.github.antoinepirlot.satunes.internet.subsonic.models.callbacks.GetAlbumsCallback
import io.github.antoinepirlot.satunes.internet.subsonic.models.callbacks.GetArtistsCallback
import io.github.antoinepirlot.satunes.internet.subsonic.models.callbacks.GetCoverArtCallback
import io.github.antoinepirlot.satunes.internet.subsonic.models.callbacks.GetGenresCallback
import io.github.antoinepirlot.satunes.internet.subsonic.models.callbacks.GetPlaylistsCallback
import io.github.antoinepirlot.satunes.internet.subsonic.models.callbacks.GetRandomMusicCallback
import io.github.antoinepirlot.satunes.internet.subsonic.models.callbacks.PingCallback
import io.github.antoinepirlot.satunes.internet.subsonic.models.callbacks.Search3Callback
import io.github.antoinepirlot.satunes.internet.subsonic.models.callbacks.SubsonicCallback
import io.github.antoinepirlot.satunes.internet.subsonic.models.callbacks.UpdatePlaylistCallback
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.InputStream

/**
 * @author Antoine Pirlot 03/09/2025
 */
class SubsonicApiRequester() : ApiRequester {
    companion object {
        private val _logger: Logger? = Logger.getLogger()
        private const val CLIENT_NAME = "Satunes"
        private const val JSON_FORMAT = "json"
        private var version: String? = null
        internal var status: String? = null
        internal var type: String? = null
        internal var serverVersion: String? = null
        internal var openSubsonic: Boolean? = null
    }

    private val _user: User
        get() = SettingsManager.user

    val inUrlMandatoryParams: String
        get() = "u=${_user.username}&t=${_user.getMd5Password()}&s=${_user.salt}&c=$CLIENT_NAME&v=$version&f=$JSON_FORMAT"

    /**
     * Returns the url as https://example.org/rest/[command]?[inUrlMandatoryParams]&[parameters]
     *
     * @param command the command as [String]. For example getSong
     * @param parameters the parameters of command. For example: id=59feo8
     */
    internal fun getCommandUrl(
        apiType: ApiType = ApiType.SUBSONIC,
        command: String,
        vararg parameters: String
    ): String {
        return when (apiType) {
            ApiType.SUBSONIC -> this.getSubsonicCommandUrl(
                command = command,
                parameters = parameters
            )

            else -> throw UnsupportedOperationException("Only Subsonic is supported at this time.")
        }
    }

    private fun getSubsonicCommandUrl(command: String, vararg parameters: String): String {
        if (!_user.isFilled()) throw IllegalStateException("User is not filled.")
        var toReturn = "${_user.url}/rest/$command?$inUrlMandatoryParams"
        for (parameter: String in parameters)
            toReturn += "&$parameter"
        return toReturn
    }

    internal fun updateVersion(version: String) {
        if (version == Companion.version) return
        Companion.version = version
    }


    /**
     * Create and start a request
     *
     * @param url the request's url
     * @param resCallback the callBack object matching the request.
     */
    private fun get(
        url: String,
        resCallback: SubsonicCallback<*>,
    ) {
        try {
            val client = OkHttpClient()
            val req: Request = Request.Builder()
                .get()
                .url(url)
                .build()
            val call: Call = client.newCall(req)
            SubsonicCall.Builder()
                .setCall(call = call)
                .setCallBack(callBack = resCallback)
                .build()
                .enqueue()
        } catch (e: Exception) {
            _logger?.severe(e.message)
            throw e
        }
    }

    override fun isOnline(): Boolean = InternetManager(context = getContext()).isConnected()

    override fun ping(
        onSucceed: (() -> Unit)?,
        onError: (() -> Unit)?,
        onFinished: (() -> Unit)?
    ) {
        this.get(
            url = this.getCommandUrl(command = "ping", parameters = arrayOf()),
            resCallback = PingCallback(
                subsonicApiRequester = this,
                onSucceed = onSucceed,
                onFinished = onFinished,
                onError = { onError?.invoke() }
            ),
        )
    }

    override fun getRandomSongs(
        size: Int,
        onDataRetrieved: (Collection<SubsonicMusic>) -> Unit,
        onFinished: () -> Unit
    ) {
        if (size !in 1..500)
            throw IllegalArgumentException("Can't get $size musics")
        get(
            url = getCommandUrl(
                command = "getRandomSongs",
                parameters = arrayOf("size=$size")
            ),
            resCallback = GetRandomMusicCallback(
                subsonicApiRequester = this@SubsonicApiRequester,
                onDataRetrieved = onDataRetrieved,
                onFinished = onFinished
            )
        )
    }

    override fun getGenres(
        onDataRetrieved: (Collection<SubsonicGenre>) -> Unit,
        onFinished: () -> Unit
    ) {
        get(
            url = getCommandUrl(
                command = "getGenres"
            ),
            resCallback = GetGenresCallback(
                subsonicApiRequester = this@SubsonicApiRequester,
                onDataRetrieved = onDataRetrieved,
                onFinished = onFinished
            )
        )
    }

    /**
     * Query subsonic to get matching media to the [query].
     * If the [query] is blank, nothing is done.
     *
     * @param query the [String] to send to api to find matching media.
     *
     * @param onDataRetrieved the function to run when got data from API.
     */
    override fun search(
        query: String,
        onFinished: () -> Unit,
        onDataRetrieved: (Collection<SubsonicMedia>) -> Unit
    ) {
        if (query.isBlank()) return
        get(
            url = getCommandUrl(
                command = "search3",
                parameters = arrayOf("query=$query")
            ),
            resCallback = Search3Callback(
                subsonicApiRequester = this,
                onFinished = onFinished,
                onDataRetrieved = onDataRetrieved
            )
        )
    }

    /**
     * Get artist from Subsonic
     *
     * @param artistId the id of artist located on the server
     * @param onDataRetrieved the function to invoke when data has been sent by the server
     */
    override fun getArtist(
        artistId: String,
        onFinished: () -> Unit,
        onDataRetrieved: (SubsonicArtist) -> Unit,
        onError: ((ApiError?) -> Unit)?
    ) {
        get(
            url = getCommandUrl(
                command = "getArtist",
                parameters = arrayOf("id=$artistId")
            ),
            resCallback = Callback(
                subsonicApiRequester = this,
                onFinished = onFinished,
                onDataRetrieved = { onDataRetrieved(it as SubsonicArtist) },
                onError = onError,
                clazz = SubsonicArtist::class
            )
        )
    }

    override fun getArtists(
        onDataRetrieved: (Collection<SubsonicArtist>) -> Unit,
        onFinished: (() -> Unit)?,
        onError: ((ApiError?) -> Unit)?
    ) {
        get(
            url = getCommandUrl(
                command = "getArtists",
                parameters = arrayOf()
            ),
            resCallback = GetArtistsCallback(
                subsonicApiRequester = this,
                onFinished = onFinished,
                onError = onError,
                onDataRetrieved = onDataRetrieved,
            )
        )
    }

    /**
     * Get genre from Subsonic
     *
     * @param title the id of genre located on the server
     * @param onDataRetrieved the function to invoke when data has been sent by the server
     */
    override fun getGenre(
        title: String,
        onFinished: () -> Unit,
        onDataRetrieved: (SubsonicGenre) -> Unit,
        onError: ((ApiError?) -> Unit)?
    ) {
        get(
            url = getCommandUrl(
                command = "getSongsByGenre",
                parameters = arrayOf("genre=$title")
            ),
            resCallback = Callback(
                subsonicApiRequester = this,
                onFinished = onFinished,
                onDataRetrieved = { onDataRetrieved(it as SubsonicGenre) },
                onError = onError,
                clazz = SubsonicGenre::class
            )
        )
    }

    override fun getAlbums(
        type: String,
        offset: Long,
        size: Int,
        onDataRetrieved: (Collection<SubsonicAlbum>) -> Unit,
        onFinished: (() -> Unit)?,
        onError: ((ApiError?) -> Unit)?
    ) {
        get(
            url = getCommandUrl(
                command = "getAlbumList2",
                parameters = arrayOf("type=$type", "offset=$offset", "size=$size")
            ),
            resCallback = GetAlbumsCallback(
                subsonicApiRequester = this,
                onFinished = onFinished,
                onError = onError,
                onDataRetrieved = onDataRetrieved
            )
        )
    }

    override fun getAlbum(
        albumId: String,
        onDataRetrieved: (SubsonicAlbum) -> Unit,
        onFinished: () -> Unit,
        onError: ((ApiError?) -> Unit)?
    ) {
        get(
            url = getCommandUrl(
                command = "getAlbum",
                parameters = arrayOf("id=$albumId")
            ),
            resCallback = Callback(
                subsonicApiRequester = this,
                onFinished = onFinished,
                onError = onError,
                onDataRetrieved = { onDataRetrieved(it as SubsonicAlbum) },
                clazz = SubsonicAlbum::class
            )
        )
    }

    override fun getCoverArt(
        mediaId: String,
        onDataRetrieved: (Bitmap?) -> Unit
    ) {
        if (mediaId.isBlank())
            throw IllegalArgumentException("Can't get coverArt from blank id")
        get(
            url = getCommandUrl(
                command = "getCoverArt",
                parameters = arrayOf("id=$mediaId")
            ),
            resCallback = GetCoverArtCallback(
                subsonicApiRequester = this@SubsonicApiRequester,
                onFinished = null,
                onError = null,
                onDataRetrieved = onDataRetrieved
            )
        )
    }

    override fun download(
        musicId: String,
        onDataRetrieved: (InputStream) -> Unit,
        onError: ((ApiError?) -> Unit)?,
        onFinished: (() -> Unit)?,
    ) {
        get(
            url = getCommandUrl(
                command = "download",
                parameters = arrayOf("id=$musicId")
            ),
            resCallback = DownloadCallback(
                subsonicApiRequester = this,
                onFinished = onFinished,
                onError = onError,
                onDataRetrieved = onDataRetrieved,
            )
        )
    }

    override fun getSong(
        musicId: String,
        onDataRetrieved: (SubsonicMusic?) -> Unit,
        onError: ((ApiError?) -> Unit)?,
        onFinished: () -> Unit,
        onSucceed: (() -> Unit)?
    ) {
        get(
            url = getCommandUrl(
                command = "getSong",
                parameters = arrayOf("id=$musicId")
            ),
            resCallback = Callback(
                subsonicApiRequester = this,
                onDataRetrieved = { onDataRetrieved(it as SubsonicMusic) },
                onError = { onError?.invoke(it) },
                onSucceed = onSucceed,
                onFinished = onFinished,
                clazz = SubsonicMusic::class
            )
        )
    }

    override fun createPlaylist(
        title: String,
        onDataRetrieved: (SubsonicPlaylist) -> Unit,
        onError: (() -> Unit)?,
        onFinished: () -> Unit,
        onSucceed: (() -> Unit)?
    ) {
        if (title.isBlank()) throw IllegalArgumentException("Can't create playlist with blank name")

        get(
            url = getCommandUrl(
                command = "createPlaylist",
                parameters = arrayOf("name=$title")
            ),
            resCallback = Callback(
                subsonicApiRequester = this,
                onDataRetrieved = { onDataRetrieved(it as SubsonicPlaylist) },
                onError = { onError?.invoke() },
                onSucceed = onSucceed,
                onFinished = onFinished,
                clazz = SubsonicPlaylist::class
            )
        )
    }

    override fun getPlaylists(
        onDataRetrieved: (Collection<SubsonicPlaylist>) -> Unit,
        onError: (() -> Unit)?,
        onFinished: (() -> Unit)?,
        onSucceed: (() -> Unit)?
    ) {
        get(
            url = getCommandUrl(
                command = "getPlaylists",
                parameters = arrayOf()
            ),
            resCallback = GetPlaylistsCallback(
                subsonicApiRequester = this,
                onDataRetrieved = onDataRetrieved,
                onSucceed = onSucceed,
                onFinished = onFinished,
                onError = { onError?.invoke() }
            )
        )
    }

    override fun getPlaylist(
        id: String,
        onDataRetrieved: (SubsonicPlaylist) -> Unit,
        onError: ((ApiError?) -> Unit)?,
        onFinished: () -> Unit,
        onSucceed: (() -> Unit)?
    ) {
        get(
            url = getCommandUrl(
                command = "getPlaylist",
                parameters = arrayOf("id=$id")
            ),
            resCallback = Callback(
                subsonicApiRequester = this,
                onDataRetrieved = { onDataRetrieved(it as SubsonicPlaylist) },
                onSucceed = onSucceed,
                onFinished = onFinished,
                onError = onError,
                clazz = SubsonicPlaylist::class
            )
        )
    }

    override fun updatePlaylist(
        playlistId: String,
        name: String?,
        musicsToAdd: Collection<SubsonicMusic>?,
        musicsIndexToRemove: Collection<Int>?,
        onError: (() -> Unit)?,
        onFinished: (() -> Unit)?,
        onSucceed: (() -> Unit)?
    ) {
        var parameters: Array<String> = arrayOf("playlistId=$playlistId")
        name?.let { parameters += "name=$it" }
        musicsToAdd?.forEach { music: SubsonicMusic ->
            parameters += "songIdToAdd=${music.subsonicId}"
        }
        musicsIndexToRemove?.forEach { index: Int ->
            parameters += "songIndexToRemove=$index"
        }
        get(
            url = getCommandUrl(
                command = "updatePlaylist",
                parameters = parameters
            ),
            resCallback = UpdatePlaylistCallback(
                subsonicApiRequester = this,
                onSucceed = onSucceed,
                onError = { onError?.invoke() },
                onFinished = onFinished
            )
        )
    }

    override fun deletePlaylist(
        playlistId: String,
        onError: (() -> Unit)?,
        onFinished: (() -> Unit)?,
        onSucceed: (() -> Unit)?
    ) {
        get(
            url = getCommandUrl(
                command = "deletePlaylist",
                parameters = arrayOf("id=$playlistId")
            ),
            resCallback = DeletePlaylistCallback(
                subsonicApiRequester = this,
                onError = { onError?.invoke() },
                onFinished = onFinished,
                onSucceed = onSucceed
            )
        )
    }

    override fun star(
        subsonicId: String,
        onError: (() -> Unit)?,
        onFinished: (() -> Unit)?,
        onSucceed: (() -> Unit)?
    ) {
        get(
            url = getCommandUrl(
                command = "star",
                parameters = arrayOf("id=$subsonicId")
            ),
            resCallback = Callback(
                subsonicApiRequester = this,
                onDataRetrieved = null, //NO DATA
                onError = { onError?.invoke() },
                onFinished = onFinished,
                onSucceed = onSucceed,
                clazz = null
            )
        )
    }

    override fun unstar(
        subsonicId: String,
        onError: (() -> Unit)?,
        onFinished: (() -> Unit)?,
        onSucceed: (() -> Unit)?
    ) {
        get(
            url = getCommandUrl(
                command = "unstar",
                parameters = arrayOf("id=$subsonicId")
            ),
            resCallback = Callback(
                subsonicApiRequester = this,
                onDataRetrieved = null, //NO DATA
                onError = { onError?.invoke() },
                onFinished = onFinished,
                onSucceed = onSucceed,
                clazz = null
            )
        )
    }
}