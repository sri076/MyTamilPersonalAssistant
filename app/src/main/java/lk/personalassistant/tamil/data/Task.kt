package lk.personalassistant.tamil.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class RepeatType(val labelTamil: String) {
    NONE("ஒருமுறை"),
    DAILY("தினமும்"),
    WEEKLY("வாரந்தோறும்")
}

object TaskCategories {
    val ALL = listOf("பொது", "வேலை", "மருத்துவம்", "குடும்பம்", "ஷாப்பிங்")
}

@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val note: String = "",
    val remindAt: Long,
    val category: String = "பொது",
    val repeatType: String = RepeatType.NONE.name,
    val phoneCall: Boolean = false,
    val completed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
