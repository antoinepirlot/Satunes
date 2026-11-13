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

package io.github.antoinepirlot.satunes.database.services.database

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.net.Uri
import io.github.antoinepirlot.android.utils.logger.Logger
import io.github.antoinepirlot.android.utils.utils.readTextFromUri
import io.github.antoinepirlot.android.utils.utils.runIOThread
import io.github.antoinepirlot.android.utils.utils.showToastOnUiThread
import io.github.antoinepirlot.android.utils.utils.writeToUri
import io.github.antoinepirlot.satunes.database.R
import io.github.antoinepirlot.satunes.database.daos.MusicDAO
import io.github.antoinepirlot.satunes.database.daos.MusicsPlaylistsRelDAO
import io.github.antoinepirlot.satunes.database.daos.PlaylistDAO
import io.github.antoinepirlot.satunes.database.exceptions.BlankStringException
import io.github.antoinepirlot.satunes.database.exceptions.PlaylistAlreadyExistsException
import io.github.antoinepirlot.satunes.database.exceptions.media.LocalMusicNotFoundException
import io.github.antoinepirlot.satunes.database.exceptions.media.LocalPlaylistNotFoundException
import io.github.antoinepirlot.satunes.database.models.FileExtensions
import io.github.antoinepirlot.satunes.database.models.SystemPlaylists
import io.github.antoinepirlot.satunes.database.models.database.SatunesDatabase
import io.github.antoinepirlot.satunes.database.models.database.relations.PlaylistWithMusics
import io.github.antoinepirlot.satunes.database.models.database.tables.MusicDB
import io.github.antoinepirlot.satunes.database.models.database.tables.MusicsPlaylistsRel
import io.github.antoinepirlot.satunes.database.models.database.tables.PlaylistDB
import io.github.antoinepirlot.satunes.database.models.media.Folder
import io.github.antoinepirlot.satunes.database.models.media.MediaImpl
import io.github.antoinepirlot.satunes.database.models.media.Music
import io.github.antoinepirlot.satunes.database.models.media.Playlist
import io.github.antoinepirlot.satunes.database.models.media.subsonic.SubsonicMusic
import io.github.antoinepirlot.satunes.database.models.media.subsonic.SubsonicPlaylist
import io.github.antoinepirlot.satunes.database.services.data.DataManager
import io.github.antoinepirlot.satunes.database.services.data.LocalDataLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/**
 * @author Antoine Pirlot on 27/03/2024
 */
class DatabaseManager private constructor(context: Context) {

    private val database: SatunesDatabase = SatunesDatabase.getDatabase(context = context)
    private val musicDao: MusicDAO = database.musicDao()
    private val playlistDao: PlaylistDAO = database.playlistDao()
    private val musicsPlaylistsRelDAO: MusicsPlaylistsRelDAO = database.musicsPlaylistsRelDao()
    private val _logger: Logger? = Logger.getLogger()

    companion object {
        private lateinit var _instance: DatabaseManager
        var importingPlaylist: Boolean = false
        var exportingPlaylist: Boolean = false

        fun getInstance(): DatabaseManager {
            if (!this::_instance.isInitialized) {
                throw IllegalStateException("The DatabaseManager has not been initialized")
            }
            return _instance
        }

        fun initInstance(context: Context): DatabaseManager {
            if (!this::_instance.isInitialized) {
                this._instance = DatabaseManager(context = context)
            }
            return this._instance
        }
    }

    internal fun loadAllPlaylistsWithMusic() {
        try {
            playlistDao.getPlaylistsWithMusics().forEach { playlistWithMusics: PlaylistWithMusics ->
                val playlist: Playlist = DataManager.addPlaylist(playlist = playlistWithMusics.toPlaylist())
                playlistWithMusics.musics.forEach { musicDB: MusicDB ->
                    runIOThread {
                        val music: Music? = musicDB.toMusic()
                        if (music != null) {
                            if (playlist.isSystemPlaylist()) {
                                if (playlist.isLikesPlaylist())
                                    music.markAsLiked()
                                else if (playlist.isDownloadsPlaylist())
                                    (music as SubsonicMusic).markAsDownloaded()
                            }
                            playlist.addMusic(music = music)
                        }
                    }
                }
            }
        } catch (e: Throwable) {
            _logger?.warning(e.message)
            throw e
        }
    }

    internal fun updateMusic(vararg musics: Music) {
        var musicDBs: Array<MusicDB> = arrayOf()
        musics.forEach { music: Music ->
            musicDBs += music.toMusicDB()
        }
        this.musicDao.update(musicDBs = musicDBs)
    }

    internal fun insertMusics(vararg musics: SubsonicMusic) {
        var musicDBs: Array<MusicDB> = arrayOf()
        musics.forEach { music: Music ->
            musicDBs += music.toMusicDB()
        }
        this.musicDao.insert(musics = musicDBs)
    }

    /**
     * Create new Playlist if doesn't exist in DB otherwise advertise the user that it already exists.
     *
     * @param subsonicId the subsonicId of the playlist
     * @param playlistTitle the playlist title
     * @param musicList the list of musics to add into playlist
     * @throws BlankStringException when playlistTitle is blank
     * @throws IllegalArgumentException when playlistTitle is in incorrect format
     * @throws PlaylistAlreadyExistsException when there's already a playlist with the same playlistTitle
     */
    fun createPlaylist(
        subsonicId: String? = null,
        playlistTitle: String,
        musicList: Collection<Music> = listOf()
    ): Playlist {
        checkString(string = playlistTitle)
        val playlistTitle: String = playlistTitle.trim()
        if (playlistDao.exists(title = playlistTitle)) throw PlaylistAlreadyExistsException()
        val playlistId: Long =
            playlistDao.insertOne(playlistDB = PlaylistDB(subsonicId = subsonicId, title = playlistTitle))
        val playlist =
            if (subsonicId != null) DataManager.getSubsonicPlaylist(subsonicId = subsonicId)!!
            else DataManager.addPlaylist(playlist = Playlist(id = playlistId, title = playlistTitle))
        if (playlist.isSubsonic())
            (playlist as SubsonicPlaylist).id = playlistId
        addMusicsToPlaylist(
            musics = musicList,
            playlist = playlist
        )
        return playlist
    }

    /**
     * Checks the validity of string.
     *
     * @throws BlankStringException if the string is blank.
     * @throws IllegalArgumentException if the string contains spaces or tabulations
     */
    private fun checkString(string: String) {
        if (string.isBlank()) throw BlankStringException()
        if (string.contains("\n") || string.contains("\t"))
            throw IllegalArgumentException("string contains spaces or tabulations")
    }

    fun updatePlaylistTitle(playlist: Playlist) {
        checkString(playlist.title)
        playlist.title = playlist.title.trim()
        val playlistDB: PlaylistDB = playlist.toPlaylistDB()
        if (playlistDao.exists(title = playlist.title)) {
            playlist.title = this.playlistDao.getOriginalPlaylistTitle(playlistId = playlist.id!!)
            throw PlaylistAlreadyExistsException()
        }
        try {
            playlistDao.update(playlistDB = playlistDB)
        } catch (e: SQLiteConstraintException) {
            _logger?.warning(e.message)
            throw e
        }
    }

    /**
     * Update the list of music of playlist.
     *
     * @param playlist is the playlist with the old music list
     * @param updatedMusicCollection the new collection of [Music]
     *
     */
    fun updatePlaylistMusics(playlist: Playlist, updatedMusicCollection: Collection<Music>) {
        if (!playlistDao.exists(title = playlist.title)) throw LocalPlaylistNotFoundException(
            playlist.id!!
        )
        try {
            val oldMusicCollection: Collection<Music> = playlist.musicCollection
            val newMusicCollection: MutableCollection<Music> = updatedMusicCollection.toMutableSet()
            val removedMusicCollection: MutableCollection<Music> = mutableListOf()
            for (music: Music in oldMusicCollection)
                if (!updatedMusicCollection.contains(music))
                    removedMusicCollection.add(element = music)
                else newMusicCollection.remove(element = music)

            removeMusicsFromPlaylist(musics = removedMusicCollection, playlist = playlist)
            addMusicsToPlaylist(musics = newMusicCollection, playlist = playlist)
        } catch (e: Throwable) {
            _logger?.severe(e.message)
            throw e
        }
    }

    fun updatePlaylistsMedia(mediaImpl: MediaImpl, playlists: Collection<Playlist>) {
        val musics: Collection<Music> =
            if (mediaImpl.isFolder()) (mediaImpl as Folder).getAllMusic()
            else mediaImpl.musicCollection
        val allPlaylists: Collection<Playlist> = DataManager.getPlaylistSet()
        for (playlist: Playlist in allPlaylists) {
            val newMusicCollection: MutableCollection<Music> =
                playlist.musicCollection.toMutableSet()
            if (playlists.contains(element = playlist)) {
                //Playlist has been checked
                newMusicCollection.addAll(elements = playlist.musicCollection)
                newMusicCollection.addAll(elements = musics)
                this.updatePlaylistMusics(playlist = playlist, newMusicCollection)
            } else {
                //Playlist has been unchecked (only remove if all of its music was inside)
                if (playlist.musicCollection.containsAll(musics)) {
                    newMusicCollection.addAll(elements = playlist.musicCollection)
                    newMusicCollection.removeAll(elements = musics)
                    this.updatePlaylistMusics(playlist = playlist, newMusicCollection)
                }
            }
        }
    }

    fun addMusicToPlaylist(music: Music, playlist: Playlist) {
        if (!music.isSubsonic() && playlist.isSubsonic()) throw IllegalArgumentException("Can't add not Subsonic Music into Subsonic Music.")
        if (playlist.title == SystemPlaylists.LIKES.title && !music.isDownloaded()) {
            music.markAsLiked()
            return
        }
        var musicDB: MusicDB? =
            if (music.isSubsonic()) musicDao.getWithSubsonicId(subsonicId = (music as SubsonicMusic).subsonicId)
            else musicDao.getWithLocalId(localId = music.id!!)
        if (musicDB == null)
            musicDB = this.addMusicDB(music = music)
        val musicsPlaylistsRel =
            MusicsPlaylistsRel(
                musicId = musicDB.id,
                playlistId = playlist.id!!,
                addedDateMs = System.currentTimeMillis()
            )
        try {
            musicsPlaylistsRelDAO.insert(musicsPlaylistsRel)
            playlist.addMusic(music = music)
        } catch (e: SQLiteConstraintException) {
            _logger?.warning(e.message)
            // Do nothing
        }
        if (playlist.isLikesPlaylist()) {
            if (music.isSubsonic()) musicDao.likeWithSubsonicId(subsonicId = (music as SubsonicMusic).subsonicId)
            else musicDao.likeWithLocalId(localId = music.id!!)
            music.markAsLiked()
        }
        if (playlist.title == SystemPlaylists.DOWNLOADS.title && music.isLiked)
            this.addToSystemPlaylist(systemPlaylist = SystemPlaylists.LIKES, musics = listOf(music))
    }

    private fun addMusicDB(music: Music): MusicDB =
        musicDao.get(musicId = musicDao.insert(music = music.toMusicDB()))!!

    fun addMusicsToPlaylist(musics: Collection<Music>, playlist: Playlist) {
        musics.forEach { music: Music ->
            addMusicToPlaylist(music = music, playlist = playlist)
        }
    }

    fun updatePlaylistsMusic(music: Music, newPlaylistsCollection: Collection<Playlist>) {
        val musicId: Long =
            if (music.isSubsonic()) musicDao.getMusicId(subsonicId = (music as SubsonicMusic).subsonicId)
            else musicDao.getMusicId(localId = music.id!!)
        val oldPlaylistCollection: Collection<Long> =
            musicsPlaylistsRelDAO.getAllPlaylistsIdsOf(musicId = musicId)
        val newPlaylists: MutableCollection<Playlist> = newPlaylistsCollection.toMutableSet()
        val removedPlaylist: MutableCollection<Playlist> = mutableSetOf()
        for (oldPlaylistId: Long in oldPlaylistCollection) {
            val playlist: Playlist = DataManager.getPlaylist(id = oldPlaylistId)!!
            if (!newPlaylistsCollection.contains(element = playlist)) removedPlaylist.add(element = playlist)
            else newPlaylists.remove(element = playlist)
        }
        removeMusicFromPlaylists(music = music, playlists = removedPlaylist)
        addMusicsToPlaylists(musics = listOf(music), playlists = newPlaylists)
    }

    fun addMusicsToPlaylists(musics: Collection<Music>, playlists: Collection<Playlist>) {
        for (playlist: Playlist in playlists) {
            this.addMusicsToPlaylist(musics = musics, playlist = playlist)
        }
    }

    fun removeMusicFromPlaylist(music: Music, playlist: Playlist) {
        val musicDB: MusicDB =
            if (music.isSubsonic()) musicDao.getWithSubsonicId(subsonicId = (music as SubsonicMusic).subsonicId)!!
            else musicDao.getWithLocalId(localId = music.id!!)!!

        if (playlist.isLikesPlaylist()) {
            if (music.isSubsonic())
                musicDao.unlikeWithSubsonicId(subsonicId = musicDB.subsonicId!!)
            else
                musicDao.unlikeWithLocalId(localId = musicDB.localId!!)
            music.markAsUnliked()
        }

        musicsPlaylistsRelDAO.delete(
            musicId = musicDB.id,
            playlistId = playlist.id!!
        )
        playlist.removeMusic(music = music)
        if (!musicsPlaylistsRelDAO.isMusicInPlaylist(musicId = musicDB.id)) {
            musicDao.delete(music = musicDB)
        }
    }

    fun removeMusicsFromPlaylist(musics: Collection<Music>, playlist: Playlist) {
        for (music: Music in musics) {
            this.removeMusicFromPlaylist(
                music = music,
                playlist = playlist
            )
        }
    }

    fun removeMusicFromPlaylists(music: Music, playlists: Collection<Playlist>) {
        playlists.forEach { playlist: Playlist ->
            removeMusicFromPlaylist(music = music, playlist = playlist)
        }
    }

    fun removePlaylist(playlist: Playlist) {
        playlistDao.remove(id = playlist.id!!)
        playlist.musicCollection.forEach { music: Music ->
            musicsPlaylistsRelDAO.delete(musicId = music.id!!, playlistId = playlist.id!!)
            if (playlist.isLikesPlaylist()) {
                musicDao.unlikeWithLocalId(localId = music.id!!)
                music.markAsUnliked()
            }
            if (!musicsPlaylistsRelDAO.isMusicInPlaylist(musicId = music.id!!)) {
                if (music.isSubsonic())
                    musicDao.deleteWithSubsonicId(subsonicId = (music as SubsonicMusic).subsonicId)
                else
                    musicDao.deleteWithLocalId(localId = music.id!!)
            }
        }
        DataManager.removePlaylist(playlist = playlist)
    }

    private fun getAllPlaylistWithMusics(): List<PlaylistWithMusics> {
        return this.playlistDao.getPlaylistsWithMusics()
    }

    fun exportPlaylist(
        context: Context,
        uri: Uri,
        playlist: Playlist,
        fileExtension: FileExtensions,
        rootPlaylistsFilesPath: String,
        multipleFiles: Boolean
    ) {
        val playlistWithMusics: List<PlaylistWithMusics> = listOf(
            this.playlistDao.getPlaylistWithMusics(playlistId = playlist.id!!)!!
        )
        this.exportPlaylists(
            context = context,
            uri = uri,
            playlistsWithMusics = playlistWithMusics,
            fileExtension = fileExtension,
            rootPlaylistsFilesPath = rootPlaylistsFilesPath,
            multipleFiles = multipleFiles
        )
    }

    fun exportPlaylists(
        context: Context, uri: Uri,
        fileExtension: FileExtensions,
        rootPlaylistsFilesPath: String,
        multipleFiles: Boolean
    ) {
        val playlistsWithMusics: List<PlaylistWithMusics> = this.getAllPlaylistWithMusics()
        this.exportPlaylists(
            context = context,
            uri = uri,
            playlistsWithMusics = playlistsWithMusics,
            fileExtension = fileExtension,
            rootPlaylistsFilesPath = rootPlaylistsFilesPath,
            multipleFiles = multipleFiles
        )
    }

    private fun exportPlaylists(
        context: Context,
        uri: Uri,
        playlistsWithMusics: List<PlaylistWithMusics>,
        fileExtension: FileExtensions,
        rootPlaylistsFilesPath: String,
        multipleFiles: Boolean
    ) {
        val uris: MutableList<Uri> = mutableListOf()
        val strings: List<String> = when (fileExtension) {
            FileExtensions.JSON -> {
                uris += uri
                listOf(Json.encodeToString(playlistsWithMusics))
            }

            FileExtensions.M3U -> {
                //TODO use it when you found a way to write multiple file at once
//                val strings: List<String> = getPlaylistsM3uFormat(
//                    rootPlaylistsFilesPath = rootPlaylistsFilesPath,
//                    multipleFiles
//                )
//                if (multipleFiles) {
//                    for (i: Int in strings.indices) {
//                        var fileName: String = uri.path!!.split(":").last()
//                        val extension: String = fileName.split(".").last()
//                        fileName = fileName.removeSuffix(".$extension")
//                        uris += "$fileName-${playlistsWithMusics[i].playlistDB.playlist!!.title}.$extension".toUri()
//                    }
//                } else {
//                    uris += uri
//                }
                uris += uri
                getPlaylistsM3uFormat(
                    rootPlaylistsFilesPath = rootPlaylistsFilesPath,
                    playlistsWithMusics = playlistsWithMusics,
                    multipleFiles = multipleFiles
                )
            }

            else -> throw UnsupportedOperationException("${fileExtension.value} is not supported.")
        }
        export(context = context, strings = strings, uris = uris)
        exportingPlaylist = false
    }

    private fun getPlaylistsM3uFormat(
        rootPlaylistsFilesPath: String,
        playlistsWithMusics: List<PlaylistWithMusics>,
        multipleFiles: Boolean
    ): List<String> {
        val toReturn: MutableList<String> = mutableListOf()
        var fileContent: String = "#EXTM3U\n"
        for (playlist: PlaylistWithMusics in playlistsWithMusics) {
            if (multipleFiles) fileContent = "#EXTM3U\n"
            val playlist: Playlist = playlist.playlistDB.playlist!!
            fileContent += """#PLAYLIST:${playlist.title}
                |${
                getPlaylistM3uFormat(
                    playlist = playlist,
                    rootPlaylistsFilesPath = rootPlaylistsFilesPath
                )
            }
                |
            """.trimMargin()
            if (multipleFiles) toReturn += fileContent
        }
        if (!multipleFiles) toReturn += fileContent
        return toReturn
    }

    private fun getPlaylistM3uFormat(playlist: Playlist, rootPlaylistsFilesPath: String): String {
        var toReturn: String = ""
        for (music: Music in playlist.musicCollection) {
            val relativePath: String = music.relativePath
            toReturn += """#EXTINF:${music.durationMs / 1000},${music.title}
                |${if (!relativePath.startsWith("/storage")) rootPlaylistsFilesPath else ""}${relativePath}
                |
            """.trimMargin() //No '/' after rootPlaylistsFilesPath as it is already present in music.relativePath
            //Warning to invisible space, they can make the difference
        }
        return toReturn
    }

    private fun export(context: Context, strings: List<String>, uris: List<Uri>) {
        try {
            for (i: Int in strings.indices) {
                if (writeToUri(context = context, uri = uris[i], string = strings[i])) {
                    showToastOnUiThread(
                        context = context,
                        message = context.getString(R.string.exporting_success)
                    )
                } else {
                    showToastOnUiThread(
                        context = context,
                        message = context.getString(R.string.exporting_failed)
                    )
                }
            }
        } catch (e: Throwable) {
            _logger?.severe(e.message)
            throw e
        }
    }

    fun importPlaylists(context: Context, uri: Uri, fileExtension: FileExtensions) {
        importingPlaylist = true
        val logger = Logger.getLogger()
        CoroutineScope(Dispatchers.IO).launch {
            showToastOnUiThread(
                context = context,
                message = context.getString(R.string.importing)
            )
            try {
                if (uri.path == null) {
                    showToastOnUiThread(
                        context = context,
                        message = context.getString(R.string.file_not_found)
                    )
                    return@launch
                }

                val playlistsWithMusics: List<PlaylistWithMusics> = when (fileExtension) {
                    FileExtensions.JSON -> {
                        val text: List<String> = readTextFromUri(context = context, uri = uri, asSingleText = true)
                            ?: throw Exception()
                        getPlaylistsWithMusicsFromJson(json = text.first())
                    }

                    FileExtensions.M3U -> {
                        val text: List<String> = readTextFromUri(context = context, uri = uri, asSingleText = false)
                            ?: throw Exception()
                        getPlaylistsWithMusicsFromM3U(text = text)
                    }

                    else -> throw UnsupportedOperationException("${fileExtension.value} not supported.")
                }

                importPlaylistsToDatabase(playlistWithMusicsList = playlistsWithMusics)
                try {
                    showToastOnUiThread(
                        context = context,
                        message = context.getString(R.string.importing_success)
                    )
                } catch (_: Throwable) {
                    /*TODO use snackbar instead of this buggy thing */
                }
            } catch (e: LocalMusicNotFoundException) {
                //id is used to store the number of musics missing
                showToastOnUiThread(
                    context = context,
                    message = context.getString(R.string.importing_missed_musics, e.getLocalId())
                )
            } catch (e: Throwable) {
                logger?.severe(e.message)
                throw e
            } finally {
                importingPlaylist = false
            }
        }
    }

    private fun getPlaylistsWithMusicsFromJson(json: String): List<PlaylistWithMusics> {
        return try {
            Json.decodeFromString(json)
        } catch (_: IllegalArgumentException) {
            val playlistWithMusics: PlaylistWithMusics = Json.decodeFromString(json)
            listOf(playlistWithMusics)
        }
    }

    private fun getPlaylistsWithMusicsFromM3U(text: List<String>): List<PlaylistWithMusics> {
        val playlistsWithMusics: MutableList<PlaylistWithMusics> = mutableListOf()
        var i: Int = 0
        do {
            while (text[i].isBlank())
                if (++i > text.lastIndex)
                    return playlistsWithMusics
            val split: List<String> = text[i].split("#PLAYLIST:") //Separate the name of playlist
            if (split.size > 1) {
                val playlistWithMusics: PlaylistWithMusics =
                    PlaylistWithMusics(PlaylistDB(title = split.last()), musics = mutableListOf())
                playlistsWithMusics.add(element = playlistWithMusics)
                i = this.loadPlaylistM3U(
                    playlist = playlistWithMusics,
                    startIndex = i + 1, //start at the next line
                    text = text
                ) //Update the current line after the last one read.
            } else i++
        } while (i <= text.lastIndex)
        return playlistsWithMusics
    }

    /**
     * Get playlist from text as m3u and add it to [playlist].
     *
     * @param playlist the playlist to add musics.
     * @param startIndex the index from where it should start to read.
     * @param text the list of text's lines to read
     *
     * @return [Int] matching the next line to read
     */
    private fun loadPlaylistM3U(playlist: PlaylistWithMusics, startIndex: Int, text: List<String>): Int {
        var i: Int = startIndex
        do {
            if (text[i].isNotBlank()) {
                val split: List<String> = text[i].split("#EXTINF:") //Separate the name of playlist
                if (split.size > 1) {
                    i++
                    while (text[i].isBlank())
                        if (++i > text.lastIndex)
                            return i
                    var path: String = text[i]
                    if (path.startsWith("file:///")) //To support old way using file:///
                        path = path.removePrefix(prefix = "file:///")
                    playlist.musics.add(element = MusicDB(absolutePath = path))
                }
            }
        } while (++i <= text.lastIndex)
        return i
    }

    @Throws(NullPointerException::class)
    private fun importPlaylistsToDatabase(playlistWithMusicsList: List<PlaylistWithMusics>) {
        var numberOfMusicMissing = 0L
        playlistWithMusicsList.forEach { playlistWithMusics: PlaylistWithMusics ->
            val musicList: MutableList<Music> = mutableListOf()
            playlistWithMusics.musics.forEach { musicDB: MusicDB ->
                runIOThread {
                    val music: Music? = musicDB.toMusic()
                    if (music != null) { //If null, music
                        musicList.add(music)
                    } else {
                        numberOfMusicMissing++
                    }
                }
            }
            try {
                createPlaylist(
                    playlistTitle = playlistWithMusics.playlistDB.title,
                    musicList = musicList,
                )
            } catch (_: PlaylistAlreadyExistsException) {
                this.addMusicsToPlaylist(
                    musics = musicList,
                    playlist = playlistWithMusics.playlistDB.playlist!!
                )
            }
        }
        if (numberOfMusicMissing > 0) {
            //id is used to store the number of musics missing
            throw LocalMusicNotFoundException(id = numberOfMusicMissing)
        }
    }

    fun addToLikesPlaylist(music: Music) {
        this.addToSystemPlaylist(systemPlaylist = SystemPlaylists.LIKES, musics = listOf(music))
    }

    fun removeFromLikesPlaylist(music: Music) {
        this.removeFromSystemPlaylist(playlist = SystemPlaylists.LIKES, musics = listOf(music))
    }

    fun removeFromDownloads(music: SubsonicMusic) {
        this.removeFromSystemPlaylist(playlist = SystemPlaylists.DOWNLOADS, musics = listOf(music))
    }

    private fun removeFromSystemPlaylist(playlist: SystemPlaylists, musics: Collection<Music>) {
        try {
            val systemPlaylist: PlaylistWithMusics =
                playlistDao.getPlaylistWithMusics(title = playlist.title)
                    ?: return
            for (music: Music in musics)
                removeMusicFromPlaylist(music = music, playlist = DataManager.getPlaylist(id = systemPlaylist.id)!!)
        } catch (e: Throwable) {
            _logger?.severe(e.message)
            throw e
        }
    }

    /**
     * Cleans playlists of not loaded musics.
     *
     * For each musics from all playlists, check if Satunes has loaded them, if not, remove them
     * from playlists.
     */
    fun cleanPlaylists() {
        _logger?.info("Cleaning playlists")
        val musicsPlaylistsRelList: List<Long> = musicsPlaylistsRelDAO.getAllMusicIds()
        for (musicId: Long in musicsPlaylistsRelList) {
            val musicDB: MusicDB? = musicDao.getWithLocalId(localId = musicId)
            if (musicDB == null) {
                _logger?.warning("Not musicDB matching with id in relation (it's weird)")
                musicsPlaylistsRelDAO.removeAll(musicId = musicId)
                musicDao.delete(musicId = musicId)
            } else {
                runIOThread {
                    val music: Music? = musicDB.toMusic()
                    if (music == null) {
                        _logger?.info("Removing not loaded music")
                        musicsPlaylistsRelDAO.removeAll(musicId = musicId)
                        musicDao.delete(musicId = musicId)
                    }
                }
            }
        }
    }

    fun getOrder(
        playlist: Playlist,
        music: Music
    ): Long {
        //TODO do not use this function but sort directly with sql
        if (!LocalDataLoader.isLoading.value) _logger?.info("Get Order")
        val musicsPlaylistsRelList: List<MusicsPlaylistsRel> =
            musicsPlaylistsRelDAO.getAllFromPlaylist(playlistId = playlist.id!!)
        val musicsPlaylistsRel: MusicsPlaylistsRel =
            musicsPlaylistsRelList.first {
                musicDao.get(musicId = it.musicId)?.toMusic() == music
            }
        return musicsPlaylistsRel.addedDateMs
    }

    fun addToDownloaded(musics: Collection<SubsonicMusic>) {
        this.addToSystemPlaylist(systemPlaylist = SystemPlaylists.DOWNLOADS, musics = musics)
    }

    private fun addToSystemPlaylist(systemPlaylist: SystemPlaylists, musics: Collection<Music>) {
        try {
            val playlist: PlaylistWithMusics? =
                playlistDao.getPlaylistWithMusics(title = systemPlaylist.title)
            if (playlist == null) {
                createPlaylist(
                    musicList = musics,
                    playlistTitle = systemPlaylist.title
                )
            } else {
                for (music: Music in musics)
                    addMusicToPlaylist(music = music, playlist = playlist.playlistDB.playlist!!)
            }
        } catch (e: Throwable) {
            _logger?.severe(e.message)
            throw e
        }
    }

    fun addDownloadedPlaylist(playlist: SubsonicPlaylist) {
        try {
            this.createPlaylist(
                subsonicId = playlist.subsonicId,
                playlistTitle = playlist.title,
                musicList = playlist.musicCollection
            )
        } catch (_: PlaylistAlreadyExistsException) {
            this.addMusicsToPlaylist(musics = playlist.subsonicMusicCollection, playlist = playlist)
        }
    }

    /**
     * Get the artwork stored path if it exists. (Music must have been downloaded)
     *
     * @param subsonicId the music's subsonic id related to the artwork
     *
     * @return the music's artwork
     */
    fun getArtworkPath(subsonicId: String): String? {
        return try {
            this.musicDao.get(subsonicId = subsonicId)?.artworkPath
        } catch (e: Exception) {
            this._logger?.warning(e.stackTraceToString())
            null
        }
    }

    fun updateArtworkPath(subsonicId: String, artworkPath: String) {
        this.musicDao.updateArtworkPath(subsonicId = subsonicId, artworkPath = artworkPath)
    }
}