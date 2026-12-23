package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.formatInr
import com.example.core.formatQty
import com.example.core.shareTextOnWhatsApp
import com.example.data.AiChatMessage
import com.example.ui.theme.*

@Composable
fun AiAssistantScreen(
    messages: List<AiChatMessage>,
    aiRunState: AiRunState,
    pendingAction: PendingAiAction?,
    onSendCommand: (String) -> Unit,
    onConfirmAction: (onWhatsAppShare: (String, String) -> Unit) -> Unit,
    onDismissAction: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    var inputText by remember { mutableStateOf("") }
    var isListening by remember { mutableStateOf(false) }

    val speechRecognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
    }

    DisposableEffect(speechRecognizer) {
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { isListening = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { isListening = false }
            override fun onError(error: Int) {
                isListening = false
                onNotify("Voice input couldn't capture audio. Please type or try again.")
            }
            override fun onResults(results: Bundle?) {
                isListening = false
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!spoken.isNullOrBlank()) {
                    inputText = spoken
                    onSendCommand(spoken)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        onDispose {
            speechRecognizer?.destroy()
        }
    }

    fun startVoiceRecognition() {
        if (speechRecognizer == null) {
            onNotify("Speech recognition service unavailable on this device. Please type your command.")
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Boliye (Hindi / Hinglish / English)...")
        }
        speechRecognizer.startListening(intent)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceRecognition()
        else onNotify("Microphone permission is needed for Hindi/Hinglish voice commands.")
    }

    val quickPrompts = listOf(
        "Aaj ki total sales batao",
        "Kaunsa maal khatam hone wala hai?",
        "Is mahine ka profit kitna hua?",
        "Sabse zyada udhaar kis par hai?"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = SaffronAccent)
                    Spacer(Modifier.width(8.dp))
                    Text("VyaparSetu AI Sahayak", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                }
                Text(
                    "Hindi, Hinglish & English voice or text commands • Confirms before saving",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickPrompts.forEach { prompt ->
                        AssistChip(
                            onClick = { onSendCommand(prompt) },
                            label = { Text(prompt) }
                        )
                    }
                }
            }
        }

        // Chat List
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Namaste! Main aapka VyaparSetu AI Sahayak hoon.", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Try saying or typing:\n• \"Sharma Traders ko 10 carton detergent becha\"\n• \"Ramesh se 15000 rupaye payment mila\"\n• \"Kaunsa maal khatam hone wala hai?\"",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            items(messages.sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }, key = { it.id }) { msg ->
                val isUser = msg.role == "USER"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        tonalElevation = if (isUser) 0.dp else 1.dp,
                        modifier = Modifier.widthIn(max = 310.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                            if (msg.executed && msg.actionSummary.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Executed: ${msg.actionSummary}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PositiveEmerald
                                )
                            }
                        }
                    }
                }
            }

            if (aiRunState is AiRunState.Thinking) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Soch raha hoon...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (aiRunState is AiRunState.Error) {
                item {
                    Surface(color = AlertRedContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(aiRunState.message, color = AlertRed, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                    }
                }
            }
        }

        // Structured Confirmation Preview Card (Never execute financial mutation without approval!)
        pendingAction?.let { action ->
            Surface(
                color = SaffronContainer,
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = SaffronAccent)
                        Spacer(Modifier.width(8.dp))
                        Text("Confirm Action Before Saving", style = MaterialTheme.typography.titleSmall, color = OnSaffronContainer)
                    }
                    Spacer(Modifier.height(6.dp))
                    when (action) {
                        is PendingAiAction.CreateSalePreview -> {
                            Text("Sale to: ${action.customerDisplayName}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("${action.product.name} × ${formatQty(action.quantity)} ${action.product.unit} @ ${formatInr(action.rate)} + GST ${formatInr(action.gstAmount)}")
                            Text("Total: ${formatInr(action.totalAmount)} (${action.paymentMethod})", fontWeight = FontWeight.Bold)
                            if (!action.stockOk) {
                                Text("Warning: Only ${formatQty(action.product.currentStock)} in stock!", color = AlertRed, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        is PendingAiAction.CreatePurchasePreview -> {
                            Text("Purchase from: ${action.supplier.name}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("${action.product.name} × ${formatQty(action.quantity)} ${action.product.unit} @ ${formatInr(action.rate)}")
                            Text("Total: ${formatInr(action.totalAmount)} (${action.paymentMethod})", fontWeight = FontWeight.Bold)
                        }
                        is PendingAiAction.RecordPaymentPreview -> {
                            Text("${action.partyType} Payment: ${action.partyName}", fontWeight = FontWeight.SemiBold)
                            Text("Amount: ${formatInr(action.amount)} via ${action.method}")
                        }
                        is PendingAiAction.WhatsAppReminderPreview -> {
                            Text("Send WhatsApp Reminder to ${action.partyName}", fontWeight = FontWeight.SemiBold)
                            Text(action.message, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onDismissAction, modifier = Modifier.weight(1f)) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                onConfirmAction { phone, msg ->
                                    shareTextOnWhatsApp(context, phone, msg)
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("ai_confirm_button")
                        ) {
                            Text("Confirm & Execute")
                        }
                    }
                }
            }
        }

        // Bottom Voice + Text Input Bar
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (granted) startVoiceRecognition()
                        else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier.testTag("ai_voice_mic_button")
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                        contentDescription = "Voice Command",
                        tint = if (isListening) AlertRed else MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text(if (isListening) "Listening..." else "Boliye ya likhiye (Hinglish/English)...") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f).testTag("ai_command_input")
                )
                Spacer(Modifier.width(6.dp))
                IconButton(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            onSendCommand(inputText)
                            inputText = ""
                        }
                    },
                    enabled = inputText.isNotBlank() && aiRunState !is AiRunState.Thinking,
                    modifier = Modifier.testTag("ai_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send command", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
