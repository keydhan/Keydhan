package com.keydhan.callingagent.data

import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream

object ReportsExcel {
    fun export(leads: List<LeadEntity>, calls: List<CallHistoryEntity>, teamJson: String, period: String, output: OutputStream) {
        XSSFWorkbook().use { book ->
            val summary = book.createSheet("Summary")
            val metrics = listOf(
                "Report Period" to period,
                "Total Leads" to leads.size.toString(),
                "Call Records" to calls.size.toString(),
                "Connected Calls" to calls.count { c -> listOf("connected", "answered", "interested", "callback", "talked").any { c.outcome.contains(it, true) || c.customerResponse.contains(it, true) || c.summary.contains(it, true) } }.toString(),
                "Interested Leads" to leads.count { it.status.contains("interested", true) }.toString(),
                "Follow-ups Pending" to leads.count { it.followUpAt != null }.toString(),
                "Disbursed Cases" to leads.count { it.status.equals("Disbursed", true) }.toString(),
                "Disbursed Amount (fallback to requested amount)" to leads.filter { it.status.equals("Disbursed", true) }.sumOf { runCatching { JSONObject(it.customFields).optDouble("disbursedAmount", it.loanAmount) }.getOrDefault(it.loanAmount) }.toString()
            )
            summary.createRow(0).also { it.createCell(0).setCellValue("Metric"); it.createCell(1).setCellValue("Value") }
            metrics.forEachIndexed { i, pair -> summary.createRow(i + 1).also { it.createCell(0).setCellValue(pair.first); it.createCell(1).setCellValue(pair.second) } }

            val pipeline = book.createSheet("Pipeline")
            pipeline.createRow(0).also { it.createCell(0).setCellValue("Stage"); it.createCell(1).setCellValue("Lead Count") }
            val stages = listOf("New Lead", "New", "Attempted", "Connected", "Interested", "Documents Pending", "Login/Attempt", "Underwriting", "PD/FI", "Sanctioned", "Disbursed", "Rejected", "Not Interested")
            stages.distinct().forEachIndexed { i, stage -> pipeline.createRow(i + 1).also { it.createCell(0).setCellValue(stage); it.createCell(1).setCellValue(leads.count { it.status.equals(stage, true) }.toDouble()) } }

            val products = book.createSheet("Products")
            products.createRow(0).also { listOf("Product", "Leads", "Interested", "Disbursed").forEachIndexed { i, v -> it.createCell(i).setCellValue(v) } }
            leads.groupBy { it.product.ifBlank { "Unspecified" } }.toList().sortedByDescending { it.second.size }.forEachIndexed { i, pair ->
                products.createRow(i + 1).also { row ->
                    row.createCell(0).setCellValue(pair.first); row.createCell(1).setCellValue(pair.second.size.toDouble())
                    row.createCell(2).setCellValue(pair.second.count { it.status.contains("interested", true) }.toDouble())
                    row.createCell(3).setCellValue(pair.second.count { it.status.equals("Disbursed", true) }.toDouble())
                }
            }

            val team = book.createSheet("Team")
            team.createRow(0).also { listOf("Employee", "Role", "Target", "Assigned Leads", "Call Records", "Connected Calls", "Disbursed Cases").forEachIndexed { i, v -> it.createCell(i).setCellValue(v) } }
            val members = runCatching { JSONArray(teamJson) }.getOrElse { JSONArray() }
            (0 until members.length()).mapNotNull { members.optJSONObject(it) }.forEachIndexed { i, member ->
                val name = member.optString("name")
                val owned = leads.filter { it.ownerId.equals(name, true) }
                val ownIds = owned.map { it.leadId }.toSet()
                val ownCalls = calls.filter { it.leadId in ownIds }
                team.createRow(i + 1).also { row ->
                    row.createCell(0).setCellValue(name); row.createCell(1).setCellValue(member.optString("role"))
                    row.createCell(2).setCellValue(member.optDouble("target")); row.createCell(3).setCellValue(owned.size.toDouble())
                    row.createCell(4).setCellValue(ownCalls.size.toDouble())
                    row.createCell(5).setCellValue(ownCalls.count { c -> listOf("connected", "answered", "interested", "callback", "talked").any { c.outcome.contains(it, true) || c.customerResponse.contains(it, true) || c.summary.contains(it, true) } }.toDouble())
                    row.createCell(6).setCellValue(owned.count { it.status.equals("Disbursed", true) }.toDouble())
                }
            }

            val callSheet = book.createSheet("Call_Log")
            callSheet.createRow(0).also { listOf("Call_ID", "Lead_ID", "Call_At", "Duration_Seconds", "Outcome", "Customer_Response", "Summary", "Follow_Up_At").forEachIndexed { i, v -> it.createCell(i).setCellValue(v) } }
            calls.forEachIndexed { i, call -> callSheet.createRow(i + 1).also { row ->
                listOf(call.callId, call.leadId, call.callAt.toString(), call.durationSeconds.toString(), call.outcome, call.customerResponse, call.summary, call.followUpAt?.toString().orEmpty()).forEachIndexed { j, v -> row.createCell(j).setCellValue(v) }
            } }
            book.write(output)
        }
    }
}
