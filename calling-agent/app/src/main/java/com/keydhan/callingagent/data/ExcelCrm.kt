package com.keydhan.callingagent.data

import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.InputStream
import java.io.OutputStream

object ExcelCrm {
    fun importLeads(input: InputStream): List<LeadEntity> {
        XSSFWorkbook(input).use { book ->
            val sheet = book.getSheetAt(0)
            if (sheet.physicalNumberOfRows < 2) return emptyList()
            val header = sheet.getRow(0)
            val columns = (0 until header.lastCellNum).associateBy { header.getCell(it)?.stringCellValue?.trim()?.lowercase().orEmpty() }
            fun cell(row: org.apache.poi.ss.usermodel.Row, key: String): String {
                val index = columns[key] ?: return ""
                return row.getCell(index)?.toString()?.trim().orEmpty()
            }
            return (1..sheet.lastRowNum).mapNotNull { i ->
                val row = sheet.getRow(i) ?: return@mapNotNull null
                val mobile = cell(row, "mobile").ifBlank { cell(row, "phone") }
                if (mobile.isBlank()) return@mapNotNull null
                val id = cell(row, "lead_id").ifBlank { mobile }
                LeadEntity(id, cell(row, "customer_name").ifBlank { cell(row, "name") }, mobile,
                    cell(row, "product"), cell(row, "status").ifBlank { "New" }, cell(row, "remarks"))
            }
        }
    }

    fun exportLeads(leads: List<LeadEntity>, output: OutputStream) {
        XSSFWorkbook().use { book ->
            val sheet = book.createSheet("CRM")
            val headers = listOf("Lead_ID", "Customer_Name", "Mobile", "Product", "Status", "Remarks", "Follow_Up")
            sheet.createRow(0).also { row -> headers.forEachIndexed { i, value -> row.createCell(i).setCellValue(value) } }
            leads.forEachIndexed { index, lead ->
                sheet.createRow(index + 1).also { row ->
                    listOf(lead.leadId, lead.customerName, lead.mobile, lead.product, lead.status, lead.remarks, lead.followUpAt?.toString().orEmpty())
                        .forEachIndexed { i, value -> row.createCell(i).setCellValue(value) }
                }
            }
            headers.indices.forEach(sheet::autoSizeColumn)
            book.write(output)
        }
    }
}
