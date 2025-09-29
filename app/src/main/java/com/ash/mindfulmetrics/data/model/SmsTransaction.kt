package com.ash.mindfulmetrics.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(
    tableName = "sms_transactions",
    indices = [androidx.room.Index(value = ["timestamp", "sender", "amount"], unique = true)]
)
data class SmsTransaction(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val sender: String,
    val amount: Double,
    val type: String, // e.g., "spent", "received"
    val timestamp: Long
)