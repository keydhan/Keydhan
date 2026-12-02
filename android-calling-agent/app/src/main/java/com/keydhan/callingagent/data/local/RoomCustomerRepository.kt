package com.keydhan.callingagent.data.local

import com.keydhan.callingagent.data.Customer
import com.keydhan.callingagent.data.CustomerRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Room-backed implementation of the customer repository.
 * All operations target the local on-device database.
 */
class RoomCustomerRepository(
    private val customerDao: CustomerDao
) : CustomerRepository {

    override fun observeCustomers(): Flow<List<Customer>> =
        customerDao.observeAll().map { entities ->
            entities.map(CustomerEntity::toDomain)
        }

    override suspend fun getCustomer(customerId: String): Customer? =
        customerDao.findById(customerId)?.toDomain()

    override suspend fun saveCustomer(customer: Customer) {
        customerDao.insertOrReplace(CustomerEntity.fromDomain(customer))
    }

    override suspend fun deleteCustomer(customerId: String) {
        customerDao.deleteById(customerId)
    }

    override fun searchCustomers(query: String): Flow<List<Customer>> =
        customerDao.search(query.trim()).map { entities ->
            entities.map(CustomerEntity::toDomain)
        }
}
