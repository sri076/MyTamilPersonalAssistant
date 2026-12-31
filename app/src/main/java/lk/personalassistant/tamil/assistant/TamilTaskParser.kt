package lk.personalassistant.tamil.assistant

import lk.personalassistant.tamil.data.RepeatType
import java.util.Calendar
import java.util.regex.Pattern

data class ParsedTamilTask(
    val title: String,
    val remindAt: Long,
    val phoneCall: Boolean,
    val category: String,
    val repeatType: RepeatType
)

object TamilTaskParser {

    fun parse(input: String, nowMillis: Long = System.currentTimeMillis()): ParsedTamilTask {
        val raw = input.trim()
        val lower = raw.lowercase()

        val phoneCall = listOf("அழைப்பு", "கால்", "போன்", "call", "phone").any { lower.contains(it) }

        val repeatType = when {
            listOf("தினமும்", "நாள்தோறும்", "நாள் தோறும்", "daily", "every day").any { lower.contains(it) } -> RepeatType.DAILY
            listOf("வாரந்தோறும்", "வாரம் தோறும்", "weekly", "every week").any { lower.contains(it) } -> RepeatType.WEEKLY
            else -> RepeatType.NONE
        }

        val category = when {
            listOf("மருத்துவ", "டாக்டர்", "மருந்து", "மாத்திரை", "ஆஸ்பத்திரி", "doctor", "medicine")
                .any { lower.contains(it) } -> "மருத்துவம்"
            listOf("வாங்க", "கடை", "பால்", "மளிகை", "சந்தை", "பொருள்", "buy", "shop")
                .any { lower.contains(it) } -> "ஷாப்பிங்"
            listOf("அம்மா", "அப்பா", "குடும்பம்", "வீடு", "மனைவி", "மகன்", "மகள்", "family", "home")
                .any { lower.contains(it) } -> "குடும்பம்"
            listOf("மீட்டிங்", "அலுவலகம்", "ஆபீஸ்", "வேலை", "கூட்டம்", "மின்னஞ்சல்", "meeting", "office", "work")
                .any { lower.contains(it) } -> "வேலை"
            else -> "பொது"
        }

        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        var dayOffset = 0
        var explicitDate = false

        when {
            lower.contains("நாளை மறுநாள்") || lower.contains("நாளைமறுநாள்") -> {
                dayOffset = 2
                explicitDate = true
            }
            lower.contains("நாளை") -> {
                dayOffset = 1
                explicitDate = true
            }
            lower.contains("இன்று") || lower.contains("இன்னைக்கு") -> {
                dayOffset = 0
                explicitDate = true
            }
            else -> {
                val weekdays = listOf(
                    "ஞாயிறு" to Calendar.SUNDAY,
                    "திங்கள்" to Calendar.MONDAY,
                    "செவ்வாய்" to Calendar.TUESDAY,
                    "புதன்" to Calendar.WEDNESDAY,
                    "வியாழன்" to Calendar.THURSDAY,
                    "வெள்ளி" to Calendar.FRIDAY,
                    "சனி" to Calendar.SATURDAY
                )
                for ((name, targetDay) in weekdays) {
                    if (lower.contains(name)) {
                        val currentDay = cal.get(Calendar.DAY_OF_WEEK)
                        var diff = targetDay - currentDay
                        if (diff <= 0) diff += 7
                        dayOffset = diff
                        explicitDate = true
                        break
                    }
                }
            }
        }

        if (dayOffset > 0) {
            cal.add(Calendar.DAY_OF_YEAR, dayOffset)
        }

        // Parse time
        val isMorning = lower.contains("காலை") || lower.contains("அதிகாலை") || lower.contains("am")
        val isAfternoon = lower.contains("மதியம்") || lower.contains("பிற்பகல்")
        val isEvening = lower.contains("மாலை") || lower.contains("சாயங்காலம்")
        val isNight = lower.contains("இரவு") || lower.contains("ராத்திரி") || lower.contains("pm")

        var parsedHour: Int? = null
        var parsedMinute = 0

        // Pattern 1: HH:MM or HH.MM
        val colonMatcher = Pattern.compile("(\\d{1,2})[:.](\\d{2})").matcher(lower)
        if (colonMatcher.find()) {
            parsedHour = colonMatcher.group(1)?.toIntOrNull()
            parsedMinute = colonMatcher.group(2)?.toIntOrNull() ?: 0
        } else {
            // Pattern 2: "<hour> மணி <min> நிமிடம்" or "<hour> மணி" or "<hour> அரை"
            val tamilTimeMatcher = Pattern.compile("(\\d{1,2})\\s*(?:அரை)?\\s*மணி(?:க்கு)?(?:\\s*(\\d{1,2})\\s*நிமிட)?").matcher(lower)
            if (tamilTimeMatcher.find()) {
                parsedHour = tamilTimeMatcher.group(1)?.toIntOrNull()
                parsedMinute = if (tamilTimeMatcher.group(0)?.contains("அரை") == true) {
                    30
                } else {
                    tamilTimeMatcher.group(2)?.toIntOrNull() ?: 0
                }
            }
        }

        if (parsedHour != null) {
            var h = parsedHour.coerceIn(0, 23)
            if (h in 1..12) {
                when {
                    isEvening || isNight -> if (h < 12) h += 12
                    isAfternoon -> if (h in 1..5) h += 12
                    isMorning -> if (h == 12) h = 0
                }
            }
            cal.set(Calendar.HOUR_OF_DAY, h)
            cal.set(Calendar.MINUTE, parsedMinute.coerceIn(0, 59))
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)

            if (!explicitDate && cal.timeInMillis <= nowMillis) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
        } else {
            if (explicitDate && dayOffset > 0) {
                cal.set(Calendar.HOUR_OF_DAY, 9)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
            } else {
                cal.timeInMillis = nowMillis + 60 * 60 * 1000L
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
            }
        }

        // Clean title by removing time/date filler phrases while preserving natural Tamil meaning
        var cleaned = raw
            .replace(Regex("\\b(\\d{1,2})[:.](\\d{2})\\b"), "")
            .replace(Regex("(\\d{1,2})\\s*(?:அரை)?\\s*மணி(?:க்கு)?(?:\\s*(\\d{1,2})\\s*நிமிட(?:ம்|த்தில்|த்திற்கு)?)?"), "")
            .replace(Regex("(நாளை மறுநாள்|நாளைமறுநாள்|நாளைக்கு|நாளை|இன்னைக்கு|இன்று)"), "")
            .replace(Regex("(அதிகாலை|காலை|மதியம்|பிற்பகல்|மாலை|சாயங்காலம்|இரவு|ராத்திரி)"), "")
            .replace(Regex("(தினமும்|நாள்தோறும்|நாள் தோறும்|வாரந்தோறும்|வாரம் தோறும்)"), "")
            .replace(Regex("(தொலைபேசி அழைப்பு நினைவூட்டல்|அழைப்பு நினைவூட்டல்|நினைவூட்டல்|நினைவுபடுத்து)"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim(',', '-', ':')
            .trim()

        if (cleaned.isBlank()) {
            cleaned = raw
        }

        return ParsedTamilTask(
            title = cleaned,
            remindAt = cal.timeInMillis,
            phoneCall = phoneCall,
            category = category,
            repeatType = repeatType
        )
    }
}
