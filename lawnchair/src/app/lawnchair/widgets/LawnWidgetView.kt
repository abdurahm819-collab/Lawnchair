package app.lawnchair.widgets

import android.content.Context
import android.content.Intent
import android.graphics.Outline
import android.net.Uri
import android.view.View
import android.view.ViewOutlineProvider
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.VideoView
import android.widget.ImageView.ScaleType

/**
 * Renderer for LawnModded-owned widgets. These tiles deliberately do not
 * inflate Android RemoteViews or AppWidgetHostView instances.
 */
class LawnWidgetView(
    context: Context,
    var spec: LawnWidgetSpec,
) : FrameLayout(context) {

    private val image = ImageView(context)
    private var video: VideoView? = null
    private var playbackAllowed = false

    init {
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dp(20f))
            }
        }
        render()
    }

    /** Updates saved geometry without recreating the video surface. */
    fun updateSpec(next: LawnWidgetSpec) {
        spec = next
    }

    /** Re-renders a widget after its media or application has been changed. */
    fun updateContent(next: LawnWidgetSpec) {
        spec = next
        render()
    }

    fun setPlaybackAllowed(allowed: Boolean) {
        playbackAllowed = allowed
        val player = video ?: return
        if (!allowed) {
            if (player.isPlaying) player.pause()
        } else if (visibility == VISIBLE && windowVisibility == VISIBLE) {
            player.start()
        }
    }

    private fun render() {
        video?.stopPlayback()
        video = null
        removeAllViews()

        when (spec.type) {
            LawnWidgetSpec.Type.PHOTO -> renderPhoto()
            LawnWidgetSpec.Type.VIDEO -> renderVideo()
            LawnWidgetSpec.Type.APP -> renderApp()
        }
    }

    private fun renderPhoto() {
        image.scaleType = ScaleType.CENTER_CROP
        image.setPadding(0, 0, 0, 0)
        image.setImageURI(spec.mediaUri?.let(Uri::parse))
        addView(image, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        setOnClickListener(null)
        contentDescription = "Photo widget"
    }

    private fun renderVideo() {
        val uri = spec.mediaUri?.let(Uri::parse) ?: return
        val player = VideoView(context)
        video = player
        addView(player, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        player.setVideoURI(uri)
        player.setOnPreparedListener { mediaPlayer ->
            mediaPlayer.isLooping = true
            mediaPlayer.setVolume(0f, 0f)
            if (playbackAllowed && visibility == VISIBLE && windowVisibility == VISIBLE) {
                player.start()
            } else {
                player.pause()
            }
        }
        player.setOnErrorListener { _, _, _ ->
            playbackAllowed = false
            true
        }
        setOnClickListener(null)
        contentDescription = "Video widget"
    }

    private fun renderApp() {
        val packageName = spec.packageName ?: return
        val appIcon = runCatching {
            context.packageManager.getApplicationIcon(packageName)
        }.getOrNull() ?: return

        image.scaleType = ScaleType.FIT_CENTER
        image.setPadding(dp(12f).toInt(), dp(12f).toInt(), dp(12f).toInt(), dp(12f).toInt())
        image.setImageDrawable(appIcon)
        addView(image, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        contentDescription = runCatching {
            context.packageManager.getApplicationLabel(
                context.packageManager.getApplicationInfo(packageName, 0),
            ).toString()
        }.getOrDefault("App shortcut")

        setOnClickListener {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
            }
        }
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (changedView === this && visibility != VISIBLE) {
            setPlaybackAllowed(false)
        }
    }

    override fun onDetachedFromWindow() {
        setPlaybackAllowed(false)
        super.onDetachedFromWindow()
    }

    private fun dp(value: Float): Float =
        value * resources.displayMetrics.density
}
