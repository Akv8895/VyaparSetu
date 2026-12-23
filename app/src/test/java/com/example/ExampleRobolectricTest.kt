package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.core.CsvImportExport
import com.example.data.Product
import com.example.data.SaleInvoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun verifyAppResourcesAndFirebaseDbConfig() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        val dbId = context.getString(R.string.firestore_database_id)
        assertEquals("VyaparSetu", appName)
        assertTrue("Expected provisioned Firestore DB ID", dbId.isNotBlank() && dbId != "(default)")
    }

    @Test
    fun verifyCsvImportAndExportRoundTrip() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleCsv = """
            Name,SKU,Category,Unit,PurchasePrice,SellingPrice,WholesalePrice,GSTRate,Stock,MinStock,Barcode
            "Toor Dal, Premium",TD-50,Pulses,Bag,4200,4550,4400,5,25,5,8901234567890
            Basmati Rice 25kg,BR-25,Grains,Bag,1900,2200,2050,5,40,8,
        """.trimIndent()
        val tempFile = File(context.cacheDir, "test_import.csv").apply { writeText(sampleCsv) }
        val parsed = CsvImportExport.parseProductsCsv(context, Uri.fromFile(tempFile))

        assertEquals(2, parsed.size)
        assertEquals("Toor Dal, Premium", parsed[0].name)
        assertEquals(4400.0, parsed[0].wholesalePrice, 0.01)
        assertEquals(25.0, parsed[0].openingStock, 0.01)

        val productExportUri = CsvImportExport.exportProductsCsv(
            context,
            listOf(
                Product(
                    id = "p1",
                    name = "Toor Dal, Premium",
                    sku = "TD-50",
                    category = "Pulses",
                    unit = "Bag",
                    purchasePrice = 4200.0,
                    sellingPrice = 4550.0,
                    wholesalePrice = 4400.0,
                    gstRate = 5.0,
                    currentStock = 25.0,
                    minStockLevel = 5.0
                )
            )
        )
        assertNotNull(productExportUri)

        val salesExportUri = CsvImportExport.exportSalesCsv(
            context,
            listOf(
                SaleInvoice(
                    id = "s1",
                    invoiceNumber = "VS-0001",
                    customerName = "Shiva Kirana",
                    itemsSummary = "Toor Dal x2",
                    subtotal = 8800.0,
                    taxAmount = 440.0,
                    totalAmount = 9240.0,
                    paidAmount = 9240.0,
                    balanceDue = 0.0,
                    paymentMethod = "UPI",
                    status = "COMPLETED"
                )
            )
        )
        assertNotNull(salesExportUri)
        val salesCsvFile = File(context.cacheDir, "exports/vyaparsetu_sales_report.csv")
        assertTrue(salesCsvFile.exists() && salesCsvFile.readText().contains("VS-0001"))
    }
}
