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

package io.github.antoinepirlot.satunes.database.models

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.antoinepirlot.satunes.database.utils.md5

/**
 * @author Antoine Pirlot 01/10/2025
 */
class User(
    url: String,
    username: String,
    password: String
) {
    var password: String by mutableStateOf(value = password)
    lateinit var salt: String
        private set

    var username: String by mutableStateOf(value = username)
    var url: String by mutableStateOf(value = url)

    fun getMd5Password(): String {
        this.salt = Math.random().toString()
        return this.password.md5(salt = this.salt)
    }

    fun isFilled(): Boolean = url.isNotBlank() && username.isNotBlank() && password.isNotBlank()
}