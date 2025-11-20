package com.ash.mindfulmetrics.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Database entity for storing rejected SMS messages for debugging and analysis.
 * Tracks SMS messages that were filtered out (promotional) or failed to parse.
 *
 * Unique constraint prevents duplicate rejections from being stored when SMS is rescanned.
 */
@Entity(
    tableName = "rejected_sms",
    indices = [Index(
        value = ["sender", "receivedTimestamp"],
        unique = true
    )]
)
data class RejectedSmsEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val sender: String,                  // SMS sender address
    val smsBody: String,                 // Full SMS message text
    val rejectionReason: String,         // Why it was rejected (PROMOTIONAL, PARSE_FAILED, etc.)
    val receivedTimestamp: Long,         // When SMS was received (from SMS metadata)
    val rejectedAt: Long = System.currentTimeMillis() // When we processed and rejected it
)
