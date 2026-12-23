package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.signOut
import com.example.core.formatInr
import com.example.core.formatQty
import com.example.core.shareTextOnWhatsApp
import com.example.data.*
import com.example.ui.theme.*
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

enum class VyaparTab(
    val label: String,
    val icon: ImageVector,
    val isPrimaryBottomNav: Boolean
) {
    DASHBOARD("Home", Icons.Rounded.Dashboard, true),
    INVENTORY("Stock", Icons.Rounded.Inventory2, true),
    SALES("Sales", Icons.Rounded.ReceiptLong, true),
    UDHAAR("Udhaar", Icons.Rounded.AccountBalanceWallet, true),
    AI_SAHAYAK("Sahayak", Icons.Rounded.AutoAwesome, true),
    PURCHASES("Purchases", Icons.Rounded.LocalShipping, false),
    REPORTS("Accounts", Icons.Rounded.Assessment, false),
    SETTINGS("Settings", Icons.Rounded.Settings, false)
}

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun VyaparAppRoot() {
    val currentUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            val viewModel: VyaparViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = this[APPLICATION_KEY]!!
                        val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                        VyaparViewModel(
                            readRepo = VyaparReadRepository(db),
                            txRepo = VyaparTransactionRepository(db),
                            aiRepo = AiAssistantRepository(),
                            currentUserId = user.uid
                        )
                    }
                }
            )
            VyaparWorkspaceHost(viewModel = viewModel, user = user)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VyaparWorkspaceHost(
    viewModel: VyaparViewModel,
    user: FirebaseUser
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val bootstrapState by viewModel.bootstrapState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val performSignOut: () -> Unit = {
        signOut(credentialManager = credentialManager, scope = scope)
    }

    when (val state = bootstrapState) {
        is AppBootstrapState.Loading -> {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing
            ) { padding ->
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "Opening your VyaparSetu workspace...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        is AppBootstrapState.Error -> {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing
            ) { padding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = AlertRed,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Unable to load business workspace", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(18.dp))
                    OutlinedButton(onClick = performSignOut) {
                        Text("Sign Out & Switch Account")
                    }
                }
            }
        }

        is AppBootstrapState.NeedsBusinessOnboarding -> {
            BusinessOnboardingScreen(
                defaultOwnerName = user.displayName ?: "Shop Owner",
                onCreateBusiness = viewModel::createBusiness,
                onSignOut = performSignOut
            )
        }

        is AppBootstrapState.Ready -> {
            VyaparMainShell(
                business = state.business,
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                onSignOut = performSignOut
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VyaparMainShell(
    business: Business,
    viewModel: VyaparViewModel,
    snackbarHostState: SnackbarHostState,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    var currentTab by remember { mutableStateOf(VyaparTab.DASHBOARD) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showAlertsSheet by remember { mutableStateOf(false) }

    var triggerAddProduct by remember { mutableStateOf(false) }
    var triggerNewSale by remember { mutableStateOf(false) }
    var triggerNewPurchase by remember { mutableStateOf(false) }
    var triggerCollectPayment by remember { mutableStateOf(false) }

    val dateFilter by viewModel.dateFilter.collectAsStateWithLifecycle()
    val metrics by viewModel.dashboardMetrics.collectAsStateWithLifecycle()
    val warehouses by viewModel.warehouses.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val stockTransactions by viewModel.stockTransactions.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val suppliers by viewModel.suppliers.collectAsStateWithLifecycle()
    val sales by viewModel.sales.collectAsStateWithLifecycle()
    val purchases by viewModel.purchases.collectAsStateWithLifecycle()
    val payments by viewModel.payments.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    val staff by viewModel.staff.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val aiMessages by viewModel.aiMessages.collectAsStateWithLifecycle()
    val aiRunState by viewModel.aiRunState.collectAsStateWithLifecycle()
    val pendingAiAction by viewModel.pendingAiAction.collectAsStateWithLifecycle()

    BackHandler(enabled = currentTab != VyaparTab.DASHBOARD) {
        currentTab = VyaparTab.DASHBOARD
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                if (!useRail && currentTab != VyaparTab.DASHBOARD) {
                    TopAppBar(
                        title = {
                            Text(
                                text = currentTab.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = { currentTab = VyaparTab.DASHBOARD }) {
                                Icon(Icons.Rounded.ArrowBackIosNew, contentDescription = "Back to Home")
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { currentTab = VyaparTab.PURCHASES },
                                modifier = Modifier.testTag("topbar_purchases")
                            ) {
                                Icon(Icons.Rounded.LocalShipping, contentDescription = "Purchases")
                            }
                            IconButton(
                                onClick = { currentTab = VyaparTab.REPORTS },
                                modifier = Modifier.testTag("topbar_reports")
                            ) {
                                Icon(Icons.Rounded.Assessment, contentDescription = "Accounts & Reports")
                            }
                            IconButton(
                                onClick = { showMoreSheet = true },
                                modifier = Modifier.testTag("topbar_more")
                            ) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "More modules")
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        VyaparTab.entries.filter { it.isPrimaryBottomNav }.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                        NavigationBarItem(
                            selected = !currentTab.isPrimaryBottomNav,
                            onClick = { showMoreSheet = true },
                            icon = { Icon(Icons.Rounded.GridView, contentDescription = "More") },
                            label = { Text("More", maxLines = 1) },
                            modifier = Modifier.testTag("nav_more")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        header = {
                            IconButton(
                                onClick = { showAlertsSheet = true },
                                modifier = Modifier.testTag("rail_alerts_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (metrics.lowStockProducts.isNotEmpty()) {
                                            Badge(containerColor = AlertRed) {
                                                Text("${metrics.lowStockProducts.size}")
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Rounded.Notifications, contentDescription = "Alerts")
                                }
                            }
                        }
                    ) {
                        VyaparTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    when (currentTab) {
                        VyaparTab.DASHBOARD -> DashboardScreen(
                            business = business,
                            metrics = metrics,
                            dateFilter = dateFilter,
                            recentSales = sales,
                            onDateFilterChange = viewModel::setDateFilter,
                            onQuickNewSale = {
                                triggerNewSale = true
                                currentTab = VyaparTab.SALES
                            },
                            onQuickNewPurchase = {
                                triggerNewPurchase = true
                                currentTab = VyaparTab.PURCHASES
                            },
                            onQuickAddProduct = {
                                triggerAddProduct = true
                                currentTab = VyaparTab.INVENTORY
                            },
                            onQuickCollectPayment = {
                                triggerCollectPayment = true
                                currentTab = VyaparTab.UDHAAR
                            },
                            onOpenNotifications = { showAlertsSheet = true },
                            onOpenAiAssistant = { currentTab = VyaparTab.AI_SAHAYAK }
                        )

                        VyaparTab.INVENTORY -> InventoryScreen(
                            products = products,
                            warehouses = warehouses,
                            stockTransactions = stockTransactions,
                            multiWarehouseEnabled = business.multiWarehouseEnabled,
                            openAddDialogTrigger = triggerAddProduct,
                            onConsumeAddDialogTrigger = { triggerAddProduct = false },
                            onCreateProduct = viewModel::createProduct,
                            onImportCsv = viewModel::importProductsCsv,
                            onAdjustStock = viewModel::adjustStock,
                            onToggleArchive = viewModel::toggleArchiveProduct,
                            onNotify = viewModel::notify
                        )

                        VyaparTab.SALES -> SalesBillingScreen(
                            business = business,
                            sales = sales,
                            products = products,
                            customers = customers,
                            warehouses = warehouses,
                            openNewSaleTrigger = triggerNewSale,
                            onConsumeNewSaleTrigger = { triggerNewSale = false },
                            onCreateCustomerInline = viewModel::createCustomer,
                            onCreateSale = viewModel::createSale,
                            onReverseSale = viewModel::reverseSale
                        )

                        VyaparTab.PURCHASES -> PurchasesScreen(
                            purchases = purchases,
                            products = products,
                            suppliers = suppliers,
                            warehouses = warehouses,
                            openNewPurchaseTrigger = triggerNewPurchase,
                            onConsumeNewPurchaseTrigger = { triggerNewPurchase = false },
                            onQuickCreateSupplier = viewModel::createSupplier,
                            onCreatePurchase = viewModel::createPurchase
                        )

                        VyaparTab.UDHAAR -> PartiesLedgerScreen(
                            business = business,
                            customers = customers,
                            suppliers = suppliers,
                            payments = payments,
                            openCollectPaymentTrigger = triggerCollectPayment,
                            onConsumeCollectTrigger = { triggerCollectPayment = false },
                            onCreateCustomer = viewModel::createCustomer,
                            onCreateSupplier = viewModel::createSupplier,
                            onRecordPayment = { partyType, partyId, partyName, amount, method, notes ->
                                viewModel.recordPayment(partyType, partyId, partyName, amount, method, notes)
                            }
                        )

                        VyaparTab.REPORTS -> ReportsAccountsScreen(
                            metrics = metrics,
                            sales = sales,
                            payments = payments,
                            expenses = expenses,
                            onAddExpense = viewModel::addExpense
                        )

                        VyaparTab.AI_SAHAYAK -> AiAssistantScreen(
                            messages = aiMessages,
                            aiRunState = aiRunState,
                            pendingAction = pendingAiAction,
                            onSendCommand = viewModel::sendAiCommand,
                            onConfirmAction = {
                                viewModel.confirmPendingAiAction { phone, msg ->
                                    shareTextOnWhatsApp(context, phone, msg)
                                }
                            },
                            onDismissAction = viewModel::dismissPendingAiAction,
                            onNotify = viewModel::notify
                        )

                        VyaparTab.SETTINGS -> SettingsScreen(
                            business = business,
                            warehouses = warehouses,
                            staff = staff,
                            auditLogs = auditLogs,
                            onUpdateBusiness = viewModel::updateBusinessSettings,
                            onAddWarehouse = viewModel::addWarehouse,
                            onInviteStaff = viewModel::inviteStaff,
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }
    }

    if (showMoreSheet) {
        ModalBottomSheet(onDismissRequest = { showMoreSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("More Business Modules", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                MoreModuleRow(
                    icon = Icons.Rounded.LocalShipping,
                    title = "Purchases & Stock Inward",
                    subtitle = "${purchases.size} purchase bills recorded",
                    onClick = {
                        showMoreSheet = false
                        currentTab = VyaparTab.PURCHASES
                    }
                )
                MoreModuleRow(
                    icon = Icons.Rounded.Assessment,
                    title = "Accounts, P&L & Expenses",
                    subtitle = "Net profit ${formatInr(metrics.netProfit)}",
                    onClick = {
                        showMoreSheet = false
                        currentTab = VyaparTab.REPORTS
                    }
                )
                MoreModuleRow(
                    icon = Icons.Rounded.Notifications,
                    title = "Smart Alerts & Stock Warnings",
                    subtitle = "${metrics.lowStockProducts.size} low-stock alerts",
                    onClick = {
                        showMoreSheet = false
                        showAlertsSheet = true
                    }
                )
                MoreModuleRow(
                    icon = Icons.Rounded.Settings,
                    title = "Settings, Staff, Godowns & Plans",
                    subtitle = "${business.businessName} • ${business.subscriptionPlan}",
                    onClick = {
                        showMoreSheet = false
                        currentTab = VyaparTab.SETTINGS
                    }
                )
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (showAlertsSheet) {
        SmartAlertsDialog(
            lowStockProducts = metrics.lowStockProducts,
            dueCustomers = customers.filter { it.outstandingBalance > 0 }.sortedByDescending { it.outstandingBalance },
            dueSuppliers = suppliers.filter { it.outstandingBalance > 0 }.sortedByDescending { it.outstandingBalance },
            onDismiss = { showAlertsSheet = false },
            onOpenInventory = {
                showAlertsSheet = false
                currentTab = VyaparTab.INVENTORY
            },
            onOpenUdhaar = {
                showAlertsSheet = false
                currentTab = VyaparTab.UDHAAR
            }
        )
    }
}

@Composable
private fun MoreModuleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null)
        }
    }
}

@Composable
private fun SmartAlertsDialog(
    lowStockProducts: List<Product>,
    dueCustomers: List<Customer>,
    dueSuppliers: List<Supplier>,
    onDismiss: () -> Unit,
    onOpenInventory: () -> Unit,
    onOpenUdhaar: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Smart Business Alerts") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text(
                        "Low Stock (${lowStockProducts.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = AlertRed
                    )
                }
                if (lowStockProducts.isEmpty()) {
                    item {
                        Text("No low-stock items right now.", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    items(lowStockProducts.take(6), key = { "ls_${it.id}" }) { p ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(p.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(
                                "${formatQty(p.currentStock)} ${p.unit} left",
                                style = MaterialTheme.typography.labelSmall,
                                color = AlertRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Customer Udhaar Due (${dueCustomers.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = SaffronAccent
                    )
                }
                if (dueCustomers.isEmpty()) {
                    item {
                        Text("All customer dues settled.", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    items(dueCustomers.take(5), key = { "dc_${it.id}" }) { c ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(c.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(formatInr(c.outstandingBalance), style = MaterialTheme.typography.labelSmall, color = AlertRed)
                        }
                    }
                }

                if (dueSuppliers.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Supplier Payables (${dueSuppliers.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = RoyalIndigo
                        )
                    }
                    items(dueSuppliers.take(4), key = { "ds_${it.id}" }) { s ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(s.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(formatInr(s.outstandingBalance), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onOpenInventory) { Text("Restock") }
                TextButton(onClick = onOpenUdhaar) { Text("Collect ₹") }
                Button(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}
