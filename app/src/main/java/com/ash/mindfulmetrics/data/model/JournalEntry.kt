package com.ash.mindfulmetrics.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.ForeignKey

@Entity(
    tableName = "journal_entries",
    foreignKeys = [
        ForeignKey(
            entity = Account::class,
            parentColumns = arrayOf("id"),
            childColumns = arrayOf("debitAccountId"),
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = Account::class,
            parentColumns = arrayOf("id"),
            childColumns = arrayOf("creditAccountId"),
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        androidx.room.Index(value = ["transactionDate"]),
        androidx.room.Index(value = ["debitAccountId"]),
        androidx.room.Index(value = ["creditAccountId"]),
        androidx.room.Index(value = ["sourceTransactionId"], unique = true)
    ]
)
data class JournalEntry(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val debitAccountId: Int,             // Account being debited
    val creditAccountId: Int,            // Account being credited
    val amount: Double,                  // Transaction amount (always positive)
    val description: String,             // Transaction description
    val transactionDate: Long,           // When the transaction occurred
    val sourceTransactionId: String,     // Reference to original SMS/transaction (for deduplication)
    val createdAt: Long = System.currentTimeMillis()
)