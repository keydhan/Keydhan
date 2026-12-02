package com.keydhan.callingagent.data

import kotlinx.coroutines.flow.Flow

/**
 * Data access contract for customer records.
 *
 * The database-backed implementation will be added separately. Keeping the
 * contract independent of storage lets the UI use the same API for local data.
 */
interface CustomerRepository {

    /** Observe the customer list; implementations should emit updated data. */
    fun observeCustomers(): Flow<List<Customer>>

    /** Find one customer by its stable local ID. */
    suspend fun getCustomer(customerId: String): Customer?

    /** Insert a new customer or update the existing record with the same ID. */
    suspend fun saveCustomer(customer: Customer)

    /** Remove a customer by ID. */
    suspend fun deleteCustomer(customerId: String)

    /** Search customer name, mobile number, or city. */
    fun searchCustomers(query: String): Flow<List<Customer>>
}
