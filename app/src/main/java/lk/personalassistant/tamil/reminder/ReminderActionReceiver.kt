package lk.personalassistant.tamil.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import lk.personalassistant.tamil.data.AppDatabase

class ReminderActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_DONE = "lk.personalassistant.tamil.ACTION_DONE"
        const val ACTION_SNOOZE = "lk.personalassistant.tamil.ACTION_SNOOZE"
        private const val SNOOZE_MS = 10 * 60 * 1000L
    }

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra("task_id", -1L)
        if (taskId <= 0) return

        NotificationManagerCompat.from(context).cancel(taskId.toInt())
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AppDatabase.get(context).taskDao()
                when (intent.action) {
                    ACTION_DONE -> {
                        dao.markCompleted(taskId, true)
                        ReminderScheduler.cancel(context, taskId)
                    }
                    ACTION_SNOOZE -> {
                        val task = dao.getById(taskId)
                        if (task != null) {
                            val newTime = System.currentTimeMillis() + SNOOZE_MS
                            dao.updateRemindAt(taskId, newTime)
                            ReminderScheduler.schedule(
                                context = context,
                                taskId = task.id,
                                title = task.title,
                                atMillis = newTime,
                                phoneCall = task.phoneCall,
                                repeatType = task.repeatType
                            )
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
