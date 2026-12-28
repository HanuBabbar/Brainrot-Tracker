package com.rogue.brainrottracker.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.rogue.brainrottracker.MainActivity

class NotificationHelper(context: Context) {

    private val appContext: Context = context.applicationContext

    fun getContext(): Context = appContext

    companion object {
        private const val CHANNEL_ID = "brainrot_limit_channel"
        private const val SERVICE_CHANNEL_ID = "brainrot_service_channel"
        private const val NOTIFICATION_ID = 1001
        const val PERSISTENT_NOTIFICATION_ID = 1002
        private const val DISABLED_NOTIFICATION_ID = 1003
        private const val FRIEND_REQUEST_CHANNEL_ID = "friend_request_channel"
        private const val FRIEND_REQUEST_NOTIFICATION_ID = 1004
        private const val FRIEND_REQUEST_TAG_PREFIX = "friend_request_"
        private const val TIME_LIMIT_NOTIFICATION_ID = 1005
    }

    init {
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Usage Limits",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications for when you reach your daily brainrot limit"
                enableVibration(true)
            }

            val serviceChannel = NotificationChannel(
                SERVICE_CHANNEL_ID,
                "Tracker Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing notification while the tracker is active"
                enableVibration(false)
            }

            val friendReqChannel = NotificationChannel(
                FRIEND_REQUEST_CHANNEL_ID,
                "Friend Requests",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications for incoming friend requests"
                enableVibration(true)
            }

            val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
            notificationManager.createNotificationChannel(serviceChannel)
            notificationManager.createNotificationChannel(friendReqChannel)
        }
    }

    private fun mainActivityPendingIntent(requestCode: Int): PendingIntent {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            appContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun canPostNotifications(): Boolean =
        NotificationManagerCompat.from(appContext).areNotificationsEnabled()

    private fun vibrateOnce() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(400)
        }
    }

    fun sendFriendRequestNotification(friendName: String, friendId: String = friendName) {
        if (!canPostNotifications()) return

        val builder = NotificationCompat.Builder(appContext, FRIEND_REQUEST_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("New Friend Request!")
            .setContentText("$friendName sent you a friend request.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(mainActivityPendingIntent(requestCode = 104))
            .setAutoCancel(true)

        val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(FRIEND_REQUEST_TAG_PREFIX + friendId, FRIEND_REQUEST_NOTIFICATION_ID, builder.build())
    }

    fun sendLimitReachedNotification(currentCount: Int, vibrate: Boolean) {
        if (!canPostNotifications()) return
        Log.d("BrainrotTracker", "Attempting to show swipe limit notification for count: $currentCount")

        val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Limit Reached!")
            .setContentText("You've swiped $currentCount videos today. Time to take a break?")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(mainActivityPendingIntent(requestCode = 101))
            .setAutoCancel(true)

        val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, builder.build())

        if (vibrate && Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            vibrateOnce()
        }
    }

    fun sendTimeLimitReachedNotification(currentMinutes: Int, limitMinutes: Int, vibrate: Boolean) {
        if (!canPostNotifications()) return
        Log.d("BrainrotTracker", "Showing time limit notification: ${currentMinutes}m / ${limitMinutes}m")

        val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Daily Time Limit Reached")
            .setContentText("You've spent ${currentMinutes}m of your ${limitMinutes}m limit today. Time for a break?")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(mainActivityPendingIntent(requestCode = 105))
            .setAutoCancel(true)

        val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(TIME_LIMIT_NOTIFICATION_ID, builder.build())

        if (vibrate && Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            vibrateOnce()
        }
    }

    fun buildPersistentServiceNotification(disableIntentAction: String, dismissedIntentAction: String): Notification {
        val disableIntent = Intent(disableIntentAction).apply {
            setPackage(appContext.packageName)
        }
        val pendingDisable = PendingIntent.getBroadcast(
            appContext,
            102,
            disableIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val deleteIntent = Intent(dismissedIntentAction).apply {
            setPackage(appContext.packageName)
        }
        val pendingDelete = PendingIntent.getBroadcast(
            appContext,
            103,
            deleteIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(appContext, SERVICE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("Brainrot Tracker Active")
            .setContentText("Exact tracking active. Pause before UPI/banking apps.")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(mainActivityPendingIntent(requestCode = 106))
            .setDeleteIntent(pendingDelete)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Pause for UPI",
                pendingDisable
            )
            .build()
    }

    fun showAppDisabledNotification() {
        if (!canPostNotifications()) return

        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            107,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(appContext, SERVICE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_close_clear_cancel)
            .setContentTitle("Exact Tracking Paused")
            .setContentText("Safe for UPI/banking apps. Tap to re-enable Accessibility.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .addAction(
                android.R.drawable.ic_menu_preferences,
                "Enable in Settings",
                pendingIntent
            )

        val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(DISABLED_NOTIFICATION_ID, builder.build())
    }
}
