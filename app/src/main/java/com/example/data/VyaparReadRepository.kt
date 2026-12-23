package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class VyaparReadRepository(
    val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun currentUserDisplayName(): String =
        auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.email?.substringBefore("@")
            ?: "Owner"

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        require(uid == userId) { "User mismatch" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { e -> handleStreamError(e, OperationType.GET, path, uid) }
        )
    }

    fun observeBusinesses(userId: String): Flow<List<Business>> = flow {
        val uid = requireUserId()
        require(uid == userId) { "User mismatch" }
        val path = "businesses"
        emitAll(
            db.collection("businesses")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { e -> handleStreamError(e, OperationType.LIST, path, uid) }
        )
    }

    fun observeWarehouses(businessId: String): Flow<List<Warehouse>> =
        observeSubcollection(businessId, "warehouses", Warehouse::class.java)

    fun observeProducts(businessId: String): Flow<List<Product>> =
        observeSubcollection(businessId, "products", Product::class.java)

    fun observeStockTransactions(businessId: String): Flow<List<StockTransaction>> =
        observeSubcollection(businessId, "stockTransactions", StockTransaction::class.java)

    fun observeCustomers(businessId: String): Flow<List<Customer>> =
        observeSubcollection(businessId, "customers", Customer::class.java)

    fun observeSuppliers(businessId: String): Flow<List<Supplier>> =
        observeSubcollection(businessId, "suppliers", Supplier::class.java)

    fun observeSales(businessId: String): Flow<List<SaleInvoice>> =
        observeSubcollection(businessId, "sales", SaleInvoice::class.java)

    fun observePurchases(businessId: String): Flow<List<PurchaseEntry>> =
        observeSubcollection(businessId, "purchases", PurchaseEntry::class.java)

    fun observePayments(businessId: String): Flow<List<PaymentRecord>> =
        observeSubcollection(businessId, "payments", PaymentRecord::class.java)

    fun observeExpenses(businessId: String): Flow<List<ExpenseRecord>> =
        observeSubcollection(businessId, "expenses", ExpenseRecord::class.java)

    fun observeStaff(businessId: String): Flow<List<StaffMember>> =
        observeSubcollection(businessId, "staff", StaffMember::class.java)

    fun observeAuditLogs(businessId: String): Flow<List<AuditLog>> =
        observeSubcollection(businessId, "auditLogs", AuditLog::class.java)

    fun observeAiMessages(businessId: String): Flow<List<AiChatMessage>> =
        observeSubcollection(businessId, "aiMessages", AiChatMessage::class.java)

    private fun <T> observeSubcollection(
        businessId: String,
        collectionName: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        if (businessId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "businesses/$businessId/$collectionName"
        emitAll(
            db.collection("businesses").document(businessId).collection(collectionName)
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { e -> handleStreamError(e, OperationType.LIST, path, uid) }
        )
    }

    private fun handleStreamError(
        error: Throwable,
        op: OperationType,
        path: String,
        uid: String
    ): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }

    suspend fun ensureUserProfile(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val email = auth.currentUser?.email?.takeIf { it.length >= 3 } ?: "user@vyaparsetu.in"
            val name = currentUserDisplayName().take(100)
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to name,
                    "email" to email,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "displayName" to name,
                        "email" to email,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createBusiness(
        businessName: String,
        ownerName: String,
        phone: String,
        address: String,
        gstin: String,
        businessType: String,
        preferredLanguage: String,
        multiWarehouseEnabled: Boolean
    ): Result<String> {
        var path = "businesses"
        return try {
            val uid = requireUserId()
            ensureUserProfile().getOrThrow()
            val email = auth.currentUser?.email.orEmpty().take(150)
            val bizRef = db.collection("businesses").document()
            path = bizRef.path
            val bizId = bizRef.id
            val memberUids = listOf(uid)
            val bizPayload = mapOf(
                "ownerUid" to uid,
                "memberUids" to memberUids,
                "businessName" to businessName.trim().take(120),
                "ownerName" to ownerName.trim().take(100),
                "phone" to phone.trim().take(20),
                "email" to email.ifBlank { null },
                "address" to address.trim().take(300).ifBlank { null },
                "gstin" to gstin.trim().uppercase().take(20).ifBlank { null },
                "businessType" to businessType.trim().take(60),
                "financialYear" to "2026-27",
                "preferredLanguage" to preferredLanguage,
                "invoicePrefix" to "VS",
                "nextInvoiceNumber" to 1L,
                "multiWarehouseEnabled" to multiWarehouseEnabled,
                "subscriptionPlan" to "TRIAL",
                "subscriptionStatus" to "TRIAL",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            bizRef.set(bizPayload).await()

            val batch = db.batch()
            val whRef = bizRef.collection("warehouses").document()
            batch.set(
                whRef,
                mapOf(
                    "businessId" to bizId,
                    "ownerUid" to uid,
                    "memberUids" to memberUids,
                    "name" to "Main Godown",
                    "code" to "MAIN",
                    "city" to (address.trim().ifBlank { "Varanasi" }).take(80),
                    "primaryLocation" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val staffRef = bizRef.collection("staff").document(uid)
            batch.set(
                staffRef,
                mapOf(
                    "businessId" to bizId,
                    "ownerUid" to uid,
                    "memberUids" to memberUids,
                    "name" to ownerName.trim().take(100),
                    "email" to email.ifBlank { "owner@vyaparsetu.in" },
                    "phone" to phone.trim().take(20),
                    "role" to "OWNER",
                    "status" to "ACTIVE",
                    "staffUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val userRef = db.collection("users").document(uid)
            batch.update(
                userRef,
                mapOf(
                    "activeBusinessId" to bizId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val auditRef = bizRef.collection("auditLogs").document()
            batch.set(
                auditRef,
                mapOf(
                    "businessId" to bizId,
                    "ownerUid" to uid,
                    "memberUids" to memberUids,
                    "actorUid" to uid,
                    "actorName" to ownerName.trim().take(100),
                    "action" to "BUSINESS_CREATED",
                    "entityType" to "BUSINESS",
                    "entityId" to bizId,
                    "summary" to "Created business ${businessName.trim()}",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(bizId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveAiMessage(
        business: Business,
        role: String,
        text: String,
        actionType: String = "",
        actionSummary: String = "",
        executed: Boolean = false
    ): Result<String> {
        var path = "businesses/${business.id}/aiMessages"
        return try {
            requireUserId()
            val ref = db.collection("businesses").document(business.id).collection("aiMessages").document()
            path = ref.path
            val payload = mapOf(
                "businessId" to business.id,
                "ownerUid" to business.ownerUid,
                "memberUids" to business.memberUids,
                "role" to role,
                "text" to text.take(4000).ifBlank { "..." },
                "actionType" to actionType.take(60).ifBlank { null },
                "actionSummary" to actionSummary.take(500).ifBlank { null },
                "executed" to executed,
                "createdAt" to FieldValue.serverTimestamp()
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

    suspend fun markAiMessageExecuted(businessId: String, messageId: String, summary: String): Result<Unit> {
        val path = "businesses/$businessId/aiMessages/$messageId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "executed" to true,
                    "actionSummary" to summary.take(500)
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
}
