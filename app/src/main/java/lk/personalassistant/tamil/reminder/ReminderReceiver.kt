package lk.personalassistant.tamil.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import lk.personalassistant.tamil.MainActivity
import lk.personalassistant.tamil.data.AppDatabase
import lk.personalassistant.tamil.data.AssistantPreferences
import lk.personalassistant.tamil.data.RepeatType
import java.util.Calendar

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra("task_id", 0L)
        val title = intent.getStringExtra("title") ?: "உங்கள் வேலை"
        val repeatType = intent.getStringExtra("repeat_type") ?: RepeatType.NONE.name
        val phoneCall = intent.getBooleanExtra("phone_call", false)

        val channelId = "task_reminders"
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(channelId, "வேலை நினைவூட்டல்கள்", NotificationManager.IMPORTANCE_HIGH)
            )
        }

        val openIntent = PendingIntent.getActivity(
            context,
            taskId.toInt(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val doneIntent = PendingIntent.getBroadcast(
            context,
            (taskId * 10 + 1).toInt(),
            Intent(context, ReminderActionReceiver::class.java).apply {
                action = ReminderActionReceiver.ACTION_DONE
                putExtra("task_id", taskId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = PendingIntent.getBroadcast(
            context,
            (taskId * 10 + 2).toInt(),
            Intent(context, ReminderActionReceiver::class.java).apply {
                action = ReminderActionReceiver.ACTION_SNOOZE
                putExtra("task_id", taskId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("நினைவூட்டல்")
            .setContentText(title)
            .setStyle(NotificationCompat.BigTextStyle().bigText("நினைவூட்டல்: $title"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.checkbox_on_background, "முடிந்தது", doneIntent)
            .addAction(android.R.drawable.ic_menu_recent_history, "10 நிமி. தள்ளிவை", snoozeIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(taskId.toInt(), notification)
        } catch (_: SecurityException) { }

        val prefs = AssistantPreferences(context)
        if (prefs.speakOnReminder) {
            val speechIntent = Intent(context, ReminderSpeechService::class.java).apply {
                putExtra(ReminderSpeechService.EXTRA_MESSAGE, "நினைவூட்டல்: $title")
                putExtra(ReminderSpeechService.EXTRA_FOREGROUND, true)
            }
            try {
                ContextCompat.startForegroundService(context, speechIntent)
            } catch (_: Exception) { }
        }

        if (phoneCall) {
            CallReminderGateway.requestCall(context, title)
        }

        if (taskId > 0 && repeatType != RepeatType.NONE.name) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val dao = AppDatabase.get(context).taskDao()
                    val task = dao.getById(taskId)
                    if (task != null && !task.completed) {
                        val cal = Calendar.getInstance().apply { timeInMillis = task.remindAt }
                        when (repeatType) {
                            RepeatType.DAILY.name -> cal.add(Calendar.DAY_OF_YEAR, 1)
                            RepeatType.WEEKLY.name -> cal.add(Calendar.DAY_OF_YEAR, 7)
                        }
                        val nextTime = cal.timeInMillis
                        dao.updateRemindAt(taskId, nextTime)
                        ReminderScheduler.schedule(context, taskId, task.title, nextTime, task.phoneCall, repeatType)
                    }
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
