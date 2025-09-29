package com.ash.mindfulmetrics.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sms_patterns")
data class SmsPattern(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,  // User-friendly name like "MPESA", "Bank Alert"
    val pattern: String,  // The regex pattern
    val isEnabled: Boolean = true,
    val description: String = ""  // Optional description
)