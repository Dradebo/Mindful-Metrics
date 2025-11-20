package com.ash.mindfulmetrics.data

import androidx.room.*
import com.ash.mindfulmetrics.data.model.JournalEntry
import com.ash.mindfulmetrics.data.model.Account
import com.ash.mindfulmetrics.data.model.AccountType

@Dao
interface JournalEntryDao {
    @Query("SELECT * FROM journal_entries ORDER BY transactionDate DESC")
    suspend fun getAllJournalEntries(): List<JournalEntry>

    @Query("SELECT * FROM journal_entries WHERE transactionDate >= :startDate AND transactionDate <= :endDate ORDER BY transactionDate DESC")
    suspend fun getJournalEntriesForPeriod(startDate: Long, endDate: Long): List<JournalEntry>

    @Query("SELECT * FROM journal_entries WHERE debitAccountId = :accountId OR creditAccountId = :accountId ORDER BY transactionDate DESC")
    suspend fun getJournalEntriesForAccount(accountId: Int): List<JournalEntry>

    @Query("SELECT * FROM journal_entries WHERE sourceTransactionId = :sourceId LIMIT 1")
    suspend fun getJournalEntryBySourceId(sourceId: String): JournalEntry?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertJournalEntry(entry: JournalEntry): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertJournalEntries(entries: List<JournalEntry>)

    @Update
    suspend fun updateJournalEntry(entry: JournalEntry)

    @Query("DELETE FROM journal_entries WHERE id = :id")
    suspend fun deleteJournalEntry(id: Int)

    // Balance calculations
    // Note: This returns the SIGNED balance based on account type
    // For ASSET/EXPENSE: balance = debits - credits (positive = debit balance)
    // For LIABILITY/INCOME/EQUITY: balance = credits - debits (positive = credit balance)
    // Caller must join with accounts table to interpret correctly
    @Query("""
        SELECT
            COALESCE(SUM(CASE WHEN debitAccountId = :accountId THEN amount ELSE 0 END), 0) -
            COALESCE(SUM(CASE WHEN creditAccountId = :accountId THEN amount ELSE 0 END), 0) as balance
        FROM journal_entries
        WHERE (debitAccountId = :accountId OR creditAccountId = :accountId)
        AND transactionDate <= :asOfDate
    """)
    suspend fun getAccountBalance(accountId: Int, asOfDate: Long = System.currentTimeMillis()): Double

    // Balance sheet data
    @Query("""
        SELECT a.*,
            CASE a.accountType
                WHEN 'ASSET' THEN
                    COALESCE(SUM(CASE WHEN je.debitAccountId = a.id THEN je.amount ELSE 0 END), 0) -
                    COALESCE(SUM(CASE WHEN je.creditAccountId = a.id THEN je.amount ELSE 0 END), 0)
                WHEN 'EXPENSE' THEN
                    COALESCE(SUM(CASE WHEN je.debitAccountId = a.id THEN je.amount ELSE 0 END), 0) -
                    COALESCE(SUM(CASE WHEN je.creditAccountId = a.id THEN je.amount ELSE 0 END), 0)
                WHEN 'LIABILITY' THEN
                    COALESCE(SUM(CASE WHEN je.creditAccountId = a.id THEN je.amount ELSE 0 END), 0) -
                    COALESCE(SUM(CASE WHEN je.debitAccountId = a.id THEN je.amount ELSE 0 END), 0)
                WHEN 'INCOME' THEN
                    COALESCE(SUM(CASE WHEN je.creditAccountId = a.id THEN je.amount ELSE 0 END), 0) -
                    COALESCE(SUM(CASE WHEN je.debitAccountId = a.id THEN je.amount ELSE 0 END), 0)
                WHEN 'EQUITY' THEN
                    COALESCE(SUM(CASE WHEN je.creditAccountId = a.id THEN je.amount ELSE 0 END), 0) -
                    COALESCE(SUM(CASE WHEN je.debitAccountId = a.id THEN je.amount ELSE 0 END), 0)
                ELSE 0
            END as balance
        FROM accounts a
        LEFT JOIN journal_entries je ON (je.debitAccountId = a.id OR je.creditAccountId = a.id)
        WHERE a.accountType = :accountType AND a.isActive = 1
        AND (je.transactionDate <= :asOfDate OR je.transactionDate IS NULL)
        GROUP BY a.id
        ORDER BY a.name
    """)
    suspend fun getAccountBalancesByType(accountType: AccountType, asOfDate: Long = System.currentTimeMillis()): List<AccountBalance>

    @Query("""
        SELECT
            COALESCE(SUM(CASE WHEN je.creditAccountId = a.id THEN je.amount ELSE 0 END), 0) -
            COALESCE(SUM(CASE WHEN je.debitAccountId = a.id THEN je.amount ELSE 0 END), 0) as totalIncome
        FROM accounts a
        LEFT JOIN journal_entries je ON (je.debitAccountId = a.id OR je.creditAccountId = a.id)
            AND je.transactionDate >= :startDate AND je.transactionDate <= :endDate
        WHERE a.accountType = 'INCOME' AND a.isActive = 1
    """)
    suspend fun getTotalIncomeForPeriod(startDate: Long, endDate: Long): Double

    @Query("""
        SELECT
            COALESCE(SUM(CASE WHEN je.debitAccountId = a.id THEN je.amount ELSE 0 END), 0) -
            COALESCE(SUM(CASE WHEN je.creditAccountId = a.id THEN je.amount ELSE 0 END), 0) as totalExpenses
        FROM accounts a
        LEFT JOIN journal_entries je ON (je.debitAccountId = a.id OR je.creditAccountId = a.id)
            AND je.transactionDate >= :startDate AND je.transactionDate <= :endDate
        WHERE a.accountType = 'EXPENSE' AND a.isActive = 1
    """)
    suspend fun getTotalExpensesForPeriod(startDate: Long, endDate: Long): Double
}

data class AccountBalance(
    val id: Int,
    val name: String,
    val accountType: AccountType,
    val description: String?,
    val isActive: Boolean,
    val parentAccountId: Int?,
    val createdAt: Long,
    val balance: Double
)