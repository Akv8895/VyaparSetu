package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.*
import com.example.data.Product
import com.example.data.StockTransaction
import com.example.data.Warehouse
import com.example.ui.theme.*

@Composable
fun InventoryScreen(
    products: List<Product>,
    warehouses: List<Warehouse>,
    stockTransactions: List<StockTransaction>,
    multiWarehouseEnabled: Boolean,
    openAddDialogTrigger: Boolean,
    onConsumeAddDialogTrigger: () -> Unit,
    onCreateProduct: (
        name: String, sku: String, barcode: String, category: String, brand: String,
        unit: String, purchasePrice: Double, sellingPrice: Double, wholesalePrice: Double,
        gstRate: Double, openingStock: Double, minStockLevel: Double,
        warehouseId: String, batchNumber: String, expiryDate: String
    ) -> Unit,
    onImportCsv: (List<CsvProductRow>) -> Unit,
    onAdjustStock: (Product, Double, String, String, String?) -> Unit,
    onToggleArchive: (Product) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var showArchived by remember { mutableStateOf(false) }
    var showLedgerSheet by remember { mutableStateOf(false) }
    var showAddProductDialog by remember { mutableStateOf(false) }
    var adjustTargetProduct by remember { mutableStateOf<Product?>(null) }

    LaunchedEffect(openAddDialogTrigger) {
        if (openAddDialogTrigger) {
            showAddProductDialog = true
            onConsumeAddDialogTrigger()
        }
    }

    val csvImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val rows = CsvImportExport.parseProductsCsv(context, uri)
            if (rows.isEmpty()) {
                onNotify("No valid product rows found in CSV")
            } else {
                onImportCsv(rows)
            }
        }
    }

    val categories = remember(products) {
        listOf("All") + products.map { it.category }.filter { it.isNotBlank() }.distinct().sorted()
    }

    val filtered = remember(products, searchQuery, selectedCategory, showArchived) {
        products.filter { p ->
            (showArchived || !p.archived) &&
                (selectedCategory == "All" || p.category == selectedCategory) &&
                (searchQuery.isBlank() ||
                    p.name.contains(searchQuery, ignoreCase = true) ||
                    p.sku.contains(searchQuery, ignoreCase = true) ||
                    p.barcode.contains(searchQuery, ignoreCase = true))
        }
    }

    val totalValuation = remember(products) {
        products.filter { !it.archived }.sumOf { it.currentStock * it.purchasePrice }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header + Search + Import/Export
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Inventory", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                    Text(
                        "${products.count { !it.archived }} items • Value ${formatInr(totalValuation)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    IconButton(onClick = { showLedgerSheet = true }) {
                        Icon(Icons.Rounded.History, contentDescription = "Stock Ledger")
                    }
                    IconButton(onClick = { csvImportLauncher.launch(arrayOf("text/*", "text/csv", "application/csv")) }) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = "Import CSV")
                    }
                    IconButton(onClick = {
                        val uri = CsvImportExport.exportProductsCsv(context, products)
                        shareFileUri(context, uri, "text/csv", "Export Inventory CSV")
                    }) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = "Export CSV")
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search name, SKU, or barcode...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inventory_search_input")
            )

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) }
                    )
                }
                FilterChip(
                    selected = showArchived,
                    onClick = { showArchived = !showArchived },
                    label = { Text("Archived") }
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (filtered.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Inventory2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("No products found", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tap '+ Add Product' or import your existing catalog via CSV.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { prod ->
                        val isLow = prod.currentStock <= prod.minStockLevel
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(prod.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "SKU: ${prod.sku} • ${prod.category}${if (prod.barcode.isNotBlank()) " • #${prod.barcode}" else ""}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        color = if (isLow) AlertRedContainer else PositiveEmeraldContainer,
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = "${formatQty(prod.currentStock)} ${prod.unit}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (isLow) AlertRed else PositiveEmerald,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Buy: ${formatInr(prod.purchasePrice)}  |  Wholesale: ${formatInr(prod.wholesalePrice)}  |  GST ${formatQty(prod.gstRate)}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Row {
                                        TextButton(onClick = { adjustTargetProduct = prod }) {
                                            Text("Adjust")
                                        }
                                        IconButton(onClick = { onToggleArchive(prod) }) {
                                            Icon(
                                                imageVector = if (prod.archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                                                contentDescription = if (prod.archived) "Restore" else "Archive"
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            ExtendedFloatingActionButton(
                onClick = { showAddProductDialog = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Add Product") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("add_product_fab")
            )
        }
    }

    if (showAddProductDialog) {
        AddProductDialog(
            warehouses = warehouses,
            multiWarehouseEnabled = multiWarehouseEnabled,
            onDismiss = { showAddProductDialog = false },
            onSave = { name, sku, barcode, cat, brand, unit, buy, sell, wholesale, gst, stock, minStock, whId, batch, exp ->
                onCreateProduct(name, sku, barcode, cat, brand, unit, buy, sell, wholesale, gst, stock, minStock, whId, batch, exp)
                showAddProductDialog = false
            }
        )
    }

    adjustTargetProduct?.let { target ->
        AdjustStockDialog(
            product = target,
            warehouses = warehouses,
            multiWarehouseEnabled = multiWarehouseEnabled,
            onDismiss = { adjustTargetProduct = null },
            onSubmit = { delta, type, reason, whId ->
                onAdjustStock(target, delta, type, reason, whId)
                adjustTargetProduct = null
            }
        )
    }

    if (showLedgerSheet) {
        AlertDialog(
            onDismissRequest = { showLedgerSheet = false },
            title = { Text("Stock Movement Ledger") },
            text = {
                if (stockTransactions.isEmpty()) {
                    Text("No stock transactions yet.")
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                        items(stockTransactions.sortedByDescending { it.createdAt?.seconds ?: 0L }.take(40)) { tx ->
                            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${tx.productName} (${tx.type})", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${if (tx.quantityDelta >= 0) "+" else ""}${formatQty(tx.quantityDelta)}",
                                        color = if (tx.quantityDelta >= 0) PositiveEmerald else AlertRed,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                Text(
                                    "${formatQty(tx.previousStock)} -> ${formatQty(tx.updatedStock)} • ${tx.reason} • ${formatTimestamp(tx.createdAt)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                HorizontalDivider(modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLedgerSheet = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun AddProductDialog(
    warehouses: List<Warehouse>,
    multiWarehouseEnabled: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        String, String, String, String, String, String,
        Double, Double, Double, Double, Double, Double, String, String, String
    ) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var sku by remember { mutableStateOf("") }
    var barcode by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("FMCG") }
    var brand by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("Carton") }
    var buyPrice by remember { mutableStateOf("") }
    var sellPrice by remember { mutableStateOf("") }
    var wholesalePrice by remember { mutableStateOf("") }
    var gstRate by remember { mutableStateOf("18") }
    var openingStock by remember { mutableStateOf("") }
    var minStock by remember { mutableStateOf("5") }
    var batch by remember { mutableStateOf("") }
    var expiry by remember { mutableStateOf("") }
    var selectedWhId by remember { mutableStateOf(warehouses.firstOrNull()?.id.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Wholesale Product") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Product Name *") },
                    modifier = Modifier.fillMaxWidth().testTag("product_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sku,
                        onValueChange = { sku = it },
                        label = { Text("SKU") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = { Text("Barcode") },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Category") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Unit") },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = buyPrice,
                        onValueChange = { buyPrice = it },
                        label = { Text("Purchase ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = wholesalePrice,
                        onValueChange = { wholesalePrice = it },
                        label = { Text("Wholesale ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sellPrice,
                        onValueChange = { sellPrice = it },
                        label = { Text("MRP / Selling ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = gstRate,
                        onValueChange = { gstRate = it },
                        label = { Text("GST %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = openingStock,
                        onValueChange = { openingStock = it },
                        label = { Text("Opening Stock") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minStock,
                        onValueChange = { minStock = it },
                        label = { Text("Min Alert") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = batch,
                        onValueChange = { batch = it },
                        label = { Text("Batch No") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = expiry,
                        onValueChange = { expiry = it },
                        label = { Text("Expiry") },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (multiWarehouseEnabled && warehouses.isNotEmpty()) {
                    Text("Godown", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        warehouses.forEach { wh ->
                            FilterChip(
                                selected = selectedWhId == wh.id,
                                onClick = { selectedWhId = wh.id },
                                label = { Text(wh.name) }
                            )
                        }
                    }
                }
                if (error != null) {
                    Text(error.orEmpty(), color = AlertRed, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val buy = buyPrice.toDoubleOrNull() ?: 0.0
                    val whRate = wholesalePrice.toDoubleOrNull() ?: buy
                    val sell = sellPrice.toDoubleOrNull() ?: whRate
                    val gst = gstRate.toDoubleOrNull() ?: 0.0
                    val stock = openingStock.toDoubleOrNull() ?: 0.0
                    val min = minStock.toDoubleOrNull() ?: 5.0
                    if (name.trim().isBlank()) {
                        error = "Product name is required"
                    } else {
                        onSave(name, sku, barcode, category, brand, unit, buy, sell, whRate, gst, stock, min, selectedWhId, batch, expiry)
                    }
                },
                modifier = Modifier.testTag("save_product_button")
            ) {
                Text("Save Product")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AdjustStockDialog(
    product: Product,
    warehouses: List<Warehouse>,
    multiWarehouseEnabled: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (Double, String, String, String?) -> Unit
) {
    var mode by remember { mutableStateOf("ADD") }
    var qtyText by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("Physical count adjustment") }
    var targetWhId by remember { mutableStateOf(product.warehouseId) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adjust Stock: ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Current Stock: ${formatQty(product.currentStock)} ${product.unit}")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = mode == "ADD", onClick = { mode = "ADD" }, label = { Text("+ Add") })
                    FilterChip(selected = mode == "DEDUCT", onClick = { mode = "DEDUCT" }, label = { Text("- Deduct") })
                    if (multiWarehouseEnabled && warehouses.size > 1) {
                        FilterChip(selected = mode == "TRANSFER", onClick = { mode = "TRANSFER" }, label = { Text("Transfer") })
                    }
                }
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { Text(if (mode == "TRANSFER") "Transfer Qty (0 for full move)" else "Quantity *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                if (mode == "TRANSFER" && warehouses.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        warehouses.forEach { wh ->
                            FilterChip(
                                selected = targetWhId == wh.id,
                                onClick = { targetWhId = wh.id },
                                label = { Text(wh.name) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason / Audit Note *") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (err != null) Text(err.orEmpty(), color = AlertRed, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                val qty = qtyText.toDoubleOrNull() ?: 0.0
                if (mode != "TRANSFER" && qty <= 0.0) {
                    err = "Enter positive quantity"
                    return@Button
                }
                val delta = when (mode) {
                    "DEDUCT" -> -qty
                    "ADD" -> qty
                    else -> 0.0
                }
                val type = if (mode == "TRANSFER") "TRANSFER" else "ADJUSTMENT"
                onSubmit(delta, type, reason, if (mode == "TRANSFER") targetWhId else null)
            }) {
                Text("Update Ledger")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
