package app.lawnchair.ui.preferences.destinations

import android.app.WallpaperManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavGraphBuilder
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.preferenceGraph
import com.android.launcher3.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val VIDEO_WALLPAPER_PREFS = "lawnmodded_video_wallpaper"
private const val SELECTED_VIDEO_URI = "selected_video_uri"
private const val VIDEO_VOLUME_PERCENT = "video_volume_percent"
private const val VIDEO_AUDIO_MUTED = "video_audio_muted"

fun NavGraphBuilder.experimentalFeaturesGraph(route: String) {
    preferenceGraph(route, { ExperimentalFeaturesPreferences() })
}

@Composable
fun ExperimentalFeaturesPreferences() {
    PreferenceLayout(label = stringResource(id = R.string.experimental_features_label)) {
        VideoWallpaperPreference()
    }
}

@Composable
private fun VideoWallpaperPreference() {
    val context = LocalContext.current
    val preferences = remember {
        context.getSharedPreferences(VIDEO_WALLPAPER_PREFS, android.content.Context.MODE_PRIVATE)
    }
    var selectedUri by remember {
        mutableStateOf(preferences.getString(SELECTED_VIDEO_URI, null)?.let { Uri.parse(it) })
    }
    var volumePercent by remember {
        mutableStateOf(preferences.getInt(VIDEO_VOLUME_PERCENT, 100).coerceIn(0, 100).toFloat())
    }
    var audioMuted by remember {
        mutableStateOf(preferences.getBoolean(VIDEO_AUDIO_MUTED, true))
    }
    var previewView by remember { mutableStateOf<VideoView?>(null) }
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) {
        onDispose { previewView?.stopPlayback() }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (_: SecurityException) {
                // Some document providers do not offer persistable permissions.
            }
            preferences.edit().putString(SELECTED_VIDEO_URI, uri.toString()).apply()
            selectedUri = uri

            // Keep Android's Recents background visually matched to the video.
            // The launcher still renders the moving video independently.
            scope.launch {
                val snapshotApplied = withContext(Dispatchers.IO) {
                    val retriever = MediaMetadataRetriever()
                    var frame: android.graphics.Bitmap? = null
                    try {
                        retriever.setDataSource(context, uri)
                        frame = retriever.getFrameAtTime(
                            0L,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        ) ?: throw IllegalStateException("Could not extract the video's first frame")
                        WallpaperManager.getInstance(context).setBitmap(
                            frame,
                            null,
                            true,
                            WallpaperManager.FLAG_SYSTEM,
                        )
                        true
                    } catch (_: Exception) {
                        false
                    } finally {
                        frame?.recycle()
                        runCatching { retriever.release() }
                    }
                }
                Toast.makeText(
                    context,
                    if (snapshotApplied) {
                        "Home wallpaper snapshot updated"
                    } else {
                        "Video selected, but the wallpaper snapshot could not be applied"
                    },
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(id = R.string.video_wallpaper_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(id = R.string.video_wallpaper_summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (selectedUri != null) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp),
                    factory = { viewContext ->
                        VideoView(viewContext).apply {
                            previewView = this
                            tag = selectedUri.toString()
                            setVideoURI(selectedUri)
                            setOnPreparedListener { player ->
                                player.isLooping = true
                                player.setVolume(0f, 0f)
                                start()
                            }
                        }
                    },
                    update = { videoView ->
                        if (videoView.tag != selectedUri.toString()) {
                            videoView.tag = selectedUri.toString()
                            videoView.setVideoURI(selectedUri)
                            videoView.setOnPreparedListener { player ->
                                player.isLooping = true
                                player.setVolume(0f, 0f)
                                videoView.start()
                            }
                        }
                    },
                )
                Text(
                    text = stringResource(id = R.string.video_wallpaper_selected),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { videoPicker.launch(arrayOf("video/*")) }) {
                        Text(stringResource(id = R.string.video_wallpaper_change))
                    }
                    OutlinedButton(onClick = {
                        preferences.edit().remove(SELECTED_VIDEO_URI).apply()
                        selectedUri = null
                    }) {
                        Text(stringResource(id = R.string.video_wallpaper_remove))
                    }
                }
            } else {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(id = R.string.video_wallpaper_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(id = R.string.video_wallpaper_empty_summary),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { videoPicker.launch(arrayOf("video/*")) },
                ) {
                    Text(stringResource(id = R.string.video_wallpaper_choose))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(id = R.string.video_wallpaper_audio_mute),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = stringResource(id = R.string.video_wallpaper_audio_mute_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = audioMuted,
                    onCheckedChange = { muted ->
                        audioMuted = muted
                        preferences.edit().putBoolean(VIDEO_AUDIO_MUTED, muted).apply()
                    },
                )
            }
            Text(
                text = stringResource(id = R.string.video_wallpaper_audio_volume, volumePercent.toInt()),
                style = MaterialTheme.typography.titleSmall,
            )
            Slider(
                value = volumePercent,
                onValueChange = { value ->
                    volumePercent = value
                    preferences.edit().putInt(VIDEO_VOLUME_PERCENT, value.toInt()).apply()
                },
                valueRange = 0f..100f,
                steps = 99,
                enabled = !audioMuted,
            )

            Text(
                text = stringResource(id = R.string.video_wallpaper_preview_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
