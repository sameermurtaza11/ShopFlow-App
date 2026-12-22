package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.local.*
import java.io.File
import java.io.FileOutputStream

object ExportUtils {

    private fun exportDir(context: Context): File =
        File(context.cacheDir, "exports").apply { mkdirs() }

    private fun shareFile(context: Context, file: File, mimeType: String, title: String, text: String? = null) {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            if (!text.isNullOrBlank()) putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    fun shareTextMessage(context: Context, message: String, title: String = "Share via WhatsApp or App") {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    private fun itemQtyLabel(item: SaleItemEntity): String {
        val qm = if (item.qtyMilli > 0L) item.qtyMilli else QtyUtils.toMilli(item.qty)
        return QtyUtils.formatQty(qm)
    }

    /** Formats a clean ESC/POS-friendly plain-text receipt sized for 58mm (32 chars) or 80mm (48 chars) thermal printers. */
    fun formatThermalReceiptText(
        business: BusinessEntity,
        sale: SaleEntity,
        items: List<SaleItemEntity>,
        payments: List<SalePaymentEntity>,
        widthMm: Int = business.receiptWidthMm
    ): String {
        val cols = if (widthMm >= 80) 48 else 32
        val sep = "-".repeat(cols)
        val hasReturns = sale.returnedTotalPaisa > 0L
        return buildString {
            appendLine(business.shopName.ifBlank { "ShopConsole" }.take(cols))
            if (business.address.isNotBlank()) appendLine(business.address.take(cols))
            if (business.phone.isNotBlank()) appendLine("Tel: ${business.phone}")
            appendLine(sep)
            appendLine("INV: ${sale.invoiceNumber}")
            appendLine("Date: ${DateUtils.formatDateTime(sale.createdAt)}")
            appendLine("Cust: ${sale.customerNameSnapshot.take(cols - 6)}")
            appendLine(sep)
            items.forEach { item ->
                appendLine(item.productNameSnapshot.take(cols))
                val left = "  ${itemQtyLabel(item)} x ${MoneyUtils.formatPkr(item.unitPricePaisa, false)}"
                val right = MoneyUtils.formatPkr(item.lineTotalPaisa, false)
                val pad = (cols - left.length - right.length).coerceAtLeast(1)
                appendLine(left + " ".repeat(pad) + right)
            }
            appendLine(sep)
            if (hasReturns) {
                val orig = if (sale.originalTotalPaisa > 0L) sale.originalTotalPaisa else sale.totalPaisa + sale.returnedTotalPaisa
                appendLine("ORIG : ${MoneyUtils.formatPkr(orig)}")
                appendLine("RET  : -${MoneyUtils.formatPkr(sale.returnedTotalPaisa)}")
                appendLine("NET  : ${MoneyUtils.formatPkr(sale.totalPaisa)}")
            } else {
                appendLine("TOTAL: ${MoneyUtils.formatPkr(sale.totalPaisa)}")
            }
            appendLine("PAID : ${MoneyUtils.formatPkr(sale.paidPaisa)}")
            if (sale.balanceDuePaisa > 0L) {
                appendLine("DUE  : ${MoneyUtils.formatPkr(sale.balanceDuePaisa)}")
            }
            if (payments.isNotEmpty()) {
                appendLine("Via  : ${payments.joinToString { it.method }}")
            }
            appendLine(sep)
            appendLine(business.invoiceFooter.ifBlank { "Thank you for your business!" })
            appendLine("Powered by ShopConsole")
        }
    }

    fun formatPurchaseReturnText(
        business: BusinessEntity,
        purchaseReturn: PurchaseReturnEntity,
        supplierName: String
    ): String = buildString {
        appendLine(business.shopName.ifBlank { "ShopConsole" })
        appendLine("PURCHASE RETURN: ${purchaseReturn.returnNumber}")
        appendLine("Supplier: $supplierName")
        appendLine("Against: ${purchaseReturn.invoiceNumberSnapshot}")
        appendLine("Total Return: ${MoneyUtils.formatPkr(purchaseReturn.totalAmountPaisa)}")
        appendLine("Cash Refunded: ${MoneyUtils.formatPkr(purchaseReturn.cashRefundedPaisa)}")
        appendLine("Payable Adj: ${MoneyUtils.formatPkr(purchaseReturn.payableAdjustedPaisa)}")
        if (purchaseReturn.notes.isNotBlank()) appendLine("Note: ${purchaseReturn.notes}")
        appendLine("Date: ${DateUtils.formatDateTime(purchaseReturn.createdAt)}")
        appendLine("Powered by ShopConsole")
    }

    fun generateAndShareInvoicePdf(
        context: Context,
        business: BusinessEntity,
        sale: SaleEntity,
        items: List<SaleItemEntity>,
        payments: List<SalePaymentEntity>
    ) {
        val doc = PdfDocument()
        val pageWidth = if (business.receiptWidthMm >= 80) 420 else 360
        val pageHeight = (330 + items.size * 26 + payments.size * 18).coerceAtLeast(520)
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint().apply { color = Color.rgb(27, 128, 101); textSize = 16f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true }
        val boldPaint = Paint().apply { color = Color.rgb(38, 51, 46); textSize = 10f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true }
        val bodyPaint = Paint().apply { color = Color.rgb(51, 65, 85); textSize = 9.5f; isAntiAlias = true }
        val mutedPaint = Paint().apply { color = Color.rgb(104, 118, 111); textSize = 8.5f; isAntiAlias = true }
        val rightPaint = Paint(bodyPaint).apply { textAlign = Paint.Align.RIGHT }
        val rightBold = Paint(boldPaint).apply { textAlign = Paint.Align.RIGHT }
        val linePaint = Paint().apply { color = Color.rgb(203, 216, 210); strokeWidth = 1f }

        var y = 30f
        canvas.drawText(business.shopName.ifBlank { "ShopConsole" }, 20f, y, titlePaint); y += 16f
        canvas.drawText(business.address, 20f, y, mutedPaint); y += 12f
        canvas.drawText("Phone: ${business.phone}", 20f, y, mutedPaint); y += 16f
        canvas.drawLine(20f, y, pageWidth - 20f, y, linePaint); y += 16f

        canvas.drawText("INVOICE: ${sale.invoiceNumber}", 20f, y, boldPaint)
        canvas.drawText(DateUtils.formatDateTime(sale.createdAt), pageWidth - 20f, y, rightPaint); y += 14f
        canvas.drawText("Customer: ${sale.customerNameSnapshot}", 20f, y, bodyPaint); y += 16f
        canvas.drawLine(20f, y, pageWidth - 20f, y, linePaint); y += 14f

        canvas.drawText("Item", 20f, y, boldPaint)
        canvas.drawText("Qty", pageWidth - 150f, y, boldPaint)
        canvas.drawText("Rate", pageWidth - 105f, y, boldPaint)
        canvas.drawText("Total", pageWidth - 20f, y, rightBold); y += 8f
        canvas.drawLine(20f, y, pageWidth - 20f, y, linePaint); y += 14f

        for (item in items) {
            canvas.drawText(item.productNameSnapshot.take(24), 20f, y, bodyPaint)
            canvas.drawText(itemQtyLabel(item), pageWidth - 148f, y, bodyPaint)
            canvas.drawText(MoneyUtils.formatPkr(item.unitPricePaisa, false), pageWidth - 105f, y, bodyPaint)
            canvas.drawText(MoneyUtils.formatPkr(item.lineTotalPaisa, false), pageWidth - 20f, y, rightPaint)
            y += 18f
        }

        y += 4f
        canvas.drawLine(20f, y, pageWidth - 20f, y, linePaint); y += 15f
        canvas.drawText("Subtotal", pageWidth - 140f, y, bodyPaint)
        canvas.drawText(MoneyUtils.formatPkr(sale.subtotalPaisa), pageWidth - 20f, y, rightPaint); y += 14f
        if (sale.discountPaisa > 0L) {
            canvas.drawText("Discount", pageWidth - 140f, y, bodyPaint)
            canvas.drawText("-${MoneyUtils.formatPkr(sale.discountPaisa)}", pageWidth - 20f, y, rightPaint); y += 14f
        }
        if (sale.taxPaisa > 0L) {
            canvas.drawText("Tax", pageWidth - 140f, y, bodyPaint)
            canvas.drawText(MoneyUtils.formatPkr(sale.taxPaisa), pageWidth - 20f, y, rightPaint); y += 14f
        }
        if (sale.returnedTotalPaisa > 0L) {
            val orig = if (sale.originalTotalPaisa > 0L) sale.originalTotalPaisa else sale.totalPaisa + sale.returnedTotalPaisa
            canvas.drawText("Original Total", pageWidth - 140f, y, bodyPaint)
            canvas.drawText(MoneyUtils.formatPkr(orig), pageWidth - 20f, y, rightPaint); y += 14f
            canvas.drawText("Returned", pageWidth - 140f, y, bodyPaint)
            canvas.drawText("-${MoneyUtils.formatPkr(sale.returnedTotalPaisa)}", pageWidth - 20f, y, rightPaint); y += 14f
        }
        canvas.drawText(if (sale.returnedTotalPaisa > 0L) "NET TOTAL" else "TOTAL", pageWidth - 140f, y, boldPaint)
        canvas.drawText(MoneyUtils.formatPkr(sale.totalPaisa), pageWidth - 20f, y, rightBold); y += 16f
        canvas.drawText("Paid", pageWidth - 140f, y, bodyPaint)
        canvas.drawText(MoneyUtils.formatPkr(sale.paidPaisa), pageWidth - 20f, y, rightPaint); y += 14f
        canvas.drawText("Balance Due", pageWidth - 140f, y, boldPaint)
        canvas.drawText(MoneyUtils.formatPkr(sale.balanceDuePaisa), pageWidth - 20f, y, rightBold); y += 18f

        if (payments.isNotEmpty()) {
            canvas.drawText("Payments Received:", 20f, y, mutedPaint); y += 12f
            payments.forEach {
                canvas.drawText("${it.accountNameSnapshot}: ${MoneyUtils.formatPkr(it.amountPaisa)}", 24f, y, mutedPaint)
                y += 12f
            }
        }
        y += 12f
        val center = Paint(mutedPaint).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(business.invoiceFooter.ifBlank { "Thank you for your business!" }, pageWidth / 2f, y, center); y += 12f
        canvas.drawText("Generated with ShopConsole", pageWidth / 2f, y, center)

        doc.finishPage(page)
        val file = File(exportDir(context), "ShopConsole_${sale.invoiceNumber}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()

        val summary = "${business.shopName}\nInvoice: ${sale.invoiceNumber}\nTotal: ${MoneyUtils.formatPkr(sale.totalPaisa)}\nPaid: ${MoneyUtils.formatPkr(sale.paidPaisa)}\nBalance: ${MoneyUtils.formatPkr(sale.balanceDuePaisa)}"
        shareFile(context, file, "application/pdf", "Share Invoice ${sale.invoiceNumber}", summary)
    }

    fun generateAndShareKhataStatementPdf(
        context: Context,
        business: BusinessEntity,
        partyName: String,
        partyPhone: String,
        currentBalancePaisa: Long,
        isCustomer: Boolean,
        rows: List<Triple<Long, String, String>>
    ) {
        val doc = PdfDocument()
        val w = 595
        val h = (260 + rows.size * 22).coerceAtLeast(600)
        val page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, 1).create())
        val c = page.canvas

        val hPaint = Paint().apply { color = Color.rgb(27, 128, 101); textSize = 18f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true }
        val bPaint = Paint().apply { color = Color.rgb(38, 51, 46); textSize = 11f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true }
        val rPaint = Paint().apply { color = Color.rgb(51, 65, 85); textSize = 10f; isAntiAlias = true }
        val linePaint = Paint().apply { color = Color.rgb(203, 216, 210); strokeWidth = 1f }

        var y = 40f
        c.drawText("${business.shopName.ifBlank { "ShopConsole" }} — Ledger Statement", 32f, y, hPaint); y += 20f
        c.drawText("${if (isCustomer) "Customer" else "Supplier"}: $partyName  |  $partyPhone", 32f, y, bPaint); y += 16f
        val balStatus = when {
            isCustomer && currentBalancePaisa > 0L -> "Customer owes shop: ${MoneyUtils.formatPkr(currentBalancePaisa)}"
            isCustomer && currentBalancePaisa < 0L -> "Shop owes customer: ${MoneyUtils.formatPkr(-currentBalancePaisa)}"
            !isCustomer && currentBalancePaisa > 0L -> "Shop owes supplier: ${MoneyUtils.formatPkr(currentBalancePaisa)}"
            !isCustomer && currentBalancePaisa < 0L -> "Advance paid to supplier: ${MoneyUtils.formatPkr(-currentBalancePaisa)}"
            else -> "Balance Settled (Rs. 0)"
        }
        c.drawText(balStatus, 32f, y, bPaint); y += 16f
        c.drawLine(32f, y, w - 32f, y, linePaint); y += 18f

        c.drawText("Date", 32f, y, bPaint)
        c.drawText("Details", 130f, y, bPaint)
        c.drawText("Amount / Balance", w - 180f, y, bPaint); y += 10f
        c.drawLine(32f, y, w - 32f, y, linePaint); y += 16f

        rows.forEach { (date, desc, amt) ->
            c.drawText(DateUtils.formatDate(date), 32f, y, rPaint)
            c.drawText(desc.take(40), 130f, y, rPaint)
            c.drawText(amt, w - 180f, y, rPaint)
            y += 20f
        }
        y += 16f
        c.drawText("Powered by ShopConsole — Your business. Under control.", 32f, y, rPaint)

        doc.finishPage(page)
        val safeName = partyName.replace(Regex("[^a-zA-Z0-9]+"), "_")
        val file = File(exportDir(context), "ShopConsole_Ledger_${safeName}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()

        shareFile(context, file, "application/pdf", "Share Ledger Statement", "${business.shopName}\n$partyName\n$balStatus")
    }

    fun exportSalesCsv(context: Context, sales: List<SaleEntity>) {
        val sb = StringBuilder()
        sb.appendLine("Invoice,Date,Customer,Subtotal PKR,Discount PKR,Tax PKR,Original Total PKR,Returned PKR,Net Total PKR,Paid PKR,Balance Due PKR,COGS PKR,Gross Profit PKR,Payment Method,Status")
        sales.forEach { s ->
            val orig = if (s.originalTotalPaisa > 0L) s.originalTotalPaisa else s.totalPaisa + s.returnedTotalPaisa
            val profit = s.totalPaisa - s.totalCogsPaisa
            sb.appendLine(
                "${s.invoiceNumber},${DateUtils.formatIso(s.createdAt)},\"${s.customerNameSnapshot}\"," +
                    "${MoneyUtils.pkrToInputString(s.subtotalPaisa).ifEmpty { "0" }}," +
                    "${MoneyUtils.pkrToInputString(s.discountPaisa).ifEmpty { "0" }}," +
                    "${MoneyUtils.pkrToInputString(s.taxPaisa).ifEmpty { "0" }}," +
                    "${MoneyUtils.pkrToInputString(orig).ifEmpty { "0" }}," +
                    "${MoneyUtils.pkrToInputString(s.returnedTotalPaisa).ifEmpty { "0" }}," +
                    "${MoneyUtils.pkrToInputString(s.totalPaisa).ifEmpty { "0" }}," +
                    "${MoneyUtils.pkrToInputString(s.paidPaisa).ifEmpty { "0" }}," +
                    "${MoneyUtils.pkrToInputString(s.balanceDuePaisa).ifEmpty { "0" }}," +
                    "${MoneyUtils.pkrToInputString(s.totalCogsPaisa).ifEmpty { "0" }}," +
                    "${MoneyUtils.pkrToInputString(profit).ifEmpty { "0" }}," +
                    "${s.paymentMethodSummary},${s.status}"
            )
        }
        val file = File(exportDir(context), "shopconsole_sales_report.csv")
        file.writeText(sb.toString())
        shareFile(context, file, "text/csv", "Export Sales Report (CSV)")
    }

    fun exportInventoryCsv(context: Context, products: List<ProductEntity>) {
        val sb = StringBuilder()
        sb.appendLine("SKU,Barcode,Product Name,Category,Stock,Unit,Min Stock,Avg Cost PKR,Selling Price PKR,Inventory Value PKR,Status")
        products.forEach { p ->
            val sm = if (p.currentStockMilli != 0L || p.currentStock == 0L) p.currentStockMilli else QtyUtils.toMilli(p.currentStock)
            val invVal = MoneyUtils.multiplyPriceByQtyMilli(p.weightedAvgCostPaisa, sm.coerceAtLeast(0L))
            sb.appendLine(
                "${p.sku},${p.barcode},\"${p.name}\",\"${p.categoryNameSnapshot}\"," +
                    "${QtyUtils.formatQty(sm)},${p.unitName},${p.minStockLevel}," +
                    "${MoneyUtils.pkrToInputString(p.weightedAvgCostPaisa).ifEmpty { "0" }}," +
                    "${MoneyUtils.pkrToInputString(p.sellingPricePaisa).ifEmpty { "0" }}," +
                    "${MoneyUtils.pkrToInputString(invVal).ifEmpty { "0" }},${p.status}"
            )
        }
        val file = File(exportDir(context), "shopconsole_inventory_report.csv")
        file.writeText(sb.toString())
        shareFile(context, file, "text/csv", "Export Inventory Report (CSV)")
    }
}
