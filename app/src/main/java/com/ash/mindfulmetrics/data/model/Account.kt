package com.ash.mindfulmetrics.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class AccountType {
    ASSET,      // Bank accounts, cash, receivables
    LIABILITY,  // Credit cards, loans, payables
    EQUITY,     // Owner's equity, retained earnings
    INCOME,     // Revenue, salary, interest received
    EXPENSE     // Costs, purchases, fees
}

@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,                    // e.g., "Mobile Money", "Bank Account", "Food Expenses"
    val accountType: AccountType,        // ASSET, LIABILITY, EQUITY, INCOME, EXPENSE
    val description: String? = null,     // Optional description
    val isActive: Boolean = true,        // Whether this account is currently in use
    val parentAccountId: Int? = null,    // For sub-accounts (e.g., "Food" under "Expenses")
    val createdAt: Long = System.currentTimeMillis()
)