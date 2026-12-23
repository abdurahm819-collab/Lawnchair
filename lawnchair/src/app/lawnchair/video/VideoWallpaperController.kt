package app.lawnchair.video

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.SurfaceTexture
import android.os.IBinder
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import com.abdurahman.videowallpaperengine.IVideoWallpaperEngine
import com.android.launcher3.InsettableFrameLayout
import com.android.launcher3.LauncherRootView

/**
 * Launcher-side bridge to the optional VideoWallpaperEngine companion.
 *
 * The TextureView is the first child of LauncherRootView, behind DragLayer.
 * This lets the video extend beneath the system bars while launcher content
 * remains above it and continues to own all touch handling.
 */
class VideoWallpaperController(
    private val context: Context,
    private val launcherRoot: LauncherRootView,
) : TextureView.SurfaceTextureListener {

    private val serviceComponent = ComponentName(
        ENGINE_PACKAGE,
        "$ENGINE_PACKAGE.VideoPlaybackService",
    )

    private var engine: IVideoWallpaperEngine? = null
    private var textureView: TextureView? = null
    private var surface: Surface? = null
    private var bound = false
    private var started = false
    private var resumed = false
    private var selectedUri: String? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            engine = IVideoWallpaperEngine.Stub.asInterface(binder)
            refreshSelection()
            // The launcher TextureView can survive while the bound service is
            // stopped and recreated. In that case SurfaceTextureAvailable will
            // not fire again, so explicitly give the new engine the live Surface.
            reattachSurface()
            updatePlayback()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            // Keep the launcher-owned TextureView and its Surface. Android may
            // reconnect this service after a process restart; onServiceConnected
            // will reattach the still-valid Surface to the new player instance.
            engine = null
        }
    }

    fun onStart() {
        started = true
        bindIfNeeded()
        refreshSelection()
    }

    fun onResume() {
        resumed = true
        bindIfNeeded()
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
        if (bound) {
            try {
                context.unbindService(connection)
            } catch (_: IllegalArgumentException) {
            }
            bound = false
            engine = null
        }
    }

    fun onDestroy() {
        onStop()
        removeTextureView()
    }

    private fun bindIfNeeded() {
        if (bound) return
        val intent = Intent().setComponent(serviceComponent)
        bound = try {
            context.bindService(intent, connection, Context.BIND_AUTO_CREATE)
        } catch (_: SecurityException) {
            false
        }
    }

    private fun refreshSelection() {
        val service = engine ?: return
        val uri = try {
            service.getSelectedUri()
        } catch (_: Exception) {
            null
        }
        if (uri.isNullOrBlank()) {
            selectedUri = null
            removeTextureView()
            return
        }
        if (selectedUri != uri) {
            selectedUri = uri
            ensureTextureView()
        }
        updatePlayback()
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
        // LauncherRootView spans the full app window. DragLayer is inset by the
        // status/navigation bars, so placing the video there leaves the old
        // system wallpaper visible in those areas. Ignore root insets and keep
        // this as the first root child, underneath DragLayer and its UI.
        val layoutParams = InsettableFrameLayout.LayoutParams(
            InsettableFrameLayout.LayoutParams.MATCH_PARENT,
            InsettableFrameLayout.LayoutParams.MATCH_PARENT,
        ).apply {
            ignoreInsets = true
        }
        launcherRoot.addView(view, 0, layoutParams)
        view.invalidate()
    }

    private fun removeTextureView() {
        engine?.let {
            try {
                it.setPlaybackEnabled(false)
                it.clearSurface()
            } catch (_: Exception) {
            }
        }
        surface?.release()
        surface = null
        textureView?.let { view ->
            view.surfaceTextureListener = null
            (view.parent as? ViewGroup)?.removeView(view)
        }
        textureView = null
    }

    private fun reattachSurface() {
        val liveSurface = surface?.takeIf { it.isValid } ?: return
        try {
            engine?.attachSurface(liveSurface)
        } catch (_: Exception) {
        }
    }

    private fun updatePlayback() {
        val service = engine ?: return
        val shouldPlay = started && resumed && selectedUri != null && surface?.isValid == true
        try {
            service.setPlaybackEnabled(shouldPlay)
        } catch (_: Exception) {
        }
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        surface?.release()
        val newSurface = Surface(texture)
        surface = newSurface
        try {
            engine?.attachSurface(newSurface)
        } catch (_: Exception) {
        }
        updatePlayback()
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        updatePlayback()
        try {
            engine?.clearSurface()
        } catch (_: Exception) {
        }
        surface?.release()
        surface = null
        return true
    }

    companion object {
        private const val ENGINE_PACKAGE = "com.abdurahman.videowallpaperengine"
    }
}
