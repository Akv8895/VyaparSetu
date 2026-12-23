package com.example.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun BusinessOnboardingScreen(
    defaultOwnerName: String,
    onCreateBusiness: (
        businessName: String,
        ownerName: String,
        phone: String,
        address: String,
        gstin: String,
        businessType: String,
        preferredLanguage: String,
        multiWarehouseEnabled: Boolean
    ) -> Unit,
    onSignOut: () -> Unit
) {
    var businessName by remember { mutableStateOf("") }
    var ownerName by remember { mutableStateOf(defaultOwnerName) }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("Varanasi, Uttar Pradesh") }
    var gstin by remember { mutableStateOf("") }
    var businessType by remember { mutableStateOf("FMCG & Kirana Wholesale") }
    var preferredLanguage by remember { mutableStateOf("HINGLISH") }
    var multiWarehouse by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val businessTypes = listOf(
        "FMCG & Kirana Wholesale",
        "Hardware & Electricals",
        "Textiles & Sarees",
        "Pharma & Medical",
        "Grain & Mandi"
    )
    val languages = listOf("HINGLISH" to "Hinglish", "HI" to "Hindi", "EN" to "English")

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 580.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Storefront,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Setup Your Vyapar",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "14-day Pro trial • INR workspace",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TextButton(onClick = onSignOut) {
                        Text("Sign Out")
                    }
                }

                Spacer(Modifier.height(20.dp))

                OutlinedTextField(
                    value = businessName,
                    onValueChange = { businessName = it },
                    label = { Text("Business / Dukaan Name *") },
                    placeholder = { Text("e.g., Kashi Wholesale Mart") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_business_name")
                )
                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = ownerName,
                    onValueChange = { ownerName = it },
                    label = { Text("Owner Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { ch -> ch.isDigit() || ch == '+' }.take(15) },
                    label = { Text("Mobile Number *") },
                    placeholder = { Text("e.g., 9839001122") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_phone")
                )
                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Shop Address & City") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = gstin,
                    onValueChange = { gstin = it.uppercase().take(15) },
                    label = { Text("GSTIN (Optional)") },
                    placeholder = { Text("e.g., 09AABCU9603R1ZM") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(16.dp))
                Text("Business Type", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    businessTypes.forEach { type ->
                        FilterChip(
                            selected = businessType == type,
                            onClick = { businessType = type },
                            label = { Text(type) }
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text("Preferred AI & Invoice Language", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    languages.forEach { (code, label) ->
                        FilterChip(
                            selected = preferredLanguage == code,
                            onClick = { preferredLanguage = code },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Multi-Godown / Warehouse Support", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Track stock across multiple shops or godowns",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = multiWarehouse,
                            onCheckedChange = { multiWarehouse = it }
                        )
                    }
                }

                if (validationError != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = validationError.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = {
                        when {
                            businessName.trim().length < 2 -> validationError = "Enter a valid business name"
                            ownerName.trim().length < 2 -> validationError = "Enter owner name"
                            phone.trim().length < 6 -> validationError = "Enter a valid phone number"
                            else -> {
                                validationError = null
                                onCreateBusiness(
                                    businessName, ownerName, phone, address,
                                    gstin, businessType, preferredLanguage, multiWarehouse
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("create_business_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("Launch My Business", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
