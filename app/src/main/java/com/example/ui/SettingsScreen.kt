package com.example.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.formatTimestamp
import com.example.data.AuditLog
import com.example.data.Business
import com.example.data.StaffMember
import com.example.data.Warehouse
import com.example.ui.theme.PositiveEmerald
import com.example.ui.theme.RoyalIndigoContainer
import com.example.ui.theme.SaffronAccent

@Composable
fun SettingsScreen(
    business: Business,
    warehouses: List<Warehouse>,
    staff: List<StaffMember>,
    auditLogs: List<AuditLog>,
    onUpdateBusiness: (String, String, String, String, String, Boolean) -> Unit,
    onAddWarehouse: (String, String, String) -> Unit,
    onInviteStaff: (String, String, String, String) -> Unit,
    onSignOut: () -> Unit
) {
    var bizName by remember(business.id) { mutableStateOf(business.businessName) }
    var phone by remember(business.id) { mutableStateOf(business.phone) }
    var address by remember(business.id) { mutableStateOf(business.address) }
    var gstin by remember(business.id) { mutableStateOf(business.gstin) }
    var lang by remember(business.id) { mutableStateOf(business.preferredLanguage) }
    var multiWh by remember(business.id) { mutableStateOf(business.multiWarehouseEnabled) }

    var showInviteStaffDialog by remember { mutableStateOf(false) }
    var showAddWhDialog by remember { mutableStateOf(false) }
    var showAuditDialog by remember { mutableStateOf(false) }
    var showWhatsAppGuide by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Settings & SaaS", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                    Text("Multi-tenant business controls, staff & billing", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sign Out")
                }
            }
        }

        // Subscription Plans
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = SaffronAccent)
                        Spacer(Modifier.width(8.dp))
                        Text("Subscription: ${business.subscriptionPlan} (${business.subscriptionStatus})", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlanCard("Basic", "₹299/mo", "1 Shop • 500 SKUs", Modifier.weight(1f))
                        PlanCard("Standard", "₹699/mo", "Multi-Staff • AI", Modifier.weight(1f))
                        PlanCard("Premium", "₹1,499/mo", "Godowns • API", Modifier.weight(1f))
                    }
                    Text(
                        "Razorpay Billing Architecture: Live plan upgrades activate only after verified Razorpay webhook signature confirmation on your backend.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Business Profile
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Business Profile", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(value = bizName, onValueChange = { bizName = it }, label = { Text("Business Name") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = gstin, onValueChange = { gstin = it.uppercase() }, label = { Text("GSTIN") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("HINGLISH", "HI", "EN").forEach { code ->
                            FilterChip(selected = lang == code, onClick = { lang = code }, label = { Text(code) })
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Multi-Warehouse / Godowns", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = multiWh, onCheckedChange = { multiWh = it })
                    }
                    Button(
                        onClick = { onUpdateBusiness(bizName, phone, address, gstin, lang, multiWh) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Business Profile")
                    }
                }
            }
        }

        // Warehouses
        if (multiWh || warehouses.isNotEmpty()) {
            item {
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Godowns & Warehouses (${warehouses.size})", style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = { showAddWhDialog = true }) { Text("+ Add") }
                        }
                        warehouses.forEach { wh ->
                            Text("• ${wh.name} (${wh.code}) — ${wh.city}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        // Staff & Roles
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Staff & RBAC Roles (${staff.size})", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { showInviteStaffDialog = true }) { Text("+ Invite Staff") }
                    }
                    staff.forEach { s ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(s.name, style = MaterialTheme.typography.titleSmall)
                                Text(s.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Surface(color = RoyalIndigoContainer, shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    "${s.role} • ${s.status}",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Audit Trail & WhatsApp Setup
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { showAuditDialog = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Audit Logs (${auditLogs.size})")
                }
                OutlinedButton(onClick = { showWhatsAppGuide = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("WhatsApp API")
                }
            }
        }
    }

    if (showAddWhDialog) {
        var name by remember { mutableStateOf("") }
        var code by remember { mutableStateOf("") }
        var city by remember { mutableStateOf("Varanasi") }
        AlertDialog(
            onDismissRequest = { showAddWhDialog = false },
            title = { Text("Add Godown / Shop") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Godown Name *") })
                    OutlinedTextField(value = code, onValueChange = { code = it.uppercase() }, label = { Text("Short Code *") })
                    OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City *") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank() && code.isNotBlank()) {
                        onAddWarehouse(name, code, city)
                        showAddWhDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddWhDialog = false }) { Text("Cancel") } }
        )
    }

    if (showInviteStaffDialog) {
        var name by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var role by remember { mutableStateOf("SALES") }
        AlertDialog(
            onDismissRequest = { showInviteStaffDialog = false },
            title = { Text("Invite Team Member") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Staff Name *") })
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Google Email *") })
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") })
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("MANAGER", "SALES", "INVENTORY").forEach { r ->
                            FilterChip(selected = role == r, onClick = { role = r }, label = { Text(r) })
                        }
                    }
                    FilterChip(selected = role == "ACCOUNTANT", onClick = { role = "ACCOUNTANT" }, label = { Text("ACCOUNTANT") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank() && email.contains("@")) {
                        onInviteStaff(name, email, phone, role)
                        showInviteStaffDialog = false
                    }
                }) { Text("Send Invite") }
            },
            dismissButton = { TextButton(onClick = { showInviteStaffDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAuditDialog) {
        AlertDialog(
            onDismissRequest = { showAuditDialog = false },
            title = { Text("Security & Financial Audit Trail") },
            text = {
                if (auditLogs.isEmpty()) Text("No audit events yet.")
                else LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(auditLogs.sortedByDescending { it.createdAt?.seconds ?: 0L }.take(40)) { log ->
                        Column(Modifier.padding(vertical = 6.dp)) {
                            Text("${log.action} • ${log.actorName}", style = MaterialTheme.typography.titleSmall)
                            Text("${log.summary} (${formatTimestamp(log.createdAt)})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            HorizontalDivider(Modifier.padding(top = 6.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAuditDialog = false }) { Text("Close") } }
        )
    }

    if (showWhatsAppGuide) {
        AlertDialog(
            onDismissRequest = { showWhatsAppGuide = false },
            title = { Text("WhatsApp Business Platform Setup") },
            text = {
                Text(
                    "Direct invoice & reminder sharing via WhatsApp app is active now.\n\nTo enable automated incoming order webhooks:\n1. Create a Meta App with WhatsApp Business API.\n2. Configure Phone Number ID, Permanent Access Token, and Webhook Verify Token in your backend Secrets.\n3. Point webhook callback to your Cloud Function endpoint to parse incoming orders into draft sales for owner confirmation.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = { TextButton(onClick = { showWhatsAppGuide = false }) { Text("Got it") } }
        )
    }
}

@Composable
private fun PlanCard(name: String, price: String, desc: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(name, style = MaterialTheme.typography.titleSmall)
            Text(price, style = MaterialTheme.typography.labelLarge, color = PositiveEmerald, fontWeight = FontWeight.Bold)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
