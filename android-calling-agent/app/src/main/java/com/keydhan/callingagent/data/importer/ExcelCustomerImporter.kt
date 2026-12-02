package com.keydhan.callingagent.data.importer

import com.keydhan.callingagent.data.CallStatus
import com.keydhan.callingagent.data.Customer
import com.keydhan.callingagent.data.CustomerRepository
import com.keydhan.callingagent.data.ExcelImportError
import com.keydhan.callingagent.data.ExcelImportResult
import com.keydhan.callingagent.data.ProductType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.WorkbookFactory
import java.io.InputStream
import java.util.UUID

/**
 * Imports customer rows from an Excel workbook into the local CRM repository.
 *
 * Expected header names are flexible. Supported columns include:
 * Name, Mobile Number, Alternate Mobile, Product Type, Loan Amount, City,
 * Notes and Call Status. The first worksheet is used.
 *
 * Apache POI must be added to the app dependencies before this class can build.
 */
class ExcelCustomerImporter(
    private val customerRepository: CustomerRepository
) {
    suspend fun import(inputStream: InputStream): ExcelImportResult =
        withContext(Dispatchers.IO) {
            val errors = mutableListOf<ExcelImportError>()
            var rowsRead = 0
            var imported = 0
            var skipped = 0

            WorkbookFactory.create(inputStream).use { workbook ->
                val sheet = workbook.getSheetAt(0)
                if (sheet.physicalNumberOfRows == 0) {
                    return@withContext ExcelImportResult(0, 0, 0)
                }

                val formatter = DataFormatter()
                val headerRow = sheet.getRow(sheet.firstRowNum)
                    ?: return@withContext ExcelImportResult(0, 0, 0)

                val headers = (headerRow.firstCellNum until headerRow.lastCellNum)
                    .associateBy(
                        keySelector = { column ->
                            normalizeHeader(formatter.formatCellValue(headerRow.getCell(column)))
                        },
                        valueTransform = { it }
                    )

                val nameColumn = findColumn(headers, "name", "customer name")
                val mobileColumn = findColumn(
                    headers, "mobile", "mobile number", "phone", "phone number"
                )

                if (nameColumn == null || mobileColumn == null) {
                    return@withContext ExcelImportResult(
                        totalRowsRead = 0,
                        importedCount = 0,
                        skippedCount = 0,
                        errors = listOf(
                            ExcelImportError(
                                rowNumber = headerRow.rowNum + 1,
                                columnName = null,
                                message = "Required columns not found. Excel must contain Name and Mobile Number."
                            )
                        )
                    )
                }

                for (rowIndex in (headerRow.rowNum + 1)..sheet.lastRowNum) {
                    val row = sheet.getRow(rowIndex) ?: continue
                    rowsRead++

                    fun value(vararg names: String): String? {
                        val column = findColumn(headers, *names) ?: return null
                        return row.getCell(column)?.let(formatter::formatCellValue)
                            ?.trim()
                            ?.takeIf(String::isNotEmpty)
                    }

                    val name = value("name", "customer name")
                    val mobile = value("mobile", "mobile number", "phone", "phone number")
                        ?.filter { it.isDigit() || it == '+' }

                    if (name.isNullOrBlank() || mobile.isNullOrBlank()) {
                        skipped++
                        errors += ExcelImportError(
                            rowNumber = rowIndex + 1,
                            columnName = if (name.isNullOrBlank()) "Name" else "Mobile Number",
                            message = "Name and mobile number are required."
                        )
                        continue
                    }

                    if (mobile.count(Char::isDigit) !in 10..15) {
                        skipped++
                        errors += ExcelImportError(
                            rowNumber = rowIndex + 1,
                            columnName = "Mobile Number",
                            message = "Mobile number must contain 10 to 15 digits."
                        )
                        continue
                    }

                    val amount = value("loan amount", "requested loan amount", "amount")
                        ?.replace(",", "")
                        ?.toLongOrNull()

                    val customer = Customer(
                        id = UUID.randomUUID().toString(),
                        name = name,
                        mobileNumber = mobile,
                        alternateMobileNumber = value(
                            "alternate mobile", "alternate mobile number"
                        ),
                        productType = parseProductType(value("product type", "loan type")),
                        requestedLoanAmount = amount,
                        city = value("city", "location"),
                        notes = value("notes", "remark", "remarks"),
                        callStatus = parseCallStatus(value("call status", "status"))
                    )

                    try {
                        customerRepository.saveCustomer(customer)
                        imported++
                    } catch (exception: Exception) {
                        skipped++
                        errors += ExcelImportError(
                            rowNumber = rowIndex + 1,
                            columnName = null,
                            message = exception.message ?: "Could not save this customer."
                        )
                    }
                }
            }

            ExcelImportResult(
                totalRowsRead = rowsRead,
                importedCount = imported,
                skippedCount = skipped,
                errors = errors
            )
        }

    private fun normalizeHeader(value: String): String =
        value.trim().lowercase().replace(Regex("[^a-z0-9]"), "")

    private fun findColumn(headers: Map<String, Int>, vararg aliases: String): Int? =
        aliases.firstNotNullOfOrNull { alias -> headers[normalizeHeader(alias)] }

    private fun parseProductType(value: String?): ProductType {
        val normalized = value.orEmpty().trim().lowercase()
        return when {
            "home" in normalized -> ProductType.HOME_LOAN
            "lap" in normalized || "property" in normalized -> ProductType.LAP
            "business" in normalized -> ProductType.BUSINESS_LOAN
            "personal" in normalized -> ProductType.PERSONAL_LOAN
            "auto" in normalized || "car" in normalized -> ProductType.AUTO_LOAN
            "real estate" in normalized || "realestate" in normalized ->
                ProductType.REAL_ESTATE
            else -> ProductType.UNKNOWN
        }
    }

    private fun parseCallStatus(value: String?): CallStatus {
        val normalized = value.orEmpty().trim().lowercase()
        return when {
            "interested" == normalized -> CallStatus.INTERESTED
            "not interested" == normalized -> CallStatus.NOT_INTERESTED
            "callback" in normalized -> CallStatus.CALLBACK_REQUESTED
            "follow" in normalized -> CallStatus.FOLLOW_UP_REQUIRED
            "converted" == normalized -> CallStatus.CONVERTED
            "do not call" == normalized || "dnc" == normalized -> CallStatus.DO_NOT_CALL
            "connected" == normalized -> CallStatus.CONNECTED
            "attempt" in normalized -> CallStatus.CALL_ATTEMPTED
            else -> CallStatus.NOT_CALLED
        }
    }
}
