package com.keydhan.callingagent.data

import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.InputStream
import java.io.OutputStream

object ExcelCrm {
    fun importLeads(input: InputStream): List<LeadEntity> {
        XSSFWorkbook(input).use { book ->
            require(book.numberOfSheets > 0) { "Excel workbook has no sheets" }
            val sheet = book.getSheetAt(0)
            if (sheet.physicalNumberOfRows < 2) return emptyList()
            val formatter = DataFormatter()
            val header = sheet.getRow(0) ?: return emptyList()
            val columns = (0 until header.lastCellNum.toInt().coerceAtLeast(0)).associateBy {
                normalize(formatter.formatCellValue(header.getCell(it)))
            }
            fun cell(row: org.apache.poi.ss.usermodel.Row, vararg keys: String): String {
                val index = keys.firstNotNullOfOrNull { columns[normalize(it)] } ?: return ""
                return formatter.formatCellValue(row.getCell(index)).trim()
            }
            return (1..sheet.lastRowNum).mapNotNull { i ->
                val row = sheet.getRow(i) ?: return@mapNotNull null
                val mobile = cell(row, "mobile", "phone", "mobile_number", "phone_number")
                    .filter { it.isDigit() }
                if (mobile.isBlank()) return@mapNotNull null
                val id = cell(row, "lead_id", "lead id", "id").ifBlank { mobile }
                LeadEntity(
                    leadId = id,
                    customerName = cell(row, "customer_name", "customer name", "name"),
                    mobile = mobile,
                    customerId = cell(row, "customer_id", "customer id", "cust_id", "cif"),
                    address = cell(row, "address", "customer_address"),
                    product = cell(row, "product", "loan_product", "loan / product"),
                    status = cell(row, "status").ifBlank { "New" },
                    remarks = cell(row, "remarks", "remark"),
                    followUpAt = cell(row, "follow_up", "follow up").toLongOrNull()
                )
            }
        }
    }

    private fun normalize(value: String) = value.trim().lowercase().replace(" ", "_")

    fun exportLeads(leads: List<LeadEntity>, output: OutputStream) {
        XSSFWorkbook().use { book ->
            val sheet = book.createSheet("CRM")
            val headers = listOf("Lead_ID", "Customer_ID", "Customer_Name", "Mobile", "Address", "Product", "Status", "Remarks", "Follow_Up")
            sheet.createRow(0).also { row ->
                headers.forEachIndexed { i, value -> row.createCell(i).setCellValue(value) }
            }
            leads.forEachIndexed { index, lead ->
                sheet.createRow(index + 1).also { row ->
                    listOf(
                        lead.leadId, lead.customerId, lead.customerName, lead.mobile, lead.address, lead.product,
                        lead.status, lead.remarks, lead.followUpAt?.toString().orEmpty()
                    ).forEachIndexed { i, value -> row.createCell(i).setCellValue(value) }
                }
            }
            headers.indices.forEach(sheet::autoSizeColumn)
            book.write(output)
        }
    }
}
