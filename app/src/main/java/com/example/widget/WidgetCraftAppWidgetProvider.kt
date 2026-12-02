package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.os.TransactionTooLargeException
import android.os.UserManager
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.data.local.AppDatabase
import com.example.model.WidgetGestureType
import com.example.model.WidgetSizePreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

open class WidgetCraftAppWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PIN_SUCCESS -> {
                val appWidgetId = intent.getIntExtra(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID
                )
                val localWidgetId = intent.getLongExtra(EXTRA_LOCAL_WIDGET_ID, -1L)
                if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID && localWidgetId > 0L) {
                    WidgetBindingStore.bind(context, appWidgetId, localWidgetId)
                    val pendingResult = goAsync()
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        try {
                            val appContext = context.applicationContext
                            updateAppWidgetSuspend(
                                context = appContext,
                                appWidgetManager = AppWidgetManager.getInstance(appContext),
                                appWidgetId = appWidgetId,
                                forceRerender = true
                            )
                            WidgetBackgroundUpdateScheduler.syncSchedule(appContext)
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
            }

            ACTION_WIDGET_TAP -> {
                if (!isUserUnlocked(context)) return
                val appWidgetId = intent.getIntExtra(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID
                )
                val normX = intent.getFloatExtra(EXTRA_TAP_NORM_X, 0.5f)
                val normY = intent.getFloatExtra(EXTRA_TAP_NORM_Y, 0.5f)
                val explicitGesture = intent.getStringExtra(EXTRA_GESTURE_TYPE)
                    ?.let { WidgetGestureType.fromWireValue(it) }
                if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    val pendingResult = goAsync()
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        try {
                            val appContext = context.applicationContext
                            val gestureType = explicitGesture ?: WidgetBindingStore.detectAndRecordTapGesture(
                                context = appContext,
                                appWidgetId = appWidgetId,
                                normX = normX,
                                normY = normY
                            )
                            val appWidgetManager = AppWidgetManager.getInstance(appContext)
                            val boundId = WidgetBindingStore.getWidgetId(appContext, appWidgetId)
                            val dao = AppDatabase.getInstance(appContext).widgetDao()
                            val widget = if (boundId != null) {
                                dao.getById(boundId) ?: dao.getLatest()
                            } else {
                                dao.getLatest()
                            }
                            if (widget != null) {
                                val (cellW, cellH) = resolveCellBoundsDp(appContext, appWidgetManager, appWidgetId)
                                val renderRes = HeadlessWidgetRuntimePool.dispatchTapAndRender(
                                    context = appContext,
                                    appWidgetId = appWidgetId,
                                    widget = widget,
                                    normX = normX,
                                    normY = normY,
                                    minWidthDp = cellW,
                                    minHeightDp = cellH,
                                    gestureType = gestureType
                                )
                                if (renderRes.isSuccess) {
                                    WidgetBindingStore.markRenderedNow(appContext, appWidgetId)
                                }
                            }
                            updateAppWidgetSuspend(
                                context = appContext,
                                appWidgetManager = appWidgetManager,
                                appWidgetId = appWidgetId
                            )
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
            }

            ACTION_BACKGROUND_REFRESH,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_USER_UNLOCKED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                if (!isUserUnlocked(context)) {
                    // Direct Boot: Credential-Encrypted storage (Room DB & SharedPreferences) is unavailable
                    // until the user unlocks the device and ACTION_USER_UNLOCKED / ACTION_BOOT_COMPLETED arrives.
                    return
                }
                val forceAll = intent.action == Intent.ACTION_TIME_CHANGED ||
                    intent.action == Intent.ACTION_TIMEZONE_CHANGED ||
                    intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
                    intent.action == Intent.ACTION_USER_UNLOCKED ||
                    intent.action == Intent.ACTION_BOOT_COMPLETED ||
                    intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
                val pendingResult = goAsync()
                val appContext = context.applicationContext
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        val completed = withTimeoutOrNull(8_000L) {
                            WidgetBackgroundUpdateScheduler.refreshDueWidgets(
                                context = appContext,
                                forceAllActive = forceAll
                            )
                            true
                        }
                        if (completed == null) {
                            runCatching { WidgetBackgroundUpdateScheduler.syncSchedule(appContext) }
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty() || !isUserUnlocked(context)) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(8_000L) {
                    appWidgetIds.forEach { appWidgetId ->
                        updateAppWidgetSuspend(
                            context = appContext,
                            appWidgetManager = appWidgetManager,
                            appWidgetId = appWidgetId,
                            forceRerender = true
                        )
                    }
                }
                runCatching { WidgetBackgroundUpdateScheduler.syncSchedule(appContext) }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                updateAppWidgetSuspend(
                    context = context.applicationContext,
                    appWidgetManager = appWidgetManager,
                    appWidgetId = appWidgetId,
                    forceRerender = true
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        WidgetBindingStore.unbindAll(context, appWidgetIds)
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                HeadlessWidgetRuntimePool.release(appWidgetIds)
                WidgetBackgroundUpdateScheduler.syncSchedule(context.applicationContext)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_PIN_SUCCESS = "com.example.widget.ACTION_PIN_SUCCESS"
        const val ACTION_WIDGET_TAP = "com.example.widget.ACTION_WIDGET_TAP"
        const val ACTION_BACKGROUND_REFRESH = "com.example.widget.ACTION_BACKGROUND_REFRESH"
        const val EXTRA_LOCAL_WIDGET_ID = "extra_local_widget_id"
        const val EXTRA_EDIT_WIDGET_ID = "extra_edit_widget_id"
        const val EXTRA_OPEN_SCREEN = "extra_open_screen"
        const val EXTRA_TAP_NORM_X = "extra_tap_norm_x"
        const val EXTRA_TAP_NORM_Y = "extra_tap_norm_y"
        const val EXTRA_GESTURE_TYPE = "extra_gesture_type"

        private val GRID_CELL_IDS = intArrayOf(
            R.id.cell_0, R.id.cell_1, R.id.cell_2, R.id.cell_3,
            R.id.cell_4, R.id.cell_5, R.id.cell_6, R.id.cell_7,
            R.id.cell_8, R.id.cell_9, R.id.cell_10, R.id.cell_11,
            R.id.cell_12, R.id.cell_13, R.id.cell_14, R.id.cell_15,
            R.id.cell_16, R.id.cell_17, R.id.cell_18, R.id.cell_19,
            R.id.cell_20, R.id.cell_21, R.id.cell_22, R.id.cell_23,
            R.id.cell_24, R.id.cell_25, R.id.cell_26, R.id.cell_27,
            R.id.cell_28, R.id.cell_29, R.id.cell_30, R.id.cell_31
        )

        private val HOTSPOT_WRAP_IDS = intArrayOf(
            R.id.hotspot_wrap_0, R.id.hotspot_wrap_1, R.id.hotspot_wrap_2, R.id.hotspot_wrap_3,
            R.id.hotspot_wrap_4, R.id.hotspot_wrap_5, R.id.hotspot_wrap_6, R.id.hotspot_wrap_7,
            R.id.hotspot_wrap_8, R.id.hotspot_wrap_9, R.id.hotspot_wrap_10, R.id.hotspot_wrap_11,
            R.id.hotspot_wrap_12, R.id.hotspot_wrap_13, R.id.hotspot_wrap_14, R.id.hotspot_wrap_15,
            R.id.hotspot_wrap_16, R.id.hotspot_wrap_17, R.id.hotspot_wrap_18, R.id.hotspot_wrap_19,
            R.id.hotspot_wrap_20, R.id.hotspot_wrap_21, R.id.hotspot_wrap_22, R.id.hotspot_wrap_23,
            R.id.hotspot_wrap_24, R.id.hotspot_wrap_25, R.id.hotspot_wrap_26, R.id.hotspot_wrap_27,
            R.id.hotspot_wrap_28, R.id.hotspot_wrap_29, R.id.hotspot_wrap_30, R.id.hotspot_wrap_31
        )

        private val HOTSPOT_BTN_IDS = intArrayOf(
            R.id.hotspot_btn_0, R.id.hotspot_btn_1, R.id.hotspot_btn_2, R.id.hotspot_btn_3,
            R.id.hotspot_btn_4, R.id.hotspot_btn_5, R.id.hotspot_btn_6, R.id.hotspot_btn_7,
            R.id.hotspot_btn_8, R.id.hotspot_btn_9, R.id.hotspot_btn_10, R.id.hotspot_btn_11,
            R.id.hotspot_btn_12, R.id.hotspot_btn_13, R.id.hotspot_btn_14, R.id.hotspot_btn_15,
            R.id.hotspot_btn_16, R.id.hotspot_btn_17, R.id.hotspot_btn_18, R.id.hotspot_btn_19,
            R.id.hotspot_btn_20, R.id.hotspot_btn_21, R.id.hotspot_btn_22, R.id.hotspot_btn_23,
            R.id.hotspot_btn_24, R.id.hotspot_btn_25, R.id.hotspot_btn_26, R.id.hotspot_btn_27,
            R.id.hotspot_btn_28, R.id.hotspot_btn_29, R.id.hotspot_btn_30, R.id.hotspot_btn_31
        )

        fun isUserUnlocked(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return true
            val userManager = context.getSystemService(Context.USER_SERVICE) as? UserManager
            return userManager?.isUserUnlocked ?: true
        }

        /**
         * Projects the center of touch-grid cell ([col], [row]) onto normalized [0..1] widget
         * coordinates by accounting for real AppWidgetOptions host dimensions and ImageView
         * `fitCenter` letterboxing/pillarboxing of the rendered widget aspect ratio.
         */
        fun computeNormalizedTapFromGridCell(
            col: Int,
            row: Int,
            hostWidthDp: Int,
            hostHeightDp: Int,
            renderedAspectRatio: Float?,
            gridCols: Int = 4,
            gridRows: Int = 6
        ): Pair<Float, Float> {
            val safeCols = gridCols.coerceAtLeast(1)
            val safeRows = gridRows.coerceAtLeast(1)
            val hostNormX = (col.coerceIn(0, safeCols - 1) + 0.5f) / safeCols.toFloat()
            val hostNormY = (row.coerceIn(0, safeRows - 1) + 0.5f) / safeRows.toFloat()

            if (hostWidthDp <= 0 || hostHeightDp <= 0 || renderedAspectRatio == null || renderedAspectRatio <= 0f) {
                return hostNormX.coerceIn(0.02f, 0.98f) to hostNormY.coerceIn(0.02f, 0.98f)
            }

            val hostRatio = hostWidthDp.toFloat() / hostHeightDp.toFloat()
            var mappedX = hostNormX
            var mappedY = hostNormY

            if (hostRatio > renderedAspectRatio) {
                val drawWidthFraction = (renderedAspectRatio / hostRatio).coerceIn(0.1f, 1f)
                val leftInset = (1f - drawWidthFraction) * 0.5f
                mappedX = (hostNormX - leftInset) / drawWidthFraction
            } else if (hostRatio < renderedAspectRatio) {
                val drawHeightFraction = (hostRatio / renderedAspectRatio).coerceIn(0.1f, 1f)
                val topInset = (1f - drawHeightFraction) * 0.5f
                mappedY = (hostNormY - topInset) / drawHeightFraction
            }

            return mappedX.coerceIn(0.02f, 0.98f) to mappedY.coerceIn(0.02f, 0.98f)
        }

        fun providerClassForPreset(preset: WidgetSizePreset): Class<out WidgetCraftAppWidgetProvider> =
            when (preset) {
                WidgetSizePreset.ONE_BY_ONE -> WidgetCraft1x1Provider::class.java
                WidgetSizePreset.TWO_BY_TWO, WidgetSizePreset.FREE -> WidgetCraftAppWidgetProvider::class.java
                WidgetSizePreset.FOUR_BY_TWO -> WidgetCraft4x2Provider::class.java
                WidgetSizePreset.FOUR_BY_FOUR -> WidgetCraft4x4Provider::class.java
            }

        suspend fun updateAllForLocalWidget(
            context: Context,
            localWidgetId: Long,
            forceRerender: Boolean = false
        ) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val boundIds = WidgetBindingStore.getAppWidgetIdsForLocalWidget(context, localWidgetId)
            boundIds.forEach { appWidgetId ->
                updateAppWidgetSuspend(
                    context = context.applicationContext,
                    appWidgetManager = appWidgetManager,
                    appWidgetId = appWidgetId,
                    forceRerender = forceRerender
                )
            }
        }

        private fun resolveCellBoundsDp(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ): Pair<Int, Int> {
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            val isLandscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val sizes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                }
                if (!sizes.isNullOrEmpty()) {
                    val matched = if (isLandscape) {
                        sizes.maxByOrNull { it.width }
                    } else {
                        sizes.maxByOrNull { it.height }
                    }
                    if (matched != null && matched.width > 0f && matched.height > 0f) {
                        return matched.width.roundToInt() to matched.height.roundToInt()
                    }
                }
            }

            val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
            val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)

            val rawW = if (isLandscape) {
                maxW.takeIf { it > 0 } ?: minW
            } else {
                minW.takeIf { it > 0 } ?: maxW
            }
            val rawH = if (isLandscape) {
                minH.takeIf { it > 0 } ?: maxH
            } else {
                maxH.takeIf { it > 0 } ?: minH
            }
            return rawW to rawH
        }

        private fun extractHostSizesDpApi31(
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ): List<SizeF> {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return emptyList()
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            val sizes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
            } else {
                @Suppress("DEPRECATION")
                options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
            }
            return sizes?.filter { it.width > 0f && it.height > 0f }?.distinctBy {
                "${it.width.roundToInt()}x${it.height.roundToInt()}"
            }.orEmpty()
        }

        private fun layoutForGridProfile(profile: AdaptiveGridProfile): Int = when (profile) {
            AdaptiveGridProfile.COMPACT_3X3 -> R.layout.widgetcraft_appwidget_3x3
            AdaptiveGridProfile.SQUARE_5X5 -> R.layout.widgetcraft_appwidget_5x5
            AdaptiveGridProfile.WIDE_8X4 -> R.layout.widgetcraft_appwidget_8x4
            AdaptiveGridProfile.TALL_4X6 -> R.layout.widgetcraft_appwidget
        }

        private fun defaultHostBoundsForPreset(preset: WidgetSizePreset): Pair<Int, Int> = when (preset) {
            WidgetSizePreset.ONE_BY_ONE -> 110 to 110
            WidgetSizePreset.TWO_BY_TWO -> 190 to 190
            WidgetSizePreset.FOUR_BY_TWO -> 336 to 172
            WidgetSizePreset.FOUR_BY_FOUR -> 336 to 336
            WidgetSizePreset.FREE -> 260 to 180
        }

        private fun buildRemoteViewsForHostSize(
            context: Context,
            receiverClass: Class<*>,
            appWidgetId: Int,
            hostWidthDp: Int,
            hostHeightDp: Int,
            bitmap: Bitmap?,
            widgetTitle: String?,
            renderedAspectRatio: Float?,
            touchTargets: List<WidgetTouchTarget>
        ): RemoteViews {
            val profile = WidgetTouchLayoutPlanner.selectAdaptiveGridProfile(
                hostWidthDp = hostWidthDp,
                hostHeightDp = hostHeightDp,
                renderedAspectRatio = renderedAspectRatio
            )
            val views = RemoteViews(context.packageName, layoutForGridProfile(profile))

            if (bitmap != null) {
                views.setViewVisibility(R.id.widget_snapshot_image, View.VISIBLE)
                views.setViewVisibility(R.id.widget_placeholder_container, View.GONE)
                views.setImageViewBitmap(R.id.widget_snapshot_image, bitmap)
                views.setContentDescription(
                    R.id.widget_snapshot_image,
                    widgetTitle?.takeIf { it.isNotBlank() } ?: context.getString(R.string.app_name)
                )
            } else {
                views.setViewVisibility(R.id.widget_snapshot_image, View.GONE)
                views.setViewVisibility(R.id.widget_placeholder_container, View.VISIBLE)
                views.setTextViewText(
                    R.id.widget_placeholder_title,
                    widgetTitle?.takeIf { it.isNotBlank() } ?: context.getString(R.string.app_name)
                )
                views.setTextViewText(
                    R.id.widget_placeholder_subtitle,
                    if (widgetTitle != null) "Нажмите для взаимодействия" else "Зажмите виджет для настройки"
                )
            }

            // Layer 1: Adaptive aspect-aware fallback touch grid
            for (row in 0 until profile.rows) {
                for (col in 0 until profile.cols) {
                    val idx = row * profile.cols + col
                    val cellId = GRID_CELL_IDS[idx]
                    val (normX, normY) = computeNormalizedTapFromGridCell(
                        col = col,
                        row = row,
                        hostWidthDp = hostWidthDp,
                        hostHeightDp = hostHeightDp,
                        renderedAspectRatio = renderedAspectRatio,
                        gridCols = profile.cols,
                        gridRows = profile.rows
                    )
                    val tapIntent = Intent(context, receiverClass).apply {
                        action = ACTION_WIDGET_TAP
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        putExtra(EXTRA_TAP_NORM_X, normX)
                        putExtra(EXTRA_TAP_NORM_Y, normY)
                    }
                    val tapPendingIntent = PendingIntent.getBroadcast(
                        context,
                        appWidgetId * 128 + idx,
                        tapIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(cellId, tapPendingIntent)
                }
            }

            // Layer 2: Exact DOM hit-target overlay positioned via ViewPadding
            val density = context.resources.displayMetrics.density
            val hostWidthPx = (hostWidthDp * density).roundToInt()
            val hostHeightPx = (hostHeightDp * density).roundToInt()
            val plannedBoxes = if (bitmap != null && hostWidthPx > 0 && hostHeightPx > 0) {
                WidgetTouchLayoutPlanner.planHotspotBoxes(
                    targets = touchTargets,
                    hostWidthPx = hostWidthPx,
                    hostHeightPx = hostHeightPx,
                    density = density,
                    renderedAspectRatio = renderedAspectRatio
                )
            } else {
                emptyList()
            }

            for (idx in HOTSPOT_WRAP_IDS.indices) {
                val wrapId = HOTSPOT_WRAP_IDS[idx]
                val btnId = HOTSPOT_BTN_IDS[idx]
                if (idx < plannedBoxes.size) {
                    val box = plannedBoxes[idx]
                    views.setViewVisibility(wrapId, View.VISIBLE)
                    views.setViewPadding(wrapId, box.padLeft, box.padTop, box.padRight, box.padBottom)
                    views.setContentDescription(
                        btnId,
                        box.target.label.ifBlank { widgetTitle ?: context.getString(R.string.app_name) }
                    )
                    val hotspotIntent = Intent(context, receiverClass).apply {
                        action = ACTION_WIDGET_TAP
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        putExtra(EXTRA_TAP_NORM_X, box.target.centerNormX)
                        putExtra(EXTRA_TAP_NORM_Y, box.target.centerNormY)
                    }
                    val hotspotPendingIntent = PendingIntent.getBroadcast(
                        context,
                        appWidgetId * 128 + 40 + idx,
                        hotspotIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(btnId, hotspotPendingIntent)
                } else {
                    views.setViewVisibility(wrapId, View.GONE)
                }
            }

            return views
        }

        suspend fun updateAppWidgetSuspend(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            forceRerender: Boolean = false
        ) {
            val dao = AppDatabase.getInstance(context).widgetDao()
            var boundLocalId = WidgetBindingStore.getWidgetId(context, appWidgetId)
            if (boundLocalId == null) {
                val pendingId = WidgetBindingStore.consumePendingPinWidgetId(context)
                if (pendingId != null) {
                    WidgetBindingStore.bind(context, appWidgetId, pendingId)
                    boundLocalId = pendingId
                }
            }

            val widget = if (boundLocalId != null) {
                dao.getById(boundLocalId) ?: dao.getLatest()
            } else {
                dao.getLatest()?.also { latest ->
                    WidgetBindingStore.bind(context, appWidgetId, latest.id)
                }
            }

            val instanceFile = WidgetBindingStore.instanceSnapshotFile(context, appWidgetId)
            val sharedFile = widget?.let { WidgetBindingStore.snapshotFile(context, it.id) }

            val (rawHostW, rawHostH) = resolveCellBoundsDp(context, appWidgetManager, appWidgetId)
            val preset = widget?.let { WidgetSizePreset.fromRaw(it.sizePreset) } ?: WidgetSizePreset.TWO_BY_TWO
            val (defaultW, defaultH) = defaultHostBoundsForPreset(preset)
            val hostWidthDp = if (rawHostW > 0) rawHostW else defaultW
            val hostHeightDp = if (rawHostH > 0) rawHostH else defaultH

            if (widget != null && (forceRerender || !instanceFile.exists())) {
                val renderRes = HeadlessWidgetRuntimePool.renderSnapshotForAppWidget(
                    context = context,
                    appWidgetId = appWidgetId,
                    widget = widget,
                    minWidthDp = hostWidthDp,
                    minHeightDp = hostHeightDp,
                    forceTickOrReload = forceRerender
                )
                if (renderRes.isSuccess) {
                    WidgetBindingStore.markRenderedNow(context, appWidgetId)
                }
            }

            val chosenFile = when {
                instanceFile.exists() -> instanceFile
                sharedFile != null && sharedFile.exists() -> sharedFile
                else -> null
            }

            val bitmap = if (chosenFile != null) {
                runCatching { BitmapFactory.decodeFile(chosenFile.absolutePath) }.getOrNull()
            } else {
                null
            }

            val renderedAspectRatio = when {
                bitmap != null && bitmap.width > 0 && bitmap.height > 0 ->
                    bitmap.width.toFloat() / bitmap.height.toFloat()
                widget != null -> preset.aspectRatio
                else -> null
            }

            val receiverClass = appWidgetManager.getAppWidgetInfo(appWidgetId)?.provider?.className
                ?.let { runCatching { Class.forName(it) }.getOrNull() }
                ?: WidgetCraftAppWidgetProvider::class.java

            val touchTargets = WidgetBindingStore.getTouchTargets(
                context = context,
                appWidgetId = appWidgetId,
                localWidgetId = widget?.id
            )

            val api31Sizes = extractHostSizesDpApi31(appWidgetManager, appWidgetId)
            val finalViews = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && api31Sizes.size > 1) {
                val sizeMap = linkedMapOf<SizeF, RemoteViews>()
                api31Sizes.forEach { sizeF ->
                    sizeMap[sizeF] = buildRemoteViewsForHostSize(
                        context = context,
                        receiverClass = receiverClass,
                        appWidgetId = appWidgetId,
                        hostWidthDp = sizeF.width.roundToInt(),
                        hostHeightDp = sizeF.height.roundToInt(),
                        bitmap = bitmap,
                        widgetTitle = widget?.title,
                        renderedAspectRatio = renderedAspectRatio,
                        touchTargets = touchTargets
                    )
                }
                RemoteViews(sizeMap)
            } else {
                val singleSize = api31Sizes.firstOrNull()
                buildRemoteViewsForHostSize(
                    context = context,
                    receiverClass = receiverClass,
                    appWidgetId = appWidgetId,
                    hostWidthDp = singleSize?.width?.roundToInt() ?: hostWidthDp,
                    hostHeightDp = singleSize?.height?.roundToInt() ?: hostHeightDp,
                    bitmap = bitmap,
                    widgetTitle = widget?.title,
                    renderedAspectRatio = renderedAspectRatio,
                    touchTargets = touchTargets
                )
            }

            try {
                appWidgetManager.updateAppWidget(appWidgetId, finalViews)
            } catch (err: RuntimeException) {
                val isBinderOrBitmapLimit = err.cause is TransactionTooLargeException ||
                    err is IllegalArgumentException
                if (bitmap != null && isBinderOrBitmapLimit) {
                    val fallbackW = (bitmap.width * 0.72f).roundToInt().coerceAtLeast(120)
                    val fallbackH = (bitmap.height * 0.72f).roundToInt().coerceAtLeast(120)
                    val scaledDown = Bitmap.createScaledBitmap(bitmap, fallbackW, fallbackH, true)
                    val compactViews = buildRemoteViewsForHostSize(
                        context = context,
                        receiverClass = receiverClass,
                        appWidgetId = appWidgetId,
                        hostWidthDp = hostWidthDp,
                        hostHeightDp = hostHeightDp,
                        bitmap = scaledDown,
                        widgetTitle = widget?.title,
                        renderedAspectRatio = renderedAspectRatio,
                        touchTargets = touchTargets
                    )
                    runCatching { appWidgetManager.updateAppWidget(appWidgetId, compactViews) }
                }
            }
        }
    }
}

class WidgetCraft1x1Provider : WidgetCraftAppWidgetProvider()
class WidgetCraft4x2Provider : WidgetCraftAppWidgetProvider()
class WidgetCraft4x4Provider : WidgetCraftAppWidgetProvider()
