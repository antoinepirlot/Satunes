package io.github.antoinepirlot.satunes.ui.components.dialog.media.options

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.antoinepirlot.satunes.data.local.LocalMainScope
import io.github.antoinepirlot.satunes.data.local.LocalSnackBarHostState
import io.github.antoinepirlot.satunes.data.viewmodels.DataViewModel
import io.github.antoinepirlot.satunes.data.viewmodels.PlaybackViewModel
import io.github.antoinepirlot.satunes.data.viewmodels.SubsonicViewModel
import io.github.antoinepirlot.satunes.database.models.DownloadStatus
import io.github.antoinepirlot.satunes.database.models.media.subsonic.SubsonicMedia
import io.github.antoinepirlot.satunes.ui.components.dialog.options.DialogOption
import io.github.antoinepirlot.satunes.ui.utils.onDownloadButtonClick
import io.github.antoinepirlot.satunes.utils.getDownloadIcon
import kotlinx.coroutines.CoroutineScope

/**
 * @author Antoine Pirlot 23/12/2025
 */
@Composable
fun DownloadMediaOption(
    modifier: Modifier = Modifier,
    subsonicViewModel: SubsonicViewModel = viewModel(),
    playbackViewModel: PlaybackViewModel = viewModel(),
    dataViewModel: DataViewModel = viewModel(),
    media: SubsonicMedia
) {
    val scope: CoroutineScope = LocalMainScope.current
    val snackbarHostState: SnackbarHostState = LocalSnackBarHostState.current
    val downloadStatus: DownloadStatus = media.downloadStatus

    DialogOption(
        modifier = modifier,
        enabled = downloadStatus != DownloadStatus.DOWNLOADING,
        onClick = {
            onDownloadButtonClick(
                subsonicViewModel = subsonicViewModel,
                playbackViewModel = playbackViewModel,
                dataViewModel = dataViewModel,
                scope = scope,
                snackbarHostState = snackbarHostState,
                media = media
            )
        },
        jetpackLibsIcons = getDownloadIcon(status = downloadStatus),
        text = stringResource(id = downloadStatus.stringId),
    )
}