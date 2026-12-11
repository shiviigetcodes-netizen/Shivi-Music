package com.opentune.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.opentune.core.R
import com.opentune.data.DebugLog as Log
import com.opentune.data.releases.NewReleases
import com.opentune.data.settings.AppSettings
import com.google.android.gms.tasks.Tasks
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Subscribes this installation to the public announcement topic. Manual
 * broadcasts are composed in Firebase Console; no server credential ships
 * in the app.
 */
object DailyMessages {
    const val TOPIC = "shivi_music_daily"
    private const val CHANNEL_ID = "daily-messages"
    private const val TAG = "DailyMessages"
    private const val PREFS = "daily-message-subscription"
    private const val PREF_SYNCED = "synced"
    private const val PREF_ENABLED = "enabled"
    private val subscriptionExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "daily-message-subscription").apply { isDaemon = true }
    }
    private val syncLock = Any()
    private var syncing = false
    private var forceSyncPending = false

    fun initialize(context: Context) {
        createChannel(context)
        syncSubscription(context)
    }

    fun isConfigured(context: Context): Boolean =
        FirebaseApp.initializeApp(context.applicationContext) != null

    fun setEnabled(context: Context, enabled: Boolean) {
        AppSettings.updateUi { it.copy(dailyMessages = enabled) }
        syncSubscription(context)
    }

    /** Syncs only when the preference changes; token rotation forces a resubscribe. */
    fun syncSubscription(context: Context, force: Boolean = false) {
        val appContext = context.applicationContext
        val startWorker = synchronized(syncLock) {
            forceSyncPending = forceSyncPending || force
            if (syncing) false else {
                syncing = true
                true
            }
        }
        if (!startWorker) return

        subscriptionExecutor.execute {
            while (true) {
                val forceThisSync = synchronized(syncLock) {
                    forceSyncPending.also { forceSyncPending = false }
                }
                val enabled = AppSettings.ui.value.dailyMessages
                try {
                    syncSubscriptionNow(appContext, enabled, forceThisSync)
                } catch (error: Exception) {
                    Log.e(TAG, "Could not sync the daily-message topic subscription", error)
                }

                val runAgain = synchronized(syncLock) {
                    if (forceSyncPending || AppSettings.ui.value.dailyMessages != enabled) {
                        true
                    } else {
                        syncing = false
                        false
                    }
                }
                if (!runAgain) return@execute
            }
        }
    }

    private fun syncSubscriptionNow(context: Context, enabled: Boolean, force: Boolean) {
        val firebase = FirebaseApp.initializeApp(context)
        if (firebase == null) {
            Log.w(TAG, "Firebase is not configured; daily messages are unavailable until google-services.json is added")
            return
        }
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!force && preferences.getBoolean(PREF_SYNCED, false) &&
            preferences.getBoolean(PREF_ENABLED, false) == enabled
        ) return

        val messaging = FirebaseMessaging.getInstance()
        val task = if (enabled) messaging.subscribeToTopic(TOPIC) else messaging.unsubscribeFromTopic(TOPIC)
        Tasks.await(task, 60, TimeUnit.SECONDS)
        preferences.edit()
            .putBoolean(PREF_ENABLED, enabled)
            .putBoolean(PREF_SYNCED, true)
            .apply()
    }

    internal fun showForegroundMessage(context: Context, message: RemoteMessage) {
        if (!AppSettings.ui.value.dailyMessages) return
        if (!NewReleases.canNotify(context) || !NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            Log.i(TAG, "A daily message arrived while notifications are not allowed")
            return
        }
        val title = message.notification?.title ?: message.data["title"]
        val body = message.notification?.body ?: message.data["body"]
        if (title.isNullOrBlank() || body.isNullOrBlank()) {
            Log.w(TAG, "Ignoring a daily message without both a title and body")
            return
        }
        createChannel(context)
        val id = message.messageId?.hashCode() ?: System.currentTimeMillis().toInt()
        val open = PendingIntent.getActivity(
            context,
            id,
            AppHooks.openApp(context),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_opentune)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "Android denied the daily notification", e)
        }
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Shivi Music messages", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = "Announcements sent by Shivi Music" },
            )
        }
    }
}

class DailyMessagesService : FirebaseMessagingService() {
    @Suppress("UNUSED_PARAMETER")
    override fun onNewToken(token: String) {
        DailyMessages.syncSubscription(applicationContext, force = true)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        DailyMessages.showForegroundMessage(applicationContext, message)
    }
}
