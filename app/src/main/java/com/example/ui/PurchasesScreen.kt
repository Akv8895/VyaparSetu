package com.example.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.formatInr
import com.example.core.formatQty
import com.example.core.formatTimestamp
import com.example.data.*
import com.example.ui.theme.AlertRed
import com.example.ui.theme.PositiveEmerald
import com.example.ui.theme.WarningAmber

@Composable
fun PurchasesScreen(
    purchases: List<PurchaseEntry>,
    products: List<Product>,
    suppliers: List<Supplier>,
    warehouses: List<Warehouse>,
    openNewPurchaseTrigger: Boolean,
    onConsumeNewPurchaseTrigger: () -> Unit,
    onQuickCreateSupplier: (String, String, String, String, String) -> Unit,
    onCreatePurchase: (
        supplierId: String, supplierName: String, warehouseId: String,
        items: List<CartLineItem>, discount: Double, transportCost: Double,
        paidAmount: Double, paymentMethod: String, onSuccess: () -> Unit
    ) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(openNewPurchaseTrigger) {
        if (openNewPurchaseTrigger) {
            showCreateDialog = true
            onConsumeNewPurchaseTrigger()
        }
    }

    val sorted = remember(purchases) {
        purchases.sortedByDescending { it.createdAt?.seconds ?: 0L }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("Purchases & Stock Inward", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
            Text(
                "${purchases.size} purchase bills • Total ${formatInr(purchases.sumOf { it.totalAmount })}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (sorted.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Rounded.LocalShipping,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("No purchase entries yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Record supplier purchases to automatically increase stock and update supplier accounts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(sorted, key = { it.id }) { p ->
                        val color = when (p.status) {
                            "PAID" -> PositiveEmerald
                            "PARTIAL" -> WarningAmber
                            else -> AlertRed
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${p.purchaseNumber} • ${p.supplierName}", style = MaterialTheme.typography.titleMedium)
                                    Text(formatInr(p.totalAmount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    p.itemsSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        "${p.paymentMethod} • ${formatTimestamp(p.createdAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        if (p.balanceDue > 0) "${p.status} (Due ${formatInr(p.balanceDue)})" else p.status,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = color
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ExtendedFloatingActionButton(
                onClick = { showCreateDialog = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("New Purchase") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("new_purchase_fab")
            )
        }
    }

    if (showCreateDialog) {
        CreatePurchaseDialog(
            products = products.filter { !it.archived },
            suppliers = suppliers,
            warehouses = warehouses,
            onDismiss = { showCreateDialog = false },
            onQuickCreateSupplier = onQuickCreateSupplier,
            onSubmit = { supId, supName, whId, items, discount, transport, paid, method ->
                onCreatePurchase(supId, supName, whId, items, discount, transport, paid, method) {
                    showCreateDialog = false
                }
            }
        )
    }
}

@Composable
private fun CreatePurchaseDialog(
    products: List<Product>,
    suppliers: List<Supplier>,
    warehouses: List<Warehouse>,
    onDismiss: () -> Unit,
    onQuickCreateSupplier: (String, String, String, String, String) -> Unit,
    onSubmit: (String, String, String, List<CartLineItem>, Double, Double, Double, String) -> Unit
) {
    var selectedSupplier by remember { mutableStateOf(suppliers.firstOrNull()) }
    var showNewSup by remember { mutableStateOf(suppliers.isEmpty()) }
    var newSupName by remember { mutableStateOf("") }
    var newSupPhone by remember { mutableStateOf("") }

    var cart by remember { mutableStateOf<List<CartLineItem>>(emptyList()) }
    var selectedProduct by remember { mutableStateOf(products.firstOrNull()) }
    var qtyText by remember { mutableStateOf("10") }
    var rateText by remember { mutableStateOf(products.firstOrNull()?.purchasePrice?.toString().orEmpty()) }
    var discountText by remember { mutableStateOf("0") }
    var transportText by remember { mutableStateOf("0") }
    var paymentMethod by remember { mutableStateOf("CASH") }
    var paidText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val subtotal = cart.sumOf { it.lineSubtotal }
    val tax = cart.sumOf { it.lineTax }
    val discount = discountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val transport = transportText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val grandTotal = (subtotal + tax + transport - discount).coerceAtLeast(0.0)

    LaunchedEffect(grandTotal, paymentMethod) {
        if (paymentMethod == "CREDIT") paidText = "0"
        else if (paidText.isBlank()) paidText = grandTotal.toLong().toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Purchase Entry") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Supplier *", style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = { showNewSup = !showNewSup }) {
                        Text(if (showNewSup) "Hide" else "+ New Supplier")
                    }
                }
                if (showNewSup) {
                    OutlinedTextField(value = newSupName, onValueChange = { newSupName = it }, label = { Text("Supplier Name *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = newSupPhone, onValueChange = { newSupPhone = it }, label = { Text("Phone *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                    Button(onClick = {
                        if (newSupName.isNotBlank() && newSupPhone.length >= 5) {
                            onQuickCreateSupplier(newSupName, "", newSupPhone, "", "")
                            showNewSup = false
                        }
                    }) { Text("Save Supplier") }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    suppliers.forEach { sup ->
                        FilterChip(
                            selected = selectedSupplier?.id == sup.id,
                            onClick = { selectedSupplier = sup },
                            label = { Text(sup.name) }
                        )
                    }
                }

                HorizontalDivider()
                Text("Stock Items", style = MaterialTheme.typography.titleSmall)
                if (products.isEmpty()) {
                    Text("Add products in Inventory first.", color = AlertRed, style = MaterialTheme.typography.bodySmall)
                } else {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        products.forEach { p ->
                            FilterChip(
                                selected = selectedProduct?.id == p.id,
                                onClick = {
                                    selectedProduct = p
                                    rateText = p.purchasePrice.toString()
                                },
                                label = { Text(p.name) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = qtyText, onValueChange = { qtyText = it }, label = { Text("Qty") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                        OutlinedTextField(value = rateText, onValueChange = { rateText = it }, label = { Text("Buy ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                        Button(onClick = {
                            val p = selectedProduct ?: return@Button
                            val q = qtyText.toDoubleOrNull() ?: 0.0
                            val r = rateText.toDoubleOrNull() ?: p.purchasePrice
                            if (q <= 0.0) {
                                error = "Enter valid qty"
                                return@Button
                            }
                            error = null
                            cart = cart + CartLineItem(p.id, p.name, p.unit, q, r, r, p.gstRate)
                            paidText = ((cart.sumOf { it.lineTotal } + transport - discount).coerceAtLeast(0.0)).toLong().toString()
                        }) { Text("Add") }
                    }
                }

                cart.forEachIndexed { idx, line ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${line.productName} x${formatQty(line.quantity)} @ ${formatInr(line.rate)}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Text(formatInr(line.lineTotal), style = MaterialTheme.typography.bodySmall)
                        IconButton(onClick = { cart = cart.filterIndexed { i, _ -> i != idx } }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = transportText, onValueChange = { transportText = it }, label = { Text("Transport ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = discountText, onValueChange = { discountText = it }, label = { Text("Discount ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                }
                Text("Grand Total (incl. GST ${formatInr(tax)}): ${formatInr(grandTotal)}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                OutlinedTextField(value = paidText, onValueChange = { paidText = it }, label = { Text("Paid to Supplier ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("CASH", "UPI", "BANK_TRANSFER", "CREDIT").forEach { m ->
                        FilterChip(selected = paymentMethod == m, onClick = { paymentMethod = m }, label = { Text(m) })
                    }
                }
                if (error != null) Text(error.orEmpty(), color = AlertRed, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                val sup = selectedSupplier ?: suppliers.firstOrNull()
                if (sup == null) {
                    error = "Select or add a supplier"
                    return@Button
                }
                if (cart.isEmpty()) {
                    error = "Add at least one item"
                    return@Button
                }
                val paid = if (paymentMethod == "CREDIT") 0.0 else (paidText.toDoubleOrNull() ?: grandTotal)
                onSubmit(sup.id, sup.name, warehouses.firstOrNull()?.id.orEmpty(), cart, discount, transport, paid, paymentMethod)
            }) { Text("Save Purchase") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
