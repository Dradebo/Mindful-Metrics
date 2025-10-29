package com.ash.mindfulmetrics.data.model

/**
 * Display model for showing transaction details in the UI.
 * Combines JournalEntry data with loaded account information.
 */
data class TransactionDisplay(
    val id: Int,
    val amount: Double,
    val description: String,
    val transactionDate: Long,
    val transactionType: TransactionType,  // INCOME, EXPENSE, or TRANSFER
    val debitAccountName: String,          // Account being debited
    val creditAccountName: String,         // Account being credited
    val sourceTransactionId: String        // Reference to original source
)
