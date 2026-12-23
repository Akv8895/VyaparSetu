package com.example.data

import android.util.Log
import com.example.core.formatInr
import com.example.core.formatQty
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiAssistantRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class AiParsedCommand(
    val intent: String,
    val replyText: String,
    val partyName: String? = null,
    val productName: String? = null,
    val quantity: Double? = null,
    val unitPrice: Double? = null,
    val paymentMethod: String? = null,
    val amount: Double? = null,
    val missingDetailsPrompt: String? = null
)

class AiAssistantRepository {

    private val commandSchema = Schema.obj(
        properties = mapOf(
            "intent" to Schema.enumeration(
                values = listOf(
                    "CREATE_SALE",
                    "CREATE_PURCHASE",
                    "RECORD_PAYMENT",
                    "QUERY_ANALYTICS",
                    "WHATSAPP_REMINDER",
                    "NEED_CLARIFICATION"
                ),
                description = "Detected wholesale business intent"
            ),
            "replyText" to Schema.string(
                description = "Clear response in Hindi/Hinglish/English using only real numbers from provided business data"
            ),
            "partyName" to Schema.string(
                description = "Customer or supplier name mentioned in command",
                nullable = true
            ),
            "productName" to Schema.string(
                description = "Product name mentioned in command",
                nullable = true
            ),
            "quantity" to Schema.double(
                description = "Numeric quantity of units/cartons",
                nullable = true
            ),
            "unitPrice" to Schema.double(
                description = "Rate per unit in INR",
                nullable = true
            ),
            "paymentMethod" to Schema.string(
                description = "One of CASH, UPI, BANK_TRANSFER, CREDIT",
                nullable = true
            ),
            "amount" to Schema.double(
                description = "Payment amount in INR",
                nullable = true
            ),
            "missingDetailsPrompt" to Schema.string(
                description = "Polite question asking for missing details if incomplete",
                nullable = true
            )
        ),
        optionalProperties = listOf(
            "partyName",
            "productName",
            "quantity",
            "unitPrice",
            "paymentMethod",
            "amount",
            "missingDetailsPrompt"
        )
    )

    private val systemPrompt = content {
        text(
            """
            You are VyaparSetu Sahayak, a smart wholesale business assistant for Indian shopkeepers in Varanasi and across India.
            You understand natural Hindi, Hinglish (Roman Hindi + English), and English.
            CRITICAL RULES:
            1. NEVER invent stock levels, prices, customer balances, sales totals, or profits. Use ONLY the live database snapshot provided in the prompt.
            2. If the user asks to create a sale ("becha", "bill banao"), purchase ("kharida", "purchase entry"), or record payment ("payment mila", "udhaar jama", "diya"), extract structured fields accurately and set intent accordingly.
            3. If quantity, product, or party is missing or ambiguous for a financial action, set intent to NEED_CLARIFICATION and ask concisely in missingDetailsPrompt.
            4. If the user asks a question ("kitna udhaar hai", "aaj ki sales", "kaunsa maal khatam hone wala hai", "is mahine ka profit", "top selling products"), set intent to QUERY_ANALYTICS and answer using exact INR figures from the live snapshot.
            5. If the user asks to send a bill or reminder on WhatsApp, set intent to WHATSAPP_REMINDER and extract partyName.
            """.trimIndent()
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = commandSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun analyzeCommand(
        userQuery: String,
        businessName: String,
        preferredLang: String,
        products: List<Product>,
        customers: List<Customer>,
        suppliers: List<Supplier>,
        sales: List<SaleInvoice>,
        purchases: List<PurchaseEntry>,
        expenses: List<ExpenseRecord>
    ): AiParsedCommand {
        val activeProducts = products.filter { !it.archived }
        val lowStock = activeProducts.filter { it.currentStock <= it.minStockLevel }
        val totalStockVal = activeProducts.sumOf { it.currentStock * it.purchasePrice }
        val validSales = sales.filter { it.status != "CANCELLED" && it.status != "RETURNED" }
        val totalSalesAmt = validSales.sumOf { it.totalAmount }
        val totalCogs = validSales.sumOf { it.cogsAmount }
        val totalExpenses = expenses.sumOf { it.amount }
        val grossProfit = totalSalesAmt - totalCogs
        val netProfit = grossProfit - totalExpenses
        val totalPurchasesAmt = purchases.sumOf { it.totalAmount }
        val custUdhaar = customers.sumOf { it.outstandingBalance }
        val supPayable = suppliers.sumOf { it.outstandingBalance }

        val topProductsText = activeProducts.take(15).joinToString("; ") {
            "${it.name} (Stock: ${formatQty(it.currentStock)} ${it.unit}, Wholesale: ${formatInr(it.wholesalePrice)}, Cost: ${formatInr(it.purchasePrice)}, GST: ${formatQty(it.gstRate)}%)"
        }
        val lowStockText = lowStock.take(12).joinToString("; ") {
            "${it.name} (${formatQty(it.currentStock)}/${formatQty(it.minStockLevel)} ${it.unit})"
        }
        val customerText = customers.take(20).joinToString("; ") {
            "${it.name} (Udhaar: ${formatInr(it.outstandingBalance)}, Phone: ${it.phone})"
        }
        val supplierText = suppliers.take(15).joinToString("; ") {
            "${it.name} (Payable: ${formatInr(it.outstandingBalance)})"
        }

        val prompt = """
            Business: $businessName | Preferred Language: $preferredLang
            LIVE METRICS:
            - Total Sales (${validSales.size} bills): ${formatInr(totalSalesAmt)}
            - Total Purchases (${purchases.size} bills): ${formatInr(totalPurchasesAmt)}
            - Gross Profit (Sales - COGS): ${formatInr(grossProfit)}
            - Operating Expenses: ${formatInr(totalExpenses)}
            - Net Profit (Gross - Expenses): ${formatInr(netProfit)}
            - Inventory Valuation: ${formatInr(totalStockVal)} (${activeProducts.size} active items)
            - Total Customer Udhaar: ${formatInr(custUdhaar)}
            - Total Supplier Payable: ${formatInr(supPayable)}
            LOW STOCK ITEMS: ${lowStockText.ifBlank { "None" }}
            PRODUCTS: ${topProductsText.ifBlank { "No products yet" }}
            CUSTOMERS: ${customerText.ifBlank { "No customers yet" }}
            SUPPLIERS: ${supplierText.ifBlank { "No suppliers yet" }}

            USER COMMAND: "$userQuery"
        """.trimIndent()

        val jsonStr = runWithFallback { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }

        if (jsonStr.isBlank()) {
            throw IllegalStateException("AI assistant returned an empty response.")
        }

        val json = JSONObject(jsonStr)
        return AiParsedCommand(
            intent = json.optString("intent", "QUERY_ANALYTICS"),
            replyText = json.optString("replyText", "Done."),
            partyName = json.optString("partyName").takeIf { it.isNotBlank() && it != "null" },
            productName = json.optString("productName").takeIf { it.isNotBlank() && it != "null" },
            quantity = if (json.has("quantity") && !json.isNull("quantity")) json.optDouble("quantity") else null,
            unitPrice = if (json.has("unitPrice") && !json.isNull("unitPrice")) json.optDouble("unitPrice") else null,
            paymentMethod = json.optString("paymentMethod").takeIf { it.isNotBlank() && it != "null" },
            amount = if (json.has("amount") && !json.isNull("amount")) json.optDouble("amount") else null,
            missingDetailsPrompt = json.optString("missingDetailsPrompt").takeIf { it.isNotBlank() && it != "null" }
        )
    }
}
