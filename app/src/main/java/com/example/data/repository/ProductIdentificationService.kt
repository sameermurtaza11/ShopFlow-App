package com.example.data.repository

import com.example.data.local.InventoryDao
import com.example.data.local.ProductEntity

/**
 * Result of resolving a scanned barcode or typed code/SKU.
 */
sealed class ProductIdentificationResult {
    data class ExactMatch(val product: ProductEntity, val matchedBy: String) : ProductIdentificationResult()
    data class AmbiguousMatch(val code: String, val matches: List<ProductEntity>) : ProductIdentificationResult()
    data class NotFound(val code: String) : ProductIdentificationResult()
}

/**
 * Global, single-source-of-truth product identification service reused across
 * New Sale (POS), Add/Edit Product, New Purchase, Product Lookup (Price Check), and Inventory.
 */
class ProductIdentificationService(private val inventoryDao: InventoryDao) {

    suspend fun identifyByCode(rawCode: String): ProductIdentificationResult {
        val code = rawCode.trim()
        if (code.isEmpty()) return ProductIdentificationResult.NotFound("")

        // 1. Exact barcode match (checks for legacy duplicates to warn user honestly)
        val barcodeMatches = inventoryDao.getProductsByBarcode(code)
        when {
            barcodeMatches.size == 1 -> return ProductIdentificationResult.ExactMatch(barcodeMatches.first(), "BARCODE")
            barcodeMatches.size > 1 -> return ProductIdentificationResult.AmbiguousMatch(code, barcodeMatches)
        }

        // 2. Exact SKU match (case-insensitive, active products only)
        inventoryDao.getProductBySku(code)?.let {
            return ProductIdentificationResult.ExactMatch(it, "SKU")
        }

        return ProductIdentificationResult.NotFound(code)
    }

    /** Checks if another active product already uses [barcode]. Excludes [excludeProductId] when editing. */
    suspend fun findBarcodeConflicts(barcode: String, excludeProductId: Long = 0L): List<ProductEntity> {
        val clean = barcode.trim()
        if (clean.isEmpty()) return emptyList()
        return inventoryDao.getProductsByBarcode(clean).filter { it.id != excludeProductId }
    }

    /** Checks if another product (optionally including soft-deleted) already uses [sku]. */
    suspend fun findSkuConflict(sku: String, excludeProductId: Long = 0L): ProductEntity? {
        val clean = sku.trim().uppercase()
        if (clean.isEmpty()) return null
        val match = inventoryDao.getAnyProductBySku(clean) ?: return null
        return if (match.id != excludeProductId) match else null
    }
}
