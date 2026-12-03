package com.keydhan.callingagent.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "leads")
data class LeadEntity(
    @PrimaryKey val leadId: String,
    val customerName: String,
    val mobile: String,
    val customerId: String = "",
    val address: String = "",
    val customFields: String = "{}",
    val product: String = "",
    val status: String = "New",
    val remarks: String = "",
    val source: String = "",
    val ownerId: String = "",
    val priority: String = "Warm",
    val loanAmount: Double = 0.0,
    val businessType: String = "",
    val businessVintageMonths: Int = 0,
    val city: String = "",
    val state: String = "",
    val pinCode: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val followUpAt: Long? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "call_history")
data class CallHistoryEntity(
    @PrimaryKey val callId: String,
    val leadId: String,
    val callAt: Long = System.currentTimeMillis(),
    val durationSeconds: Int = 0,
    val outcome: String = "",
    val customerResponse: String = "",
    val summary: String = "",
    val followUpAt: Long? = null
)

@Entity(tableName = "knowledge_entries")
data class KnowledgeEntryEntity(
    @PrimaryKey val entryId: String,
    val title: String,
    val content: String,
    val approved: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
