package app.lawnchair.video

import android.content.Context
import android.graphics.SurfaceTexture
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import android.view.View
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.android.launcher3.InsettableFrameLayout
import com.android.launcher3.LauncherRootView

/**
 * Owns the in-process video wallpaper renderer.
 *
 * Playback is paused when Lawnchair loses foreground visibility, but the
 * TextureView remains in the launcher hierarchy. A recreated Surface is
 * attached to the existing player without resetting the selected video.
 */
class VideoWallpaperController(
    private val context: Context,
    private val launcherRoot: LauncherRootView,
) : TextureView.SurfaceTextureListener {

    private val preferences by lazy {
        context.getSharedPreferences(VIDEO_WALLPAPER_PREFS, Context.MODE_PRIVATE)
    }

    private var textureView: TextureView? = null
    private var surface: Surface? = null
    private var player: ExoPlayer? = null
    private var started = false
    private var resumed = false
    private var selectedUri: String? = null

    fun onStart() {
        started = true
        refreshSelection()
        updatePlayback()
    }

    fun onResume() {
        resumed = true
        refreshSelection()
        updatePlayback()
    }

    fun onPause() {
        resumed = false
        updatePlayback()
    }

    fun onStop() {
        started = false
        updatePlayback()
    }

    fun onDestroy() {
        started = false
        resumed = false
        player?.clearVideoSurface()
        player?.release()
        player = null
        surface?.release()
        surface = null
        textureView?.surfaceTextureListener = null
        textureView?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }
        textureView = null
    }

    private fun refreshSelection() {
        val uri = preferences.getString(SELECTED_VIDEO_URI, null)
        if (uri == selectedUri) return

        selectedUri = uri
        if (uri.isNullOrBlank()) {
            player?.stop()
            player?.clearMediaItems()
            removeTextureView()
            return
        }

        ensureTextureView()
        val exo = ensurePlayer()
        exo.setMediaItem(MediaItem.fromUri(Uri.parse(uri)))
        exo.repeatMode = Player.REPEAT_MODE_ONE
        exo.volume = 0f
        exo.prepare()
        updatePlayback()
    }

    private fun ensurePlayer(): ExoPlayer {
        player?.let { return it }
        val trackSelector = DefaultTrackSelector(context).apply {
            // Do not select or decode audio tracks from wallpaper videos.
            parameters = buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .build()
        }
        return ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .build()
            .also { exo ->
                exo.repeatMode = Player.REPEAT_MODE_ONE
                exo.volume = 0f
                exo.playWhenReady = false
                exo.addListener(object : Player.Listener {
                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        if (selectedUri != null) {
                            exo.prepare()
                            updatePlayback()
                        }
                    }
                })
                player = exo
                surface?.takeIf { it.isValid }?.let(exo::setVideoSurface)
            }
    }

    private fun ensureTextureView() {
        if (textureView != null) return
        val view = TextureView(context).apply {
            isOpaque = false
            isClickable = false
            isFocusable = false
            surfaceTextureListener = this@VideoWallpaperController
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        textureView = view
        val layoutParams = InsettableFrameLayout.LayoutParams(
            InsettableFrameLayout.LayoutParams.MATCH_PARENT,
            InsettableFrameLayout.LayoutParams.MATCH_PARENT,
        ).apply { ignoreInsets = true }
        launcherRoot.addView(view, 0, layoutParams)
        view.invalidate()
    }

    private fun removeTextureView() {
        player?.clearVideoSurface()
        surface?.release()
        surface = null
        textureView?.let { view ->
            view.surfaceTextureListener = null
            (view.parent as? android.view.ViewGroup)?.removeView(view)
        }
        textureView = null
    }

    private fun updatePlayback() {
        val exo = player ?: return
        val shouldPlay = started && resumed && selectedUri != null && surface?.isValid == true
        if (shouldPlay) {
            if (exo.playbackState == Player.STATE_IDLE) exo.prepare()
            exo.play()
        } else {
            // Pause only. Do not clear the Surface or remove the TextureView:
            // the last rendered frame remains available while another app is open.
            exo.pause()
        }
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        surface?.release()
        surface = Surface(texture)
        ensurePlayer().setVideoSurface(surface)
        updatePlayback()
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        // The system is destroying this SurfaceTexture. Detach the player but
        // retain the player, selected URI and playback position for recreation.
        player?.clearVideoSurface()
        surface?.release()
        surface = null
        return true
    }

    companion object {
        private const val VIDEO_WALLPAPER_PREFS = "lawnmodded_video_wallpaper"
        private const val SELECTED_VIDEO_URI = "selected_video_uri"
    }
}
