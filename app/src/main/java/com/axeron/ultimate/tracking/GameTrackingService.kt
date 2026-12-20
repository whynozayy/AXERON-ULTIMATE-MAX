package com.axeron.ultimate.tracking

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.axeron.ultimate.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class GameTrackingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var trackingJob: Job? = null
    private lateinit var store: SessionStore
    private lateinit var prefs: android.content.SharedPreferences
    private var state = TrackerState()
    private var lastEventMs = 0L

    override fun onCreate() {
        super.onCreate()
        store = SessionStore(applicationContext)
        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        state = TrackerState(
            activePackage = prefs.getString(KEY_ACTIVE_PACKAGE, null),
            activeSessionId = prefs.getLong(KEY_ACTIVE_ID, -1L).takeIf { it > 0L }
        )
        val recovering = state.activeSessionId != null
        if (recovering) {
            store.closeDangling(prefs.getLong(KEY_HEARTBEAT, System.currentTimeMillis()))
            state = TrackerState()
            saveState()
        }
        val defaultLookback = if (recovering) MAX_QUERY_WINDOW_MS else FIRST_RUN_LOOKBACK_MS
        lastEventMs = prefs.getLong(KEY_LAST_EVENT, System.currentTimeMillis() - defaultLookback)
        if (recovering) lastEventMs = System.currentTimeMillis() - MAX_QUERY_WINDOW_MS
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTracking()
            return START_NOT_STICKY
        }
        if (!UsageAccess.isGranted(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        startForeground(NOTIFICATION_ID, buildNotification("Waiting for a selected game"), type)
        prefs.edit().putLong(KEY_HEARTBEAT, System.currentTimeMillis()).apply()
        if (trackingJob?.isActive != true) {
            trackingJob = scope.launch {
                while (isActive) {
                    if (!UsageAccess.isGranted(this@GameTrackingService)) {
                        stopTracking()
                        break
                    }
                    runCatching { pollUsageEvents() }
                    prefs.edit().putLong(KEY_HEARTBEAT, System.currentTimeMillis()).apply()
                    updateNotification()
                    delay(POLL_INTERVAL_MS)
                }
            }
        }
        return START_STICKY
    }

    private fun pollUsageEvents() {
        val manager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val begin = if (lastEventMs <= 0L) now - MAX_QUERY_WINDOW_MS else (lastEventMs - 1_000L).coerceAtLeast(now - MAX_QUERY_WINDOW_MS)
        val events = manager.queryEvents(begin, now) ?: run { lastEventMs = now; prefs.edit().putLong(KEY_LAST_EVENT, now).apply(); return }
        val targets = TrackingConfig.targets(this)
        val event = UsageEvents.Event()
        var newest = lastEventMs
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val timestamp = event.timeStamp
            if (timestamp <= lastEventMs) continue
            newest = maxOf(newest, timestamp)
            if (event.eventType == UsageEvents.Event.SCREEN_NON_INTERACTIVE && state.activeSessionId != null) {
                state.activeSessionId?.let { store.finish(it, timestamp) }
                state = TrackerState()
                saveState()
                continue
            }
            val pkg = event.packageName ?: continue
            val pair = UsageEventReducer.reduce(
                state, pkg, event.eventType,
                UsageEvents.Event.ACTIVITY_RESUMED,
                UsageEvents.Event.ACTIVITY_PAUSED,
                timestamp,
                targets
            )
            state = pair.first
            val action = pair.second
            action.finishSessionId?.let { id -> store.finish(id, action.finishAt ?: timestamp) }
            if (action.startPackage != null && action.startLabel != null && action.startAt != null) {
                val id = store.start(action.startPackage, action.startLabel, action.startAt)
                state = TrackerState(action.startPackage, id)
            }
            saveState()
        }
        lastEventMs = maxOf(newest, now)
        prefs.edit().putLong(KEY_LAST_EVENT, lastEventMs).apply()
    }

    private fun saveState() {
        prefs.edit()
            .putString(KEY_ACTIVE_PACKAGE, state.activePackage)
            .putLong(KEY_ACTIVE_ID, state.activeSessionId ?: -1L)
            .apply()
    }

    private fun stopTracking() {
        state.activeSessionId?.let { store.finish(it, System.currentTimeMillis()) }
        state = TrackerState()
        saveState()
        trackingJob?.cancel()
        prefs.edit().putLong(KEY_HEARTBEAT, 0L).apply()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.tracker_channel_name), NotificationManager.IMPORTANCE_LOW).apply {
                    description = getString(R.string.tracker_channel_description)
                }
            )
        }
    }

    private fun buildNotification(text: String): Notification {
        val stopIntent = Intent(this, GameTrackingService::class.java).setAction(ACTION_STOP)
        val pending = android.app.PendingIntent.getService(
            this, 1, stopIntent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_axeron)
            .setContentTitle("AXERON game tracking")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(android.R.drawable.ic_media_pause, "Stop", pending)
            .build()
    }

    private fun updateNotification() {
        val label = state.activePackage?.let { packageName -> TrackingConfig.targets(this).firstOrNull { packageName in it.packageNames }?.label } ?: "Waiting for a selected game"
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(if (state.activeSessionId != null) "Tracking $label" else label))
    }

    override fun onDestroy() {
        trackingJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.axeron.ultimate.action.START_TRACKING"
        const val ACTION_STOP = "com.axeron.ultimate.action.STOP_TRACKING"
        const val PREFS = "axeron_tracker"
        const val KEY_ACTIVE_PACKAGE = "active_package"
        const val KEY_ACTIVE_ID = "active_session_id"
        const val KEY_HEARTBEAT = "heartbeat_ms"
        const val KEY_LAST_EVENT = "last_event_ms"
        private const val CHANNEL_ID = "axeron_game_tracking"
        private const val NOTIFICATION_ID = 5101
        private const val POLL_INTERVAL_MS = 5_000L
        private const val FIRST_RUN_LOOKBACK_MS = 24 * 60 * 60 * 1000L
        private const val MAX_QUERY_WINDOW_MS = 24 * 60 * 60 * 1000L
    }
}
