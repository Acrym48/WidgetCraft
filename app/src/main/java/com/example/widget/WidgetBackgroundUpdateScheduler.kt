package com.example.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.example.data.local.AppDatabase
import com.example.data.local.WidgetEntity
import com.example.model.WidgetRefreshInterval
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Coordinates background snapshot refreshes for home screen widgets.
 *
 * Limitations & OS constraints (AlarmManager.RTC & Doze):
 * - Uses inexact [AlarmManager.RTC] (never RTC_WAKEUP) so WidgetCraft does not wake a sleeping
 *   device from Doze and does not require SCHEDULE_EXACT_ALARM / USE_EXACT_ALARM permissions.
 * - During Doze (Android 6+) and App Standby Buckets, the OS defers and batches [AlarmManager.RTC]
 *   alarms into maintenance windows (typically every 15–60+ minutes depending on OEM battery policy).
 * - Sub-minute tickers (0.5s–59s) run only while the screen is interactive
 *   ([PowerManager.isInteractive] == true) and pause automatically on `ACTION_SCREEN_OFF`.
 */
object WidgetBackgroundUpdateScheduler {

    private const val ALARM_REQUEST_CODE = 4101
    private const val JOB_ID = 4102
    private const val JOB_PERIOD_MILLIS = 15L * 60_000L

    private val schedulerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshMutex = Mutex()
    private val receiverLock = Any()
    private val tickerLock = Any()

    @Volatile
    private var dynamicReceiver: BroadcastReceiver? = null

    @Volatile
    private var receiverIncludesTimeTick: Boolean = false

    @Volatile
    private var subMinuteTickerJob: Job? = null

    @Volatile
    private var tickerMinMillis: Long = 0L

    @Volatile
    private var latestSubMinuteSchedules: List<Pair<Long, Long>> = emptyList()

    private data class ActiveScheduleItem(
        val appWidgetId: Int,
        val widget: WidgetEntity,
        val intervalMillis: Long,
        val lastRenderedAtMillis: Long
    )

    fun syncScheduleAsync(context: Context) {
        val appContext = context.applicationContext
        schedulerScope.launch {
            runCatching { syncSchedule(appContext) }
        }
    }

    suspend fun syncSchedule(context: Context) {
        val appContext = context.applicationContext
        refreshMutex.withLock {
            val activeItems = loadAndPruneActiveSchedules(appContext)
            updateSchedulingMechanisms(
                appContext = appContext,
                activeItems = activeItems,
                nowMillis = System.currentTimeMillis(),
                fromTickerLoop = false
            )
        }
    }

    suspend fun refreshDueWidgets(
        context: Context,
        forceAllActive: Boolean = false,
        fromTickerLoop: Boolean = false,
        assumeInteractive: Boolean = false
    ) {
        val appContext = context.applicationContext
        refreshMutex.withLock {
            val now = System.currentTimeMillis()
            val activeItems = loadAndPruneActiveSchedules(appContext)
            if (activeItems.isEmpty()) {
                updateSchedulingMechanisms(
                    appContext = appContext,
                    activeItems = emptyList(),
                    nowMillis = now,
                    fromTickerLoop = fromTickerLoop,
                    assumeInteractive = assumeInteractive
                )
                return
            }

            val appWidgetManager = AppWidgetManager.getInstance(appContext)
            val updatedTimes = mutableMapOf<Int, Long>()

            for (item in activeItems) {
                if (isWidgetDueForRefresh(
                        intervalMillis = item.intervalMillis,
                        lastRenderedAtMillis = item.lastRenderedAtMillis,
                        nowMillis = now,
                        forceAllActive = forceAllActive
                    )
                ) {
                    runCatching {
                        withTimeoutOrNull(4_500L) {
                            WidgetCraftAppWidgetProvider.updateAppWidgetSuspend(
                                context = appContext,
                                appWidgetManager = appWidgetManager,
                                appWidgetId = item.appWidgetId,
                                forceRerender = true
                            )
                        }
                    }
                    updatedTimes[item.appWidgetId] = WidgetBindingStore.getLastRenderedAt(
                        appContext,
                        item.appWidgetId
                    ).takeIf { it > 0L } ?: System.currentTimeMillis()
                }
            }

            val refreshedItems = activeItems.map { item ->
                val newTime = updatedTimes[item.appWidgetId] ?: item.lastRenderedAtMillis
                item.copy(lastRenderedAtMillis = newTime)
            }
            updateSchedulingMechanisms(
                appContext = appContext,
                activeItems = refreshedItems,
                nowMillis = System.currentTimeMillis(),
                fromTickerLoop = fromTickerLoop,
                assumeInteractive = assumeInteractive
            )
        }
    }

    internal fun isWidgetDueForRefresh(
        interval: WidgetRefreshInterval,
        lastRenderedAtMillis: Long,
        nowMillis: Long,
        forceAllActive: Boolean = false
    ): Boolean = isWidgetDueForRefresh(
        intervalMillis = interval.millis,
        lastRenderedAtMillis = lastRenderedAtMillis,
        nowMillis = nowMillis,
        forceAllActive = forceAllActive
    )

    internal fun isWidgetDueForRefresh(
        intervalSeconds: Int,
        lastRenderedAtMillis: Long,
        nowMillis: Long,
        forceAllActive: Boolean = false
    ): Boolean = isWidgetDueForRefresh(
        intervalMillis = intervalSeconds * 1000L,
        lastRenderedAtMillis = lastRenderedAtMillis,
        nowMillis = nowMillis,
        forceAllActive = forceAllActive
    )

    internal fun isWidgetDueForRefresh(
        intervalMillis: Long,
        lastRenderedAtMillis: Long,
        nowMillis: Long,
        forceAllActive: Boolean = false
    ): Boolean {
        if (intervalMillis <= 0L) return false
        if (forceAllActive) return true
        if (lastRenderedAtMillis <= 0L) return true
        if (nowMillis < lastRenderedAtMillis) return true

        return when {
            intervalMillis < 1_000L -> {
                (nowMillis - lastRenderedAtMillis) >= (intervalMillis - 80L)
            }

            intervalMillis == 1_000L -> {
                val currentSecondBucket = nowMillis / 1000L
                val lastSecondBucket = lastRenderedAtMillis / 1000L
                currentSecondBucket != lastSecondBucket || (nowMillis - lastRenderedAtMillis) >= 900L
            }

            intervalMillis < 60_000L -> {
                (nowMillis - lastRenderedAtMillis) >= (intervalMillis - 200L)
            }

            intervalMillis == 60_000L -> {
                val currentMinuteBucket = nowMillis / 60_000L
                val lastMinuteBucket = lastRenderedAtMillis / 60_000L
                currentMinuteBucket != lastMinuteBucket || (nowMillis - lastRenderedAtMillis) >= 55_000L
            }

            else -> {
                (nowMillis - lastRenderedAtMillis) >= (intervalMillis - 15_000L)
            }
        }
    }

    internal fun computeNextTriggerMillis(
        activeSchedules: List<Pair<WidgetRefreshInterval, Long>>,
        nowMillis: Long
    ): Long? = computeNextTriggerMillisForMillis(
        activeSchedules = activeSchedules.map { (interval, ts) -> interval.millis to ts },
        nowMillis = nowMillis
    )

    internal fun computeNextTriggerMillisForSeconds(
        activeSchedules: List<Pair<Int, Long>>,
        nowMillis: Long
    ): Long? = computeNextTriggerMillisForMillis(
        activeSchedules = activeSchedules.map { (seconds, ts) -> (seconds * 1000L) to ts },
        nowMillis = nowMillis
    )

    internal fun computeNextTriggerMillisForMillis(
        activeSchedules: List<Pair<Long, Long>>,
        nowMillis: Long
    ): Long? {
        var earliest: Long? = null
        for ((intervalMillis, lastRenderedAt) in activeSchedules) {
            if (intervalMillis <= 0L) continue
            val candidate = if (intervalMillis == 60_000L) {
                ((nowMillis / 60_000L) + 1L) * 60_000L + 150L
            } else {
                val rawTarget = if (lastRenderedAt in 1L..nowMillis) {
                    lastRenderedAt + intervalMillis
                } else {
                    nowMillis + intervalMillis
                }
                maxOf(nowMillis + 15_000L, rawTarget)
            }
            if (earliest == null || candidate < earliest) {
                earliest = candidate
            }
        }
        return earliest
    }

    internal fun computeNextSubMinuteDelayMillis(
        subMinuteSchedules: List<Pair<Int, Long>>,
        nowMillis: Long
    ): Long? = computeNextSubMinuteDelayMillisForMillis(
        subMinuteSchedules = subMinuteSchedules.map { (seconds, ts) -> (seconds * 1000L) to ts },
        nowMillis = nowMillis
    )

    internal fun computeNextSubMinuteDelayMillisForMillis(
        subMinuteSchedules: List<Pair<Long, Long>>,
        nowMillis: Long
    ): Long? {
        var minDelay: Long? = null
        for ((intervalMillis, lastRenderedAt) in subMinuteSchedules) {
            if (intervalMillis !in 1L until 60_000L) continue
            val delayMs = if (intervalMillis == 1_000L) {
                val nextSecondBoundary = ((nowMillis / 1000L) + 1L) * 1000L + 20L
                val rawDelay = nextSecondBoundary - nowMillis
                if (rawDelay < 80L) {
                    (rawDelay + 1000L).coerceIn(200L, 1200L)
                } else {
                    rawDelay.coerceIn(120L, 1200L)
                }
            } else {
                val nextDue = if (lastRenderedAt in 1L..nowMillis) {
                    var target = lastRenderedAt + intervalMillis
                    while (target <= nowMillis) {
                        target += intervalMillis
                    }
                    target
                } else {
                    nowMillis + intervalMillis
                }
                (nextDue - nowMillis).coerceAtLeast(80L)
            }
            if (minDelay == null || delayMs < minDelay) {
                minDelay = delayMs
            }
        }
        return minDelay
    }

    private suspend fun loadAndPruneActiveSchedules(appContext: Context): List<ActiveScheduleItem> {
        val appWidgetManager = AppWidgetManager.getInstance(appContext)
        val placedIds = collectAllPlacedAppWidgetIds(appContext, appWidgetManager)
        val bindings = WidgetBindingStore.getAllBindings(appContext)

        val staleIds = bindings.keys.filter { it !in placedIds }
        if (staleIds.isNotEmpty()) {
            WidgetBindingStore.unbindAll(appContext, staleIds.toIntArray())
        }

        val widgetsById = AppDatabase.getInstance(appContext)
            .widgetDao()
            .getAllSync()
            .associateBy { it.id }

        val activeItems = mutableListOf<ActiveScheduleItem>()
        for ((appWidgetId, localWidgetId) in bindings) {
            if (appWidgetId !in placedIds) continue
            val widget = widgetsById[localWidgetId] ?: continue
            val intervalMillis = widget.resolvedRefreshIntervalMillis()
            if (intervalMillis > 0L) {
                val lastRenderedAt = WidgetBindingStore.getLastRenderedAt(appContext, appWidgetId)
                activeItems += ActiveScheduleItem(
                    appWidgetId = appWidgetId,
                    widget = widget,
                    intervalMillis = intervalMillis,
                    lastRenderedAtMillis = lastRenderedAt
                )
            }
        }
        return activeItems
    }

    private fun collectAllPlacedAppWidgetIds(
        appContext: Context,
        appWidgetManager: AppWidgetManager
    ): Set<Int> {
        val providers = listOf(
            WidgetCraftAppWidgetProvider::class.java,
            WidgetCraft1x1Provider::class.java,
            WidgetCraft4x2Provider::class.java,
            WidgetCraft4x4Provider::class.java
        )
        val ids = HashSet<Int>()
        providers.forEach { providerClass ->
            runCatching {
                appWidgetManager.getAppWidgetIds(ComponentName(appContext, providerClass))
            }.getOrNull()?.forEach { id ->
                if (id > 0) ids.add(id)
            }
        }
        return ids
    }

    private fun updateSchedulingMechanisms(
        appContext: Context,
        activeItems: List<ActiveScheduleItem>,
        nowMillis: Long,
        fromTickerLoop: Boolean,
        assumeInteractive: Boolean = false
    ) {
        val hasAnyActive = activeItems.isNotEmpty()
        val hasMinuteOrLongerWidget = activeItems.any { it.intervalMillis >= 60_000L }
        val subMinuteItems = activeItems.filter { it.intervalMillis in 1L until 60_000L }
        latestSubMinuteSchedules = subMinuteItems.map { it.intervalMillis to it.lastRenderedAtMillis }

        syncDynamicReceiver(
            appContext = appContext,
            enable = hasAnyActive,
            includeTimeTick = hasMinuteOrLongerWidget
        )
        syncSubMinuteTicker(
            appContext = appContext,
            subMinuteItems = subMinuteItems,
            fromTickerLoop = fromTickerLoop,
            assumeInteractive = assumeInteractive
        )
        syncInexactAlarm(
            appContext = appContext,
            activeItems = activeItems,
            nowMillis = nowMillis
        )
        syncPeriodicJob(
            appContext = appContext,
            enable = hasAnyActive
        )
    }

    private fun isDeviceInteractive(appContext: Context): Boolean {
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isInteractive
    }

    private fun syncSubMinuteTicker(
        appContext: Context,
        subMinuteItems: List<ActiveScheduleItem>,
        fromTickerLoop: Boolean,
        assumeInteractive: Boolean = false
    ) {
        val minMillis = subMinuteItems.minOfOrNull { it.intervalMillis } ?: 0L
        val interactiveNow = assumeInteractive || isDeviceInteractive(appContext)
        val shouldRun = minMillis > 0L && interactiveNow

        synchronized(tickerLock) {
            if (!shouldRun) {
                tickerMinMillis = 0L
                if (!fromTickerLoop) {
                    subMinuteTickerJob?.cancel()
                    subMinuteTickerJob = null
                }
                return
            }

            val currentJob = subMinuteTickerJob
            if (currentJob != null && currentJob.isActive) {
                if (fromTickerLoop || minMillis >= tickerMinMillis) {
                    tickerMinMillis = minMillis
                    return
                }
                currentJob.cancel()
            }

            tickerMinMillis = minMillis
            subMinuteTickerJob = schedulerScope.launch {
                try {
                    while (isActive && (assumeInteractive || isDeviceInteractive(appContext))) {
                        val schedules = latestSubMinuteSchedules
                        if (schedules.isEmpty()) break
                        val waitMs = computeNextSubMinuteDelayMillisForMillis(
                            subMinuteSchedules = schedules,
                            nowMillis = System.currentTimeMillis()
                        ) ?: break
                        delay(waitMs)
                        if (!isActive || !isDeviceInteractive(appContext) || latestSubMinuteSchedules.isEmpty()) {
                            break
                        }
                        try {
                            refreshDueWidgets(
                                context = appContext,
                                forceAllActive = false,
                                fromTickerLoop = true
                            )
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (_: Throwable) {
                            // Keep ticker loop alive across transient WebView/IO failures
                        }
                    }
                } finally {
                    synchronized(tickerLock) {
                        if (subMinuteTickerJob === coroutineContext[Job]) {
                            subMinuteTickerJob = null
                            tickerMinMillis = 0L
                        }
                    }
                }
            }
        }
    }

    private fun stopSubMinuteTicker() {
        synchronized(tickerLock) {
            tickerMinMillis = 0L
            subMinuteTickerJob?.cancel()
            subMinuteTickerJob = null
        }
    }

    private fun syncDynamicReceiver(
        appContext: Context,
        enable: Boolean,
        includeTimeTick: Boolean
    ) {
        synchronized(receiverLock) {
            val current = dynamicReceiver
            if (!enable) {
                if (current != null) {
                    runCatching { appContext.unregisterReceiver(current) }
                    dynamicReceiver = null
                    receiverIncludesTimeTick = false
                }
                return
            }

            if (current != null && receiverIncludesTimeTick == includeTimeTick) {
                return
            }

            if (current != null) {
                runCatching { appContext.unregisterReceiver(current) }
                dynamicReceiver = null
            }

            val filter = IntentFilter().apply {
                if (includeTimeTick) {
                    addAction(Intent.ACTION_TIME_TICK)
                }
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    val action = intent.action ?: return
                    if (action == Intent.ACTION_SCREEN_OFF) {
                        stopSubMinuteTicker()
                        return
                    }
                    val forceAll = action == Intent.ACTION_TIME_CHANGED ||
                        action == Intent.ACTION_TIMEZONE_CHANGED ||
                        action == Intent.ACTION_SCREEN_ON ||
                        action == Intent.ACTION_USER_PRESENT
                    val wakingScreen = action == Intent.ACTION_SCREEN_ON ||
                        action == Intent.ACTION_USER_PRESENT
                    val pendingResult = goAsync()
                    schedulerScope.launch {
                        try {
                            withTimeoutOrNull(8_000L) {
                                refreshDueWidgets(
                                    context = appContext,
                                    forceAllActive = forceAll,
                                    assumeInteractive = wakingScreen
                                )
                            }
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
            }

            runCatching {
                ContextCompat.registerReceiver(
                    appContext,
                    receiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                dynamicReceiver = receiver
                receiverIncludesTimeTick = includeTimeTick
            }
        }
    }

    private fun syncInexactAlarm(
        appContext: Context,
        activeItems: List<ActiveScheduleItem>,
        nowMillis: Long
    ) {
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(appContext, WidgetCraftAppWidgetProvider::class.java).apply {
            action = WidgetCraftAppWidgetProvider.ACTION_BACKGROUND_REFRESH
        }

        if (activeItems.isEmpty()) {
            val existing = PendingIntent.getBroadcast(
                appContext,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (existing != null) {
                alarmManager.cancel(existing)
                existing.cancel()
            }
            return
        }

        val nextTriggerMillis = computeNextTriggerMillisForMillis(
            activeSchedules = activeItems.map { it.intervalMillis to it.lastRenderedAtMillis },
            nowMillis = nowMillis
        ) ?: return

        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        // AlarmManager.RTC intentionally avoids waking the CPU during Doze while
        // setAndAllowWhileIdle improves delivery consistency without requiring exact-alarm permissions.
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, nextTriggerMillis, pendingIntent)
        }.onFailure {
            runCatching { alarmManager.set(AlarmManager.RTC, nextTriggerMillis, pendingIntent) }
        }
    }

    private fun syncPeriodicJob(
        appContext: Context,
        enable: Boolean
    ) {
        val jobScheduler = appContext.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        if (!enable) {
            jobScheduler.cancel(JOB_ID)
            return
        }

        if (jobScheduler.getPendingJob(JOB_ID) != null) {
            return
        }

        val jobInfo = JobInfo.Builder(
            JOB_ID,
            ComponentName(appContext, WidgetRefreshJobService::class.java)
        )
            .setPeriodic(JOB_PERIOD_MILLIS)
            .setPersisted(true)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_NONE)
            .build()

        runCatching { jobScheduler.schedule(jobInfo) }
    }
}
