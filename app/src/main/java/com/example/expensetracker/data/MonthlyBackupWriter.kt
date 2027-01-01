package com.example.expensetracker.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.expensetracker.model.ExpenseUiState
import com.example.expensetracker.model.YearMonthKey
import com.example.expensetracker.model.buildCsvExport
import com.example.expensetracker.model.filterTransactionsForMonth

object MonthlyBackupWriter {

    data class WriteSummary(
        val monthsWritten: Int,
        val fileCount: Int,
        val folderLabel: String
    )

    data class FolderRestoreSummary(
        val fileCount: Int,
        val transactionCount: Int,
        val planCount: Int,
        val loanCount: Int
    )

    fun readAllBackupsFromFolder(
        context: Context,
        treeUri: Uri
    ): Result<BackupPayload> = runCatching {
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val existingByName = listExistingFiles(context, treeUri, treeDocId)
        val jsonEntries = existingByName.entries
            .filter { (name, _) -> name.endsWith(".json", ignoreCase = true) }
            .sortedBy { it.key }

        if (jsonEntries.isEmpty()) {
            error("No Daily Ledger .json backup files found in this folder.")
        }

        val payloads = jsonEntries.mapNotNull { (_, uri) ->
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readText()
                }?.let { raw ->
                    BackupManager.decodeFromJson(raw).getOrNull()
                }
            }.getOrNull()
        }

        if (payloads.isEmpty()) {
            error("No valid Daily Ledger backup files found in this folder.")
        }

        val newest = payloads.maxBy { it.exportedAtMillis }
        val mergedTransactions = payloads
            .flatMap { it.transactions }
            .distinctBy { tx -> "${tx.title}|${tx.amountMinor}|${tx.type.name}|${tx.category.name}|${tx.timestampMillis}" }
            .sortedByDescending { it.timestampMillis }

        val mergedPlans = payloads
            .flatMap { it.plannedItems }
            .distinctBy { p -> "${p.title.lowercase()}|${p.category.name}|${p.type.name}" }

        val mergedLoans = payloads
            .flatMap { it.loans }
            .distinctBy { l -> "${l.borrowerName.lowercase()}|${l.amountMinor}|${l.lentDateMillis}" }

        BackupPayload(
            version = newest.version,
            scope = BackupPayload.SCOPE_FULL,
            month = null,
            exportedAtMillis = newest.exportedAtMillis,
            currencyCode = newest.currencyCode,
            themeMode = newest.themeMode,
            monthlyBudgetMinor = newest.monthlyBudgetMinor,
            categoryBudgets = newest.categoryBudgets,
            transactions = mergedTransactions,
            plannedItems = mergedPlans,
            loans = mergedLoans
        )
    }

    fun writeAllMonths(
        context: Context,
        treeUri: Uri,
        state: ExpenseUiState
    ): Result<WriteSummary> = runCatching {
        val months = BackupManager.availableMonths(state.transactions)
            .ifEmpty { listOf(state.selectedMonth) }
        writeMonthsInternal(context, treeUri, state, months)
    }

    fun writeSingleMonth(
        context: Context,
        treeUri: Uri,
        state: ExpenseUiState,
        month: YearMonthKey
    ): Result<WriteSummary> = runCatching {
        writeMonthsInternal(context, treeUri, state, listOf(month))
    }

    private fun writeMonthsInternal(
        context: Context,
        treeUri: Uri,
        state: ExpenseUiState,
        months: List<YearMonthKey>
    ): WriteSummary {
        val resolver = context.contentResolver
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val existingByName = listExistingFiles(context, treeUri, treeDocId)

        var filesWritten = 0
        months.forEach { month ->
            val baseName = BackupManager.monthlyFileBaseName(month)

            // 1. Restorable JSON backup for this month (+ plans, budgets, and loans)
            val jsonName = "$baseName.json"
            val jsonContent = BackupManager.encodeMonthToJson(state, month)
            writeOrOverwriteFile(resolver, parentDocUri, existingByName, jsonName, "application/json", jsonContent)
            filesWritten++

            // 2. Human-readable CSV spreadsheet for this month (opens in Excel / Sheets from File Manager)
            val csvName = "$baseName.csv"
            val monthTxs = filterTransactionsForMonth(state.transactions, month)
            val csvContent = buildCsvExport(monthTxs, state.currency)
            writeOrOverwriteFile(resolver, parentDocUri, existingByName, csvName, "text/csv", csvContent)
            filesWritten++
        }

        val label = extractFolderLabel(treeDocId)
        return WriteSummary(monthsWritten = months.size, fileCount = filesWritten, folderLabel = label)
    }

    private fun listExistingFiles(
        context: Context,
        treeUri: Uri,
        treeDocId: String
    ): MutableMap<String, Uri> {
        val result = mutableMapOf<String, Uri>()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
        context.contentResolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
            ),
            null,
            null,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                val docId = cursor.getString(idIdx)
                val name = cursor.getString(nameIdx)
                if (!docId.isNullOrBlank() && !name.isNullOrBlank()) {
                    result[name] = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                }
            }
        }
        return result
    }

    private fun writeOrOverwriteFile(
        resolver: android.content.ContentResolver,
        parentDocUri: Uri,
        existingByName: MutableMap<String, Uri>,
        displayName: String,
        mimeType: String,
        content: String
    ) {
        val targetUri = existingByName[displayName]
            ?: DocumentsContract.createDocument(resolver, parentDocUri, mimeType, displayName)
            ?: error("Could not create $displayName in selected folder.")
        existingByName[displayName] = targetUri

        val stream = try {
            resolver.openOutputStream(targetUri, "wt")
        } catch (_: Throwable) {
            resolver.openOutputStream(targetUri, "w")
        } ?: error("Could not write to $displayName.")

        stream.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
            out.flush()
        }
    }

    fun extractFolderLabel(treeUri: Uri): String {
        return runCatching {
            extractFolderLabel(DocumentsContract.getTreeDocumentId(treeUri))
        }.getOrDefault("Selected folder")
    }

    private fun extractFolderLabel(treeDocId: String): String {
        return treeDocId.substringAfterLast(':', treeDocId)
            .substringAfterLast('/')
            .ifBlank { "Selected folder" }
    }
}
