package lk.personalassistant.tamil.data

import android.content.Context

class AssistantPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("tamil_assistant_prefs", Context.MODE_PRIVATE)

    var userName: String
        get() = prefs.getString("user_name", "") ?: ""
        set(value) = prefs.edit().putString("user_name", value.trim()).apply()

    var speechRate: Float
        get() = prefs.getFloat("speech_rate", 0.92f)
        set(value) = prefs.edit().putFloat("speech_rate", value.coerceIn(0.6f, 1.4f)).apply()

    var speakOnReminder: Boolean
        get() = prefs.getBoolean("speak_on_reminder", true)
        set(value) = prefs.edit().putBoolean("speak_on_reminder", value).apply()

    var phoneNumber: String
        get() = prefs.getString("phone_number", "") ?: ""
        set(value) = prefs.edit().putString("phone_number", value.trim()).apply()

    var callWebhookUrl: String
        get() = prefs.getString("call_webhook_url", "") ?: ""
        set(value) = prefs.edit().putString("call_webhook_url", value.trim()).apply()
}
