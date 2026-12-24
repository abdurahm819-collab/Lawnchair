package app.lawnchair.widgets

import android.content.Context
import android.content.Intent
import android.graphics.Outline
import android.net.Uri
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.VideoView
import android.widget.ImageView.ScaleType
import android.view.ViewGroup.LayoutParams.MATCH_PARENT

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
    private var playbackEnabled = true

    init {
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dp(20f))
            }
        }
        addView(image, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        render()
    }

    fun update(next: LawnWidgetSpec) {
        spec = next
        render()
    }

    fun pausePlayback() {
        playbackEnabled = false
        video?.let { if (it.isPlaying) it.pause() }
    }

    fun resumePlayback() {
        playbackEnabled = true
        video?.let { player ->
            if (playbackEnabled && visibility == VISIBLE && windowVisibility == VISIBLE) player.start()
        }
    }

    private fun render() {
        video?.stopPlayback()
        video = null
        image.visibility = GONE
        removeView(image)

        when (spec.type) {
            LawnWidgetSpec.Type.PHOTO -> renderPhoto()
            LawnWidgetSpec.Type.VIDEO -> renderVideo()
            LawnWidgetSpec.Type.APP -> renderApp()
        }
    }

    private fun renderPhoto() {
        image.scaleType = ScaleType.CENTER_CROP
        image.setImageURI(spec.mediaUri?.let(Uri::parse))
        image.visibility = VISIBLE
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
            if (visibility == VISIBLE && windowVisibility == VISIBLE) player.start()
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
        image.setPadding(dp(18f).toInt(), dp(18f).toInt(), dp(18f).toInt(), dp(18f).toInt())
        image.setImageDrawable(appIcon)
        image.visibility = VISIBLE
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

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        resumePlayback()
    }

    override fun onDetachedFromWindow() {
        pausePlayback()
        super.onDetachedFromWindow()
    }

    private fun dp(value: Float): Float =
        value * resources.displayMetrics.density
}
