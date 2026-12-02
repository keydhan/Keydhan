package com.keydhan.callingagent.data

/**
 * Summary returned after parsing and validating a customer spreadsheet.
 *
 * Row numbers are 1-based spreadsheet row numbers, including the header row.
 */
data class ExcelImportResult(
    val totalRowsRead: Int,
    val importedCount: Int,
    val skippedCount: Int,
    val errors: List<ExcelImportError> = emptyList()
) {
    val hasErrors: Boolean
        get() = errors.isNotEmpty()

    val isSuccessful: Boolean
        get() = importedCount > 0 && errors.isEmpty()

    init {
        require(totalRowsRead >= 0) { "Total rows cannot be negative" }
        require(importedCount >= 0) { "Imported count cannot be negative" }
        require(skippedCount >= 0) { "Skipped count cannot be negative" }
        require(importedCount + skippedCount <= totalRowsRead) {
            "Imported and skipped counts cannot exceed rows read"
        }
    }
}

data class ExcelImportError(
    val rowNumber: Int,
    val columnName: String?,
    val message: String
) {
    init {
        require(rowNumber >= 1) { "Spreadsheet row number must be at least 1" }
        require(message.isNotBlank()) { "Error message cannot be blank" }
    }
}
