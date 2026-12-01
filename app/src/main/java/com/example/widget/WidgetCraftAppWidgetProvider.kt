package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.data.local.AppDatabase
import com.example.model.WidgetSizePreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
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
                val appWidgetId = intent.getIntExtra(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID
                )
                val normX = intent.getFloatExtra(EXTRA_TAP_NORM_X, 0.5f)
                val normY = intent.getFloatExtra(EXTRA_TAP_NORM_Y, 0.5f)
                if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    val pendingResult = goAsync()
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        try {
                            val appContext = context.applicationContext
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
                                    minHeightDp = cellH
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
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                val forceAll = intent.action == Intent.ACTION_TIME_CHANGED ||
                    intent.action == Intent.ACTION_TIMEZONE_CHANGED ||
                    intent.action == Intent.ACTION_BOOT_COMPLETED ||
                    intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        WidgetBackgroundUpdateScheduler.refreshDueWidgets(
                            context = context.applicationContext,
                            forceAllActive = forceAll
                        )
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
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val appContext = context.applicationContext
                appWidgetIds.forEach { appWidgetId ->
                    updateAppWidgetSuspend(
                        context = appContext,
                        appWidgetManager = appWidgetManager,
                        appWidgetId = appWidgetId,
                        forceRerender = true
                    )
                }
                WidgetBackgroundUpdateScheduler.syncSchedule(appContext)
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
        const val EXTRA_TAP_NORM_X = "extra_tap_norm_x"
        const val EXTRA_TAP_NORM_Y = "extra_tap_norm_y"

        private val TOUCH_CELL_IDS = intArrayOf(
            R.id.touch_0_0, R.id.touch_0_1, R.id.touch_0_2, R.id.touch_0_3,
            R.id.touch_1_0, R.id.touch_1_1, R.id.touch_1_2, R.id.touch_1_3,
            R.id.touch_2_0, R.id.touch_2_1, R.id.touch_2_2, R.id.touch_2_3,
            R.id.touch_3_0, R.id.touch_3_1, R.id.touch_3_2, R.id.touch_3_3,
            R.id.touch_4_0, R.id.touch_4_1, R.id.touch_4_2, R.id.touch_4_3,
            R.id.touch_5_0, R.id.touch_5_1, R.id.touch_5_2, R.id.touch_5_3
        )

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

            if (widget != null && (forceRerender || !instanceFile.exists())) {
                val (cellW, cellH) = resolveCellBoundsDp(context, appWidgetManager, appWidgetId)
                val renderRes = HeadlessWidgetRuntimePool.renderSnapshotForAppWidget(
                    context = context,
                    appWidgetId = appWidgetId,
                    widget = widget,
                    minWidthDp = cellW,
                    minHeightDp = cellH,
                    forceTickOrReload = forceRerender
                )
                if (renderRes.isSuccess) {
                    WidgetBindingStore.markRenderedNow(context, appWidgetId)
                }
            }

            val views = RemoteViews(context.packageName, R.layout.widgetcraft_appwidget)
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

            if (bitmap != null) {
                views.setViewVisibility(R.id.widget_snapshot_image, View.VISIBLE)
                views.setViewVisibility(R.id.widget_placeholder_container, View.GONE)
                views.setImageViewBitmap(R.id.widget_snapshot_image, bitmap)
            } else {
                views.setViewVisibility(R.id.widget_snapshot_image, View.GONE)
                views.setViewVisibility(R.id.widget_placeholder_container, View.VISIBLE)
                views.setTextViewText(
                    R.id.widget_placeholder_title,
                    widget?.title ?: context.getString(R.string.app_name)
                )
                views.setTextViewText(
                    R.id.widget_placeholder_subtitle,
                    if (widget != null) "Нажмите для взаимодействия" else "Зажмите виджет для настройки"
                )
            }

            val receiverClass = appWidgetManager.getAppWidgetInfo(appWidgetId)?.provider?.className
                ?.let { runCatching { Class.forName(it) }.getOrNull() }
                ?: WidgetCraftAppWidgetProvider::class.java

            for (row in 0 until 6) {
                for (col in 0 until 4) {
                    val idx = row * 4 + col
                    val cellId = TOUCH_CELL_IDS[idx]
                    val normX = (col + 0.5f) / 4f
                    val normY = (row + 0.5f) / 6f
                    val tapIntent = Intent(context, receiverClass).apply {
                        action = ACTION_WIDGET_TAP
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        putExtra(EXTRA_TAP_NORM_X, normX)
                        putExtra(EXTRA_TAP_NORM_Y, normY)
                    }
                    val tapPendingIntent = PendingIntent.getBroadcast(
                        context,
                        appWidgetId * 32 + idx,
                        tapIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(cellId, tapPendingIntent)
                }
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}

class WidgetCraft1x1Provider : WidgetCraftAppWidgetProvider()
class WidgetCraft4x2Provider : WidgetCraftAppWidgetProvider()
class WidgetCraft4x4Provider : WidgetCraftAppWidgetProvider()
