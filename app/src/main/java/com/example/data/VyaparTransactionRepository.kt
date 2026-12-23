package com.example.data

import com.example.core.CsvProductRow
import com.example.core.OperationType
import com.example.core.formatInr
import com.example.core.formatQty
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.Locale

class VyaparTransactionRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before writing.")

    private fun actorName(): String =
        auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.email?.substringBefore("@")
            ?: "Staff"

    private fun bizRef(businessId: String) = db.collection("businesses").document(businessId)

    suspend fun createProduct(
        business: Business,
        name: String,
        sku: String,
        barcode: String,
        category: String,
        brand: String,
        unit: String,
        purchasePrice: Double,
        sellingPrice: Double,
        wholesalePrice: Double,
        gstRate: Double,
        openingStock: Double,
        minStockLevel: Double,
        warehouseId: String,
        batchNumber: String,
        expiryDate: String
    ): Result<String> {
        var path = "businesses/${business.id}/products"
        return try {
            val uid = requireUserId()
            require(name.trim().isNotBlank()) { "Product name is required" }
            val pRef = bizRef(business.id).collection("products").document()
            path = pRef.path
            val txRef = bizRef(business.id).collection("stockTransactions").document()
            val auditRef = bizRef(business.id).collection("auditLogs").document()

            val batch = db.batch()
            val productPayload = mapOf(
                "businessId" to business.id,
                "ownerUid" to business.ownerUid,
                "memberUids" to business.memberUids,
                "name" to name.trim().take(140),
                "sku" to sku.trim().ifBlank { "SKU-${pRef.id.take(6).uppercase()}" }.take(60),
                "barcode" to barcode.trim().take(64).ifBlank { null },
                "category" to category.trim().ifBlank { "General" }.take(60),
                "brand" to brand.trim().take(60).ifBlank { null },
                "unit" to unit.trim().ifBlank { "Carton" }.take(25),
                "purchasePrice" to purchasePrice.coerceAtLeast(0.0),
                "sellingPrice" to sellingPrice.coerceAtLeast(0.0),
                "wholesalePrice" to wholesalePrice.coerceAtLeast(0.0),
                "gstRate" to gstRate.coerceIn(0.0, 28.0),
                "openingStock" to openingStock.coerceAtLeast(0.0),
                "currentStock" to openingStock.coerceAtLeast(0.0),
                "minStockLevel" to minStockLevel.coerceAtLeast(0.0),
                "warehouseId" to warehouseId.take(128).ifBlank { null },
                "batchNumber" to batchNumber.trim().take(40).ifBlank { null },
                "expiryDate" to expiryDate.trim().take(30).ifBlank { null },
                "archived" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(pRef, productPayload)

            if (openingStock > 0.0) {
                val txPayload = mapOf(
                    "businessId" to business.id,
                    "ownerUid" to business.ownerUid,
                    "memberUids" to business.memberUids,
                    "productId" to pRef.id,
                    "productName" to name.trim().take(140),
                    "warehouseId" to warehouseId.take(128).ifBlank { null },
                    "type" to "OPENING",
                    "quantityDelta" to openingStock,
                    "previousStock" to 0.0,
                    "updatedStock" to openingStock,
                    "reason" to "Opening stock entry",
                    "actorUid" to uid,
                    "actorName" to actorName(),
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(txRef, txPayload)
            }

            batch.set(
                auditRef,
                mapOf(
                    "businessId" to business.id,
                    "ownerUid" to business.ownerUid,
                    "memberUids" to business.memberUids,
                    "actorUid" to uid,
                    "actorName" to actorName(),
                    "action" to "PRODUCT_CREATED",
                    "entityType" to "PRODUCT",
                    "entityId" to pRef.id,
                    "summary" to "Added ${name.trim()} (${formatQty(openingStock)} $unit)",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(pRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun bulkImportProducts(business: Business, rows: List<CsvProductRow>, defaultWarehouseId: String): Result<Int> {
        val path = "businesses/${business.id}/products"
        return try {
            val uid = requireUserId()
            require(rows.isNotEmpty()) { "CSV file contains no product rows" }
            var imported = 0
            rows.chunked(120).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { row ->
                    val pRef = bizRef(business.id).collection("products").document()
                    batch.set(
                        pRef,
                        mapOf(
                            "businessId" to business.id,
                            "ownerUid" to business.ownerUid,
                            "memberUids" to business.memberUids,
                            "name" to row.name.take(140),
                            "sku" to row.sku.take(60),
                            "barcode" to row.barcode.take(64).ifBlank { null },
                            "category" to row.category.take(60),
                            "unit" to row.unit.take(25),
                            "purchasePrice" to row.purchasePrice,
                            "sellingPrice" to row.sellingPrice,
                            "wholesalePrice" to row.wholesalePrice,
                            "gstRate" to row.gstRate,
                            "openingStock" to row.openingStock,
                            "currentStock" to row.openingStock,
                            "minStockLevel" to row.minStockLevel,
                            "warehouseId" to defaultWarehouseId.ifBlank { null },
                            "archived" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                    )
                    if (row.openingStock > 0.0) {
                        val txRef = bizRef(business.id).collection("stockTransactions").document()
                        batch.set(
                            txRef,
                            mapOf(
                                "businessId" to business.id,
                                "ownerUid" to business.ownerUid,
                                "memberUids" to business.memberUids,
                                "productId" to pRef.id,
                                "productName" to row.name.take(140),
                                "warehouseId" to defaultWarehouseId.ifBlank { null },
                                "type" to "OPENING",
                                "quantityDelta" to row.openingStock,
                                "previousStock" to 0.0,
                                "updatedStock" to row.openingStock,
                                "reason" to "CSV Bulk Import",
                                "actorUid" to uid,
                                "actorName" to actorName(),
                                "createdAt" to FieldValue.serverTimestamp()
                            ).filterValues { it != null }
                        )
                    }
                    imported++
                }
                batch.commit().await()
            }
            Result.success(imported)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun adjustStock(
        business: Business,
        product: Product,
        delta: Double,
        type: String,
        reason: String,
        targetWarehouseId: String? = null
    ): Result<Unit> {
        val path = "businesses/${business.id}/products/${product.id}"
        return try {
            val uid = requireUserId()
            val prodRef = bizRef(business.id).collection("products").document(product.id)
            val txRef = bizRef(business.id).collection("stockTransactions").document()
            val auditRef = bizRef(business.id).collection("auditLogs").document()

            db.runTransaction { tx ->
                val snap = tx.get(prodRef)
                val current = (snap.get("currentStock") as? Number)?.toDouble() ?: 0.0
                val updated = current + delta
                if (updated < 0.0) throw IllegalStateException("Insufficient stock for ${product.name}")

                val updateMap = mutableMapOf<String, Any>(
                    "currentStock" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!targetWarehouseId.isNullOrBlank()) {
                    updateMap["warehouseId"] = targetWarehouseId
                }
                tx.update(prodRef, updateMap)

                tx.set(
                    txRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerUid" to business.ownerUid,
                        "memberUids" to business.memberUids,
                        "productId" to product.id,
                        "productName" to product.name.take(140),
                        "warehouseId" to (targetWarehouseId ?: product.warehouseId).ifBlank { null },
                        "type" to type,
                        "quantityDelta" to delta,
                        "previousStock" to current,
                        "updatedStock" to updated,
                        "reason" to reason.take(200).ifBlank { "Manual stock update" },
                        "actorUid" to uid,
                        "actorName" to actorName(),
                        "createdAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                )

                tx.set(
                    auditRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerUid" to business.ownerUid,
                        "memberUids" to business.memberUids,
                        "actorUid" to uid,
                        "actorName" to actorName(),
                        "action" to "STOCK_$type",
                        "entityType" to "PRODUCT",
                        "entityId" to product.id,
                        "summary" to "${product.name}: ${formatQty(current)} -> ${formatQty(updated)} ($reason)",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleArchiveProduct(business: Business, product: Product): Result<Unit> {
        val path = "businesses/${business.id}/products/${product.id}"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "archived" to !product.archived,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createCustomer(
        business: Business,
        name: String,
        businessName: String,
        phone: String,
        address: String,
        gstin: String,
        creditLimit: Double
    ): Result<String> {
        var path = "businesses/${business.id}/customers"
        return try {
            val uid = requireUserId()
            require(name.trim().isNotBlank() && phone.trim().length >= 5) { "Customer name & valid phone required" }
            val ref = bizRef(business.id).collection("customers").document()
            path = ref.path
            val payload = mapOf(
                "businessId" to business.id,
                "ownerUid" to business.ownerUid,
                "memberUids" to business.memberUids,
                "name" to name.trim().take(120),
                "businessName" to businessName.trim().take(140).ifBlank { null },
                "phone" to phone.trim().take(20),
                "address" to address.trim().take(300).ifBlank { null },
                "gstin" to gstin.trim().uppercase().take(20).ifBlank { null },
                "creditLimit" to creditLimit.coerceAtLeast(0.0),
                "outstandingBalance" to 0.0,
                "totalPurchases" to 0.0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createSupplier(
        business: Business,
        name: String,
        businessName: String,
        phone: String,
        address: String,
        gstin: String
    ): Result<String> {
        var path = "businesses/${business.id}/suppliers"
        return try {
            requireUserId()
            require(name.trim().isNotBlank() && phone.trim().length >= 5) { "Supplier name & valid phone required" }
            val ref = bizRef(business.id).collection("suppliers").document()
            path = ref.path
            val payload = mapOf(
                "businessId" to business.id,
                "ownerUid" to business.ownerUid,
                "memberUids" to business.memberUids,
                "name" to name.trim().take(120),
                "businessName" to businessName.trim().take(140).ifBlank { null },
                "phone" to phone.trim().take(20),
                "address" to address.trim().take(300).ifBlank { null },
                "gstin" to gstin.trim().uppercase().take(20).ifBlank { null },
                "outstandingBalance" to 0.0,
                "totalSupplied" to 0.0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun finalizeSaleTransaction(
        business: Business,
        customerId: String,
        customerName: String,
        customerPhone: String,
        warehouseId: String,
        cartItems: List<CartLineItem>,
        discountAmount: Double,
        paidAmount: Double,
        paymentMethod: String
    ): Result<String> {
        var path = "businesses/${business.id}/sales"
        return try {
            val uid = requireUserId()
            require(cartItems.isNotEmpty()) { "Add at least one item to invoice" }
            val bizDocRef = bizRef(business.id)
            val saleRef = bizDocRef.collection("sales").document()
            path = saleRef.path
            val custRef = if (customerId != "walk_in") bizDocRef.collection("customers").document(customerId) else null

            val invoiceNo = db.runTransaction { tx ->
                // 1. ALL READS FIRST
                val bizSnap = tx.get(bizDocRef)
                val nextNum = (bizSnap.get("nextInvoiceNumber") as? Number)?.toLong() ?: 1L
                val prefix = (bizSnap.get("invoicePrefix") as? String)?.ifBlank { "VS" } ?: "VS"
                val invNumber = String.format(Locale.US, "%s-%04d", prefix, nextNum)

                val prodSnaps = cartItems.map { item ->
                    val ref = bizDocRef.collection("products").document(item.productId)
                    ref to tx.get(ref)
                }
                val custSnap = custRef?.let { tx.get(it) }

                // Validate stock availability
                prodSnaps.forEachIndexed { idx, (_, snap) ->
                    val item = cartItems[idx]
                    val avail = (snap.get("currentStock") as? Number)?.toDouble() ?: 0.0
                    if (avail < item.quantity) {
                        throw IllegalStateException("Insufficient stock for ${item.productName}: available ${formatQty(avail)}")
                    }
                }

                val subtotal = cartItems.sumOf { it.lineSubtotal }
                val taxTotal = cartItems.sumOf { it.lineTax }
                val cogsTotal = cartItems.sumOf { it.lineCogs }
                val cleanDiscount = discountAmount.coerceIn(0.0, subtotal + taxTotal)
                val grandTotal = (subtotal + taxTotal - cleanDiscount).coerceAtLeast(0.0)
                val actualPaid = paidAmount.coerceIn(0.0, grandTotal)
                val balanceDue = (grandTotal - actualPaid).coerceAtLeast(0.0)
                val status = when {
                    balanceDue <= 0.01 -> "COMPLETED"
                    actualPaid > 0.0 -> "PARTIAL"
                    else -> "UNPAID"
                }

                // 2. ALL WRITES AFTER READS
                tx.update(
                    bizDocRef,
                    mapOf(
                        "nextInvoiceNumber" to (nextNum + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                prodSnaps.forEachIndexed { idx, (pRef, snap) ->
                    val item = cartItems[idx]
                    val prev = (snap.get("currentStock") as? Number)?.toDouble() ?: 0.0
                    val updated = (prev - item.quantity).coerceAtLeast(0.0)
                    tx.update(
                        pRef,
                        mapOf(
                            "currentStock" to updated,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    val stRef = bizDocRef.collection("stockTransactions").document()
                    tx.set(
                        stRef,
                        mapOf(
                            "businessId" to business.id,
                            "ownerUid" to business.ownerUid,
                            "memberUids" to business.memberUids,
                            "productId" to item.productId,
                            "productName" to item.productName.take(140),
                            "warehouseId" to warehouseId.ifBlank { null },
                            "type" to "SALE",
                            "quantityDelta" to -item.quantity,
                            "previousStock" to prev,
                            "updatedStock" to updated,
                            "referenceId" to saleRef.id,
                            "referenceNumber" to invNumber,
                            "reason" to "Sale $invNumber to $customerName",
                            "actorUid" to uid,
                            "actorName" to actorName(),
                            "createdAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                    )
                }

                if (custRef != null && custSnap != null && custSnap.exists()) {
                    val prevBal = (custSnap.get("outstandingBalance") as? Number)?.toDouble() ?: 0.0
                    val prevTotal = (custSnap.get("totalPurchases") as? Number)?.toDouble() ?: 0.0
                    tx.update(
                        custRef,
                        mapOf(
                            "outstandingBalance" to (prevBal + balanceDue),
                            "totalPurchases" to (prevTotal + grandTotal),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val itemMaps = cartItems.map {
                    mapOf(
                        "productId" to it.productId,
                        "name" to it.productName,
                        "unit" to it.unit,
                        "qty" to it.quantity,
                        "rate" to it.rate,
                        "costPrice" to it.costPrice,
                        "taxRate" to it.gstRate,
                        "total" to it.lineTotal
                    )
                }
                val summary = cartItems.joinToString(", ") { "${it.productName} x${formatQty(it.quantity)}" }.take(300)

                tx.set(
                    saleRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerUid" to business.ownerUid,
                        "memberUids" to business.memberUids,
                        "invoiceNumber" to invNumber,
                        "customerId" to customerId,
                        "customerName" to customerName.take(120),
                        "customerPhone" to customerPhone.take(20).ifBlank { null },
                        "warehouseId" to warehouseId.ifBlank { null },
                        "items" to itemMaps,
                        "itemsSummary" to summary,
                        "subtotal" to subtotal,
                        "discountAmount" to cleanDiscount,
                        "taxAmount" to taxTotal,
                        "totalAmount" to grandTotal,
                        "cogsAmount" to cogsTotal,
                        "paidAmount" to actualPaid,
                        "balanceDue" to balanceDue,
                        "paymentMethod" to paymentMethod,
                        "status" to status,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                )

                if (actualPaid > 0.0 && paymentMethod != "CREDIT") {
                    val payRef = bizDocRef.collection("payments").document()
                    tx.set(
                        payRef,
                        mapOf(
                            "businessId" to business.id,
                            "ownerUid" to business.ownerUid,
                            "memberUids" to business.memberUids,
                            "partyType" to "CUSTOMER",
                            "partyId" to customerId,
                            "partyName" to customerName.take(120),
                            "invoiceId" to saleRef.id,
                            "invoiceNumber" to invNumber,
                            "amount" to actualPaid,
                            "method" to paymentMethod,
                            "direction" to "IN",
                            "notes" to "Payment with $invNumber",
                            "actorUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val auditRef = bizDocRef.collection("auditLogs").document()
                tx.set(
                    auditRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerUid" to business.ownerUid,
                        "memberUids" to business.memberUids,
                        "actorUid" to uid,
                        "actorName" to actorName(),
                        "action" to "SALE_CREATED",
                        "entityType" to "SALE",
                        "entityId" to saleRef.id,
                        "summary" to "Invoice $invNumber for $customerName: ${formatInr(grandTotal)} ($status)",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                invNumber
            }.await()

            Result.success(invoiceNo)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun reverseSaleInvoice(business: Business, sale: SaleInvoice, targetStatus: String): Result<Unit> {
        val path = "businesses/${business.id}/sales/${sale.id}"
        return try {
            val uid = requireUserId()
            val bizDocRef = bizRef(business.id)
            val saleRef = bizDocRef.collection("sales").document(sale.id)
            val custRef = if (sale.customerId != "walk_in") bizDocRef.collection("customers").document(sale.customerId) else null

            db.runTransaction { tx ->
                val saleSnap = tx.get(saleRef)
                val currentStatus = saleSnap.getString("status") ?: "COMPLETED"
                if (currentStatus == "CANCELLED" || currentStatus == "RETURNED") {
                    throw IllegalStateException("Invoice ${sale.invoiceNumber} is already $currentStatus")
                }
                val prodSnaps = sale.items.mapNotNull { line ->
                    val pid = line["productId"] as? String ?: return@mapNotNull null
                    val qty = (line["qty"] as? Number)?.toDouble() ?: 0.0
                    val name = line["name"] as? String ?: "Item"
                    val ref = bizDocRef.collection("products").document(pid)
                    Triple(ref, tx.get(ref), Pair(qty, name))
                }
                val custSnap = custRef?.let { tx.get(it) }

                prodSnaps.forEach { (pRef, snap, qtyName) ->
                    if (snap.exists()) {
                        val prev = (snap.get("currentStock") as? Number)?.toDouble() ?: 0.0
                        val updated = prev + qtyName.first
                        tx.update(
                            pRef,
                            mapOf(
                                "currentStock" to updated,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        val stRef = bizDocRef.collection("stockTransactions").document()
                        tx.set(
                            stRef,
                            mapOf(
                                "businessId" to business.id,
                                "ownerUid" to business.ownerUid,
                                "memberUids" to business.memberUids,
                                "productId" to pRef.id,
                                "productName" to qtyName.second.take(140),
                                "type" to "RETURN",
                                "quantityDelta" to qtyName.first,
                                "previousStock" to prev,
                                "updatedStock" to updated,
                                "referenceId" to sale.id,
                                "referenceNumber" to sale.invoiceNumber,
                                "reason" to "Reversal of ${sale.invoiceNumber} ($targetStatus)",
                                "actorUid" to uid,
                                "actorName" to actorName(),
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                if (custRef != null && custSnap != null && custSnap.exists()) {
                    val prevBal = (custSnap.get("outstandingBalance") as? Number)?.toDouble() ?: 0.0
                    val newBal = (prevBal - sale.balanceDue).coerceAtLeast(0.0)
                    tx.update(
                        custRef,
                        mapOf(
                            "outstandingBalance" to newBal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.update(
                    saleRef,
                    mapOf(
                        "balanceDue" to 0.0,
                        "status" to targetStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val auditRef = bizDocRef.collection("auditLogs").document()
                tx.set(
                    auditRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerUid" to business.ownerUid,
                        "memberUids" to business.memberUids,
                        "actorUid" to uid,
                        "actorName" to actorName(),
                        "action" to "SALE_$targetStatus",
                        "entityType" to "SALE",
                        "entityId" to sale.id,
                        "summary" to "Reversed ${sale.invoiceNumber} ($targetStatus)",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun finalizePurchaseTransaction(
        business: Business,
        supplierId: String,
        supplierName: String,
        warehouseId: String,
        cartItems: List<CartLineItem>,
        discountAmount: Double,
        transportCost: Double,
        paidAmount: Double,
        paymentMethod: String
    ): Result<String> {
        var path = "businesses/${business.id}/purchases"
        return try {
            val uid = requireUserId()
            require(cartItems.isNotEmpty()) { "Add at least one item to purchase" }
            val bizDocRef = bizRef(business.id)
            val purchaseRef = bizDocRef.collection("purchases").document()
            path = purchaseRef.path
            val supRef = bizDocRef.collection("suppliers").document(supplierId)
            val purNumber = "PO-${purchaseRef.id.take(6).uppercase()}"

            db.runTransaction { tx ->
                val prodSnaps = cartItems.map { item ->
                    val ref = bizDocRef.collection("products").document(item.productId)
                    ref to tx.get(ref)
                }
                val supSnap = tx.get(supRef)

                val subtotal = cartItems.sumOf { it.lineSubtotal }
                val taxTotal = cartItems.sumOf { it.lineTax }
                val cleanDiscount = discountAmount.coerceIn(0.0, subtotal + taxTotal)
                val cleanTransport = transportCost.coerceAtLeast(0.0)
                val grandTotal = (subtotal + taxTotal + cleanTransport - cleanDiscount).coerceAtLeast(0.0)
                val actualPaid = paidAmount.coerceIn(0.0, grandTotal)
                val balanceDue = (grandTotal - actualPaid).coerceAtLeast(0.0)
                val status = when {
                    balanceDue <= 0.01 -> "PAID"
                    actualPaid > 0.0 -> "PARTIAL"
                    else -> "UNPAID"
                }

                prodSnaps.forEachIndexed { idx, (pRef, snap) ->
                    val item = cartItems[idx]
                    val prev = (snap.get("currentStock") as? Number)?.toDouble() ?: 0.0
                    val updated = prev + item.quantity
                    tx.update(
                        pRef,
                        mapOf(
                            "currentStock" to updated,
                            "purchasePrice" to item.rate,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    val stRef = bizDocRef.collection("stockTransactions").document()
                    tx.set(
                        stRef,
                        mapOf(
                            "businessId" to business.id,
                            "ownerUid" to business.ownerUid,
                            "memberUids" to business.memberUids,
                            "productId" to item.productId,
                            "productName" to item.productName.take(140),
                            "warehouseId" to warehouseId.ifBlank { null },
                            "type" to "PURCHASE",
                            "quantityDelta" to item.quantity,
                            "previousStock" to prev,
                            "updatedStock" to updated,
                            "referenceId" to purchaseRef.id,
                            "referenceNumber" to purNumber,
                            "reason" to "Purchase $purNumber from $supplierName",
                            "actorUid" to uid,
                            "actorName" to actorName(),
                            "createdAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                    )
                }

                if (supSnap.exists()) {
                    val prevBal = (supSnap.get("outstandingBalance") as? Number)?.toDouble() ?: 0.0
                    val prevSupplied = (supSnap.get("totalSupplied") as? Number)?.toDouble() ?: 0.0
                    tx.update(
                        supRef,
                        mapOf(
                            "outstandingBalance" to (prevBal + balanceDue),
                            "totalSupplied" to (prevSupplied + grandTotal),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val itemMaps = cartItems.map {
                    mapOf(
                        "productId" to it.productId,
                        "name" to it.productName,
                        "unit" to it.unit,
                        "qty" to it.quantity,
                        "rate" to it.rate,
                        "taxRate" to it.gstRate,
                        "total" to it.lineTotal
                    )
                }
                val summary = cartItems.joinToString(", ") { "${it.productName} x${formatQty(it.quantity)}" }.take(300)

                tx.set(
                    purchaseRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerUid" to business.ownerUid,
                        "memberUids" to business.memberUids,
                        "purchaseNumber" to purNumber,
                        "supplierId" to supplierId,
                        "supplierName" to supplierName.take(120),
                        "warehouseId" to warehouseId.ifBlank { null },
                        "items" to itemMaps,
                        "itemsSummary" to summary,
                        "subtotal" to subtotal,
                        "discountAmount" to cleanDiscount,
                        "taxAmount" to taxTotal,
                        "transportCost" to cleanTransport,
                        "totalAmount" to grandTotal,
                        "paidAmount" to actualPaid,
                        "balanceDue" to balanceDue,
                        "paymentMethod" to paymentMethod,
                        "status" to status,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                )

                if (actualPaid > 0.0 && paymentMethod != "CREDIT") {
                    val payRef = bizDocRef.collection("payments").document()
                    tx.set(
                        payRef,
                        mapOf(
                            "businessId" to business.id,
                            "ownerUid" to business.ownerUid,
                            "memberUids" to business.memberUids,
                            "partyType" to "SUPPLIER",
                            "partyId" to supplierId,
                            "partyName" to supplierName.take(120),
                            "invoiceId" to purchaseRef.id,
                            "invoiceNumber" to purNumber,
                            "amount" to actualPaid,
                            "method" to paymentMethod,
                            "direction" to "OUT",
                            "notes" to "Payment for $purNumber",
                            "actorUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val auditRef = bizDocRef.collection("auditLogs").document()
                tx.set(
                    auditRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerUid" to business.ownerUid,
                        "memberUids" to business.memberUids,
                        "actorUid" to uid,
                        "actorName" to actorName(),
                        "action" to "PURCHASE_CREATED",
                        "entityType" to "PURCHASE",
                        "entityId" to purchaseRef.id,
                        "summary" to "Purchase $purNumber from $supplierName: ${formatInr(grandTotal)}",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(purNumber)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordPartyPayment(
        business: Business,
        partyType: String,
        partyId: String,
        partyName: String,
        amount: Double,
        method: String,
        notes: String,
        linkedInvoiceId: String = "",
        linkedInvoiceNumber: String = ""
    ): Result<Unit> {
        val path = "businesses/${business.id}/payments"
        return try {
            val uid = requireUserId()
            require(amount > 0.0) { "Payment amount must be greater than zero" }
            val bizDocRef = bizRef(business.id)
            val partyCol = if (partyType == "CUSTOMER") "customers" else "suppliers"
            val partyRef = bizDocRef.collection(partyCol).document(partyId)
            val invCol = if (partyType == "CUSTOMER") "sales" else "purchases"
            val invRef = if (linkedInvoiceId.isNotBlank()) bizDocRef.collection(invCol).document(linkedInvoiceId) else null
            val payRef = bizDocRef.collection("payments").document()
            val auditRef = bizDocRef.collection("auditLogs").document()

            db.runTransaction { tx ->
                val partySnap = tx.get(partyRef)
                val invSnap = invRef?.let { tx.get(it) }

                if (partySnap.exists()) {
                    val prevBal = (partySnap.get("outstandingBalance") as? Number)?.toDouble() ?: 0.0
                    val newBal = (prevBal - amount).coerceAtLeast(0.0)
                    tx.update(
                        partyRef,
                        mapOf(
                            "outstandingBalance" to newBal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (invRef != null && invSnap != null && invSnap.exists()) {
                    val prevPaid = (invSnap.get("paidAmount") as? Number)?.toDouble() ?: 0.0
                    val total = (invSnap.get("totalAmount") as? Number)?.toDouble() ?: 0.0
                    val newPaid = (prevPaid + amount).coerceAtMost(total)
                    val newDue = (total - newPaid).coerceAtLeast(0.0)
                    val newStatus = if (newDue <= 0.01) {
                        if (partyType == "CUSTOMER") "COMPLETED" else "PAID"
                    } else "PARTIAL"
                    tx.update(
                        invRef,
                        mapOf(
                            "paidAmount" to newPaid,
                            "balanceDue" to newDue,
                            "status" to newStatus,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val direction = if (partyType == "CUSTOMER") "IN" else "OUT"
                tx.set(
                    payRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerUid" to business.ownerUid,
                        "memberUids" to business.memberUids,
                        "partyType" to partyType,
                        "partyId" to partyId,
                        "partyName" to partyName.take(120),
                        "invoiceId" to linkedInvoiceId.ifBlank { null },
                        "invoiceNumber" to linkedInvoiceNumber.ifBlank { null },
                        "amount" to amount,
                        "method" to method,
                        "direction" to direction,
                        "notes" to notes.take(200).ifBlank { null },
                        "actorUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                )

                tx.set(
                    auditRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerUid" to business.ownerUid,
                        "memberUids" to business.memberUids,
                        "actorUid" to uid,
                        "actorName" to actorName(),
                        "action" to "PAYMENT_$direction",
                        "entityType" to partyType,
                        "entityId" to partyId,
                        "summary" to "${if (direction == "IN") "Received" else "Paid"} ${formatInr(amount)} ($method) — $partyName",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addExpense(
        business: Business,
        title: String,
        category: String,
        amount: Double,
        method: String,
        notes: String
    ): Result<Unit> {
        val path = "businesses/${business.id}/expenses"
        return try {
            val uid = requireUserId()
            require(title.trim().isNotBlank() && amount > 0.0) { "Expense title and positive amount required" }
            val ref = bizRef(business.id).collection("expenses").document()
            ref.set(
                mapOf(
                    "businessId" to business.id,
                    "ownerUid" to business.ownerUid,
                    "memberUids" to business.memberUids,
                    "title" to title.trim().take(120),
                    "category" to category,
                    "amount" to amount,
                    "method" to method,
                    "notes" to notes.trim().take(200).ifBlank { null },
                    "actorUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addWarehouse(business: Business, name: String, code: String, city: String): Result<Unit> {
        val path = "businesses/${business.id}/warehouses"
        return try {
            requireUserId()
            require(name.trim().isNotBlank() && code.trim().isNotBlank()) { "Godown name and code are required" }
            val ref = bizRef(business.id).collection("warehouses").document()
            ref.set(
                mapOf(
                    "businessId" to business.id,
                    "ownerUid" to business.ownerUid,
                    "memberUids" to business.memberUids,
                    "name" to name.trim().take(100),
                    "code" to code.trim().uppercase().take(20),
                    "city" to city.trim().ifBlank { "Local" }.take(80),
                    "primaryLocation" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun inviteStaff(
        business: Business,
        name: String,
        email: String,
        phone: String,
        role: String
    ): Result<Unit> {
        val path = "businesses/${business.id}/staff"
        return try {
            val uid = requireUserId()
            val ref = bizRef(business.id).collection("staff").document()
            val batch = db.batch()
            batch.set(
                ref,
                mapOf(
                    "businessId" to business.id,
                    "ownerUid" to business.ownerUid,
                    "memberUids" to business.memberUids,
                    "name" to name.trim().take(100),
                    "email" to email.trim().take(150),
                    "phone" to phone.trim().take(20).ifBlank { null },
                    "role" to role,
                    "status" to "INVITED",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            )
            val auditRef = bizRef(business.id).collection("auditLogs").document()
            batch.set(
                auditRef,
                mapOf(
                    "businessId" to business.id,
                    "ownerUid" to business.ownerUid,
                    "memberUids" to business.memberUids,
                    "actorUid" to uid,
                    "actorName" to actorName(),
                    "action" to "STAFF_INVITED",
                    "entityType" to "STAFF",
                    "entityId" to ref.id,
                    "summary" to "Invited ${name.trim()} as $role (${email.trim()})",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBusinessSettings(
        business: Business,
        businessName: String,
        phone: String,
        address: String,
        gstin: String,
        preferredLanguage: String,
        multiWarehouseEnabled: Boolean
    ): Result<Unit> {
        val path = "businesses/${business.id}"
        return try {
            requireUserId()
            val updateMap = mutableMapOf<String, Any>(
                "businessName" to businessName.trim().take(120),
                "phone" to phone.trim().take(20),
                "preferredLanguage" to preferredLanguage,
                "multiWarehouseEnabled" to multiWarehouseEnabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (address.trim().isNotBlank()) updateMap["address"] = address.trim().take(300)
            if (gstin.trim().isNotBlank()) updateMap["gstin"] = gstin.trim().uppercase().take(20)
            db.document(path).update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
