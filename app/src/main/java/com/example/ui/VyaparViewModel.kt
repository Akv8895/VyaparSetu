package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.CsvProductRow
import com.example.core.formatInr
import com.example.core.formatQty
import com.example.data.*
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Calendar

enum class DateRangeFilter(val label: String) {
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    THIS_WEEK("This Week"),
    THIS_MONTH("This Month"),
    THIS_FY("This FY")
}

sealed interface AppBootstrapState {
    data object Loading : AppBootstrapState
    data object NeedsBusinessOnboarding : AppBootstrapState
    data class Ready(val business: Business) : AppBootstrapState
    data class Error(val message: String) : AppBootstrapState
}

sealed interface PendingAiAction {
    data class CreateSalePreview(
        val customer: Customer?,
        val customerDisplayName: String,
        val product: Product,
        val quantity: Double,
        val rate: Double,
        val gstAmount: Double,
        val totalAmount: Double,
        val paymentMethod: String,
        val paidAmount: Double,
        val stockOk: Boolean
    ) : PendingAiAction

    data class CreatePurchasePreview(
        val supplier: Supplier,
        val product: Product,
        val quantity: Double,
        val rate: Double,
        val gstAmount: Double,
        val totalAmount: Double,
        val paymentMethod: String,
        val paidAmount: Double
    ) : PendingAiAction

    data class RecordPaymentPreview(
        val partyType: String,
        val partyId: String,
        val partyName: String,
        val amount: Double,
        val method: String
    ) : PendingAiAction

    data class WhatsAppReminderPreview(
        val partyName: String,
        val phone: String,
        val message: String
    ) : PendingAiAction
}

sealed interface AiRunState {
    data object Idle : AiRunState
    data object Thinking : AiRunState
    data class Error(val message: String) : AiRunState
}

data class DashboardMetrics(
    val periodSales: Double = 0.0,
    val periodPurchases: Double = 0.0,
    val grossProfit: Double = 0.0,
    val operatingExpenses: Double = 0.0,
    val netProfit: Double = 0.0,
    val inventoryValuation: Double = 0.0,
    val customerReceivables: Double = 0.0,
    val supplierPayables: Double = 0.0,
    val totalCashIn: Double = 0.0,
    val lowStockProducts: List<Product> = emptyList(),
    val topSellingProducts: List<Pair<String, Double>> = emptyList(),
    val slowMovingProducts: List<Product> = emptyList(),
    val salesTrendPoints: List<Pair<String, Double>> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class VyaparViewModel(
    private val readRepo: VyaparReadRepository,
    private val txRepo: VyaparTransactionRepository,
    private val aiRepo: AiAssistantRepository,
    val currentUserId: String
) : ViewModel() {

    private val _selectedBusinessId = MutableStateFlow<String?>(null)
    private val _dateFilter = MutableStateFlow(DateRangeFilter.THIS_MONTH)
    val dateFilter: StateFlow<DateRangeFilter> = _dateFilter.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    private val _aiRunState = MutableStateFlow<AiRunState>(AiRunState.Idle)
    val aiRunState: StateFlow<AiRunState> = _aiRunState.asStateFlow()

    private val _pendingAiAction = MutableStateFlow<PendingAiAction?>(null)
    val pendingAiAction: StateFlow<PendingAiAction?> = _pendingAiAction.asStateFlow()

    init {
        viewModelScope.launch {
            readRepo.ensureUserProfile()
        }
    }

    private fun <T> Flow<List<T>>.unwrapFirestoreErrors(fallbackError: String): Flow<Result<List<T>>> =
        this.map<List<T>, Result<List<T>>> { Result.success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                emit(Result.failure(fsError ?: error))
            }

    val businessesResult: StateFlow<Result<List<Business>>?> = readRepo.observeBusinesses(currentUserId)
        .unwrapFirestoreErrors("Failed to load businesses")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val bootstrapState: StateFlow<AppBootstrapState> = combine(
        businessesResult,
        _selectedBusinessId
    ) { res, selectedId ->
        when {
            res == null -> AppBootstrapState.Loading
            res.isFailure -> AppBootstrapState.Error(
                res.exceptionOrNull()?.localizedMessage ?: "Failed to connect to VyaparSetu workspace."
            )
            else -> {
                val list = res.getOrNull().orEmpty()
                if (list.isEmpty()) {
                    AppBootstrapState.NeedsBusinessOnboarding
                } else {
                    val active = list.firstOrNull { it.id == selectedId } ?: list.first()
                    AppBootstrapState.Ready(active)
                }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppBootstrapState.Loading)

    private val activeBusinessFlow: Flow<Business?> = bootstrapState.map {
        (it as? AppBootstrapState.Ready)?.business
    }.distinctUntilChangedBy { it?.id }

    private fun <T> observeActive(loader: (String) -> Flow<List<T>>): StateFlow<List<T>> =
        activeBusinessFlow.flatMapLatest { biz ->
            if (biz == null) flowOf(emptyList())
            else loader(biz.id).catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                Log.w("VyaparVM", "Stream error", fsError ?: error)
                emit(emptyList())
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val warehouses: StateFlow<List<Warehouse>> = observeActive { readRepo.observeWarehouses(it) }
    val products: StateFlow<List<Product>> = observeActive { readRepo.observeProducts(it) }
    val stockTransactions: StateFlow<List<StockTransaction>> = observeActive { readRepo.observeStockTransactions(it) }
    val customers: StateFlow<List<Customer>> = observeActive { readRepo.observeCustomers(it) }
    val suppliers: StateFlow<List<Supplier>> = observeActive { readRepo.observeSuppliers(it) }
    val sales: StateFlow<List<SaleInvoice>> = observeActive { readRepo.observeSales(it) }
    val purchases: StateFlow<List<PurchaseEntry>> = observeActive { readRepo.observePurchases(it) }
    val payments: StateFlow<List<PaymentRecord>> = observeActive { readRepo.observePayments(it) }
    val expenses: StateFlow<List<ExpenseRecord>> = observeActive { readRepo.observeExpenses(it) }
    val staff: StateFlow<List<StaffMember>> = observeActive { readRepo.observeStaff(it) }
    val auditLogs: StateFlow<List<AuditLog>> = observeActive { readRepo.observeAuditLogs(it) }
    val aiMessages: StateFlow<List<AiChatMessage>> = observeActive { readRepo.observeAiMessages(it) }

    val dashboardMetrics: StateFlow<DashboardMetrics> = combine(
        _dateFilter,
        products,
        sales,
        purchases,
        customers,
        suppliers,
        expenses,
        payments
    ) { arr ->
        val filter = arr[0] as DateRangeFilter
        @Suppress("UNCHECKED_CAST")
        val prods = (arr[1] as List<Product>).filter { !it.archived }
        @Suppress("UNCHECKED_CAST")
        val allSales = arr[2] as List<SaleInvoice>
        @Suppress("UNCHECKED_CAST")
        val allPurchases = arr[3] as List<PurchaseEntry>
        @Suppress("UNCHECKED_CAST")
        val allCustomers = arr[4] as List<Customer>
        @Suppress("UNCHECKED_CAST")
        val allSuppliers = arr[5] as List<Supplier>
        @Suppress("UNCHECKED_CAST")
        val allExpenses = arr[6] as List<ExpenseRecord>
        @Suppress("UNCHECKED_CAST")
        val allPayments = arr[7] as List<PaymentRecord>

        computeDashboardMetrics(
            filter, prods, allSales, allPurchases, allCustomers, allSuppliers, allExpenses, allPayments
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DashboardMetrics())

    fun setDateFilter(filter: DateRangeFilter) {
        _dateFilter.value = filter
    }

    fun selectBusiness(businessId: String) {
        _selectedBusinessId.value = businessId
    }

    private fun currentBusiness(): Business? =
        (bootstrapState.value as? AppBootstrapState.Ready)?.business

    fun notify(msg: String) {
        _snackbarMessage.tryEmit(msg)
    }

    fun createBusiness(
        businessName: String,
        ownerName: String,
        phone: String,
        address: String,
        gstin: String,
        businessType: String,
        preferredLanguage: String,
        multiWarehouseEnabled: Boolean
    ) {
        viewModelScope.launch {
            val res = readRepo.createBusiness(
                businessName, ownerName, phone, address, gstin,
                businessType, preferredLanguage, multiWarehouseEnabled
            )
            res.onSuccess { id ->
                _selectedBusinessId.value = id
                notify("Business '$businessName' ready!")
            }.onFailure { e ->
                notify(e.localizedMessage ?: "Failed to create business")
            }
        }
    }

    fun createProduct(
        name: String, sku: String, barcode: String, category: String, brand: String,
        unit: String, purchasePrice: Double, sellingPrice: Double, wholesalePrice: Double,
        gstRate: Double, openingStock: Double, minStockLevel: Double,
        warehouseId: String, batchNumber: String, expiryDate: String
    ) {
        val biz = currentBusiness() ?: return
        viewModelScope.launch {
            txRepo.createProduct(
                biz, name, sku, barcode, category, brand, unit,
                purchasePrice, sellingPrice, wholesalePrice, gstRate,
                openingStock, minStockLevel, warehouseId, batchNumber, expiryDate
            ).onSuccess {
                notify("Product '$name' added")
            }.onFailure {
                notify(it.localizedMessage ?: "Failed to add product")
            }
        }
    }

    fun importProductsCsv(rows: List<CsvProductRow>) {
        val biz = currentBusiness() ?: return
        val whId = warehouses.value.firstOrNull { it.primaryLocation }?.id.orEmpty()
        viewModelScope.launch {
            txRepo.bulkImportProducts(biz, rows, whId)
                .onSuccess { count -> notify("Imported $count products successfully") }
                .onFailure { notify(it.localizedMessage ?: "CSV import failed") }
        }
    }

    fun adjustStock(product: Product, delta: Double, type: String, reason: String, targetWhId: String? = null) {
        val biz = currentBusiness() ?: return
        viewModelScope.launch {
            txRepo.adjustStock(biz, product, delta, type, reason, targetWhId)
                .onSuccess { notify("Stock updated for ${product.name}") }
                .onFailure { notify(it.localizedMessage ?: "Stock update failed") }
        }
    }

    fun toggleArchiveProduct(product: Product) {
        val biz = currentBusiness() ?: return
        viewModelScope.launch {
            txRepo.toggleArchiveProduct(biz, product)
                .onSuccess { notify(if (product.archived) "Product restored" else "Product archived") }
                .onFailure { notify(it.localizedMessage ?: "Action failed") }
        }
    }

    fun createCustomer(name: String, businessName: String, phone: String, address: String, gstin: String, creditLimit: Double) {
        val biz = currentBusiness() ?: return
        viewModelScope.launch {
            txRepo.createCustomer(biz, name, businessName, phone, address, gstin, creditLimit)
                .onSuccess { notify("Customer '$name' saved") }
                .onFailure { notify(it.localizedMessage ?: "Failed to save customer") }
        }
    }

    fun createSupplier(name: String, businessName: String, phone: String, address: String, gstin: String) {
        val biz = currentBusiness() ?: return
        viewModelScope.launch {
            txRepo.createSupplier(biz, name, businessName, phone, address, gstin)
                .onSuccess { notify("Supplier '$name' saved") }
                .onFailure { notify(it.localizedMessage ?: "Failed to save supplier") }
        }
    }

    fun createSale(
        customerId: String, customerName: String, customerPhone: String,
        warehouseId: String, items: List<CartLineItem>, discount: Double,
        paidAmount: Double, paymentMethod: String, onSuccess: () -> Unit = {}
    ) {
        val biz = currentBusiness() ?: return
        viewModelScope.launch {
            txRepo.finalizeSaleTransaction(
                biz, customerId, customerName, customerPhone, warehouseId,
                items, discount, paidAmount, paymentMethod
            ).onSuccess { inv ->
                notify("Invoice $inv created!")
                onSuccess()
            }.onFailure {
                notify(it.localizedMessage ?: "Sale failed")
            }
        }
    }

    fun reverseSale(sale: SaleInvoice, targetStatus: String) {
        val biz = currentBusiness() ?: return
        viewModelScope.launch {
            txRepo.reverseSaleInvoice(biz, sale, targetStatus)
                .onSuccess { notify("Invoice ${sale.invoiceNumber} marked $targetStatus") }
                .onFailure { notify(it.localizedMessage ?: "Reversal failed") }
        }
    }

    fun createPurchase(
        supplierId: String, supplierName: String, warehouseId: String,
        items: List<CartLineItem>, discount: Double, transportCost: Double,
        paidAmount: Double, paymentMethod: String, onSuccess: () -> Unit = {}
    ) {
        val biz = currentBusiness() ?: return
        viewModelScope.launch {
            txRepo.finalizePurchaseTransaction(
                biz, supplierId, supplierName, warehouseId, items,
                discount, transportCost, paidAmount, paymentMethod
            ).onSuccess { po ->
                notify("Purchase $po recorded & stock updated!")
                onSuccess()
            }.onFailure {
                notify(it.localizedMessage ?: "Purchase failed")
            }
        }
    }

    fun recordPayment(
        partyType: String, partyId: String, partyName: String,
        amount: Double, method: String, notes: String,
        linkedInvoiceId: String = "", linkedInvoiceNumber: String = ""
    ) {
        val biz = currentBusiness() ?: return
        viewModelScope.launch {
            txRepo.recordPartyPayment(
                biz, partyType, partyId, partyName, amount, method, notes,
                linkedInvoiceId, linkedInvoiceNumber
            ).onSuccess {
                notify("Payment of ${formatInr(amount)} recorded for $partyName")
            }.onFailure {
                notify(it.localizedMessage ?: "Payment failed")
            }
        }
    }

    fun addExpense(title: String, category: String, amount: Double, method: String, notes: String) {
        val biz = currentBusiness() ?: return
        viewModelScope.launch {
            txRepo.addExpense(biz, title, category, amount, method, notes)
                .onSuccess { notify("Expense recorded") }
                .onFailure { notify(it.localizedMessage ?: "Failed to record expense") }
        }
    }

    fun addWarehouse(name: String, code: String, city: String) {
        val biz = currentBusiness() ?: return
        viewModelScope.launch {
            txRepo.addWarehouse(biz, name, code, city)
                .onSuccess { notify("Godown '$name' added") }
                .onFailure { notify(it.localizedMessage ?: "Failed to add godown") }
        }
    }

    fun inviteStaff(name: String, email: String, phone: String, role: String) {
        val biz = currentBusiness() ?: return
        viewModelScope.launch {
            txRepo.inviteStaff(biz, name, email, phone, role)
                .onSuccess { notify("Staff invite recorded for $name ($role)") }
                .onFailure { notify(it.localizedMessage ?: "Failed to invite staff") }
        }
    }

    fun updateBusinessSettings(
        businessName: String, phone: String, address: String, gstin: String,
        preferredLanguage: String, multiWarehouseEnabled: Boolean
    ) {
        val biz = currentBusiness() ?: return
        viewModelScope.launch {
            txRepo.updateBusinessSettings(
                biz, businessName, phone, address, gstin, preferredLanguage, multiWarehouseEnabled
            ).onSuccess {
                notify("Business settings updated")
            }.onFailure {
                notify(it.localizedMessage ?: "Update failed")
            }
        }
    }

    // --- AI Business Assistant (Voice + Text -> Structured Preview -> Confirmed Execution) ---

    fun sendAiCommand(query: String) {
        val biz = currentBusiness() ?: return
        val trimmed = query.trim()
        if (trimmed.isBlank()) return

        viewModelScope.launch {
            _aiRunState.value = AiRunState.Thinking
            _pendingAiAction.value = null
            readRepo.saveAiMessage(biz, "USER", trimmed)

            try {
                val parsed = aiRepo.analyzeCommand(
                    userQuery = trimmed,
                    businessName = biz.businessName,
                    preferredLang = biz.preferredLanguage,
                    products = products.value,
                    customers = customers.value,
                    suppliers = suppliers.value,
                    sales = sales.value,
                    purchases = purchases.value,
                    expenses = expenses.value
                )

                val preview = buildPendingAction(parsed)
                _pendingAiAction.value = preview
                val displayMsg = parsed.missingDetailsPrompt?.takeIf { parsed.intent == "NEED_CLARIFICATION" }
                    ?: parsed.replyText

                readRepo.saveAiMessage(
                    business = biz,
                    role = "ASSISTANT",
                    text = displayMsg,
                    actionType = parsed.intent,
                    actionSummary = preview?.let { describePendingAction(it) }.orEmpty(),
                    executed = false
                )
                _aiRunState.value = AiRunState.Idle
            } catch (e: TimeoutCancellationException) {
                _aiRunState.value = AiRunState.Error("AI request timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("VyaparVM", "AI command failed", e)
                _aiRunState.value = AiRunState.Error(e.localizedMessage ?: "AI Assistant error")
            }
        }
    }

    private fun buildPendingAction(parsed: AiParsedCommand): PendingAiAction? {
        val activeProducts = products.value.filter { !it.archived }
        return when (parsed.intent) {
            "CREATE_SALE" -> {
                val prod = parsed.productName?.let { name ->
                    activeProducts.firstOrNull { it.name.contains(name, ignoreCase = true) || name.contains(it.name, ignoreCase = true) }
                } ?: return null
                val qty = parsed.quantity?.takeIf { it > 0 } ?: return null
                val rate = parsed.unitPrice?.takeIf { it > 0 } ?: prod.wholesalePrice.takeIf { it > 0 } ?: prod.sellingPrice
                val cust = parsed.partyName?.let { cname ->
                    customers.value.firstOrNull { it.name.contains(cname, ignoreCase = true) || cname.contains(it.name, ignoreCase = true) }
                }
                val method = parsed.paymentMethod?.uppercase()?.takeIf {
                    it in listOf("CASH", "UPI", "BANK_TRANSFER", "CREDIT")
                } ?: if (cust != null) "CREDIT" else "CASH"
                val sub = qty * rate
                val tax = sub * (prod.gstRate / 100.0)
                val total = sub + tax
                val paid = if (method == "CREDIT") 0.0 else total
                PendingAiAction.CreateSalePreview(
                    customer = cust,
                    customerDisplayName = cust?.name ?: parsed.partyName ?: "Walk-in Customer",
                    product = prod,
                    quantity = qty,
                    rate = rate,
                    gstAmount = tax,
                    totalAmount = total,
                    paymentMethod = method,
                    paidAmount = paid,
                    stockOk = prod.currentStock >= qty
                )
            }
            "CREATE_PURCHASE" -> {
                val prod = parsed.productName?.let { name ->
                    activeProducts.firstOrNull { it.name.contains(name, ignoreCase = true) || name.contains(it.name, ignoreCase = true) }
                } ?: return null
                val sup = parsed.partyName?.let { sname ->
                    suppliers.value.firstOrNull { it.name.contains(sname, ignoreCase = true) || sname.contains(it.name, ignoreCase = true) }
                } ?: suppliers.value.firstOrNull() ?: return null
                val qty = parsed.quantity?.takeIf { it > 0 } ?: return null
                val rate = parsed.unitPrice?.takeIf { it > 0 } ?: prod.purchasePrice
                val method = parsed.paymentMethod?.uppercase()?.takeIf {
                    it in listOf("CASH", "UPI", "BANK_TRANSFER", "CREDIT")
                } ?: "CASH"
                val sub = qty * rate
                val tax = sub * (prod.gstRate / 100.0)
                val total = sub + tax
                val paid = if (method == "CREDIT") 0.0 else total
                PendingAiAction.CreatePurchasePreview(
                    supplier = sup,
                    product = prod,
                    quantity = qty,
                    rate = rate,
                    gstAmount = tax,
                    totalAmount = total,
                    paymentMethod = method,
                    paidAmount = paid
                )
            }
            "RECORD_PAYMENT" -> {
                val amt = parsed.amount?.takeIf { it > 0 } ?: return null
                val pname = parsed.partyName ?: return null
                val cust = customers.value.firstOrNull { it.name.contains(pname, ignoreCase = true) }
                val sup = suppliers.value.firstOrNull { it.name.contains(pname, ignoreCase = true) }
                val (type, id, resolvedName) = when {
                    cust != null -> Triple("CUSTOMER", cust.id, cust.name)
                    sup != null -> Triple("SUPPLIER", sup.id, sup.name)
                    else -> return null
                }
                val method = parsed.paymentMethod?.uppercase()?.takeIf {
                    it in listOf("CASH", "UPI", "BANK_TRANSFER")
                } ?: "CASH"
                PendingAiAction.RecordPaymentPreview(type, id, resolvedName, amt, method)
            }
            "WHATSAPP_REMINDER" -> {
                val pname = parsed.partyName ?: return null
                val cust = customers.value.firstOrNull { it.name.contains(pname, ignoreCase = true) } ?: return null
                val msg = "Namaste ${cust.name} ji, ${currentBusiness()?.businessName ?: "VyaparSetu"} ki taraf se reminder: aapka pending udhaar ${formatInr(cust.outstandingBalance)} hai. Kripya jald bhugtan karein. Dhanyavaad!"
                PendingAiAction.WhatsAppReminderPreview(cust.name, cust.phone, msg)
            }
            else -> null
        }
    }

    private fun describePendingAction(action: PendingAiAction): String = when (action) {
        is PendingAiAction.CreateSalePreview ->
            "Sale: ${action.product.name} x${formatQty(action.quantity)} to ${action.customerDisplayName} = ${formatInr(action.totalAmount)} (${action.paymentMethod})"
        is PendingAiAction.CreatePurchasePreview ->
            "Purchase: ${action.product.name} x${formatQty(action.quantity)} from ${action.supplier.name} = ${formatInr(action.totalAmount)}"
        is PendingAiAction.RecordPaymentPreview ->
            "Payment (${action.partyType}): ${formatInr(action.amount)} (${action.method}) — ${action.partyName}"
        is PendingAiAction.WhatsAppReminderPreview ->
            "WhatsApp Reminder to ${action.partyName}"
    }

    fun confirmPendingAiAction(onWhatsAppShare: (String, String) -> Unit) {
        val action = _pendingAiAction.value ?: return
        val biz = currentBusiness() ?: return
        val whId = warehouses.value.firstOrNull { it.primaryLocation }?.id.orEmpty()

        when (action) {
            is PendingAiAction.CreateSalePreview -> {
                if (!action.stockOk) {
                    notify("Insufficient stock for ${action.product.name}")
                    return
                }
                val item = CartLineItem(
                    productId = action.product.id,
                    productName = action.product.name,
                    unit = action.product.unit,
                    quantity = action.quantity,
                    rate = action.rate,
                    costPrice = action.product.purchasePrice,
                    gstRate = action.product.gstRate
                )
                createSale(
                    customerId = action.customer?.id ?: "walk_in",
                    customerName = action.customerDisplayName,
                    customerPhone = action.customer?.phone.orEmpty(),
                    warehouseId = whId,
                    items = listOf(item),
                    discount = 0.0,
                    paidAmount = action.paidAmount,
                    paymentMethod = action.paymentMethod
                ) {
                    _pendingAiAction.value = null
                    viewModelScope.launch {
                        readRepo.saveAiMessage(biz, "ASSISTANT", "Confirmed & executed: ${describePendingAction(action)}", executed = true)
                    }
                }
            }
            is PendingAiAction.CreatePurchasePreview -> {
                val item = CartLineItem(
                    productId = action.product.id,
                    productName = action.product.name,
                    unit = action.product.unit,
                    quantity = action.quantity,
                    rate = action.rate,
                    costPrice = action.rate,
                    gstRate = action.product.gstRate
                )
                createPurchase(
                    supplierId = action.supplier.id,
                    supplierName = action.supplier.name,
                    warehouseId = whId,
                    items = listOf(item),
                    discount = 0.0,
                    transportCost = 0.0,
                    paidAmount = action.paidAmount,
                    paymentMethod = action.paymentMethod
                ) {
                    _pendingAiAction.value = null
                    viewModelScope.launch {
                        readRepo.saveAiMessage(biz, "ASSISTANT", "Confirmed & executed: ${describePendingAction(action)}", executed = true)
                    }
                }
            }
            is PendingAiAction.RecordPaymentPreview -> {
                recordPayment(
                    partyType = action.partyType,
                    partyId = action.partyId,
                    partyName = action.partyName,
                    amount = action.amount,
                    method = action.method,
                    notes = "Recorded via VyaparSetu AI"
                )
                _pendingAiAction.value = null
                viewModelScope.launch {
                    readRepo.saveAiMessage(biz, "ASSISTANT", "Confirmed & recorded: ${describePendingAction(action)}", executed = true)
                }
            }
            is PendingAiAction.WhatsAppReminderPreview -> {
                onWhatsAppShare(action.phone, action.message)
                _pendingAiAction.value = null
            }
        }
    }

    fun dismissPendingAiAction() {
        _pendingAiAction.value = null
    }

    private fun computeDashboardMetrics(
        filter: DateRangeFilter,
        prods: List<Product>,
        allSales: List<SaleInvoice>,
        allPurchases: List<PurchaseEntry>,
        allCustomers: List<Customer>,
        allSuppliers: List<Supplier>,
        allExpenses: List<ExpenseRecord>,
        allPayments: List<PaymentRecord>
    ): DashboardMetrics {
        val (startMs, endMs) = dateBounds(filter)
        fun Timestamp?.inRange(): Boolean {
            val ms = this?.toDate()?.time ?: System.currentTimeMillis()
            return ms in startMs..endMs
        }

        val validSales = allSales.filter { it.status != "CANCELLED" && it.status != "RETURNED" && it.createdAt.inRange() }
        val validPurchases = allPurchases.filter { it.status != "RETURNED" && it.createdAt.inRange() }
        val periodExpenses = allExpenses.filter { it.createdAt.inRange() }
        val periodCashIn = allPayments.filter { it.direction == "IN" && it.createdAt.inRange() }.sumOf { it.amount }

        val periodSales = validSales.sumOf { it.totalAmount }
        val periodCogs = validSales.sumOf { it.cogsAmount }
        val gross = periodSales - periodCogs
        val opEx = periodExpenses.sumOf { it.amount }
        val net = gross - opEx

        val inventoryVal = prods.sumOf { it.currentStock * it.purchasePrice }
        val lowStock = prods.filter { it.currentStock <= it.minStockLevel }.sortedBy { it.currentStock }

        val qtyByProduct = mutableMapOf<String, Double>()
        validSales.forEach { sale ->
            sale.items.forEach { line ->
                val name = line["name"] as? String ?: "Item"
                val qty = (line["qty"] as? Number)?.toDouble() ?: 0.0
                qtyByProduct[name] = (qtyByProduct[name] ?: 0.0) + qty
            }
        }
        val topSelling = qtyByProduct.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value }
        val soldNames = qtyByProduct.keys
        val slowMoving = prods.filter { it.currentStock > 0 && it.name !in soldNames }.take(5)

        val trend = validSales.groupBy { s ->
            val cal = Calendar.getInstance().apply { time = s.createdAt?.toDate() ?: java.util.Date() }
            "${cal.get(Calendar.DAY_OF_MONTH)}/${cal.get(Calendar.MONTH) + 1}"
        }.entries.toList().takeLast(7).map { it.key to it.value.sumOf { s -> s.totalAmount } }

        return DashboardMetrics(
            periodSales = periodSales,
            periodPurchases = validPurchases.sumOf { it.totalAmount },
            grossProfit = gross,
            operatingExpenses = opEx,
            netProfit = net,
            inventoryValuation = inventoryVal,
            customerReceivables = allCustomers.sumOf { it.outstandingBalance },
            supplierPayables = allSuppliers.sumOf { it.outstandingBalance },
            totalCashIn = periodCashIn,
            lowStockProducts = lowStock,
            topSellingProducts = topSelling,
            slowMovingProducts = slowMoving,
            salesTrendPoints = trend
        )
    }

    private fun dateBounds(filter: DateRangeFilter): Pair<Long, Long> {
        val now = Calendar.getInstance()
        val end = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        val startCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        return when (filter) {
            DateRangeFilter.TODAY -> startCal.timeInMillis to end
            DateRangeFilter.YESTERDAY -> {
                startCal.add(Calendar.DAY_OF_YEAR, -1)
                val yEnd = startCal.timeInMillis + 86_399_999L
                startCal.timeInMillis to yEnd
            }
            DateRangeFilter.THIS_WEEK -> {
                startCal.set(Calendar.DAY_OF_WEEK, startCal.firstDayOfWeek)
                startCal.timeInMillis to end
            }
            DateRangeFilter.THIS_MONTH -> {
                startCal.set(Calendar.DAY_OF_MONTH, 1)
                startCal.timeInMillis to end
            }
            DateRangeFilter.THIS_FY -> {
                val month = now.get(Calendar.MONTH)
                val fyYear = if (month < Calendar.APRIL) now.get(Calendar.YEAR) - 1 else now.get(Calendar.YEAR)
                startCal.set(fyYear, Calendar.APRIL, 1)
                startCal.timeInMillis to end
            }
        }
    }
}
