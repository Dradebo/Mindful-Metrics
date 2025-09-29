package com.ash.mindfulmetrics.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_goals")
data class UserGoal(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val goalType: GoalType,
    val targetValue: Double,
    val timeFrame: TimeFrame,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

enum class GoalType {
    DAILY_SPENDING,
    WEEKLY_SPENDING,
    MONTHLY_SPENDING,
    DAILY_APP_TIME,
    WEEKLY_APP_TIME,
    DAILY_PHOTOS
}

enum class TimeFrame {
    DAILY,
    WEEKLY,
    MONTHLY
}