package com.ash.mindfulmetrics.data

import androidx.room.*
import com.ash.mindfulmetrics.data.model.UserGoal
import com.ash.mindfulmetrics.data.model.GoalType
import kotlinx.coroutines.flow.Flow

@Dao
interface UserGoalDao {
    @Query("SELECT * FROM user_goals WHERE isActive = 1 ORDER BY createdAt DESC")
    fun getActiveGoals(): Flow<List<UserGoal>>

    @Query("SELECT * FROM user_goals WHERE goalType = :goalType AND isActive = 1 LIMIT 1")
    suspend fun getActiveGoalByType(goalType: GoalType): UserGoal?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoal(goal: UserGoal)

    @Update
    suspend fun updateGoal(goal: UserGoal)

    @Delete
    suspend fun deleteGoal(goal: UserGoal)

    @Query("UPDATE user_goals SET isActive = 0, updatedAt = :timestamp WHERE goalType = :goalType")
    suspend fun deactivateGoalsByType(goalType: GoalType, timestamp: Long = System.currentTimeMillis())
}