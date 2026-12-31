package lk.personalassistant.tamil.assistant

import lk.personalassistant.tamil.data.RepeatType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class TamilTaskParserTest {

    private fun fixedNow(): Long {
        return Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 30, 8, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun parsesTomorrowMorningMedicalTaskWithCall() {
        val parsed = TamilTaskParser.parse(
            "நாளை காலை 9 மணிக்கு மருத்துவரைப் பார்க்க அழைப்பு நினைவூட்டல்",
            fixedNow()
        )
        val cal = Calendar.getInstance().apply { timeInMillis = parsed.remindAt }
        assertEquals(2026, cal.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, cal.get(Calendar.MONTH))
        assertEquals(31, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, cal.get(Calendar.MINUTE))
        assertEquals("மருத்துவம்", parsed.category)
        assertTrue(parsed.phoneCall)
        assertEquals(RepeatType.NONE, parsed.repeatType)
        assertTrue(parsed.title.contains("மருத்துவரைப் பார்க்க"))
    }

    @Test
    fun parsesEveningTimeAndShoppingCategory() {
        val parsed = TamilTaskParser.parse(
            "இன்று மாலை 5:30 பால் வாங்க வேண்டும்",
            fixedNow()
        )
        val cal = Calendar.getInstance().apply { timeInMillis = parsed.remindAt }
        assertEquals(30, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(17, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, cal.get(Calendar.MINUTE))
        assertEquals("ஷாப்பிங்", parsed.category)
        assertFalse(parsed.phoneCall)
    }

    @Test
    fun parsesDailyRepeatAndWorkCategory() {
        val parsed = TamilTaskParser.parse(
            "தினமும் காலை 10 மணிக்கு அலுவலகம் மீட்டிங்",
            fixedNow()
        )
        assertEquals(RepeatType.DAILY, parsed.repeatType)
        assertEquals("வேலை", parsed.category)
    }
}
