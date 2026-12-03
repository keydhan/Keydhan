package com.keydhan.callingagent.data

import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.json.JSONObject
import org.json.JSONException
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
            val headerNames = (0 until header.lastCellNum.toInt().coerceAtLeast(0)).associateWith { formatter.formatCellValue(header.getCell(it)).trim() }
            val columns = headerNames.entries.associate { normalize(it.value) to it.key }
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
                val known = setOf("lead_id", "id", "customer_name", "name", "mobile", "phone", "mobile_number", "phone_number", "customer_id", "cust_id", "cif", "address", "customer_address", "product", "loan_product", "loan_/_product", "status", "remarks", "remark", "follow_up", "follow_up_date", "followup_date", "source", "lead_source", "owner", "owner_id", "priority", "loan_amount", "business_type", "business_vintage_months", "business_vintage", "city", "state", "pin_code", "pincode", "created_at")
                val extras = JSONObject()
                headerNames.forEach { (columnIndex, originalHeader) ->
                    val key = normalize(originalHeader)
                    if (key.isNotBlank() && key !in known) {
                        val value = formatter.formatCellValue(row.getCell(columnIndex)).trim()
                        if (value.isNotBlank()) extras.put(originalHeader, value)
                    }
                }
                LeadEntity(
                    leadId = id,
                    customerName = cell(row, "customer_name", "customer name", "name"),
                    mobile = mobile,
                    customerId = cell(row, "customer_id", "customer id", "cust_id", "cif"),
                    address = cell(row, "address", "customer_address"),
                    customFields = extras.toString(),
                    product = cell(row, "product", "loan_product", "loan / product"),
                    status = cell(row, "status").ifBlank { "New" },
                    remarks = cell(row, "remarks", "remark"),
                    source = cell(row, "source", "lead_source"),
                    ownerId = cell(row, "owner", "owner_id"),
                    priority = cell(row, "priority").ifBlank { "Warm" },
                    loanAmount = cell(row, "loan_amount", "loan amount").replace(",", "").toDoubleOrNull() ?: 0.0,
                    businessType = cell(row, "business_type", "business type"),
                    businessVintageMonths = cell(row, "business_vintage_months", "business_vintage").toIntOrNull() ?: 0,
                    city = cell(row, "city"),
                    state = cell(row, "state"),
                    pinCode = cell(row, "pin_code", "pincode", "pin code"),
                    createdAt = cell(row, "created_at").toLongOrNull() ?: System.currentTimeMillis(),
                    followUpAt = cell(row, "follow_up", "follow_up_date", "followup_date").toLongOrNull()
                )
            }
        }
    }

    private fun normalize(value: String) = value.trim().lowercase().replace(" ", "_")

    fun exportLeads(leads: List<LeadEntity>, output: OutputStream) {
        XSSFWorkbook().use { book ->
            val sheet = book.createSheet("CRM")
            val customHeaders = leads.flatMap { lead ->
                runCatching { JSONObject(lead.customFields).keys().asSequence().toList() }.getOrDefault(emptyList())
            }.distinct()
            val headers = listOf("Lead_ID", "Customer_ID", "Customer_Name", "Mobile", "Address", "Product", "Status", "Remarks", "Source", "Owner_ID", "Priority", "Loan_Amount", "Business_Type", "Business_Vintage_Months", "City", "State", "PIN_Code", "Created_At", "Follow_Up") + customHeaders
            sheet.createRow(0).also { row ->
                headers.forEachIndexed { i, value -> row.createCell(i).setCellValue(value) }
            }
            leads.forEachIndexed { index, lead ->
                sheet.createRow(index + 1).also { row ->
                    (listOf(
                        lead.leadId, lead.customerId, lead.customerName, lead.mobile, lead.address, lead.product,
                        lead.status, lead.remarks, lead.source, lead.ownerId, lead.priority, lead.loanAmount.toString(), lead.businessType, lead.businessVintageMonths.toString(), lead.city, lead.state, lead.pinCode, lead.createdAt.toString(), lead.followUpAt?.toString().orEmpty()
                    ) + customHeaders.map { key -> runCatching { JSONObject(lead.customFields).optString(key) }.getOrDefault("") })
                        .forEachIndexed { i, value -> row.createCell(i).setCellValue(value) }
                }
            }
            headers.indices.forEach(sheet::autoSizeColumn)
            book.write(output)
        }
    }
}
