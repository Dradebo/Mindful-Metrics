package com.ash.mindfulmetrics.utils

import android.content.Context
import com.ash.mindfulmetrics.data.RejectedSmsDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

/**
 * Utility for exporting rejected SMS messages to text file for debugging analysis.
 * Helps diagnose why SMS parsing is failing by showing actual message content.
 */
object SmsExporter {

    /**
     * Export all rejected SMS to a timestamped text file in app's external files directory.
     * File location: /storage/emulated/0/Android/data/com.ash.mindfulmetrics/files/
     *
     * @param context Application context
     * @param rejectedSmsDao DAO for accessing rejected SMS from database
     * @return The created export file
     */
    suspend fun exportRejectedSmsToFile(
        context: Context,
        rejectedSmsDao: RejectedSmsDao
    ): File = withContext(Dispatchers.IO) {

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val exportDir = context.getExternalFilesDir(null)
        val exportFile = File(exportDir, "rejected_sms_$timestamp.txt")

        // Get all rejected SMS grouped by reason
        val allRejected = rejectedSmsDao.getRecent(10000) // Get all
        val groupedByReason = allRejected.groupBy { it.rejectionReason }

        exportFile.bufferedWriter().use { writer ->
            writer.write("===== REJECTED SMS EXPORT =====\n")
            writer.write("Generated: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}\n")
            writer.write("Total rejected: ${allRejected.size}\n\n")

            // Summary statistics
            writer.write("REJECTION SUMMARY:\n")
            groupedByReason.forEach { (reason, messages) ->
                writer.write("  $reason: ${messages.size}\n")
            }
            writer.write("\n")
            writer.write("=".repeat(80) + "\n\n")

            // Detailed breakdown by rejection reason
            groupedByReason.forEach { (reason, messages) ->
                writer.write("\n")
                writer.write("=".repeat(80) + "\n")
                writer.write("REJECTION REASON: $reason (${messages.size} messages)\n")
                writer.write("=".repeat(80) + "\n\n")

                // Show first 20 samples of each rejection type
                messages.take(20).forEachIndexed { index, sms ->
                    writer.write("--- Sample ${index + 1} ---\n")
                    writer.write("Sender: ${sms.sender}\n")
                    writer.write("Received: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                        .format(Date(sms.receivedTimestamp))}\n")
                    writer.write("Body:\n${sms.smsBody}\n\n")
                }

                if (messages.size > 20) {
                    writer.write("... and ${messages.size - 20} more messages with this reason\n\n")
                }
            }
        }

        exportFile
    }
}
