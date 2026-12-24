package app.grindquest.phone

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.grindquest.common.grind
import app.grindquest.core.Look
import app.grindquest.core.Quest
import app.grindquest.ui.themeOf

/**
 * The water reminder. One alarm is set for the next one and set again after every change, so a
 * glass logged on the watch moves it too. The watch shows the phone's notification with the same
 * buttons, so it needs no reminder of its own.
 */
class Reminder(private val context: Context, private val quest: Quest) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = NotificationManagerCompat.from(context)

    init {
        val channel = NotificationChannel(CHANNEL, "Water reminders", NotificationManager.IMPORTANCE_HIGH)
        channel.description = "When it's time for the next glass"
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    val allowed: Boolean get() = notifications.areNotificationsEnabled()

    @SuppressLint("MissingPermission") // Checked with canScheduleExactAlarms.
    fun update() {
        val today = quest.today()
        val due = today.water.next
        if (due == null || due > today.minute || !quest.remindersOn) notifications.cancel(ID)

        val intent = broadcast(FIRE)
        // Without permission nothing counts as shown, so the reminder comes as soon as it is allowed.
        val at = quest.nextReminder().takeIf { allowed }
        if (at == null) {
            alarms.cancel(intent)
            return
        }
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    }

    fun fire() {
        val at = quest.nextReminder()
        if (allowed && at != null && at <= System.currentTimeMillis() + 1000) {
            show()
            quest.reminderShown() // Sets the next alarm as well.
        } else {
            update()
        }
    }

    fun drank() {
        notifications.cancel(ID)
        quest.drink()
    }

    fun later() {
        notifications.cancel(ID)
        quest.snoozeWater()
    }

    @SuppressLint("MissingPermission") // Checked with areNotificationsEnabled.
    private fun show() {
        val today = quest.today()
        val glass = "${today.water.glassMl} ml"
        val title = when (today.look) {
            Look.Trail -> "Time for $glass"
            Look.Scoreboard -> glass
            Look.DayLine -> "Drink $glass"
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_small)
            .setColor(themeOf(today.look).accent.toArgb())
            .setContentTitle(title)
            .setContentText("You have had ${today.water.amount} of ${today.water.goal} L.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(0, "Drank it", broadcast(DRANK))
            .addAction(0, "In 15 min", broadcast(LATER))
            .build()
        notifications.notify(ID, notification)
    }

    private fun broadcast(action: String): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, ReminderReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val FIRE = "app.grindquest.FIRE"
        const val DRANK = "app.grindquest.DRANK"
        const val LATER = "app.grindquest.LATER"
        private const val CHANNEL = "water"
        private const val ID = 1
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminder = (context.grind as PhoneApplication).reminder
        when (intent.action) {
            Reminder.FIRE -> reminder.fire()
            Reminder.DRANK -> reminder.drank()
            Reminder.LATER -> reminder.later()
        }
    }
}

/** After a restart, an update or a clock change the alarm is gone or wrong. */
class ClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = (context.grind as PhoneApplication).reminder.update()
}
