package com.ash.mindfulmetrics.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.ash.mindfulmetrics.data.model.RejectedSmsEntity

@Dao
interface RejectedSmsDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rejectedSms: RejectedSmsEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rejectedSms: List<RejectedSmsEntity>)

    @Query("SELECT * FROM rejected_sms ORDER BY receivedTimestamp DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 100): List<RejectedSmsEntity>

    @Query("SELECT * FROM rejected_sms WHERE rejectionReason = :reason ORDER BY receivedTimestamp DESC")
    suspend fun getByReason(reason: String): List<RejectedSmsEntity>

    @Query("SELECT COUNT(*) FROM rejected_sms WHERE rejectionReason = :reason")
    suspend fun countByReason(reason: String): Int

    @Query("SELECT COUNT(*) FROM rejected_sms")
    suspend fun getTotalCount(): Int

    @Query("DELETE FROM rejected_sms WHERE receivedTimestamp < :beforeTimestamp")
    suspend fun deleteOlderThan(beforeTimestamp: Long): Int

    @Query("DELETE FROM rejected_sms")
    suspend fun deleteAll(): Int
}
