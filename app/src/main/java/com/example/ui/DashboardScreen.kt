package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.formatInr
import com.example.core.formatQty
import com.example.core.formatTimestamp
import com.example.data.Business
import com.example.data.SaleInvoice
import com.example.ui.theme.*

@Composable
fun DashboardScreen(
    business: Business,
    metrics: DashboardMetrics,
    dateFilter: DateRangeFilter,
    recentSales: List<SaleInvoice>,
    onDateFilterChange: (DateRangeFilter) -> Unit,
    onQuickNewSale: () -> Unit,
    onQuickNewPurchase: () -> Unit,
    onQuickAddProduct: () -> Unit,
    onQuickCollectPayment: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenAiAssistant: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = business.businessName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${business.businessType} • ${business.subscriptionPlan}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    BadgedBox(
                        badge = {
                            if (metrics.lowStockProducts.isNotEmpty() || metrics.customerReceivables > 0) {
                                Badge(containerColor = AlertRed) {
                                    Text("${metrics.lowStockProducts.size}")
                                }
                            }
                        }
                    ) {
                        IconButton(
                            onClick = onOpenNotifications,
                            modifier = Modifier.testTag("notifications_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Notifications,
                                contentDescription = "Smart alerts"
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenAiAssistant,
                        modifier = Modifier.testTag("header_ai_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Open AI Sahayak",
                            tint = SaffronAccent
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DateRangeFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = dateFilter == filter,
                        onClick = { onDateFilterChange(filter) },
                        label = { Text(filter.label) },
                        modifier = Modifier.testTag("filter_${filter.name.lowercase()}")
                    )
                }
            }
        }

        // Hero KPI Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(NavyPrimary, RoyalIndigo)))
                    .padding(18.dp)
            ) {
                Column {
                    Text(
                        text = "${dateFilter.label} Business Pulse",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = formatInr(metrics.periodSales),
                                style = MaterialTheme.typography.displaySmall,
                                color = Color.White
                            )
                            Text(
                                text = "Total Sales",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }
                        Surface(
                            color = PositiveEmerald.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    text = formatInr(metrics.grossProfit),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color(0xFF6EE7B7)
                                )
                                Text(
                                    text = "Gross Profit",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.16f))
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        HeroSubStat("Purchases", formatInr(metrics.periodPurchases))
                        HeroSubStat("Stock Value", formatInr(metrics.inventoryValuation))
                        HeroSubStat("Net Profit", formatInr(metrics.netProfit))
                    }
                }
            }
        }

        // Quick Actions (Large touch-friendly controls for shopkeepers)
        item {
            Text("Quick Actions", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionTile(
                    title = "New Sale",
                    icon = Icons.Rounded.ReceiptLong,
                    tint = NavyPrimary,
                    bg = IndigoPrimaryContainer,
                    onClick = onQuickNewSale,
                    modifier = Modifier.weight(1f).testTag("quick_new_sale")
                )
                QuickActionTile(
                    title = "Purchase",
                    icon = Icons.Rounded.LocalShipping,
                    tint = RoyalIndigo,
                    bg = RoyalIndigoContainer,
                    onClick = onQuickNewPurchase,
                    modifier = Modifier.weight(1f).testTag("quick_new_purchase")
                )
                QuickActionTile(
                    title = "Add Item",
                    icon = Icons.Rounded.AddBox,
                    tint = PositiveEmerald,
                    bg = PositiveEmeraldContainer,
                    onClick = onQuickAddProduct,
                    modifier = Modifier.weight(1f).testTag("quick_add_product")
                )
                QuickActionTile(
                    title = "Collect ₹",
                    icon = Icons.Rounded.Payments,
                    tint = SaffronAccent,
                    bg = SaffronContainer,
                    onClick = onQuickCollectPayment,
                    modifier = Modifier.weight(1f).testTag("quick_collect_payment")
                )
            }
        }

        // Receivables vs Payables
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTileCard(
                    title = "Customer Udhaar",
                    value = formatInr(metrics.customerReceivables),
                    subtitle = "Receivable",
                    accentColor = if (metrics.customerReceivables > 0) AlertRed else PositiveEmerald,
                    bgColor = if (metrics.customerReceivables > 0) AlertRedContainer else PositiveEmeraldContainer,
                    modifier = Modifier.weight(1f)
                )
                MetricTileCard(
                    title = "Supplier Payable",
                    value = formatInr(metrics.supplierPayables),
                    subtitle = "Due to suppliers",
                    accentColor = RoyalIndigo,
                    bgColor = RoyalIndigoContainer,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Sales Trend Chart
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Sales Trend", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Collected: ${formatInr(metrics.totalCashIn)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = PositiveEmerald
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    if (metrics.salesTrendPoints.isEmpty()) {
                        Text(
                            text = "Create sales invoices to see your live daily revenue bars here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        SalesBarChart(points = metrics.salesTrendPoints)
                    }
                }
            }
        }

        // Low Stock Alerts
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (metrics.lowStockProducts.isNotEmpty()) AlertRedContainer else MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = if (metrics.lowStockProducts.isNotEmpty()) AlertRed else PositiveEmerald
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Low Stock Alerts (${metrics.lowStockProducts.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    if (metrics.lowStockProducts.isEmpty()) {
                        Text(
                            "All products are safely above minimum stock levels.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        metrics.lowStockProducts.take(4).forEach { prod ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(prod.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text(
                                    text = "${formatQty(prod.currentStock)} / ${formatQty(prod.minStockLevel)} ${prod.unit}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AlertRed,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top Selling & Slow Moving
        if (metrics.topSellingProducts.isNotEmpty() || metrics.slowMovingProducts.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Top Selling", style = MaterialTheme.typography.titleSmall, color = PositiveEmerald)
                            Spacer(Modifier.height(6.dp))
                            if (metrics.topSellingProducts.isEmpty()) {
                                Text("No sales yet", style = MaterialTheme.typography.bodySmall)
                            } else {
                                metrics.topSellingProducts.take(3).forEach { (name, qty) ->
                                    Text(
                                        "$name (${formatQty(qty)})",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Slow Moving", style = MaterialTheme.typography.titleSmall, color = SaffronAccent)
                            Spacer(Modifier.height(6.dp))
                            if (metrics.slowMovingProducts.isEmpty()) {
                                Text("All stock active", style = MaterialTheme.typography.bodySmall)
                            } else {
                                metrics.slowMovingProducts.take(3).forEach { prod ->
                                    Text(
                                        "${prod.name} (${formatQty(prod.currentStock)})",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Transactions
        item {
            Text("Recent Sales", style = MaterialTheme.typography.titleMedium)
        }
        if (recentSales.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "No sales invoices recorded yet. Tap 'New Sale' to create your first GST or wholesale bill.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(recentSales.take(5), key = { it.id }) { sale ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${sale.invoiceNumber} • ${sale.customerName}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${sale.itemsSummary} • ${formatTimestamp(sale.createdAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(formatInr(sale.totalAmount), style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = sale.status,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (sale.status == "COMPLETED") PositiveEmerald else AlertRed
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun HeroSubStat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f))
        Text(value, style = MaterialTheme.typography.titleSmall, color = Color.White)
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    icon: ImageVector,
    tint: Color,
    bg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        modifier = modifier
            .heightIn(min = 78.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(imageVector = icon, contentDescription = title, tint = tint, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = tint,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MetricTileCard(
    title: String,
    value: String,
    subtitle: String,
    accentColor: Color,
    bgColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Surface(color = bgColor, shape = RoundedCornerShape(8.dp)) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, color = accentColor)
            Text(title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SalesBarChart(points: List<Pair<String, Double>>) {
    val maxVal = (points.maxOfOrNull { it.second } ?: 1.0).coerceAtLeast(1.0)
    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
        ) {
            val count = points.size
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.52f).coerceAtMost(44f)
            points.forEachIndexed { idx, (_, value) ->
                val ratio = (value / maxVal).toFloat().coerceIn(0.05f, 1f)
                val barHeight = size.height * ratio
                val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                drawRoundRect(
                    color = RoyalIndigo,
                    topLeft = Offset(left, size.height - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(10f, 10f)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            points.forEach { (label, _) ->
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
