package io.github.antoinepirlot.satunes.database.models

import io.github.antoinepirlot.jetpack_libs.models.JetpackLibsIcons
import io.github.antoinepirlot.satunes.database.R

/**
 * @author Antoine Pirlot 23/12/2025
 */
enum class DownloadStatus(val stringId: Int, val icon: JetpackLibsIcons) {
    NOT_DOWNLOADED(stringId = R.string.download_text, icon = JetpackLibsIcons.DOWNLOAD),
    DOWNLOADED(stringId = R.string.downloaded_text, icon = JetpackLibsIcons.DOWNLOADED),
    DOWNLOADING(stringId = R.string.downloading_text, icon = JetpackLibsIcons.DOWNLOADING),
    ERROR(stringId = R.string.download_text, JetpackLibsIcons.DOWNLOAD_ERROR);

}