package com.appvendor.feature_tables.data.repository

import com.appvendor.core.network.ApiResult
import com.appvendor.core.network.GsonListParser
import com.appvendor.core.network.safeApiCall
import com.appvendor.feature_tables.data.remote.TableSessionApiService
import com.appvendor.feature_tables.data.remote.dto.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TableSessionRepository @Inject constructor(
    private val api: TableSessionApiService
) {
    suspend fun getTables(): ApiResult<List<TableDto>> {
        return when (val res = safeApiCall { api.getTables() }) {
            is ApiResult.Success -> ApiResult.Success(
                GsonListParser.parseList<TableDto>(res.data.data, "tables", "content", "items")
            )
            is ApiResult.Error -> res
            is ApiResult.Loading -> res
        }
    }

    suspend fun updateTableStatus(tableId: String, status: String): ApiResult<TableDto> {
        return when (val res = safeApiCall { api.updateTableStatus(tableId, UpdateTableStatusRequest(status)) }) {
            is ApiResult.Success -> res.data.data?.let { ApiResult.Success(it) } ?: ApiResult.Error("Table update failed")
            is ApiResult.Error -> res
            is ApiResult.Loading -> res
        }
    }

    suspend fun getMergedBill(tableId: String): ApiResult<MergedBillDto> {
        return when (val res = safeApiCall { api.getMergedBill(tableId) }) {
            is ApiResult.Success -> res.data.data?.let { ApiResult.Success(it) } ?: ApiResult.Error("No merged bill found")
            is ApiResult.Error -> res
            is ApiResult.Loading -> res
        }
    }

    suspend fun completeMergedBill(
        tableId: String,
        markPaid: Boolean = true,
        markTableFree: Boolean = true,
        billId: String? = null
    ): ApiResult<Unit> {
        return when (val res = safeApiCall {
            api.completeMergedBill(tableId, CompleteMergedBillRequest(markPaid, markTableFree, billId))
        }) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Error -> res
            is ApiResult.Loading -> res
        }
    }

    suspend fun recordSessionPayment(
        sessionId: String,
        amount: Double,
        source: String = "CASH",
        note: String? = null,
        closeIfPaid: Boolean = true
    ): ApiResult<OrderSessionDto> {
        return when (val res = safeApiCall {
            api.recordSessionPayment(sessionId, SessionPaymentRequest(amount, source, note, closeIfPaid))
        }) {
            is ApiResult.Success -> res.data.data?.let { ApiResult.Success(it) } ?: ApiResult.Error("Payment failed")
            is ApiResult.Error -> res
            is ApiResult.Loading -> res
        }
    }

    suspend fun transferTable(sessionId: String, targetTableId: String): ApiResult<OrderSessionDto> {
        return when (val res = safeApiCall { api.transferTable(sessionId, TransferTableRequest(targetTableId)) }) {
            is ApiResult.Success -> res.data.data?.let { ApiResult.Success(it) } ?: ApiResult.Error("Transfer failed")
            is ApiResult.Error -> res
            is ApiResult.Loading -> res
        }
    }
}
