package lk.personalassistant.tamil.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY completed ASC, remindAt ASC")
    fun observeAll(): Flow<List<Task>>

    @Query("SELECT * FROM tasks ORDER BY remindAt ASC")
    suspend fun getAllOnce(): List<Task>

    @Query("SELECT * FROM tasks WHERE completed = 0 AND remindAt > :now ORDER BY remindAt ASC")
    suspend fun getPendingFutureTasks(now: Long): List<Task>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): Task?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: Task): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tasks: List<Task>)

    @Update
    suspend fun update(task: Task)

    @Delete
    suspend fun delete(task: Task)

    @Query("UPDATE tasks SET completed = :completed WHERE id = :id")
    suspend fun markCompleted(id: Long, completed: Boolean)

    @Query("UPDATE tasks SET remindAt = :newTime WHERE id = :id")
    suspend fun updateRemindAt(id: Long, newTime: Long)
}
