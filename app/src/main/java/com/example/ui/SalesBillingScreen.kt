package com.example.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.*
import com.example.data.*
import com.example.ui.theme.*

@Composable
fun SalesBillingScreen(
    business: Business,
    sales: List<SaleInvoice>,
    products: List<Product>,
    customers: List<Customer>,
    warehouses: List<Warehouse>,
    openNewSaleTrigger: Boolean,
    onConsumeNewSaleTrigger: () -> Unit,
    onCreateCustomerInline: (String, String, String, String, String, Double) -> Unit,
    onCreateSale: (
        customerId: String, customerName: String, customerPhone: String,
        warehouseId: String, items: List<CartLineItem>, discount: Double,
        paidAmount: Double, paymentMethod: String, onSuccess: () -> Unit
    ) -> Unit,
    onReverseSale: (SaleInvoice, String) -> Unit
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var showCreateSaleDialog by remember { mutableStateOf(false) }
    var selectedSaleDetail by remember { mutableStateOf<SaleInvoice?>(null) }

    LaunchedEffect(openNewSaleTrigger) {
        if (openNewSaleTrigger) {
            showCreateSaleDialog = true
            onConsumeNewSaleTrigger()
        }
    }

    val filteredSales = remember(sales, search, statusFilter) {
        sales.filter { s ->
            (statusFilter == "ALL" || s.status == statusFilter) &&
                (search.isBlank() || s.invoiceNumber.contains(search, true) || s.customerName.contains(search, true))
        }.sortedByDescending { it.createdAt?.seconds ?: 0L }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("Sales & Billing", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
            Text(
                "${sales.size} invoices • Total ${formatInr(sales.filter { it.status != "CANCELLED" && it.status != "RETURNED" }.sumOf { it.totalAmount })}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search invoice number or customer...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ALL", "COMPLETED", "PARTIAL", "UNPAID", "CANCELLED", "RETURNED").forEach { st ->
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = st },
                        label = { Text(st) }
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (filteredSales.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Rounded.ReceiptLong,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("No sales invoices yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tap '+ New Sale' to bill a customer, deduct stock, and share a PDF invoice on WhatsApp.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredSales, key = { it.id }) { sale ->
                        val statusColor = when (sale.status) {
                            "COMPLETED" -> PositiveEmerald
                            "PARTIAL" -> WarningAmber
                            else -> AlertRed
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedSaleDetail = sale }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${sale.invoiceNumber} • ${sale.customerName}", style = MaterialTheme.typography.titleMedium)
                                    Text(formatInr(sale.totalAmount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    sale.itemsSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "${sale.paymentMethod} • ${formatTimestamp(sale.createdAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (sale.balanceDue > 0) "${sale.status} (Due ${formatInr(sale.balanceDue)})" else sale.status,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ExtendedFloatingActionButton(
                onClick = { showCreateSaleDialog = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("New Sale") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("new_sale_fab")
            )
        }
    }

    if (showCreateSaleDialog) {
        CreateSaleDialog(
            products = products.filter { !it.archived },
            customers = customers,
            warehouses = warehouses,
            onDismiss = { showCreateSaleDialog = false },
            onQuickCreateCustomer = onCreateCustomerInline,
            onSubmit = { custId, custName, custPhone, whId, items, discount, paid, method ->
                onCreateSale(custId, custName, custPhone, whId, items, discount, paid, method) {
                    showCreateSaleDialog = false
                }
            }
        )
    }

    selectedSaleDetail?.let { sale ->
        AlertDialog(
            onDismissRequest = { selectedSaleDetail = null },
            title = { Text("Invoice ${sale.invoiceNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Customer: ${sale.customerName}", style = MaterialTheme.typography.titleSmall)
                    Text("Status: ${sale.status} (${sale.paymentMethod})", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    sale.items.forEach { item ->
                        val name = item["name"] as? String ?: "Item"
                        val qty = (item["qty"] as? Number)?.toDouble() ?: 0.0
                        val total = (item["total"] as? Number)?.toDouble() ?: 0.0
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("$name x${formatQty(qty)}", style = MaterialTheme.typography.bodySmall)
                            Text(formatInr(total), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("Subtotal: ${formatInr(sale.subtotal)} | Tax: ${formatInr(sale.taxAmount)}", style = MaterialTheme.typography.bodySmall)
                    Text("Grand Total: ${formatInr(sale.totalAmount)}", style = MaterialTheme.typography.titleSmall)
                    Text("Paid: ${formatInr(sale.paidAmount)} | Balance Due: ${formatInr(sale.balanceDue)}", style = MaterialTheme.typography.bodySmall)

                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val uri = PdfGenerator.generateSaleInvoicePdf(context, business, sale)
                                shareFileUri(context, uri, "application/pdf", "Share Invoice ${sale.invoiceNumber}")
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF")
                        }
                        Button(
                            onClick = {
                                val msg = "Namaste ${sale.customerName},\nInvoice *${sale.invoiceNumber}* (${business.businessName}):\nItems: ${sale.itemsSummary}\nTotal: ${formatInr(sale.totalAmount)}\nPaid: ${formatInr(sale.paidAmount)}\nBalance Due: ${formatInr(sale.balanceDue)}\nDhanyavaad!"
                                shareTextOnWhatsApp(context, sale.customerPhone, msg)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("WhatsApp")
                        }
                    }
                    if (sale.status != "CANCELLED" && sale.status != "RETURNED") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = {
                                    onReverseSale(sale, "RETURNED")
                                    selectedSaleDetail = null
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Sales Return", color = WarningAmber)
                            }
                            TextButton(
                                onClick = {
                                    onReverseSale(sale, "CANCELLED")
                                    selectedSaleDetail = null
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Cancel Bill", color = AlertRed)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedSaleDetail = null }) { Text("Done") }
            }
        )
    }
}

@Composable
private fun CreateSaleDialog(
    products: List<Product>,
    customers: List<Customer>,
    warehouses: List<Warehouse>,
    onDismiss: () -> Unit,
    onQuickCreateCustomer: (String, String, String, String, String, Double) -> Unit,
    onSubmit: (String, String, String, String, List<CartLineItem>, Double, Double, String) -> Unit
) {
    var selectedCustomer by remember { mutableStateOf<Customer?>(null) }
    var walkInName by remember { mutableStateOf("Walk-in Customer") }
    var showNewCustFields by remember { mutableStateOf(false) }
    var newCustName by remember { mutableStateOf("") }
    var newCustPhone by remember { mutableStateOf("") }

    var cart by remember { mutableStateOf<List<CartLineItem>>(emptyList()) }
    var selectedProduct by remember { mutableStateOf(products.firstOrNull()) }
    var qtyText by remember { mutableStateOf("1") }
    var rateText by remember { mutableStateOf(products.firstOrNull()?.wholesalePrice?.toString().orEmpty()) }
    var discountText by remember { mutableStateOf("0") }
    var paymentMethod by remember { mutableStateOf("CASH") }
    var paidText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val subtotal = cart.sumOf { it.lineSubtotal }
    val tax = cart.sumOf { it.lineTax }
    val discount = discountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val grandTotal = (subtotal + tax - discount).coerceAtLeast(0.0)

    LaunchedEffect(grandTotal, paymentMethod) {
        if (paymentMethod == "CREDIT") {
            paidText = "0"
        } else if (paidText.isBlank()) {
            paidText = grandTotal.toLong().toString()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Sales Invoice") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Customer", style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = { showNewCustFields = !showNewCustFields }) {
                        Text(if (showNewCustFields) "Hide" else "+ Quick Add")
                    }
                }
                if (showNewCustFields) {
                    OutlinedTextField(value = newCustName, onValueChange = { newCustName = it }, label = { Text("Customer Name *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = newCustPhone, onValueChange = { newCustPhone = it }, label = { Text("Phone *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                    Button(onClick = {
                        if (newCustName.isNotBlank() && newCustPhone.length >= 5) {
                            onQuickCreateCustomer(newCustName, "", newCustPhone, "", "", 50000.0)
                            showNewCustFields = false
                        }
                    }) { Text("Save Customer") }
                }

                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = selectedCustomer == null,
                        onClick = { selectedCustomer = null },
                        label = { Text("Walk-in") }
                    )
                    customers.forEach { cust ->
                        FilterChip(
                            selected = selectedCustomer?.id == cust.id,
                            onClick = { selectedCustomer = cust },
                            label = { Text(cust.name) }
                        )
                    }
                }

                HorizontalDivider()
                Text("Add Items", style = MaterialTheme.typography.titleSmall)
                if (products.isEmpty()) {
                    Text("No active products in inventory. Add products first.", color = AlertRed, style = MaterialTheme.typography.bodySmall)
                } else {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        products.forEach { p ->
                            FilterChip(
                                selected = selectedProduct?.id == p.id,
                                onClick = {
                                    selectedProduct = p
                                    rateText = (if (p.wholesalePrice > 0) p.wholesalePrice else p.sellingPrice).toString()
                                },
                                label = { Text("${p.name} (${formatQty(p.currentStock)})") }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it },
                            label = { Text("Qty") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = rateText,
                            onValueChange = { rateText = it },
                            label = { Text("Rate ₹") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            val prod = selectedProduct ?: return@Button
                            val qty = qtyText.toDoubleOrNull() ?: 0.0
                            val rate = rateText.toDoubleOrNull() ?: prod.wholesalePrice
                            if (qty <= 0.0) {
                                error = "Enter valid quantity"
                                return@Button
                            }
                            if (qty > prod.currentStock) {
                                error = "Only ${formatQty(prod.currentStock)} ${prod.unit} in stock"
                                return@Button
                            }
                            error = null
                            cart = cart + CartLineItem(prod.id, prod.name, prod.unit, qty, rate, prod.purchasePrice, prod.gstRate)
                            paidText = ((cart.sumOf { it.lineTotal } - discount).coerceAtLeast(0.0)).toLong().toString()
                        }) {
                            Text("Add")
                        }
                    }
                }

                cart.forEachIndexed { idx, line ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${line.productName} x${formatQty(line.quantity)} @ ${formatInr(line.rate)}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Text(formatInr(line.lineTotal), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        IconButton(onClick = { cart = cart.filterIndexed { i, _ -> i != idx } }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove item", modifier = Modifier.size(16.dp))
                        }
                    }
                }

                HorizontalDivider()
                Text("Total (incl. GST ${formatInr(tax)}): ${formatInr(grandTotal)}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = discountText,
                        onValueChange = { discountText = it },
                        label = { Text("Discount ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = paidText,
                        onValueChange = { paidText = it },
                        label = { Text("Paid Now ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("CASH", "UPI", "BANK_TRANSFER", "CREDIT").forEach { m ->
                        FilterChip(
                            selected = paymentMethod == m,
                            onClick = { paymentMethod = m },
                            label = { Text(m) }
                        )
                    }
                }

                if (error != null) Text(error.orEmpty(), color = AlertRed, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (cart.isEmpty()) {
                        error = "Add at least one item"
                        return@Button
                    }
                    val cust = selectedCustomer
                    val paid = if (paymentMethod == "CREDIT") 0.0 else (paidText.toDoubleOrNull() ?: grandTotal)
                    if (cust == null && paid < grandTotal - 0.01) {
                        error = "Select a registered customer for credit/udhaar bills"
                        return@Button
                    }
                    onSubmit(
                        cust?.id ?: "walk_in",
                        cust?.name ?: walkInName,
                        cust?.phone.orEmpty(),
                        warehouses.firstOrNull()?.id.orEmpty(),
                        cart,
                        discount,
                        paid,
                        paymentMethod
                    )
                },
                modifier = Modifier.testTag("finalize_sale_button")
            ) {
                Text("Generate Bill")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
