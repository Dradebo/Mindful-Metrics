package com.ash.mindfulmetrics.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.ash.mindfulmetrics.data.model.SmsTransaction

@Dao
interface SmsTransactionDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSmsTransaction(smsTransaction: SmsTransaction)

    @Query("SELECT SUM(amount) FROM sms_transactions WHERE type = 'spent' AND DATE(timestamp / 1000, 'unixepoch') = DATE('now', 'localtime')")
    suspend fun getTotalSpentToday(): Double?

    @Query("SELECT SUM(amount) FROM sms_transactions WHERE type = 'spent' AND DATE(timestamp / 1000, 'unixepoch') >= DATE('now', 'weekday 0', '-7 days')")
    suspend fun getTotalSpentThisWeek(): Double?

}