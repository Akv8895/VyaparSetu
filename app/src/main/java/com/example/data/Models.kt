package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val activeBusinessId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Business(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val businessName: String = "",
    val ownerName: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val gstin: String = "",
    val businessType: String = "Wholesale & Distribution",
    val financialYear: String = "2026-27",
    val preferredLanguage: String = "HINGLISH",
    val invoicePrefix: String = "VS",
    val nextInvoiceNumber: Long = 1L,
    val multiWarehouseEnabled: Boolean = false,
    val subscriptionPlan: String = "TRIAL",
    val subscriptionStatus: String = "TRIAL",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Warehouse(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val code: String = "",
    val city: String = "",
    val primaryLocation: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val sku: String = "",
    val barcode: String = "",
    val category: String = "General",
    val brand: String = "",
    val description: String = "",
    val unit: String = "Carton",
    val purchasePrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val wholesalePrice: Double = 0.0,
    val gstRate: Double = 0.0,
    val openingStock: Double = 0.0,
    val currentStock: Double = 0.0,
    val minStockLevel: Double = 5.0,
    val preferredSupplierId: String = "",
    val preferredSupplierName: String = "",
    val warehouseId: String = "",
    val batchNumber: String = "",
    val expiryDate: String = "",
    val archived: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StockTransaction(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val productId: String = "",
    val productName: String = "",
    val warehouseId: String = "",
    val type: String = "OPENING",
    val quantityDelta: Double = 0.0,
    val previousStock: Double = 0.0,
    val updatedStock: Double = 0.0,
    val referenceId: String = "",
    val referenceNumber: String = "",
    val reason: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Customer(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val businessName: String = "",
    val phone: String = "",
    val address: String = "",
    val gstin: String = "",
    val creditLimit: Double = 0.0,
    val outstandingBalance: Double = 0.0,
    val totalPurchases: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Supplier(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val businessName: String = "",
    val phone: String = "",
    val address: String = "",
    val gstin: String = "",
    val outstandingBalance: Double = 0.0,
    val totalSupplied: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SaleInvoice(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val invoiceNumber: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val warehouseId: String = "",
    val items: List<Map<String, Any>> = emptyList(),
    val itemsSummary: String = "",
    val subtotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val taxAmount: Double = 0.0,
    val totalAmount: Double = 0.0,
    val cogsAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val balanceDue: Double = 0.0,
    val paymentMethod: String = "CASH",
    val status: String = "COMPLETED",
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PurchaseEntry(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val purchaseNumber: String = "",
    val supplierId: String = "",
    val supplierName: String = "",
    val warehouseId: String = "",
    val items: List<Map<String, Any>> = emptyList(),
    val itemsSummary: String = "",
    val subtotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val taxAmount: Double = 0.0,
    val transportCost: Double = 0.0,
    val totalAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val balanceDue: Double = 0.0,
    val paymentMethod: String = "CASH",
    val status: String = "PAID",
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PaymentRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val partyType: String = "CUSTOMER",
    val partyId: String = "",
    val partyName: String = "",
    val invoiceId: String = "",
    val invoiceNumber: String = "",
    val amount: Double = 0.0,
    val method: String = "CASH",
    val direction: String = "IN",
    val notes: String = "",
    val actorUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ExpenseRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val category: String = "OTHER",
    val amount: Double = 0.0,
    val method: String = "CASH",
    val notes: String = "",
    val actorUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StaffMember(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val role: String = "SALES",
    val status: String = "INVITED",
    val staffUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val actorUid: String = "",
    val actorName: String = "",
    val action: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AiChatMessage(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val role: String = "USER",
    val text: String = "",
    val actionType: String = "",
    val actionSummary: String = "",
    val executed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class CartLineItem(
    val productId: String,
    val productName: String,
    val unit: String,
    val quantity: Double,
    val rate: Double,
    val costPrice: Double,
    val gstRate: Double
) {
    val lineSubtotal: Double get() = quantity * rate
    val lineTax: Double get() = lineSubtotal * (gstRate / 100.0)
    val lineTotal: Double get() = lineSubtotal + lineTax
    val lineCogs: Double get() = quantity * costPrice
}
