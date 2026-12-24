package app.lawnchair.widgets

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * A LawnWidgets item is rendered by LawnModded itself. It is not an Android
 * AppWidget and does not use AppWidgetHost/AppWidgetProvider.
 */
data class LawnWidgetSpec(
    val id: String = UUID.randomUUID().toString(),
    val type: Type,
    val xDp: Float = 16f,
    val yDp: Float = 120f,
    val widthDp: Float = 112f,
    val heightDp: Float = 112f,
    /** Stable Workspace screen ID, not the currently displayed page index. */
    val page: Int = 0,
    val mediaUri: String? = null,
    val packageName: String? = null,
) {
    enum class Type { PHOTO, VIDEO, APP }

    fun toJson() = JSONObject().apply {
        put("id", id)
        put("type", type.name)
        put("xDp", xDp.toDouble())
        put("yDp", yDp.toDouble())
        put("widthDp", widthDp.toDouble())
        put("heightDp", heightDp.toDouble())
        put("page", page)
        put("mediaUri", mediaUri)
        put("packageName", packageName)
    }

    companion object {
        fun fromJson(value: JSONObject): LawnWidgetSpec? = runCatching {
            LawnWidgetSpec(
                id = value.getString("id"),
                type = Type.valueOf(value.getString("type")),
                xDp = value.optDouble("xDp", 16.0).toFloat().coerceIn(0f, 10000f),
                yDp = value.optDouble("yDp", 120.0).toFloat().coerceIn(0f, 10000f),
                widthDp = value.optDouble("widthDp", 112.0).toFloat().coerceIn(64f, 2000f),
                heightDp = value.optDouble("heightDp", 112.0).toFloat().coerceIn(64f, 2000f),
                page = value.optInt("page", 0).coerceAtLeast(0),
                mediaUri = value.optString("mediaUri").takeIf { it.isNotBlank() && it != "null" },
                packageName = value.optString("packageName").takeIf { it.isNotBlank() && it != "null" },
            )
        }.getOrNull()
    }
}

class LawnWidgetStore(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun getAll(): List<LawnWidgetSpec> {
        val stored = preferences.getString(KEY_WIDGETS, "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(stored)
            buildList {
                for (index in 0 until array.length()) {
                    LawnWidgetSpec.fromJson(array.optJSONObject(index) ?: continue)?.let(::add)
                }
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun save(widget: LawnWidgetSpec) {
        val widgets = getAll().filterNot { it.id == widget.id } + widget
        write(widgets)
    }

    @Synchronized
    fun remove(id: String) {
        write(getAll().filterNot { it.id == id })
    }

    @Synchronized
    fun replaceAll(widgets: List<LawnWidgetSpec>) {
        write(widgets)
    }

    private fun write(widgets: List<LawnWidgetSpec>) {
        val array = JSONArray()
        widgets.forEach { array.put(it.toJson()) }
        preferences.edit().putString(KEY_WIDGETS, array.toString()).apply()
    }

    companion object {
        private const val PREFERENCES_NAME = "lawnmodded_widgets"
        private const val KEY_WIDGETS = "widgets"
    }
}
