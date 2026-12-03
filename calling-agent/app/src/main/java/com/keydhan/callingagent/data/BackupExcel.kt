package com.keydhan.callingagent.data

import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream

data class CrmBackup(
    val leads: List<LeadEntity>,
    val calls: List<CallHistoryEntity>,
    val knowledge: List<KnowledgeEntryEntity>,
    val teamJson: String = "[]"
)

object BackupExcel {
    fun export(snapshot: CrmBackup, output: OutputStream) {
        XSSFWorkbook().use { book ->
            val leads = book.createSheet("Leads")
            val leadHeaders = listOf("Lead_ID", "Customer_ID", "Customer_Name", "Mobile", "Address", "Product", "Status", "Remarks", "Follow_Up_At", "Updated_At", "Custom_Fields_JSON")
            leads.createRow(0).also { r -> leadHeaders.forEachIndexed { i, v -> r.createCell(i).setCellValue(v) } }
            snapshot.leads.forEachIndexed { n, lead ->
                leads.createRow(n + 1).also { r ->
                    listOf(lead.leadId, lead.customerId, lead.customerName, lead.mobile, lead.address, lead.product, lead.status, lead.remarks, lead.followUpAt?.toString().orEmpty(), lead.updatedAt.toString(), lead.customFields)
                        .forEachIndexed { i, v -> r.createCell(i).setCellValue(v) }
                }
            }
            val calls = book.createSheet("Call_History")
            val callHeaders = listOf("Call_ID", "Lead_ID", "Call_At", "Duration_Seconds", "Outcome", "Customer_Response", "Summary", "Follow_Up_At")
            calls.createRow(0).also { r -> callHeaders.forEachIndexed { i, v -> r.createCell(i).setCellValue(v) } }
            snapshot.calls.forEachIndexed { n, call ->
                calls.createRow(n + 1).also { r ->
                    listOf(call.callId, call.leadId, call.callAt.toString(), call.durationSeconds.toString(), call.outcome, call.customerResponse, call.summary, call.followUpAt?.toString().orEmpty())
                        .forEachIndexed { i, v -> r.createCell(i).setCellValue(v) }
                }
            }
            val knowledge = book.createSheet("Knowledge")
            val knowledgeHeaders = listOf("Entry_ID", "Title", "Content", "Approved", "Created_At")
            knowledge.createRow(0).also { r -> knowledgeHeaders.forEachIndexed { i, v -> r.createCell(i).setCellValue(v) } }
            snapshot.knowledge.forEachIndexed { n, item ->
                knowledge.createRow(n + 1).also { r ->
                    listOf(item.entryId, item.title, item.content, item.approved.toString(), item.createdAt.toString())
                        .forEachIndexed { i, v -> r.createCell(i).setCellValue(v) }
                }
            }
            val team = book.createSheet("Team_Targets")
            team.createRow(0).also { r -> listOf("Team_Members_JSON").forEachIndexed { i, v -> r.createCell(i).setCellValue(v) } }
            team.createRow(1).createCell(0).setCellValue(snapshot.teamJson)
            book.write(output)
        }
    }

    fun import(input: InputStream): CrmBackup {
        XSSFWorkbook(input).use { book ->
            val formatter = DataFormatter()
            fun rows(sheetName: String): List<List<String>> {
                val sheet = book.getSheet(sheetName) ?: return emptyList()
                if (sheet.lastRowNum < 1) return emptyList()
                val header = sheet.getRow(0) ?: return emptyList()
                val width = header.lastCellNum.toInt().coerceAtLeast(0)
                return (1..sheet.lastRowNum).mapNotNull { index ->
                    val row = sheet.getRow(index) ?: return@mapNotNull null
                    (0 until width).map { formatter.formatCellValue(row.getCell(it)).trim() }
                }
            }
            val leads = rows("Leads").mapNotNull { v ->
                val id = v.getOrNull(0).orEmpty()
                val mobile = v.getOrNull(3).orEmpty()
                if (id.isBlank() || mobile.isBlank()) null else LeadEntity(
                    leadId = id, customerId = v.getOrNull(1).orEmpty(), customerName = v.getOrNull(2).orEmpty(), mobile = mobile,
                    address = v.getOrNull(4).orEmpty(), product = v.getOrNull(5).orEmpty(), status = v.getOrNull(6).orEmpty(),
                    remarks = v.getOrNull(7).orEmpty(), followUpAt = v.getOrNull(8)?.toLongOrNull(),
                    updatedAt = v.getOrNull(9)?.toLongOrNull() ?: System.currentTimeMillis(),
                    customFields = v.getOrNull(10)?.takeIf { it.isNotBlank() } ?: "{}"
                )
            }
            val calls = rows("Call_History").mapNotNull { v ->
                val id = v.getOrNull(0).orEmpty()
                val leadId = v.getOrNull(1).orEmpty()
                if (id.isBlank() || leadId.isBlank()) null else CallHistoryEntity(
                    callId = id, leadId = leadId, callAt = v.getOrNull(2)?.toLongOrNull() ?: System.currentTimeMillis(),
                    durationSeconds = v.getOrNull(3)?.toIntOrNull() ?: 0, outcome = v.getOrNull(4).orEmpty(),
                    customerResponse = v.getOrNull(5).orEmpty(), summary = v.getOrNull(6).orEmpty(),
                    followUpAt = v.getOrNull(7)?.toLongOrNull()
                )
            }
            val knowledge = rows("Knowledge").mapNotNull { v ->
                val id = v.getOrNull(0).orEmpty()
                if (id.isBlank()) null else KnowledgeEntryEntity(
                    entryId = id, title = v.getOrNull(1).orEmpty(), content = v.getOrNull(2).orEmpty(),
                    approved = v.getOrNull(3).toBoolean(), createdAt = v.getOrNull(4)?.toLongOrNull() ?: System.currentTimeMillis()
                )
            }
            val teamJson = book.getSheet("Team_Targets")?.getRow(1)?.getCell(0)?.let { formatter.formatCellValue(it).trim() }?.takeIf { it.isNotBlank() } ?: "[]"
            require(leads.isNotEmpty() || calls.isNotEmpty() || knowledge.isNotEmpty() || teamJson != "[]") { "No CRM backup sheets found. Select a KeyDhan backup workbook." }
            return CrmBackup(leads, calls, knowledge, teamJson)
        }
    }
}
