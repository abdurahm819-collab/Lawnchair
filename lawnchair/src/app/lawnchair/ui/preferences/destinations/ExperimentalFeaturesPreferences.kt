package app.lawnchair.ui.preferences.destinations

import android.content.Intent
import android.net.Uri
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavGraphBuilder
import app.lawnchair.LawnchairLauncher
import app.lawnchair.preferences.getAdapter
import app.lawnchair.preferences.preferenceManager
import app.lawnchair.preferences2.preferenceManager2
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.preferenceGraph
import com.android.launcher3.R

private const val VIDEO_WALLPAPER_PREFS = "lawnmodded_video_wallpaper"
private const val SELECTED_VIDEO_URI = "selected_video_uri"

fun NavGraphBuilder.experimentalFeaturesGraph(route: String) {
    preferenceGraph(route, { ExperimentalFeaturesPreferences() })
}

@Composable
fun ExperimentalFeaturesPreferences() {
    val prefs = preferenceManager()
    val prefs2 = preferenceManager2()
    PreferenceLayout(label = stringResource(id = R.string.experimental_features_label)) {
        LawnWidgetsPreference()
        VideoWallpaperPreference()

        PreferenceGroup(heading = stringResource(id = R.string.other_experimental_features)) {
            SwitchPreference(
                adapter = prefs2.enableFontSelection.getAdapter(),
                label = stringResource(id = R.string.font_picker_label),
                description = stringResource(id = R.string.font_picker_description),
            )
            SwitchPreference(
                adapter = prefs2.enableSmartspaceCalendarSelection.getAdapter(),
                label = stringResource(id = R.string.smartspace_calendar_label),
                description = stringResource(id = R.string.smartspace_calendar_description),
            )
            SwitchPreference(
                adapter = prefs.workspaceIncreaseMaxGridSize.getAdapter(),
                label = stringResource(id = R.string.workspace_increase_max_grid_size_label),
                description = stringResource(id = R.string.workspace_increase_max_grid_size_description),
            )
            SwitchPreference(
                adapter = prefs2.alwaysReloadIcons.getAdapter(),
                label = stringResource(id = R.string.always_reload_icons_label),
                description = stringResource(id = R.string.always_reload_icons_description),
            )
            SwitchPreference(
                adapter = prefs.performWideSearchExperimental.getAdapter(),
                label = stringResource(id = R.string.perform_wide_search_title),
                description = stringResource(id = R.string.perform_wide_search_description),
            )
            SwitchPreference(
                adapter = prefs.recentsActionLocked.getAdapter(),
                label = stringResource(id = R.string.recents_lock_unlock),
                description = stringResource(id = R.string.recents_lock_unlock_description),
            )
        }
    }
}

@Composable
private fun LawnWidgetsPreference() {
    val context = LocalContext.current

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
                text = "LawnWidgets",
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "Create and manage custom photo, video, and app widgets on your home screen.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    LawnchairLauncher.instance?.openLawnWidgets()
                    context.startActivity(
                        Intent(Intent.ACTION_MAIN)
                            .addCategory(Intent.CATEGORY_HOME)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                },
            ) {
                Text("Open widget editor")
            }
        }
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
    var previewView by remember { mutableStateOf<VideoView?>(null) }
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

            Text(
                text = stringResource(id = R.string.video_wallpaper_preview_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
