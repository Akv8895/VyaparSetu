package com.example.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.CsvImportExport
import com.example.core.formatInr
import com.example.core.formatQty
import com.example.core.formatTimestamp
import com.example.core.shareFileUri
import com.example.data.*
import com.example.ui.theme.AlertRed
import com.example.ui.theme.PositiveEmerald

@Composable
fun ReportsAccountsScreen(
    metrics: DashboardMetrics,
    sales: List<SaleInvoice>,
    payments: List<PaymentRecord>,
    expenses: List<ExpenseRecord>,
    onAddExpense: (title: String, category: String, amount: Double, method: String, notes: String) -> Unit
) {
    val context = LocalContext.current
    var showExpenseDialog by remember { mutableStateOf(false) }

    val validSales = remember(sales) { sales.filter { it.status != "CANCELLED" && it.status != "RETURNED" } }
    val totalCogs = remember(validSales) { validSales.sumOf { it.cogsAmount } }
    val cashIn = remember(payments) { payments.filter { it.direction == "IN" && it.method == "CASH" }.sumOf { it.amount } }
    val upiIn = remember(payments) { payments.filter { it.direction == "IN" && it.method == "UPI" }.sumOf { it.amount } }
    val bankIn = remember(payments) { payments.filter { it.direction == "IN" && it.method == "BANK_TRANSFER" }.sumOf { it.amount } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Accounts & Reports", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                    Text("True P&L with COGS & operating expenses", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilledTonalButton(onClick = {
                    val uri = CsvImportExport.exportSalesCsv(context, sales)
                    shareFileUri(context, uri, "text/csv", "Export Sales CSV")
                }) {
                    Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sales CSV")
                }
            }
        }

        // Profit & Loss Statement
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Profit & Loss Statement", style = MaterialTheme.typography.titleMedium)
                    PlRow("Sales Revenue", formatInr(metrics.periodSales), PositiveEmerald)
                    PlRow("Cost of Goods Sold (COGS)", "- ${formatInr(totalCogs)}", AlertRed)
                    HorizontalDivider()
                    PlRow("Gross Profit", formatInr(metrics.grossProfit), MaterialTheme.colorScheme.primary, bold = true)
                    PlRow("Operating Expenses", "- ${formatInr(metrics.operatingExpenses)}", AlertRed)
                    HorizontalDivider()
                    PlRow(
                        "Net Profit",
                        formatInr(metrics.netProfit),
                        if (metrics.netProfit >= 0) PositiveEmerald else AlertRed,
                        bold = true
                    )
                }
            }
        }

        // Payment Collection Breakdown
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Collection by Payment Mode", style = MaterialTheme.typography.titleMedium)
                    PlRow("Cash Received", formatInr(cashIn), MaterialTheme.colorScheme.onSurface)
                    PlRow("UPI Received", formatInr(upiIn), MaterialTheme.colorScheme.onSurface)
                    PlRow("Bank Transfer", formatInr(bankIn), MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        // Top Products
        if (metrics.topSellingProducts.isNotEmpty()) {
            item {
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Top Selling Products", style = MaterialTheme.typography.titleMedium)
                        metrics.topSellingProducts.forEach { (name, qty) ->
                            PlRow(name, "${formatQty(qty)} units", MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        // Operating Expenses
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Operating Expenses (${expenses.size})", style = MaterialTheme.typography.titleMedium)
                Button(onClick = { showExpenseDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Expense")
                }
            }
        }

        if (expenses.isEmpty()) {
            item {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Record shop rent, staff salary, electricity, or transport expenses to see accurate net profit.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(expenses.sortedByDescending { it.createdAt?.seconds ?: 0L }, key = { it.id }) { exp ->
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${exp.title} (${exp.category})", style = MaterialTheme.typography.titleSmall)
                            Text("${exp.method} • ${formatTimestamp(exp.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(formatInr(exp.amount), style = MaterialTheme.typography.titleSmall, color = AlertRed)
                    }
                }
            }
        }
    }

    if (showExpenseDialog) {
        var title by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("RENT") }
        var amountText by remember { mutableStateOf("") }
        var method by remember { mutableStateOf("CASH") }
        var notes by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showExpenseDialog = false },
            title = { Text("Record Business Expense") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Expense Title *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = amountText, onValueChange = { amountText = it }, label = { Text("Amount ₹ *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("RENT", "SALARY", "TRANSPORT", "UTILITIES", "OTHER").take(3).forEach { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("UTILITIES", "OTHER").forEach { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CASH", "UPI", "BANK_TRANSFER").forEach { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                        }
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
                    if (err != null) Text(err.orEmpty(), color = AlertRed, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (title.isBlank() || amt <= 0.0) err = "Enter title and positive amount"
                    else {
                        onAddExpense(title, category, amt, method, notes)
                        showExpenseDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showExpenseDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun PlRow(label: String, value: String, color: androidx.compose.ui.graphics.Color, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium)
        Text(
            value,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = color,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
        )
    }
}
