package lk.personalassistant.tamil.data

import org.json.JSONArray
import org.json.JSONObject

object TaskBackupManager {
    fun exportToJson(tasks: List<Task>): String {
        val array = JSONArray()
        for (t in tasks) {
            val obj = JSONObject().apply {
                put("title", t.title)
                put("note", t.note)
                put("remindAt", t.remindAt)
                put("category", t.category)
                put("repeatType", t.repeatType)
                put("phoneCall", t.phoneCall)
                put("completed", t.completed)
                put("createdAt", t.createdAt)
            }
            array.put(obj)
        }
        return JSONObject().apply {
            put("version", 1)
            put("exportedAt", System.currentTimeMillis())
            put("tasks", array)
        }.toString(2)
    }

    fun importFromJson(json: String): List<Task> {
        val root = JSONObject(json)
        val array = root.getJSONArray("tasks")
        val list = mutableListOf<Task>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            list.add(
                Task(
                    title = obj.getString("title"),
                    note = obj.optString("note", ""),
                    remindAt = obj.getLong("remindAt"),
                    category = obj.optString("category", "பொது"),
                    repeatType = obj.optString("repeatType", RepeatType.NONE.name),
                    phoneCall = obj.optBoolean("phoneCall", false),
                    completed = obj.optBoolean("completed", false),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }
        return list
    }
}
