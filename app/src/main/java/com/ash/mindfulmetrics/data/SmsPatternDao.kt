package com.ash.mindfulmetrics.data

import androidx.room.*
import com.ash.mindfulmetrics.data.model.SmsPattern
import kotlinx.coroutines.flow.Flow

@Dao
interface SmsPatternDao {
    @Query("SELECT * FROM sms_patterns ORDER BY name ASC")
    fun getAllPatterns(): Flow<List<SmsPattern>>

    @Query("SELECT * FROM sms_patterns WHERE isEnabled = 1 ORDER BY name ASC")
    suspend fun getEnabledPatterns(): List<SmsPattern>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPattern(pattern: SmsPattern)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPatterns(patterns: List<SmsPattern>)

    @Update
    suspend fun updatePattern(pattern: SmsPattern)

    @Delete
    suspend fun deletePattern(pattern: SmsPattern)

    @Query("DELETE FROM sms_patterns")
    suspend fun deleteAllPatterns()
}