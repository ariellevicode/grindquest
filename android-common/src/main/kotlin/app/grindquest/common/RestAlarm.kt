package app.grindquest.common

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.grindquest.core.Quest
import app.grindquest.core.Text
import app.grindquest.ui.themeOf

/**
 * Tells when the rest between two sets is over. The phone and the watch each set their own alarm
 * from the same records, so the one that is at hand always knows, also when the other is not near.
 */
class RestAlarm(private val context: Context, private val quest: Quest, private val screen: Class<out Activity>, private val icon: Int) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = NotificationManagerCompat.from(context)
    private var set: Long? = null

    /** True while the app is in view. Then a buzz is enough. */
    var inView = false
        set(value) {
            field = value
            if (value) notifications.cancel(ID)
        }

    init {
        val channel = NotificationChannel(CHANNEL, "Rest timer", NotificationManager.IMPORTANCE_HIGH)
        channel.description = "When the rest between two sets is over"
        channel.vibrationPattern = PATTERN
        channel.enableVibration(true)
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    @SuppressLint("MissingPermission") // Checked with canScheduleExactAlarms.
    fun update() {
        val at = quest.restEnds()
        if (at == set) return
        set = at
        val intent = PendingIntent.getBroadcast(
            context, 0, Intent(context, RestReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (at == null) {
            alarms.cancel(intent)
            return
        }
        notifications.cancel(ID)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    }

    fun fire() {
        val live = quest.today().gym.live ?: return
        val over = System.currentTimeMillis() - (live.rest ?: return).until
        if (over < 0) { // The rest was made longer.
            set = null
            update()
        } else if (over < STALE) {
            val lift = live.now
            val next = lift?.next
            tell(if (lift == null || next == null) "That was the last set" else "${lift.lift.name}, ${Text.set(next.kg, next.reps)}")
        }
    }

    @SuppressLint("MissingPermission") // Checked just before.
    private fun tell(next: String) {
        if (inView || !allowed(context)) {
            buzz()
            return
        }
        val open = PendingIntent.getActivity(
            context, 1, Intent(context, screen).putExtra(WORKOUT, true), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        notifications.notify(
            ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(icon)
                .setColor(themeOf(quest.today().look).accent.toArgb())
                .setContentTitle("Rest is over")
                .setContentText(next)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setLocalOnly(true) // The other device tells it itself.
                .setTimeoutAfter(STALE)
                .setCategory(Notification.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build(),
        )
    }

    private fun buzz() {
        val vibrator = context.getSystemService(Vibrator::class.java)
        val effect = VibrationEffect.createWaveform(PATTERN, -1)
        // As an alarm, because other vibrations are dropped while the app is not in view.
        if (Build.VERSION.SDK_INT >= 33) vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        else @Suppress("DEPRECATION") vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
    }

    companion object {
        const val WORKOUT = "workout"
        private const val CHANNEL = "rest"
        private const val ID = 2
        private const val STALE = 90_000L
        private val PATTERN = longArrayOf(0, 250, 120, 250, 120, 400)

        fun allowed(context: Context): Boolean =
            NotificationManagerCompat.from(context).areNotificationsEnabled() &&
                (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    }
}

class RestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = context.grind.rest.fire()
}
