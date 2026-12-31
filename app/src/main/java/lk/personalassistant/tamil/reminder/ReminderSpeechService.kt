package lk.personalassistant.tamil.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import lk.personalassistant.tamil.data.AssistantPreferences
import java.util.Locale

class ReminderSpeechService : Service(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var isReady = false
    private var pendingMessage: String? = null

    companion object {
        private const val CHANNEL_ID = "tts_playback"
        private const val FOREGROUND_ID = 9001
        const val EXTRA_MESSAGE = "message"
        const val EXTRA_FOREGROUND = "foreground"
    }

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this, this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.getBooleanExtra(EXTRA_FOREGROUND, false) == true) {
            promoteToForeground()
        }
        val msg = intent?.getStringExtra(EXTRA_MESSAGE) ?: "உங்களுக்கு ஒரு நினைவூட்டல் உள்ளது"
        pendingMessage = msg
        if (isReady) {
            speakMessage(msg)
        }
        return START_NOT_STICKY
    }

    private fun promoteToForeground() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "தமிழ் குரல் நினைவூட்டல்",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("எனது தமிழ் உதவியாளர்")
            .setContentText("குரல் நினைவூட்டல் ஒலிக்கிறது...")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        startForeground(FOREGROUND_ID, notification)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val prefs = AssistantPreferences(this)
            val locales = listOf(Locale("ta", "IN"), Locale("ta", "LK"), Locale("ta"))
            var supported = false
            for (loc in locales) {
                val res = tts?.setLanguage(loc)
                if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                    supported = true
                    break
                }
            }
            tts?.setSpeechRate(prefs.speechRate)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    stopSelf()
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    stopSelf()
                }
                override fun onError(utteranceId: String?, errorCode: Int) {
                    stopSelf()
                }
            })
            isReady = true
            val msg = pendingMessage
            if (supported && !msg.isNullOrBlank()) {
                speakMessage(msg)
            } else {
                stopSelf()
            }
        } else {
            stopSelf()
        }
    }

    private fun speakMessage(message: String) {
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "task-reminder-${System.currentTimeMillis()}")
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
