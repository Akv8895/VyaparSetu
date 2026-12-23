package com.example.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import com.example.data.*
import com.example.ui.theme.*

@Composable
fun PartiesLedgerScreen(
    business: Business,
    customers: List<Customer>,
    suppliers: List<Supplier>,
    payments: List<PaymentRecord>,
    openCollectPaymentTrigger: Boolean,
    onConsumeCollectTrigger: () -> Unit,
    onCreateCustomer: (String, String, String, String, String, Double) -> Unit,
    onCreateSupplier: (String, String, String, String, String) -> Unit,
    onRecordPayment: (
        partyType: String, partyId: String, partyName: String,
        amount: Double, method: String, notes: String
    ) -> Unit
) {
    val context = LocalContext.current
    var tabIndex by remember { mutableIntStateOf(0) } // 0 = Customers (Udhaar), 1 = Suppliers
    var showAddPartyDialog by remember { mutableStateOf(false) }
    var paymentTarget by remember { mutableStateOf<Triple<String, String, String>?>(null) } // type, id, name
    var historyTarget by remember { mutableStateOf<Pair<String, String>?>(null) } // id, name

    LaunchedEffect(openCollectPaymentTrigger) {
        if (openCollectPaymentTrigger) {
            tabIndex = 0
            val firstWithDue = customers.firstOrNull { it.outstandingBalance > 0 } ?: customers.firstOrNull()
            if (firstWithDue != null) {
                paymentTarget = Triple("CUSTOMER", firstWithDue.id, firstWithDue.name)
            } else {
                showAddPartyDialog = true
            }
            onConsumeCollectTrigger()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("Udhaar & Party Ledgers", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(10.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = tabIndex == 0,
                    onClick = { tabIndex = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) {
                    Text("Customers (${customers.size})")
                }
                SegmentedButton(
                    selected = tabIndex == 1,
                    onClick = { tabIndex = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) {
                    Text("Suppliers (${suppliers.size})")
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (tabIndex == 0) {
                if (customers.isEmpty()) {
                    EmptyPartyState("No customers yet", "Add retailers or buyers to track credit limits and udhaar balances.")
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(customers, key = { it.id }) { cust ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(Modifier.weight(1f)) {
                                            Text(cust.name, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                "${cust.phone}${if (cust.businessName.isNotBlank()) " • ${cust.businessName}" else ""}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                formatInr(cust.outstandingBalance),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = if (cust.outstandingBalance > 0) AlertRed else PositiveEmerald,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text("Udhaar Due", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "Total Billed: ${formatInr(cust.totalPurchases)} • Credit Limit: ${formatInr(cust.creditLimit)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { paymentTarget = Triple("CUSTOMER", cust.id, cust.name) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Collect ₹")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val msg = "Namaste ${cust.name} ji, ${business.businessName} se reminder: aapka pending balance ${formatInr(cust.outstandingBalance)} hai. Kripya bhugtan karein. Dhanyavaad!"
                                                shareTextOnWhatsApp(context, cust.phone, msg)
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("WhatsApp")
                                        }
                                        IconButton(onClick = { historyTarget = cust.id to cust.name }) {
                                            Icon(Icons.Rounded.Receipt, contentDescription = "Ledger History")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (suppliers.isEmpty()) {
                    EmptyPartyState("No suppliers yet", "Add distributors and manufacturers to manage purchase accounts.")
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(suppliers, key = { it.id }) { sup ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(Modifier.weight(1f)) {
                                            Text(sup.name, style = MaterialTheme.typography.titleMedium)
                                            Text(sup.phone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                formatInr(sup.outstandingBalance),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = if (sup.outstandingBalance > 0) RoyalIndigo else PositiveEmerald,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text("Payable", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { paymentTarget = Triple("SUPPLIER", sup.id, sup.name) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Pay Supplier ₹")
                                        }
                                        IconButton(onClick = { historyTarget = sup.id to sup.name }) {
                                            Icon(Icons.Rounded.Receipt, contentDescription = "Ledger History")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            ExtendedFloatingActionButton(
                onClick = { showAddPartyDialog = true },
                icon = { Icon(Icons.Rounded.PersonAdd, contentDescription = null) },
                text = { Text(if (tabIndex == 0) "Add Customer" else "Add Supplier") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("add_party_fab")
            )
        }
    }

    if (showAddPartyDialog) {
        AddPartyDialog(
            isCustomer = tabIndex == 0,
            onDismiss = { showAddPartyDialog = false },
            onSaveCustomer = { name, bizName, phone, addr, gst, limit ->
                onCreateCustomer(name, bizName, phone, addr, gst, limit)
                showAddPartyDialog = false
            },
            onSaveSupplier = { name, bizName, phone, addr, gst ->
                onCreateSupplier(name, bizName, phone, addr, gst)
                showAddPartyDialog = false
            }
        )
    }

    paymentTarget?.let { (type, id, name) ->
        RecordPaymentDialog(
            partyType = type,
            partyName = name,
            onDismiss = { paymentTarget = null },
            onConfirm = { amount, method, notes ->
                onRecordPayment(type, id, name, amount, method, notes)
                paymentTarget = null
            }
        )
    }

    historyTarget?.let { (partyId, partyName) ->
        val partyPayments = payments.filter { it.partyId == partyId }.sortedByDescending { it.createdAt?.seconds ?: 0L }
        AlertDialog(
            onDismissRequest = { historyTarget = null },
            title = { Text("$partyName — Payment Ledger") },
            text = {
                if (partyPayments.isEmpty()) {
                    Text("No payments recorded yet.")
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(partyPayments) { pay ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${formatInr(pay.amount)} (${pay.method})", style = MaterialTheme.typography.titleSmall)
                                    Text(formatTimestamp(pay.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = {
                                    val uri = PdfGenerator.generatePaymentReceiptPdf(context, business, pay)
                                    shareFileUri(context, uri, "application/pdf", "Payment Receipt")
                                }) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Receipt PDF")
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { historyTarget = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun EmptyPartyState(title: String, subtitle: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Rounded.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AddPartyDialog(
    isCustomer: Boolean,
    onDismiss: () -> Unit,
    onSaveCustomer: (String, String, String, String, String, Double) -> Unit,
    onSaveSupplier: (String, String, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var bizName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var gstin by remember { mutableStateOf("") }
    var creditLimit by remember { mutableStateOf("50000") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isCustomer) "Add Customer" else "Add Supplier") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bizName, onValueChange = { bizName = it }, label = { Text("Firm / Shop Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = gstin, onValueChange = { gstin = it.uppercase() }, label = { Text("GSTIN (Optional)") }, modifier = Modifier.fillMaxWidth())
                if (isCustomer) {
                    OutlinedTextField(value = creditLimit, onValueChange = { creditLimit = it }, label = { Text("Credit Limit ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                }
                if (err != null) Text(err.orEmpty(), color = AlertRed, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.trim().isBlank() || phone.trim().length < 5) {
                    err = "Enter name and valid phone"
                    return@Button
                }
                if (isCustomer) {
                    onSaveCustomer(name, bizName, phone, address, gstin, creditLimit.toDoubleOrNull() ?: 50000.0)
                } else {
                    onSaveSupplier(name, bizName, phone, address, gstin)
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RecordPaymentDialog(
    partyType: String,
    partyName: String,
    onDismiss: () -> Unit,
    onConfirm: (Double, String, String) -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("CASH") }
    var notes by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (partyType == "CUSTOMER") "Collect from $partyName" else "Pay $partyName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount ₹ *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("CASH", "UPI", "BANK_TRANSFER").forEach { m ->
                        FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (Optional)") }, modifier = Modifier.fillMaxWidth())
                if (err != null) Text(err.orEmpty(), color = AlertRed, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                val amt = amountText.toDoubleOrNull() ?: 0.0
                if (amt <= 0.0) err = "Enter positive amount"
                else onConfirm(amt, method, notes)
            }) { Text("Confirm") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
