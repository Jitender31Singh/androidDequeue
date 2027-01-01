package com.appvendor.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.appvendor.MainActivity
import com.appvendor.R
import com.appvendor.core.utils.Constants
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

enum class NotificationSoundType {
    NONE,
    NEW_ORDER,
    WAITER_CALL
}

@Singleton
class NotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val recentEvents = ConcurrentHashMap<String, Long>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeRingtone: Ringtone? = null
    private var stopSoundJob: Job? = null

    /**
     * Shows a system notification and optionally plays a sound, deduplicating identical
     * events arriving from both FCM and STOMP WebSocket within [DEDUP_WINDOW_MS].
     */
    fun notifyEvent(
        dedupKey: String,
        notificationId: Int,
        title: String,
        body: String,
        orderId: String? = null,
        soundType: NotificationSoundType = NotificationSoundType.NONE
    ) {
        if (!shouldNotify(dedupKey)) {
            return
        }

        if (soundType != NotificationSoundType.NONE) {
            playSound(soundType)
        }

        showSystemNotification(
            notificationId = notificationId,
            title = title,
            body = body,
            orderId = orderId,
            silent = soundType != NotificationSoundType.NONE
        )
    }

    private fun shouldNotify(dedupKey: String): Boolean {
        val now = System.currentTimeMillis()
        // Prune expired entries occasionally
        if (recentEvents.size > 50) {
            recentEvents.entries.removeIf { now - it.value > DEDUP_WINDOW_MS }
        }
        val previous = recentEvents.put(dedupKey, now)
        if (previous != null && (now - previous) < DEDUP_WINDOW_MS) {
            return false
        }
        return true
    }

    private fun showSystemNotification(
        notificationId: Int,
        title: String,
        body: String,
        orderId: String?,
        silent: Boolean
    ) {
        try {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    Constants.NOTIFICATION_CHANNEL_ID,
                    Constants.NOTIFICATION_CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifications for orders and waiter calls"
                }
                notificationManager.createNotificationChannel(channel)
            }

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (!orderId.isNullOrBlank()) {
                    action = Intent.ACTION_VIEW
                    data = Uri.parse("appvendor://order_detail/$orderId")
                }
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, Constants.NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(R.mipmap.app_icon)
                .setContentTitle(title)
                .setContentText(body)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)

            if (silent) {
                builder.setSilent(true)
            }

            notificationManager.notify(notificationId, builder.build())
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun playSound(soundType: NotificationSoundType) {
        scope.launch {
            try {
                stopSoundJob?.cancel()
                if (activeRingtone?.isPlaying == true) {
                    activeRingtone?.stop()
                }

                val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                val soundUri = when (soundType) {
                    NotificationSoundType.NEW_ORDER -> {
                        alarmUri ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    }
                    NotificationSoundType.WAITER_CALL -> {
                        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                        if (ringtoneUri != null && ringtoneUri != alarmUri) {
                            ringtoneUri
                        } else {
                            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                        }
                    }
                    NotificationSoundType.NONE -> return@launch
                }

                val ringtone = RingtoneManager.getRingtone(context, soundUri) ?: return@launch
                activeRingtone = ringtone
                ringtone.play()

                val durationMs = if (soundType == NotificationSoundType.WAITER_CALL) 3000L else 4000L
                stopSoundJob = launch {
                    delay(durationMs)
                    if (ringtone.isPlaying) {
                        ringtone.stop()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    companion object {
        private const val DEDUP_WINDOW_MS = 10_000L
    }
}
