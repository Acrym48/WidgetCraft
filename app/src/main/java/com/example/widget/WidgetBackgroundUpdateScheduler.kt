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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
    private var tickerMinSeconds: Int = 0

    @Volatile
    private var latestSubMinuteSchedules: List<Pair<Int, Long>> = emptyList()

    private data class ActiveScheduleItem(
        val appWidgetId: Int,
        val widget: WidgetEntity,
        val intervalSeconds: Int,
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
        val activeItems = loadAndPruneActiveSchedules(appContext)
        updateSchedulingMechanisms(
            appContext = appContext,
            activeItems = activeItems,
            nowMillis = System.currentTimeMillis(),
            fromTickerLoop = false
        )
    }

    suspend fun refreshDueWidgets(
        context: Context,
        forceAllActive: Boolean = false,
        fromTickerLoop: Boolean = false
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
                    fromTickerLoop = fromTickerLoop
                )
                return
            }

            val appWidgetManager = AppWidgetManager.getInstance(appContext)
            val updatedTimes = mutableMapOf<Int, Long>()

            for (item in activeItems) {
                if (isWidgetDueForRefresh(
                        intervalSeconds = item.intervalSeconds,
                        lastRenderedAtMillis = item.lastRenderedAtMillis,
                        nowMillis = now,
                        forceAllActive = forceAllActive
                    )
                ) {
                    runCatching {
                        WidgetCraftAppWidgetProvider.updateAppWidgetSuspend(
                            context = appContext,
                            appWidgetManager = appWidgetManager,
                            appWidgetId = item.appWidgetId,
                            forceRerender = true
                        )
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
                fromTickerLoop = fromTickerLoop
            )
        }
    }

    internal fun isWidgetDueForRefresh(
        interval: WidgetRefreshInterval,
        lastRenderedAtMillis: Long,
        nowMillis: Long,
        forceAllActive: Boolean = false
    ): Boolean = isWidgetDueForRefresh(
        intervalSeconds = interval.seconds,
        lastRenderedAtMillis = lastRenderedAtMillis,
        nowMillis = nowMillis,
        forceAllActive = forceAllActive
    )

    internal fun isWidgetDueForRefresh(
        intervalSeconds: Int,
        lastRenderedAtMillis: Long,
        nowMillis: Long,
        forceAllActive: Boolean = false
    ): Boolean {
        if (intervalSeconds <= 0) return false
        if (forceAllActive) return true
        if (lastRenderedAtMillis <= 0L) return true
        if (nowMillis < lastRenderedAtMillis) return true

        return when {
            intervalSeconds == 1 -> {
                val currentSecondBucket = nowMillis / 1000L
                val lastSecondBucket = lastRenderedAtMillis / 1000L
                currentSecondBucket != lastSecondBucket || (nowMillis - lastRenderedAtMillis) >= 900L
            }

            intervalSeconds < 60 -> {
                val intervalMs = intervalSeconds * 1000L
                (nowMillis - lastRenderedAtMillis) >= (intervalMs - 200L)
            }

            intervalSeconds == 60 -> {
                val currentMinuteBucket = nowMillis / 60_000L
                val lastMinuteBucket = lastRenderedAtMillis / 60_000L
                currentMinuteBucket != lastMinuteBucket || (nowMillis - lastRenderedAtMillis) >= 55_000L
            }

            else -> {
                val intervalMs = intervalSeconds * 1000L
                (nowMillis - lastRenderedAtMillis) >= (intervalMs - 15_000L)
            }
        }
    }

    internal fun computeNextTriggerMillis(
        activeSchedules: List<Pair<WidgetRefreshInterval, Long>>,
        nowMillis: Long
    ): Long? = computeNextTriggerMillisForSeconds(
        activeSchedules = activeSchedules.map { (interval, ts) -> interval.seconds to ts },
        nowMillis = nowMillis
    )

    internal fun computeNextTriggerMillisForSeconds(
        activeSchedules: List<Pair<Int, Long>>,
        nowMillis: Long
    ): Long? {
        var earliest: Long? = null
        for ((intervalSeconds, lastRenderedAt) in activeSchedules) {
            if (intervalSeconds <= 0) continue
            val candidate = if (intervalSeconds == 60) {
                ((nowMillis / 60_000L) + 1L) * 60_000L + 150L
            } else {
                val intervalMs = intervalSeconds * 1000L
                val rawTarget = if (lastRenderedAt in 1L..nowMillis) {
                    lastRenderedAt + intervalMs
                } else {
                    nowMillis + intervalMs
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
    ): Long? {
        var minDelay: Long? = null
        for ((intervalSeconds, lastRenderedAt) in subMinuteSchedules) {
            if (intervalSeconds !in 1 until 60) continue
            val delayMs = if (intervalSeconds == 1) {
                val nextSecondBoundary = ((nowMillis / 1000L) + 1L) * 1000L + 20L
                (nextSecondBoundary - nowMillis).coerceIn(250L, 1200L)
            } else {
                val intervalMs = intervalSeconds * 1000L
                val nextDue = if (lastRenderedAt in 1L..nowMillis) {
                    lastRenderedAt + intervalMs
                } else {
                    nowMillis + intervalMs
                }
                (nextDue - nowMillis).coerceAtLeast(250L)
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
            val intervalSeconds = widget.resolvedRefreshIntervalSeconds()
            if (intervalSeconds > 0) {
                val lastRenderedAt = WidgetBindingStore.getLastRenderedAt(appContext, appWidgetId)
                activeItems += ActiveScheduleItem(
                    appWidgetId = appWidgetId,
                    widget = widget,
                    intervalSeconds = intervalSeconds,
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
        fromTickerLoop: Boolean
    ) {
        val hasAnyActive = activeItems.isNotEmpty()
        val hasMinuteWidget = activeItems.any { it.intervalSeconds == 60 }
        val subMinuteItems = activeItems.filter { it.intervalSeconds in 1 until 60 }
        latestSubMinuteSchedules = subMinuteItems.map { it.intervalSeconds to it.lastRenderedAtMillis }

        syncDynamicReceiver(
            appContext = appContext,
            enable = hasAnyActive,
            includeTimeTick = hasMinuteWidget
        )
        syncSubMinuteTicker(
            appContext = appContext,
            subMinuteItems = subMinuteItems,
            fromTickerLoop = fromTickerLoop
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
        fromTickerLoop: Boolean
    ) {
        val minSeconds = subMinuteItems.minOfOrNull { it.intervalSeconds } ?: 0
        val shouldRun = minSeconds > 0 && isDeviceInteractive(appContext)

        synchronized(tickerLock) {
            if (!shouldRun) {
                tickerMinSeconds = 0
                if (!fromTickerLoop) {
                    subMinuteTickerJob?.cancel()
                    subMinuteTickerJob = null
                }
                return
            }

            val currentJob = subMinuteTickerJob
            if (currentJob != null && currentJob.isActive) {
                if (fromTickerLoop || minSeconds >= tickerMinSeconds) {
                    tickerMinSeconds = minSeconds
                    return
                }
                currentJob.cancel()
            }

            tickerMinSeconds = minSeconds
            subMinuteTickerJob = schedulerScope.launch {
                try {
                    while (isActive && isDeviceInteractive(appContext)) {
                        val schedules = latestSubMinuteSchedules
                        if (schedules.isEmpty()) break
                        val waitMs = computeNextSubMinuteDelayMillis(
                            subMinuteSchedules = schedules,
                            nowMillis = System.currentTimeMillis()
                        ) ?: break
                        delay(waitMs)
                        if (!isActive || !isDeviceInteractive(appContext) || latestSubMinuteSchedules.isEmpty()) {
                            break
                        }
                        refreshDueWidgets(
                            context = appContext,
                            forceAllActive = false,
                            fromTickerLoop = true
                        )
                    }
                } finally {
                    synchronized(tickerLock) {
                        if (subMinuteTickerJob === coroutineContext[Job]) {
                            subMinuteTickerJob = null
                            tickerMinSeconds = 0
                        }
                    }
                }
            }
        }
    }

    private fun stopSubMinuteTicker() {
        synchronized(tickerLock) {
            tickerMinSeconds = 0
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
                        action == Intent.ACTION_TIMEZONE_CHANGED
                    val pendingResult = goAsync()
                    schedulerScope.launch {
                        try {
                            refreshDueWidgets(appContext, forceAllActive = forceAll)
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

        val nextTriggerMillis = computeNextTriggerMillisForSeconds(
            activeSchedules = activeItems.map { it.intervalSeconds to it.lastRenderedAtMillis },
            nowMillis = nowMillis
        ) ?: return

        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.set(AlarmManager.RTC, nextTriggerMillis, pendingIntent)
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
