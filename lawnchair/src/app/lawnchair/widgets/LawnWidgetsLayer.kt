package app.lawnchair.widgets

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import app.lawnchair.LawnchairLauncher
import com.android.launcher3.CellLayout
import com.android.launcher3.LauncherState
import com.android.launcher3.statemanager.StateManager
import kotlin.math.ceil
import kotlin.math.max

/**
 * LawnModded-owned home-screen widgets.
 *
 * Widget positions are stored relative to a Workspace screen, while this view
 * is a transparent DragLayer overlay. That lets widgets follow Workspace page
 * scrolling without registering them as Android AppWidgets.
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
    private var pendingWidgetId: String? = null
    private var draggingWidgetId: String? = null
    private var hostResumed = false

    private val workspaceScrollListener = ViewTreeObserver.OnScrollChangedListener {
        updateWidgetPositions()
    }
    private val workspaceLayoutListener = ViewTreeObserver.OnGlobalLayoutListener {
        updateWidgetPositions()
    }
    private val stateListener = object : StateManager.StateListener<LauncherState> {
        override fun onStateTransitionStart(toState: LauncherState) {
            applyLauncherState(toState)
        }

        override fun onStateTransitionComplete(finalState: LauncherState) {
            applyLauncherState(finalState)
        }
    }

    init {
        setBackgroundColor(Color.TRANSPARENT)
        clipChildren = false
        clipToPadding = false
        isClickable = false
        isFocusable = false
        visibility = GONE

        createButton.setOnClickListener { showTypePicker() }
        doneButton.setOnClickListener { setEditing(false) }
        addView(
            createButton,
            LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
            ).apply {
                bottomMargin = dp(18)
            },
        )
        addView(
            doneButton,
            LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.END,
            ).apply {
                bottomMargin = dp(18)
                marginEnd = dp(16)
            },
        )

        renderStoredWidgets()
        setEditing(false)
    }

    fun openWidgets() {
        visibility = VISIBLE
        bringToFront()
        setEditing(true)
        updateWidgetPositions()
    }

    fun handleActivityResult(requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if (requestCode != REQUEST_MEDIA) return false

        val type = pendingType
        val widgetId = pendingWidgetId
        pendingType = null
        pendingWidgetId = null
        if (resultCode != Activity.RESULT_OK || data?.data == null || type == null) {
            return true
        }

        val uri = data.data!!
        val hasPersistentAccess = runCatching {
            launcher.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
            launcher.contentResolver.persistedUriPermissions.any { permission ->
                permission.uri == uri &&
                    permission.isReadPermission
            }
        }.getOrDefault(false)
        if (!hasPersistentAccess) {
            Toast.makeText(
                launcher,
                "This file provider did not allow persistent access. Choose the file again using the system file picker.",
                Toast.LENGTH_LONG,
            ).show()
            return true
        }

        if (widgetId != null) {
            val existing = store.getAll().firstOrNull { it.id == widgetId } ?: run {
                releaseUriPermissionIfUnused(uri.toString())
                return true
            }
            val oldUri = existing.mediaUri
            val updated = existing.copy(mediaUri = uri.toString())
            store.save(updated)
            oldUri?.takeIf { it != uri.toString() }?.let(::releaseUriPermissionIfUnused)
            val holder = tiles[widgetId]
            holder?.tag = updated
            (holder?.getChildAt(0) as? LawnWidgetView)?.updateContent(updated)
            openWidgets()
            return true
        }

        val screenId = currentScreenId()
        val size = defaultSize(type)
        val position = findAvailablePosition(screenId, size.first, size.second)
        if (position == null) {
            releaseUriPermissionIfUnused(uri.toString())
            Toast.makeText(launcher, "No free space on this home screen.", Toast.LENGTH_SHORT).show()
            return true
        }
        val spec = LawnWidgetSpec(
            type = type,
            page = screenId,
            mediaUri = uri.toString(),
            xDp = position.first,
            yDp = position.second,
            widthDp = size.first,
            heightDp = size.second,
        )
        store.save(spec)
        addWidget(spec)
        openWidgets()
        return true
    }

    fun onHostResume() {
        hostResumed = true
        if (visibility != VISIBLE) return
        updateWidgetPositions()
    }

    fun onHostPause() {
        hostResumed = false
        tiles.values.forEach { holder ->
            (holder.getChildAt(0) as? LawnWidgetView)?.setPlaybackAllowed(false)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        launcher.stateManager.addStateListener(stateListener)
        val observer = launcher.workspace.viewTreeObserver
        if (observer.isAlive) {
            observer.addOnScrollChangedListener(workspaceScrollListener)
            observer.addOnGlobalLayoutListener(workspaceLayoutListener)
        }
        applyLauncherState(launcher.stateManager.state)
        updateWidgetPositions()
    }

    override fun onDetachedFromWindow() {
        launcher.stateManager.removeStateListener(stateListener)
        val observer = launcher.workspace.viewTreeObserver
        if (observer.isAlive) {
            observer.removeOnScrollChangedListener(workspaceScrollListener)
            observer.removeOnGlobalLayoutListener(workspaceLayoutListener)
        }
        super.onDetachedFromWindow()
    }

    private fun applyLauncherState(state: LauncherState) {
        val isHomeSurface = state == LauncherState.NORMAL
        visibility = if (isHomeSurface) VISIBLE else GONE
        if (!isHomeSurface) setEditing(false)
        if (isHomeSurface) updateWidgetPositions() else onHostPause()
    }

    private fun setEditing(value: Boolean) {
        editing = value
        createButton.visibility = if (value) VISIBLE else GONE
        doneButton.visibility = if (value) VISIBLE else GONE
        tiles.forEach { (_, holder) ->
            holder.foreground = if (value) {
                GradientDrawable().apply {
                    setColor(Color.TRANSPARENT)
                    setStroke(dp(1), 0xFF8AB4F8.toInt())
                    cornerRadius = dp(20).toFloat()
                }
            } else {
                null
            }
            holder.getChildAt(1)?.visibility = if (value) VISIBLE else GONE
            holder.getChildAt(2)?.visibility = if (value) VISIBLE else GONE
            holder.getChildAt(3)?.visibility = if (value) VISIBLE else GONE
            (holder.getChildAt(0) as? LawnWidgetView)?.let { widget ->
                widget.isClickable = !value && widget.spec.type == LawnWidgetSpec.Type.APP
            }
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

    private fun launchMediaPicker(type: LawnWidgetSpec.Type, widgetId: String? = null) {
        pendingType = type
        pendingWidgetId = widgetId
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            this.type = if (type == LawnWidgetSpec.Type.PHOTO) "image/*" else "video/*"
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
            )
        }
        launcher.startActivityForResult(intent, REQUEST_MEDIA)
    }

    private fun showAppPicker(widgetId: String? = null) {
        val pm = launcher.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launcherIntent, 0)
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }

        if (apps.isEmpty()) {
            AlertDialog.Builder(launcher)
                .setMessage("No launchable apps were found.")
                .setPositiveButton("OK", null)
                .show()
            return
        }

        val labels = apps.map { it.loadLabel(pm).toString() }.toTypedArray()
        AlertDialog.Builder(launcher)
            .setTitle("Choose an app")
            .setItems(labels) { _, which ->
                val packageName = apps[which].activityInfo.packageName
                val existing = widgetId?.let { id -> store.getAll().firstOrNull { it.id == id } }
                val spec = if (existing != null) {
                    existing.copy(packageName = packageName)
                } else {
                    val screenId = currentScreenId()
                    val size = defaultSize(LawnWidgetSpec.Type.APP)
                    val position = findAvailablePosition(screenId, size.first, size.second)
                    if (position == null) {
                        Toast.makeText(launcher, "No free space on this home screen.", Toast.LENGTH_SHORT).show()
                        return@setItems
                    }
                    LawnWidgetSpec(
                        type = LawnWidgetSpec.Type.APP,
                        packageName = packageName,
                        page = screenId,
                        xDp = position.first,
                        yDp = position.second,
                        widthDp = size.first,
                        heightDp = size.second,
                    )
                }
                store.save(spec)
                if (existing != null) {
                    val holder = tiles[existing.id]
                    holder?.tag = spec
                    (holder?.getChildAt(0) as? LawnWidgetView)?.updateContent(spec)
                } else {
                    addWidget(spec)
                }
                openWidgets()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showWidgetEditor(spec: LawnWidgetSpec) {
        val changeLabel = when (spec.type) {
            LawnWidgetSpec.Type.PHOTO -> "Change photo"
            LawnWidgetSpec.Type.VIDEO -> "Change video"
            LawnWidgetSpec.Type.APP -> "Choose another app"
        }
        AlertDialog.Builder(launcher)
            .setTitle("Edit widget")
            .setItems(arrayOf(changeLabel, "Cancel")) { _, which ->
                if (which == 0) {
                    when (spec.type) {
                        LawnWidgetSpec.Type.PHOTO,
                        LawnWidgetSpec.Type.VIDEO -> launchMediaPicker(spec.type, spec.id)
                        LawnWidgetSpec.Type.APP -> showAppPicker(spec.id)
                    }
                }
            }
            .show()
    }

    private fun renderStoredWidgets() {
        store.getAll().forEach(::addWidget)
    }

    private fun addWidget(spec: LawnWidgetSpec) {
        tiles.remove(spec.id)?.let(::removeView)

        val holder = FrameLayout(launcher).apply {
            clipChildren = false
            clipToPadding = false
            tag = spec
        }
        val widget = LawnWidgetView(launcher, spec)
        holder.addView(
            widget,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )

        val resize = TextView(launcher).apply {
            text = "↘"
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setBackgroundColor(0xCC30343B.toInt())
            visibility = if (editing) VISIBLE else GONE
            contentDescription = "Resize widget"
        }
        holder.addView(resize, LayoutParams(dp(32), dp(32), Gravity.BOTTOM or Gravity.END))

        val remove = TextView(launcher).apply {
            text = "×"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setBackgroundColor(0xCCB3261E.toInt())
            visibility = if (editing) VISIBLE else GONE
            contentDescription = "Remove widget"
            setOnClickListener { removeWidget(spec.id, holder) }
        }
        holder.addView(remove, LayoutParams(dp(32), dp(32), Gravity.TOP or Gravity.END))

        val edit = TextView(launcher).apply {
            text = "⋯"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setBackgroundColor(0xCC30343B.toInt())
            visibility = if (editing) VISIBLE else GONE
            contentDescription = "Edit widget"
            setOnClickListener { showWidgetEditor(holder.tag as? LawnWidgetSpec ?: spec) }
        }
        holder.addView(edit, LayoutParams(dp(32), dp(32), Gravity.TOP or Gravity.START))

        addView(holder, LayoutParams(dp(spec.widthDp), dp(spec.heightDp)))
        tiles[spec.id] = holder
        installMoveGesture(spec, holder, widget)
        installResizeGesture(spec, holder, resize)
        updateWidgetPositions()
    }

    private fun installMoveGesture(
        original: LawnWidgetSpec,
        holder: FrameLayout,
        widget: LawnWidgetView,
    ) {
        var activeSpec = original
        var pointerRawX = 0f
        var pointerRawY = 0f
        var touchOffsetX = 0f
        var touchOffsetY = 0f
        var pageSwitchPending = false
        var dragSessionToken = 0

        widget.setOnTouchListener { _, event ->
            if (!editing) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragSessionToken++
                    pointerRawX = event.rawX
                    pointerRawY = event.rawY
                    val layerLocation = IntArray(2)
                    launcher.dragLayer.getLocationOnScreen(layerLocation)
                    touchOffsetX = event.rawX - layerLocation[0] - holder.x
                    touchOffsetY = event.rawY - layerLocation[1] - holder.y
                    draggingWidgetId = original.id
                    holder.bringToFront()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    pointerRawX = event.rawX
                    pointerRawY = event.rawY
                    val page = pageFor(activeSpec.page) ?: return@setOnTouchListener true
                    val pageOrigin = pageOriginInLayer(page)
                    val layerLocation = IntArray(2)
                    launcher.dragLayer.getLocationOnScreen(layerLocation)
                    val holderWidth = holder.layoutParams.width
                    val holderHeight = holder.layoutParams.height
                    val maxX = pageOrigin.first + max(0, page.width - holderWidth)
                    val maxY = pageOrigin.second + max(0, page.height - holderHeight)
                    holder.x = (event.rawX - layerLocation[0] - touchOffsetX)
                        .coerceIn(pageOrigin.first, maxX)
                    holder.y = (event.rawY - layerLocation[1] - touchOffsetY)
                        .coerceIn(pageOrigin.second, maxY)

                    val density = resources.displayMetrics.density
                    activeSpec = activeSpec.copy(
                        xDp = ((holder.x - pageOrigin.first) / density).coerceAtLeast(0f),
                        yDp = ((holder.y - pageOrigin.second) / density).coerceAtLeast(0f),
                    )
                    holder.tag = activeSpec

                    if (!pageSwitchPending) {
                        val edgeSize = dp(28).toFloat()
                        val workspace = launcher.workspace
                        val currentPage = workspace.currentPage
                        val direction = when {
                            event.rawX <= layerLocation[0] + edgeSize && currentPage > 0 -> -1
                            event.rawX >= layerLocation[0] + width - edgeSize &&
                                currentPage < workspace.pageCount - 1 -> 1
                            else -> 0
                        }
                        if (direction != 0) {
                            val targetPage = currentPage + direction
                            if (workspace.snapToPage(targetPage)) {
                                pageSwitchPending = true
                                val scheduledDragSession = dragSessionToken
                                launcher.dragLayer.postDelayed({
                                    if (scheduledDragSession != dragSessionToken) return@postDelayed
                                    pageSwitchPending = false
                                    if (tiles.containsKey(original.id) &&
                                        draggingWidgetId == original.id
                                    ) {
                                        val currentLayerLocation = IntArray(2)
                                        launcher.dragLayer.getLocationOnScreen(currentLayerLocation)
                                        val newPageIndex = workspace.currentPage
                                        val newScreenId = workspace.getScreenIdForPageIndex(newPageIndex)
                                        val newPage = workspace.getScreenWithId(newScreenId)
                                        if (newScreenId >= 0 && newPage != null) {
                                            val newOrigin = pageOriginInLayer(newPage)
                                            val newMaxX = newOrigin.first +
                                                max(0, newPage.width - holderWidth)
                                            val newMaxY = newOrigin.second +
                                                max(0, newPage.height - holderHeight)
                                            holder.x = (pointerRawX - currentLayerLocation[0] -
                                                touchOffsetX).coerceIn(newOrigin.first, newMaxX)
                                            holder.y = (pointerRawY - currentLayerLocation[1] -
                                                touchOffsetY).coerceIn(newOrigin.second, newMaxY)
                                            activeSpec = activeSpec.copy(
                                                page = newScreenId,
                                                xDp = ((holder.x - newOrigin.first) / density)
                                                    .coerceAtLeast(0f),
                                                yDp = ((holder.y - newOrigin.second) / density)
                                                    .coerceAtLeast(0f),
                                            )
                                            holder.tag = activeSpec
                                            store.save(activeSpec)
                                            updateWidgetPositions()
                                        }
                                    }
                                }, PAGE_SWITCH_DELAY_MS)
                            }
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    // Invalidate any delayed page-switch callback from this drag.
                    dragSessionToken++
                    pageSwitchPending = false
                    draggingWidgetId = null
                    persistGeometry(activeSpec, holder)
                    updateWidgetPositions()
                    true
                }
                else -> true
            }
        }
    }

    private fun installResizeGesture(
        original: LawnWidgetSpec,
        holder: FrameLayout,
        resize: View,
    ) {
        var downRawX = 0f
        var downRawY = 0f
        var startWidth = 0
        var startHeight = 0

        resize.setOnTouchListener { _, event ->
            if (!editing) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startWidth = holder.width
                    startHeight = holder.height
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val currentSpec = holder.tag as? LawnWidgetSpec ?: original
                    val page = pageFor(currentSpec.page) ?: return@setOnTouchListener true
                    val pageOrigin = pageOriginInLayer(page)
                    val density = resources.displayMetrics.density
                    val localLeft = holder.x - pageOrigin.first
                    val localTop = holder.y - pageOrigin.second
                    val maxWidth = max(dp(64), (page.width - localLeft).toInt())
                    val maxHeight = max(dp(64), (page.height - localTop).toInt())
                    val params = holder.layoutParams
                    params.width = (startWidth + event.rawX - downRawX)
                        .toInt().coerceIn(dp(64), maxWidth)
                    params.height = (startHeight + event.rawY - downRawY)
                        .toInt().coerceIn(dp(64), maxHeight)
                    holder.layoutParams = params
                    holder.requestLayout()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val currentSpec = holder.tag as? LawnWidgetSpec ?: original
                    persistGeometry(currentSpec, holder)
                    true
                }
                else -> true
            }
        }
    }

    private fun removeWidget(widgetId: String, holder: FrameLayout) {
        val mediaUri = (holder.tag as? LawnWidgetSpec)?.mediaUri
        store.remove(widgetId)
        mediaUri?.let(::releaseUriPermissionIfUnused)
        tiles.remove(widgetId)
        removeView(holder)
    }

    /**
     * Persisted URI grants are shared by URI, not owned by one widget. Keep a
     * grant while any saved widget still references that media item.
     */
    private fun releaseUriPermissionIfUnused(uriString: String) {
        if (store.getAll().none { it.mediaUri == uriString }) {
            runCatching {
                launcher.contentResolver.releasePersistableUriPermission(
                    Uri.parse(uriString),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
    }

    private fun persistGeometry(original: LawnWidgetSpec, holder: FrameLayout) {
        val page = pageFor(original.page) ?: return
        val pageOrigin = pageOriginInLayer(page)
        val density = resources.displayMetrics.density
        val updated = original.copy(
            xDp = ((holder.x - pageOrigin.first) / density).coerceAtLeast(0f),
            yDp = ((holder.y - pageOrigin.second) / density).coerceAtLeast(0f),
            widthDp = (holder.layoutParams.width / density).coerceAtLeast(64f),
            heightDp = (holder.layoutParams.height / density).coerceAtLeast(64f),
        )
        holder.tag = updated
        store.save(updated)
        (holder.getChildAt(0) as? LawnWidgetView)?.updateSpec(updated)
    }

    private fun updateWidgetPositions() {
        if (!isAttachedToWindow || width == 0 || height == 0) return
        tiles.forEach { (id, holder) ->
            if (id == draggingWidgetId) return@forEach
            val spec = holder.tag as? LawnWidgetSpec ?: return@forEach
            val page = pageFor(spec.page) ?: return@forEach
            if (page.width <= 0 || page.height <= 0) return@forEach
            val origin = pageOriginInLayer(page)
            val params = holder.layoutParams
            val maxWidth = max(dp(64), page.width)
            val maxHeight = max(dp(64), page.height)
            val nextWidth = params.width.coerceAtMost(maxWidth)
            val nextHeight = params.height.coerceAtMost(maxHeight)
            if (params.width != nextWidth || params.height != nextHeight) {
                params.width = nextWidth
                params.height = nextHeight
                holder.layoutParams = params
            }

            val density = resources.displayMetrics.density
            val maxX = max(0, page.width - nextWidth) / density
            val maxY = max(0, page.height - nextHeight) / density
            val nextX = spec.xDp.coerceAtMost(maxX)
            val nextY = spec.yDp.coerceAtMost(maxY)
            if (nextX != spec.xDp || nextY != spec.yDp ||
                nextWidth != dp(spec.widthDp) || nextHeight != dp(spec.heightDp)
            ) {
                val adjusted = spec.copy(
                    xDp = nextX,
                    yDp = nextY,
                    widthDp = nextWidth / density,
                    heightDp = nextHeight / density,
                )
                holder.tag = adjusted
                store.save(adjusted)
                (holder.getChildAt(0) as? LawnWidgetView)?.updateSpec(adjusted)
            }
            holder.x = origin.first + dp(nextX).toFloat()
            holder.y = origin.second + dp(nextY).toFloat()
            val holderWidth = holder.layoutParams.width
            val holderHeight = holder.layoutParams.height
            val visibleOnScreen = holder.x + holderWidth > 0 &&
                holder.y + holderHeight > 0 &&
                holder.x < width && holder.y < height
            holder.visibility = if (visibleOnScreen) VISIBLE else GONE
            (holder.getChildAt(0) as? LawnWidgetView)?.setPlaybackAllowed(
                visibleOnScreen && visibility == VISIBLE && hostResumed,
            )
        }
    }

    private fun pageFor(screenId: Int): CellLayout? {
        // Never silently move a saved widget to a different page if its original
        // Workspace screen has temporarily not been bound yet.
        return launcher.workspace.getScreenWithId(screenId)
    }

    private fun currentScreenId(): Int {
        val workspace = launcher.workspace
        val id = workspace.getScreenIdForPageIndex(workspace.currentPage)
        return if (id >= 0) id else 0
    }

    private fun pageOriginInLayer(page: View): Pair<Float, Float> {
        val pageLocation = IntArray(2)
        val layerLocation = IntArray(2)
        page.getLocationOnScreen(pageLocation)
        launcher.dragLayer.getLocationOnScreen(layerLocation)
        return Pair(
            (pageLocation[0] - layerLocation[0]).toFloat(),
            (pageLocation[1] - layerLocation[1]).toFloat(),
        )
    }

    private fun defaultSize(type: LawnWidgetSpec.Type): Pair<Float, Float> = when (type) {
        LawnWidgetSpec.Type.PHOTO -> Pair(148f, 148f)
        LawnWidgetSpec.Type.VIDEO -> Pair(184f, 120f)
        LawnWidgetSpec.Type.APP -> Pair(68f, 68f)
    }

    /**
     * Look for an empty grid region on the current screen, including space
     * occupied by other LawnWidgets. Coordinates are saved relative to the page.
     */
    private fun findAvailablePosition(
        screenId: Int,
        widthDp: Float,
        heightDp: Float,
    ): Pair<Float, Float>? {
        val page = pageFor(screenId) ?: return null
        val container = page.shortcutsAndWidgets
        val density = resources.displayMetrics.density
        val spanX = ceil((widthDp * density) / max(1, page.cellWidth)).toInt()
            .coerceIn(1, page.countX)
        val spanY = ceil((heightDp * density) / max(1, page.cellHeight)).toInt()
            .coerceIn(1, page.countY)
        val existing = store.getAll().filter { it.page == screenId }
        val cellBounds = Rect()

        for (cellY in 0..(page.countY - spanY)) {
            for (cellX in 0..(page.countX - spanX)) {
                var free = true
                for (x in cellX until cellX + spanX) {
                    for (y in cellY until cellY + spanY) {
                        if (container.getChildAt(x, y) != null) free = false
                    }
                }
                if (!free) continue

                page.cellToRect(cellX, cellY, spanX, spanY, cellBounds)
                val candidateX = cellBounds.left / density
                val candidateY = cellBounds.top / density
                val intersectsCustom = existing.any { item ->
                    candidateX < item.xDp + item.widthDp &&
                        candidateX + widthDp > item.xDp &&
                        candidateY < item.yDp + item.heightDp &&
                        candidateY + heightDp > item.yDp
                }
                if (!intersectsCustom) return Pair(candidateX, candidateY)
            }
        }
        return null
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun dp(value: Float): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        const val REQUEST_MEDIA = 0x4C57
        private const val PAGE_SWITCH_DELAY_MS = 450L
    }
}
