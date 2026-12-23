package com.example.core

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.Product
import com.example.data.SaleInvoice
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

data class CsvProductRow(
    val name: String,
    val sku: String,
    val category: String,
    val unit: String,
    val purchasePrice: Double,
    val sellingPrice: Double,
    val wholesalePrice: Double,
    val gstRate: Double,
    val openingStock: Double,
    val minStockLevel: Double,
    val barcode: String
)

object CsvImportExport {

    fun parseProductsCsv(context: Context, uri: Uri): List<CsvProductRow> {
        val rows = mutableListOf<CsvProductRow>()
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BufferedReader(InputStreamReader(stream)).use { reader ->
                val lines = reader.readLines().filter { it.isNotBlank() }
                if (lines.isEmpty()) return emptyList()
                val startIndex = if (lines.first().lowercase().contains("name")) 1 else 0
                for (i in startIndex until lines.size) {
                    val cols = splitCsvLine(lines[i])
                    if (cols.isEmpty() || cols[0].isBlank()) continue
                    val name = cols.getOrNull(0)?.trim().orEmpty().take(140)
                    val sku = cols.getOrNull(1)?.trim().orEmpty().ifBlank {
                        "SKU-${name.take(4).uppercase()}-${100 + i}"
                    }
                    val category = cols.getOrNull(2)?.trim().orEmpty().ifBlank { "General" }
                    val unit = cols.getOrNull(3)?.trim().orEmpty().ifBlank { "Pcs" }
                    val purchasePrice = cols.getOrNull(4)?.trim()?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    val sellingPrice = cols.getOrNull(5)?.trim()?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: purchasePrice
                    val wholesalePrice = cols.getOrNull(6)?.trim()?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: sellingPrice
                    val gstRate = cols.getOrNull(7)?.trim()?.toDoubleOrNull()?.coerceIn(0.0, 28.0) ?: 0.0
                    val stock = cols.getOrNull(8)?.trim()?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    val minStock = cols.getOrNull(9)?.trim()?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 5.0
                    val barcode = cols.getOrNull(10)?.trim().orEmpty()
                    rows.add(
                        CsvProductRow(
                            name = name,
                            sku = sku,
                            category = category,
                            unit = unit,
                            purchasePrice = purchasePrice,
                            sellingPrice = sellingPrice,
                            wholesalePrice = wholesalePrice,
                            gstRate = gstRate,
                            openingStock = stock,
                            minStockLevel = minStock,
                            barcode = barcode
                        )
                    )
                }
            }
        }
        return rows
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(sb.toString())
                    sb.clear()
                }
                else -> sb.append(ch)
            }
        }
        result.add(sb.toString())
        return result
    }

    fun exportProductsCsv(context: Context, products: List<Product>): Uri {
        val sb = StringBuilder()
        sb.appendLine("Name,SKU,Category,Unit,PurchasePrice,SellingPrice,WholesalePrice,GSTRate,CurrentStock,MinStock,Barcode")
        products.forEach { p ->
            sb.appendLine(
                listOf(
                    escapeCsv(p.name),
                    escapeCsv(p.sku),
                    escapeCsv(p.category),
                    escapeCsv(p.unit),
                    p.purchasePrice,
                    p.sellingPrice,
                    p.wholesalePrice,
                    p.gstRate,
                    p.currentStock,
                    p.minStockLevel,
                    escapeCsv(p.barcode)
                ).joinToString(",")
            )
        }
        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(outDir, "vyaparsetu_inventory.csv")
        file.writeText(sb.toString())
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun exportSalesCsv(context: Context, sales: List<SaleInvoice>): Uri {
        val sb = StringBuilder()
        sb.appendLine("InvoiceNo,Date,Customer,Items,Subtotal,Discount,Tax,Total,Paid,BalanceDue,Method,Status")
        sales.forEach { s ->
            sb.appendLine(
                listOf(
                    escapeCsv(s.invoiceNumber),
                    escapeCsv(formatDateOnly(s.createdAt)),
                    escapeCsv(s.customerName),
                    escapeCsv(s.itemsSummary),
                    s.subtotal,
                    s.discountAmount,
                    s.taxAmount,
                    s.totalAmount,
                    s.paidAmount,
                    s.balanceDue,
                    s.paymentMethod,
                    s.status
                ).joinToString(",")
            )
        }
        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(outDir, "vyaparsetu_sales_report.csv")
        file.writeText(sb.toString())
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private fun escapeCsv(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
