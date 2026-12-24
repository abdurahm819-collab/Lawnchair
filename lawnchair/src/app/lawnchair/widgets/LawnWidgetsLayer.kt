package app.lawnchair.widgets

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import app.lawnchair.LawnchairLauncher
import com.android.launcher3.Utilities
import kotlin.math.max
import kotlin.math.min

/**
 * LawnModded-owned widget surface. This intentionally does not use Android
 * AppWidgetHost, RemoteViews, or AppWidgetProvider.
 */
class LawnWidgetsLayer(
    private val launcher: LawnchairLauncher,
) : FrameLayout(launcher) {

    private val store = LawnWidgetStore(launcher)
    private val tiles = LinkedHashMap<String, FrameLayout>()
    private val createButton = Button(launcher).apply { text = "Create a widget" }
    private val doneButton = Button(launcher).apply { text = "Done" }
    private var editing = false
    private var pendingType: LawnWidgetSpec.Type? = null

    init {
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        clipChildren = false
        clipToPadding = false
        isClickable = false
        isFocusable = false

        createButton.setOnClickListener { showTypePicker() }
        doneButton.setOnClickListener { setEditing(false) }
        addView(createButton, LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
        ))
        addView(doneButton, LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.END,
        ))
        renderStoredWidgets()
        setEditing(false)
    }

    fun openWidgets() {
        visibility = VISIBLE
        setEditing(true)
        bringToFront()
    }

    fun handleActivityResult(requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if (requestCode != REQUEST_MEDIA || resultCode != android.app.Activity.RESULT_OK) {
            return requestCode == REQUEST_MEDIA
        }
        val uri = data?.data ?: return true
        val type = pendingType ?: return true
        runCatching {
            launcher.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val spec = LawnWidgetSpec(
            type = type,
            mediaUri = uri.toString(),
            xDp = 16f + (store.getAll().size % 3) * 120f,
            yDp = 120f + (store.getAll().size / 3) * 120f,
        )
        store.save(spec)
        addWidget(spec)
        pendingType = null
        setEditing(true)
        return true
    }

    fun onHostResume() {
        tiles.values.forEach { holder ->
            (holder.getChildAt(0) as? LawnWidgetView)?.resumePlayback()
        }
    }

    fun onHostPause() {
        tiles.values.forEach { holder ->
            (holder.getChildAt(0) as? LawnWidgetView)?.pausePlayback()
        }
    }

    private fun setEditing(value: Boolean) {
        editing = value
        createButton.visibility = if (value) VISIBLE else GONE
        doneButton.visibility = if (value) VISIBLE else GONE
        tiles.values.forEach { holder ->
            holder.foreground = if (value) {
                android.graphics.drawable.GradientDrawable().apply {
                    setColor(android.graphics.Color.TRANSPARENT)
                    setStroke(dp(1), 0xFF8AB4F8.toInt())
                    cornerRadius = dp(20).toFloat()
                }
            } else null
            holder.getChildAt(1)?.visibility = if (value) VISIBLE else GONE
            holder.getChildAt(2)?.visibility = if (value) VISIBLE else GONE
            (holder.getChildAt(0) as? LawnWidgetView)?.isClickable = !value
        }
    }

    private fun showTypePicker() {
        val labels = arrayOf("Photo", "Video", "App")
        AlertDialog.Builder(launcher)
            .setTitle("Create a widget")
            .setItems(labels) { _, which ->
                when (which) {
                    0 -> launchMediaPicker(LawnWidgetSpec.Type.PHOTO)
                    1 -> launchMediaPicker(LawnWidgetSpec.Type.VIDEO)
                    2 -> showAppPicker()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun launchMediaPicker(type: LawnWidgetSpec.Type) {
        pendingType = type
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            this.type = if (type == LawnWidgetSpec.Type.PHOTO) "image/*" else "video/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        launcher.startActivityForResult(intent, REQUEST_MEDIA)
    }

    private fun showAppPicker() {
        val pm = launcher.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(intent, 0)
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }
        if (apps.isEmpty()) return
        val labels = apps.map { it.loadLabel(pm).toString() }.toTypedArray()
        AlertDialog.Builder(launcher)
            .setTitle("Choose an app")
            .setItems(labels) { _, which ->
                val packageName = apps[which].activityInfo.packageName
                val spec = LawnWidgetSpec(
                    type = LawnWidgetSpec.Type.APP,
                    packageName = packageName,
                    xDp = 16f + (store.getAll().size % 3) * 120f,
                    yDp = 120f + (store.getAll().size / 3) * 120f,
                )
                store.save(spec)
                addWidget(spec)
                setEditing(true)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun renderStoredWidgets() {
        store.getAll().forEach(::addWidget)
    }

    private fun addWidget(spec: LawnWidgetSpec) {
        tiles.remove(spec.id)?.let(::removeView)
        val holder = FrameLayout(launcher)
        val widget = LawnWidgetView(launcher, spec)
        holder.addView(widget, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        val resize = TextView(launcher).apply {
            text = "↘"
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(android.graphics.Color.WHITE)
            setBackgroundColor(0xCC30343B.toInt())
            visibility = if (editing) VISIBLE else GONE
        }
        holder.addView(resize, LayoutParams(dp(30), dp(30), Gravity.BOTTOM or Gravity.END))
        val remove = TextView(launcher).apply {
            text = "×"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(android.graphics.Color.WHITE)
            setBackgroundColor(0xCCB3261E.toInt())
            visibility = if (editing) VISIBLE else GONE
            setOnClickListener {
                store.remove(spec.id)
                tiles.remove(spec.id)
                removeView(holder)
            }
        }
        holder.addView(remove, LayoutParams(dp(30), dp(30), Gravity.TOP or Gravity.END))
        holder.x = dp(spec.xDp).toFloat()
        holder.y = dp(spec.yDp).toFloat()
        addView(holder, LayoutParams(dp(spec.widthDp), dp(spec.heightDp)))
        tiles[spec.id] = holder

        var lastX = 0f
        var lastY = 0f
        widget.setOnTouchListener { view, event ->
            if (!editing) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastX = event.rawX
                    lastY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    holder.x += event.rawX - lastX
                    holder.y += event.rawY - lastY
                    lastX = event.rawX
                    lastY = event.rawY
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    persistGeometry(spec, holder)
                    true
                }
                else -> true
            }
        }
        resize.setOnTouchListener { _, event ->
            if (!editing) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastX = event.rawX
                    lastY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val params = holder.layoutParams
                    params.width = max(dp(64), params.width + (event.rawX - lastX).toInt())
                    params.height = max(dp(64), params.height + (event.rawY - lastY).toInt())
                    holder.layoutParams = params
                    lastX = event.rawX
                    lastY = event.rawY
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    persistGeometry(spec, holder)
                    true
                }
                else -> true
            }
        }
        holder.setOnLongClickListener {
            AlertDialog.Builder(launcher)
                .setItems(arrayOf("Remove widget", "Cancel")) { _, which ->
                    if (which == 0) {
                        store.remove(spec.id)
                        tiles.remove(spec.id)
                        removeView(holder)
                    }
                }.show()
            true
        }
    }

    private fun persistGeometry(original: LawnWidgetSpec, holder: FrameLayout) {
        val density = resources.displayMetrics.density
        val updated = original.copy(
            xDp = holder.x / density,
            yDp = holder.y / density,
            widthDp = holder.layoutParams.width / density,
            heightDp = holder.layoutParams.height / density,
        )
        store.save(updated)
        val widget = holder.getChildAt(0) as? LawnWidgetView
        widget?.update(updated)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val REQUEST_MEDIA = 0x4C57
    }
}
