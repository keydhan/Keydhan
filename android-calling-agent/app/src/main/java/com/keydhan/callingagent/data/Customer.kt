package com.keydhan.callingagent.data

/**
 * Local customer record used by the CRM and calling workflows.
 *
 * Keep customer data on-device by default. Do not place sensitive identity
 * documents, account credentials, or full financial account numbers here.
 */
data class Customer(
    val id: String,
    val name: String,
    val mobileNumber: String,
    val alternateMobileNumber: String? = null,
    val productType: ProductType = ProductType.UNKNOWN,
    val requestedLoanAmount: Long? = null,
    val city: String? = null,
    val notes: String? = null,
    val callStatus: CallStatus = CallStatus.NOT_CALLED,
    val createdAtEpochMillis: Long = System.currentTimeMillis(),
    val updatedAtEpochMillis: Long = System.currentTimeMillis()
) {
    init {
        require(id.isNotBlank()) { "Customer id cannot be blank" }
        require(name.isNotBlank()) { "Customer name cannot be blank" }
        require(mobileNumber.isNotBlank()) { "Mobile number cannot be blank" }
        require(requestedLoanAmount == null || requestedLoanAmount >= 0L) {
            "Requested loan amount cannot be negative"
        }
    }
}

enum class ProductType {
    HOME_LOAN,
    LAP,
    BUSINESS_LOAN,
    PERSONAL_LOAN,
    AUTO_LOAN,
    REAL_ESTATE,
    UNKNOWN
}

enum class CallStatus {
    NOT_CALLED,
    CALL_ATTEMPTED,
    CONNECTED,
    CALLBACK_REQUESTED,
    INTERESTED,
    NOT_INTERESTED,
    FOLLOW_UP_REQUIRED,
    CONVERTED,
    DO_NOT_CALL
}
