package com.example.widget

import android.content.Context
import com.example.model.WidgetGestureType
import java.io.File
import kotlin.math.hypot

object WidgetBindingStore {

    private const val PREFS_NAME = "widgetcraft_appwidget_bindings"
    private const val KEY_PREFIX = "appwidget_"
    private const val KEY_LAST_RENDER_PREFIX = "last_rendered_"
    private const val KEY_LAST_TAP_TS_PREFIX = "last_tap_ts_"
    private const val KEY_LAST_TAP_X_PREFIX = "last_tap_x_"
    private const val KEY_LAST_TAP_Y_PREFIX = "last_tap_y_"
    private const val KEY_PENDING_PIN_ID = "pending_pin_local_widget_id"
    private const val KEY_PENDING_PIN_TIME = "pending_pin_timestamp"
    private const val KEY_TOUCH_TARGETS_INSTANCE_PREFIX = "touch_targets_instance_"
    private const val KEY_TOUCH_TARGETS_WIDGET_PREFIX = "touch_targets_widget_"
    private const val PENDING_PIN_TTL_MS = 90_000L
    private const val DOUBLE_TAP_WINDOW_MS = 280L
    private const val DOUBLE_TAP_MAX_NORM_DISTANCE = 0.09f

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun bind(context: Context, appWidgetId: Int, localWidgetId: Long) {
        if (appWidgetId <= 0 || localWidgetId <= 0L) return
        prefs(context).edit()
            .putLong("$KEY_PREFIX$appWidgetId", localWidgetId)
            .apply()
    }

    fun getWidgetId(context: Context, appWidgetId: Int): Long? {
        val id = prefs(context).getLong("$KEY_PREFIX$appWidgetId", -1L)
        return id.takeIf { it > 0L }
    }

    fun getAllBindings(context: Context): Map<Int, Long> {
        val result = linkedMapOf<Int, Long>()
        prefs(context).all.forEach { (key, value) ->
            if (key.startsWith(KEY_PREFIX) && value is Long && value > 0L) {
                val appWidgetId = key.removePrefix(KEY_PREFIX).toIntOrNull()
                if (appWidgetId != null && appWidgetId > 0) {
                    result[appWidgetId] = value
                }
            }
        }
        return result
    }

    fun markRenderedNow(
        context: Context,
        appWidgetId: Int,
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        if (appWidgetId <= 0) return
        prefs(context).edit()
            .putLong("$KEY_LAST_RENDER_PREFIX$appWidgetId", timestampMillis)
            .apply()
    }

    fun getLastRenderedAt(context: Context, appWidgetId: Int): Long {
        if (appWidgetId <= 0) return 0L
        return prefs(context).getLong("$KEY_LAST_RENDER_PREFIX$appWidgetId", 0L)
    }

    fun detectAndRecordTapGesture(
        context: Context,
        appWidgetId: Int,
        normX: Float,
        normY: Float,
        nowMillis: Long = System.currentTimeMillis()
    ): WidgetGestureType {
        if (appWidgetId <= 0) return WidgetGestureType.TAP
        val p = prefs(context)
        val lastTs = p.getLong("$KEY_LAST_TAP_TS_PREFIX$appWidgetId", 0L)
        val lastX = p.getFloat("$KEY_LAST_TAP_X_PREFIX$appWidgetId", -1f)
        val lastY = p.getFloat("$KEY_LAST_TAP_Y_PREFIX$appWidgetId", -1f)
        val gesture = classifyTapGesture(
            lastTapMs = lastTs,
            lastX = lastX,
            lastY = lastY,
            nowMs = nowMillis,
            x = normX,
            y = normY
        )
        if (gesture == WidgetGestureType.DOUBLE_TAP) {
            p.edit()
                .remove("$KEY_LAST_TAP_TS_PREFIX$appWidgetId")
                .remove("$KEY_LAST_TAP_X_PREFIX$appWidgetId")
                .remove("$KEY_LAST_TAP_Y_PREFIX$appWidgetId")
                .apply()
        } else {
            p.edit()
                .putLong("$KEY_LAST_TAP_TS_PREFIX$appWidgetId", nowMillis)
                .putFloat("$KEY_LAST_TAP_X_PREFIX$appWidgetId", normX)
                .putFloat("$KEY_LAST_TAP_Y_PREFIX$appWidgetId", normY)
                .apply()
        }
        return gesture
    }

    fun classifyTapGesture(
        lastTapMs: Long,
        lastX: Float,
        lastY: Float,
        nowMs: Long,
        x: Float,
        y: Float,
        thresholdMs: Long = DOUBLE_TAP_WINDOW_MS,
        maxDistance: Float = DOUBLE_TAP_MAX_NORM_DISTANCE
    ): WidgetGestureType {
        if (lastTapMs <= 0L || lastX < 0f || lastY < 0f) return WidgetGestureType.TAP
        val delta = nowMs - lastTapMs
        if (delta !in 1L..thresholdMs) return WidgetGestureType.TAP
        val dist = hypot((x - lastX).toDouble(), (y - lastY).toDouble()).toFloat()
        return if (dist <= maxDistance) WidgetGestureType.DOUBLE_TAP else WidgetGestureType.TAP
    }

    fun unbindAll(context: Context, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val editor = prefs(context).edit()
        appWidgetIds.forEach { appWidgetId ->
            editor.remove("$KEY_PREFIX$appWidgetId")
            editor.remove("$KEY_LAST_RENDER_PREFIX$appWidgetId")
            editor.remove("$KEY_LAST_TAP_TS_PREFIX$appWidgetId")
            editor.remove("$KEY_LAST_TAP_X_PREFIX$appWidgetId")
            editor.remove("$KEY_LAST_TAP_Y_PREFIX$appWidgetId")
            editor.remove("$KEY_TOUCH_TARGETS_INSTANCE_PREFIX$appWidgetId")
            runCatching { instanceSnapshotFile(context, appWidgetId).delete() }
        }
        editor.apply()
    }

    fun saveTouchTargets(
        context: Context,
        appWidgetId: Int,
        localWidgetId: Long,
        targets: List<WidgetTouchTarget>
    ) {
        val json = WidgetTouchLayoutPlanner.serializeTouchTargetsJson(targets)
        val editor = prefs(context).edit()
        if (appWidgetId > 0) {
            editor.putString("$KEY_TOUCH_TARGETS_INSTANCE_PREFIX$appWidgetId", json)
        }
        if (localWidgetId > 0L) {
            editor.putString("$KEY_TOUCH_TARGETS_WIDGET_PREFIX$localWidgetId", json)
        }
        editor.apply()
    }

    fun getTouchTargets(
        context: Context,
        appWidgetId: Int,
        localWidgetId: Long? = null
    ): List<WidgetTouchTarget> {
        val p = prefs(context)
        val rawInstance = if (appWidgetId > 0) {
            p.getString("$KEY_TOUCH_TARGETS_INSTANCE_PREFIX$appWidgetId", null)
        } else {
            null
        }
        if (!rawInstance.isNullOrBlank()) {
            return WidgetTouchLayoutPlanner.parseTouchTargetsJson(rawInstance)
        }
        val rawWidget = if (localWidgetId != null && localWidgetId > 0L) {
            p.getString("$KEY_TOUCH_TARGETS_WIDGET_PREFIX$localWidgetId", null)
        } else {
            null
        }
        return WidgetTouchLayoutPlanner.parseTouchTargetsJson(rawWidget)
    }

    fun getAppWidgetIdsForLocalWidget(context: Context, localWidgetId: Long): List<Int> {
        if (localWidgetId <= 0L) return emptyList()
        return prefs(context).all.mapNotNull { (key, value) ->
            if (key.startsWith(KEY_PREFIX) && value is Long && value == localWidgetId) {
                key.removePrefix(KEY_PREFIX).toIntOrNull()
            } else {
                null
            }
        }
    }

    fun hasBindingsForWidget(context: Context, localWidgetId: Long): Boolean =
        getAppWidgetIdsForLocalWidget(context, localWidgetId).isNotEmpty()

    fun setPendingPinWidgetId(context: Context, localWidgetId: Long) {
        prefs(context).edit()
            .putLong(KEY_PENDING_PIN_ID, localWidgetId)
            .putLong(KEY_PENDING_PIN_TIME, System.currentTimeMillis())
            .apply()
    }

    fun consumePendingPinWidgetId(context: Context): Long? {
        val p = prefs(context)
        val id = p.getLong(KEY_PENDING_PIN_ID, -1L)
        val ts = p.getLong(KEY_PENDING_PIN_TIME, 0L)
        if (id <= 0L) return null
        p.edit().remove(KEY_PENDING_PIN_ID).remove(KEY_PENDING_PIN_TIME).apply()
        return if (System.currentTimeMillis() - ts <= PENDING_PIN_TTL_MS) id else null
    }

    fun snapshotFile(context: Context, localWidgetId: Long): File {
        val dir = File(context.applicationContext.filesDir, "widget_snapshots")
        return File(dir, "widget_$localWidgetId.png")
    }

    fun instanceSnapshotFile(context: Context, appWidgetId: Int): File {
        val dir = File(context.applicationContext.filesDir, "widget_snapshots")
        return File(dir, "instance_$appWidgetId.png")
    }
}
