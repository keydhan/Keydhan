package com.keydhan.callingagent.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.keydhan.callingagent.data.CallStatus
import com.keydhan.callingagent.data.Customer
import com.keydhan.callingagent.data.ProductType

/**
 * Room table for locally stored CRM customers.
 *
 * Mobile numbers are indexed for quick lookup. The app should not sync this
 * table to a remote service without the user's explicit action and consent.
 */
@Entity(
    tableName = "customers",
    indices = [
        Index(value = ["mobileNumber"]),
        Index(value = ["name"])
    ]
)
data class CustomerEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val mobileNumber: String,
    val alternateMobileNumber: String?,
    val productType: String,
    val requestedLoanAmount: Long?,
    val city: String?,
    val notes: String?,
    val callStatus: String,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long
) {
    fun toDomain(): Customer = Customer(
        id = id,
        name = name,
        mobileNumber = mobileNumber,
        alternateMobileNumber = alternateMobileNumber,
        productType = runCatching { ProductType.valueOf(productType) }
            .getOrDefault(ProductType.UNKNOWN),
        requestedLoanAmount = requestedLoanAmount,
        city = city,
        notes = notes,
        callStatus = runCatching { CallStatus.valueOf(callStatus) }
            .getOrDefault(CallStatus.NOT_CALLED),
        createdAtEpochMillis = createdAtEpochMillis,
        updatedAtEpochMillis = updatedAtEpochMillis
    )

    companion object {
        fun fromDomain(customer: Customer): CustomerEntity = CustomerEntity(
            id = customer.id,
            name = customer.name,
            mobileNumber = customer.mobileNumber,
            alternateMobileNumber = customer.alternateMobileNumber,
            productType = customer.productType.name,
            requestedLoanAmount = customer.requestedLoanAmount,
            city = customer.city,
            notes = customer.notes,
            callStatus = customer.callStatus.name,
            createdAtEpochMillis = customer.createdAtEpochMillis,
            updatedAtEpochMillis = customer.updatedAtEpochMillis
        )
    }
}
