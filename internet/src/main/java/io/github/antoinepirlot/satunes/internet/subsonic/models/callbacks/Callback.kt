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

/**
 * @file Callback
 * @author Antoine Pirlot (PirloTech)
 * @since 15/07/2026
 */

package io.github.antoinepirlot.satunes.internet.subsonic.models.callbacks

import io.github.antoinepirlot.satunes.database.models.media.subsonic.SubsonicMedia
import io.github.antoinepirlot.satunes.internet.subsonic.SubsonicApiRequester
import io.github.antoinepirlot.satunes.internet.subsonic.models.responses.Error
import okhttp3.Call
import okhttp3.Response
import kotlin.reflect.KClass

internal class Callback(
    subsonicApiRequester: SubsonicApiRequester,
    onDataRetrieved: ((SubsonicMedia) -> Unit)?,
    onSucceed: (() -> Unit)? = null,
    onFinished: (() -> Unit)? = null,
    onError: ((Error?) -> Unit)? = null,
    private val clazz: KClass<*>? //Only SubsonicMedia's classes
) : SubsonicCallback<SubsonicMedia>(
    subsonicApiRequester = subsonicApiRequester,
    onDataRetrieved = onDataRetrieved,
    onSucceed = onSucceed,
    onFinished = onFinished,
    onError = onError
) {

    init {
        if (this.onDataRetrieved != null && clazz == null)
            throw IllegalArgumentException("Clazz must be specified!")
    }

    override fun onResponse(call: Call, response: Response) {
        super.onResponse(call, response)
        this.processData { this.onSucceed?.invoke() }
        this.onFinished?.invoke()
    }

    override fun processData(block: () -> Unit) {
        super.processData {
            this.onDataRetrieved?.invoke(
                this.subsonicResponse!!.getSubsonicMedia(subsonicApiRequester = subsonicApiRequester, clazz = clazz!!)
            )
            block()
        }
    }
}