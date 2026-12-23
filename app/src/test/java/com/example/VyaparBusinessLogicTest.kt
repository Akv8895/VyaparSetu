package com.example

import com.example.core.formatInr
import com.example.core.formatQty
import com.example.data.CartLineItem
import org.junit.Assert.assertEquals
import org.junit.Test

class VyaparBusinessLogicTest {

    @Test
    fun cartLineItem_calculatesSubtotalTaxTotalAndCogsCorrectly() {
        val item = CartLineItem(
            productId = "p1",
            productName = "Fortune Mustard Oil 15L Tin",
            unit = "Tin",
            quantity = 4.0,
            rate = 1850.0,
            costPrice = 1700.0,
            gstRate = 5.0
        )

        assertEquals(7400.0, item.lineSubtotal, 0.001)
        assertEquals(370.0, item.lineTax, 0.001)
        assertEquals(7770.0, item.lineTotal, 0.001)
        assertEquals(6800.0, item.lineCogs, 0.001)
    }

    @Test
    fun formatters_renderIndianCurrencyAndCleanQuantities() {
        assertEquals("₹1,25,450", formatInr(125450.0))
        assertEquals("₹1,00,00,000", formatInr(10000000.0))
        assertEquals("₹499.50", formatInr(499.5))
        assertEquals("-₹2,500", formatInr(-2500.0))
        assertEquals("10", formatQty(10.0))
        assertEquals("2.50", formatQty(2.5))
    }
}
