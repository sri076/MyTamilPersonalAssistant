package lk.personalassistant.tamil.reminder

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import lk.personalassistant.tamil.data.AssistantPreferences
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Integration boundary for a cloud calling provider (for example, a provider
 * that supports Sri Lanka +94 destinations). Never silently places calls.
 *
 * Before enabling: configure provider credentials on a secure backend,
 * verify the user's phone number and consent, add spending limits, and test
 * with an allow-listed number. Do not embed API secrets in the Android app.
 */
object CallReminderGateway {
    fun requestCall(context: Context, taskTitle: String) {
        val prefs = AssistantPreferences(context)
        val webhookUrl = prefs.callWebhookUrl
        val phoneNumber = prefs.phoneNumber

        if (webhookUrl.isBlank() || phoneNumber.isBlank()) {
            Log.i("CallReminder", "Call requested for: $taskTitle. Webhook or phone number is not configured.")
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val conn = (URL(webhookUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 8000
                    readTimeout = 8000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }
                val payload = JSONObject().apply {
                    put("phoneNumber", phoneNumber)
                    put("message", "நினைவூட்டல்: $taskTitle")
                    put("language", "ta-IN")
                }.toString()
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                Log.i("CallReminder", "Cloud call webhook response: $code")
                conn.disconnect()
            } catch (e: Exception) {
                Log.e("CallReminder", "Failed to trigger cloud call webhook", e)
            }
        }
    }
}
