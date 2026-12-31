package lk.personalassistant.tamil.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import lk.personalassistant.tamil.data.AppDatabase

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AppDatabase.get(context).taskDao()
                val futureTasks = dao.getPendingFutureTasks(System.currentTimeMillis())
                for (task in futureTasks) {
                    ReminderScheduler.schedule(
                        context = context,
                        taskId = task.id,
                        title = task.title,
                        atMillis = task.remindAt,
                        phoneCall = task.phoneCall,
                        repeatType = task.repeatType
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
