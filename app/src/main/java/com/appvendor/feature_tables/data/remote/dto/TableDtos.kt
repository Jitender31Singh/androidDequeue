package com.appvendor.feature_tables.data.remote.dto

data class TableActiveOrderDto(
    val id: String = "",
    val queueNumber: String = "",
    val status: String = "",
    val totalAmount: Double = 0.0,
    val paymentStatus: String? = null
)

data class TableDto(
    val id: String = "",
    val tableNumber: String = "",
    val tableName: String? = null,
    val section: String? = null,
    val capacity: Int = 4,
    val status: String = "FREE", // FREE, OCCUPIED, RESERVED, CLEANING
    val activeSessionId: String? = null,
    val activeOrders: List<TableActiveOrderDto> = emptyList()
)

data class UpdateTableStatusRequest(
    val status: String
)

data class MergedBillOrderDto(
    val orderId: String = "",
    val queueNumber: String = "",
    val totalAmount: Double = 0.0,
    val paymentStatus: String? = null
)

data class MergedBillDto(
    val tableId: String = "",
    val tableNumber: String = "",
    val billId: String? = null,
    val billNumber: String? = null,
    val subtotal: Double = 0.0,
    val taxAmount: Double = 0.0,
    val serviceChargeAmount: Double = 0.0,
    val totalAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val dueAmount: Double = 0.0,
    val orders: List<MergedBillOrderDto> = emptyList()
)

data class CompleteMergedBillRequest(
    val markPaid: Boolean = true,
    val markTableFree: Boolean = true,
    val billId: String? = null
)

data class OrderSessionDto(
    val id: String = "",
    val tableId: String? = null,
    val tableNumber: String? = null,
    val status: String = "OPEN",
    val totalAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val dueAmount: Double = 0.0,
    val billNumber: String? = null
)

data class SessionPaymentRequest(
    val amount: Double,
    val source: String = "CASH", // CASH, OFFLINE, CASHFREE
    val note: String? = null,
    val closeIfPaid: Boolean = false
)

data class TransferTableRequest(
    val targetTableId: String
)

data class MergeSessionRequest(
    val sourceSessionId: String
)

data class RecordSplitPaymentRequest(
    val source: String = "CASH",
    val note: String? = null
)

data class CloseSessionRequest(
    val markTableFree: Boolean = true
)
