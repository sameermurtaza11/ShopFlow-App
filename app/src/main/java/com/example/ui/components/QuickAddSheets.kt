package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.ui.ShopFlowViewModel
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.LocalFinancialColors
import com.example.util.MoneyUtils
import com.example.util.QtyUtils
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Generates a collision-safe SKU suggestion like "SKU-7F2A91".
 */
fun generateSuggestedSku(prefix: String = "SKU"): String {
    val cleanPrefix = prefix.trim().uppercase().filter { it.isLetterOrDigit() }.take(4).ifBlank { "SKU" }
    val token = UUID.randomUUID().toString().replace("-", "").take(6).uppercase()
    return "$cleanPrefix-$token"
}

/**
 * Reusable dynamic payment account selector (supports unlimited custom Bank/E-Wallet/Other accounts).
 * Automatically hides archived accounts so users only transact with active accounts.
 */
@Composable
fun PaymentAccountSelector(
    accounts: List<FinancialAccountEntity>,
    selectedAccountId: Long?,
    onSelect: (FinancialAccountEntity) -> Unit,
    modifier: Modifier = Modifier,
    showBalances: Boolean = false
) {
    val active = remember(accounts) { accounts.filter { !it.isArchived } }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        active.forEach { acc ->
            val isSelected = acc.id == selectedAccountId
            val icon = when (acc.type.uppercase()) {
                "CASH" -> Icons.Rounded.Payments
                "BANK" -> Icons.Rounded.AccountBalance
                "EASYPAISA", "JAZZCASH", "EWALLET" -> Icons.Rounded.AccountBalanceWallet
                else -> Icons.Rounded.CreditCard
            }
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(acc) },
                leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = {
                    val text = if (showBalances) "${acc.name} (${MoneyUtils.formatCompactPkr(acc.balancePaisa)})" else acc.name
                    Text(text, maxLines = 1, softWrap = false)
                },
                modifier = Modifier.testTag("account_chip_${acc.id}")
            )
        }
    }
}

/**
 * Reusable inline customer Create/Edit sheet with duplicate phone warning,
 * credit limit support, and progressive disclosure for optional details.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddCustomerSheet(
    vm: ShopFlowViewModel,
    existingCustomer: CustomerEntity? = null,
    onDismiss: () -> Unit,
    onCreated: (CustomerEntity) -> Unit
) {
    val s = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val isEdit = existingCustomer != null

    var name by remember(existingCustomer?.id) { mutableStateOf(existingCustomer?.name ?: "") }
    var phone by remember(existingCustomer?.id) { mutableStateOf(existingCustomer?.phone ?: "") }
    var address by remember(existingCustomer?.id) { mutableStateOf(existingCustomer?.address ?: "") }
    var openingBalText by remember(existingCustomer?.id) { mutableStateOf("") }
    var creditLimitText by remember(existingCustomer?.id) {
        mutableStateOf(
            if ((existingCustomer?.creditLimitPaisa ?: 0L) > 0L) {
                MoneyUtils.pkrToInputString(existingCustomer!!.creditLimitPaisa)
            } else ""
        )
    }
    var notes by remember(existingCustomer?.id) { mutableStateOf(existingCustomer?.notes ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var duplicateMatches by remember { mutableStateOf<List<CustomerEntity>>(emptyList()) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(phone, existingCustomer?.id) {
        duplicateMatches = if (phone.filter(Char::isDigit).length >= 7) {
            vm.repo.findCustomersByPhone(phone).filter { it.id != (existingCustomer?.id ?: 0L) }
        } else emptyList()
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isEdit) "Edit Customer" else s.newCustomer,
                style = MaterialTheme.typography.titleLarge
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; errorMsg = null },
                label = { Text("Customer Name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("quick_customer_name")
            )
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it; errorMsg = null },
                label = { Text("Phone") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth().testTag("quick_customer_phone")
            )
            if (duplicateMatches.isNotEmpty()) {
                val fin = LocalFinancialColors.current
                Surface(
                    color = fin.warningBg.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, fin.warning.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "A customer with this phone already exists:",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = fin.warning
                        )
                        duplicateMatches.take(2).forEach { existing ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${existing.name} (${existing.phone})",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { onCreated(existing) }) { Text("Use existing") }
                            }
                        }
                    }
                }
            }

            ExpandableFormSection(
                title = "Credit Limit, Address & Notes",
                icon = Icons.Rounded.Tune,
                subtitle = "Optional details",
                initiallyExpanded = isEdit && (address.isNotBlank() || creditLimitText.isNotBlank() || notes.isNotBlank()),
                testTag = "quick_customer_more_section"
            ) {
                OutlinedTextField(
                    value = creditLimitText,
                    onValueChange = { creditLimitText = it; errorMsg = null },
                    label = { Text("Credit Limit (PKR, 0 = unlimited)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("quick_customer_credit_limit")
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!isEdit) {
                    OutlinedTextField(
                        value = openingBalText,
                        onValueChange = { openingBalText = it; errorMsg = null },
                        label = { Text("Opening Receivable Balance (PKR)") },
                        supportingText = { Text("Amount customer already owes you before today") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (errorMsg != null) {
                FormErrorBanner(errorMsg!!)
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text(s.cancel) }
                Button(
                    enabled = !isSaving,
                    onClick = {
                        if (name.isBlank()) {
                            errorMsg = "Customer name is required"
                            return@Button
                        }
                        val limitPaisa = if (creditLimitText.isBlank()) 0L else {
                            MoneyUtils.parsePkrToPaisa(creditLimitText)
                                ?: run { errorMsg = "Invalid credit limit amount"; return@Button }
                        }
                        if (limitPaisa < 0L) {
                            errorMsg = "Credit limit cannot be negative"
                            return@Button
                        }
                        if (isEdit) {
                            isSaving = true
                            val target = existingCustomer!!
                            val updated = target.copy(
                                name = name.trim(),
                                phone = phone.trim(),
                                address = address.trim(),
                                creditLimitPaisa = limitPaisa,
                                notes = notes.trim()
                            )
                            vm.updateCustomer(updated) {
                                isSaving = false
                                onCreated(updated)
                            }
                        } else {
                            val openPaisa = MoneyUtils.parsePkrToPaisa(openingBalText)
                            if (openPaisa == null) {
                                errorMsg = "Invalid opening balance"
                                return@Button
                            }
                            isSaving = true
                            scope.launch {
                                vm.repo.addCustomer(name, phone, address, openPaisa, notes, limitPaisa)
                                    .onSuccess { newId ->
                                        val entity = vm.repo.db.partyDao().getCustomerById(newId)
                                            ?: CustomerEntity(
                                                id = newId,
                                                name = name.trim(),
                                                phone = phone.trim(),
                                                address = address.trim(),
                                                openingBalancePaisa = openPaisa,
                                                currentBalancePaisa = openPaisa,
                                                creditLimitPaisa = limitPaisa,
                                                notes = notes.trim()
                                            )
                                        vm.emitMessage("Customer added")
                                        onCreated(entity)
                                    }
                                    .onFailure { errorMsg = it.message ?: "Could not add customer" }
                                isSaving = false
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("quick_customer_save")
                ) { Text(if (isEdit) "Update" else s.save) }
            }
        }
    }
}

/**
 * Reusable inline supplier Create/Edit sheet with duplicate phone check
 * and progressive disclosure for optional details.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddSupplierSheet(
    vm: ShopFlowViewModel,
    existingSupplier: SupplierEntity? = null,
    onDismiss: () -> Unit,
    onCreated: (SupplierEntity) -> Unit
) {
    val s = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val isEdit = existingSupplier != null

    var name by remember(existingSupplier?.id) { mutableStateOf(existingSupplier?.name ?: "") }
    var phone by remember(existingSupplier?.id) { mutableStateOf(existingSupplier?.phone ?: "") }
    var address by remember(existingSupplier?.id) { mutableStateOf(existingSupplier?.address ?: "") }
    var openingBalText by remember(existingSupplier?.id) { mutableStateOf("") }
    var notes by remember(existingSupplier?.id) { mutableStateOf(existingSupplier?.notes ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var duplicateMatches by remember { mutableStateOf<List<SupplierEntity>>(emptyList()) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(phone, existingSupplier?.id) {
        duplicateMatches = if (phone.filter(Char::isDigit).length >= 7) {
            vm.repo.findSuppliersByPhone(phone).filter { it.id != (existingSupplier?.id ?: 0L) }
        } else emptyList()
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isEdit) "Edit Supplier" else s.newSupplier,
                style = MaterialTheme.typography.titleLarge
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; errorMsg = null },
                label = { Text("Supplier Name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("quick_supplier_name")
            )
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it; errorMsg = null },
                label = { Text("Phone") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth().testTag("quick_supplier_phone")
            )
            if (duplicateMatches.isNotEmpty()) {
                val fin = LocalFinancialColors.current
                Surface(
                    color = fin.warningBg.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, fin.warning.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Existing supplier with same phone:",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = fin.warning
                        )
                        duplicateMatches.take(2).forEach { existing ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${existing.name} (${existing.phone})",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { onCreated(existing) }) { Text("Use existing") }
                            }
                        }
                    }
                }
            }

            ExpandableFormSection(
                title = "Address, Opening Balance & Notes",
                icon = Icons.Rounded.Tune,
                subtitle = "Optional details",
                initiallyExpanded = isEdit && (address.isNotBlank() || notes.isNotBlank()),
                testTag = "quick_supplier_more_section"
            ) {
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!isEdit) {
                    OutlinedTextField(
                        value = openingBalText,
                        onValueChange = { openingBalText = it; errorMsg = null },
                        label = { Text("Opening Payable Balance (PKR)") },
                        supportingText = { Text("Amount you already owe this supplier before today") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (errorMsg != null) {
                FormErrorBanner(errorMsg!!)
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text(s.cancel) }
                Button(
                    enabled = !isSaving,
                    onClick = {
                        if (name.isBlank()) {
                            errorMsg = "Supplier name is required"
                            return@Button
                        }
                        if (isEdit) {
                            isSaving = true
                            val target = existingSupplier!!
                            val updated = target.copy(
                                name = name.trim(),
                                phone = phone.trim(),
                                address = address.trim(),
                                notes = notes.trim()
                            )
                            vm.updateSupplier(updated) {
                                isSaving = false
                                onCreated(updated)
                            }
                        } else {
                            val openPaisa = MoneyUtils.parsePkrToPaisa(openingBalText)
                            if (openPaisa == null) {
                                errorMsg = "Invalid opening balance"
                                return@Button
                            }
                            isSaving = true
                            scope.launch {
                                vm.repo.addSupplier(name, phone, address, openPaisa, notes)
                                    .onSuccess { newId ->
                                        val entity = vm.repo.db.partyDao().getSupplierById(newId)
                                            ?: SupplierEntity(
                                                id = newId,
                                                name = name.trim(),
                                                phone = phone.trim(),
                                                address = address.trim(),
                                                openingBalancePaisa = openPaisa,
                                                currentBalancePaisa = openPaisa,
                                                notes = notes.trim()
                                            )
                                        vm.emitMessage("Supplier added")
                                        onCreated(entity)
                                    }
                                    .onFailure { errorMsg = it.message ?: "Could not add supplier" }
                                isSaving = false
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("quick_supplier_save")
                ) { Text(if (isEdit) "Update" else s.save) }
            }
        }
    }
}

/**
 * Reusable product-master creation form shared by the inline expandable section in
 * NewPurchaseScreen and the QuickAddProductSheet modal. Always saves with 0 opening stock
 * so stock and financial records change ONLY when a purchase is explicitly saved.
 */
@Composable
fun ProductMasterCreatorForm(
    vm: ShopFlowViewModel,
    initialBarcode: String = "",
    initialName: String = "",
    saveButtonLabel: String? = null,
    onCancel: () -> Unit,
    onCreated: (ProductEntity, Long) -> Unit // (product, initialPurchaseCostPaisa)
) {
    val s = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val categories by vm.categories.collectAsState()
    val existingProducts by vm.products.collectAsState()
    val defaultCat = categories.firstOrNull()

    var name by remember(initialName, initialBarcode) { mutableStateOf(initialName) }
    var sku by remember(initialName, initialBarcode) { mutableStateOf(generateSuggestedSku(initialName)) }
    var barcode by remember(initialName, initialBarcode) { mutableStateOf(initialBarcode) }
    var purchasePrice by remember(initialName, initialBarcode) { mutableStateOf("") }
    var sellingPrice by remember(initialName, initialBarcode) { mutableStateOf("") }
    var wholesalePrice by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var baseUnitName by remember { mutableStateOf("") }
    var unitConversionFactor by remember { mutableStateOf("1") }
    var minStock by remember { mutableStateOf("10") }
    var selectedUnit by remember { mutableStateOf("PCS") }
    var selectedCatId by remember(defaultCat?.id) { mutableStateOf(defaultCat?.id ?: 1L) }
    var selectedCatName by remember(defaultCat?.name) { mutableStateOf(defaultCat?.name ?: "General") }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showNewCategoryDialog by remember { mutableStateOf(false) }
    var newCategoryName by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val quickUnits = listOf("PCS", "PKT", "BOX", "CTN", "KG", "G", "L", "ML", "DOZ", "BTL", "BAG")

    val barcodeMatch = remember(barcode, existingProducts) {
        val code = barcode.trim()
        if (code.length < 3) null else existingProducts.firstOrNull { it.barcode.equals(code, ignoreCase = true) }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FormInfoBanner("Creates catalog item with 0 stock — stock increases only when you save the purchase.")

        if (barcodeMatch != null) {
            FormWarningBanner("Barcode matches existing item: ${barcodeMatch.name} (${barcodeMatch.sku}).")
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it; errorMsg = null },
            label = { Text("Product Name *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("quick_product_name")
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = sku,
                onValueChange = { sku = it.uppercase(); errorMsg = null },
                label = { Text("SKU *") },
                trailingIcon = {
                    IconButton(onClick = { sku = generateSuggestedSku(name) }) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = "Auto-generate SKU")
                    }
                },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("quick_product_sku")
            )
            OutlinedTextField(
                value = barcode,
                onValueChange = { barcode = it },
                label = { Text("Barcode") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("quick_product_barcode")
            )
        }

        EntitySelectorField(
            label = "Category",
            valueText = selectedCatName,
            placeholder = "Select category",
            leadingIcon = Icons.Rounded.Category,
            onClick = { showCategoryPicker = true },
            onQuickAdd = { showNewCategoryDialog = true },
            quickAddContentDescription = "New category",
            testTag = "quick_product_category"
        )

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = purchasePrice,
                onValueChange = { purchasePrice = it.filter { c -> c.isDigit() || c == '.' }; errorMsg = null },
                label = { Text("Cost (PKR) *") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f).testTag("quick_product_cost")
            )
            OutlinedTextField(
                value = sellingPrice,
                onValueChange = { sellingPrice = it.filter { c -> c.isDigit() || c == '.' }; errorMsg = null },
                label = { Text("Sell (PKR) *") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f).testTag("quick_product_sell")
            )
        }

        val parsedCost = MoneyUtils.parsePkrToPaisa(purchasePrice)
        val parsedSell = MoneyUtils.parsePkrToPaisa(sellingPrice)
        if (parsedCost != null && parsedSell != null && parsedSell > 0L && parsedSell < parsedCost) {
            FormWarningBanner("Selling price is below cost price (${MoneyUtils.formatPkr(parsedSell - parsedCost)} loss per unit).")
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Base Unit", style = MaterialTheme.typography.labelMedium)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickUnits.forEach { u ->
                    FilterChip(
                        selected = selectedUnit == u,
                        onClick = { selectedUnit = u },
                        label = { Text(u, maxLines = 1) }
                    )
                }
            }
        }

        ExpandableFormSection(
            title = "Brand, Wholesale & Unit Conversion",
            icon = Icons.Rounded.Tune,
            subtitle = "Optional catalog details",
            testTag = "quick_product_more_section"
        ) {
            OutlinedTextField(
                value = brand,
                onValueChange = { brand = it },
                label = { Text("Brand") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = wholesalePrice,
                    onValueChange = { wholesalePrice = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Wholesale (PKR)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = minStock,
                    onValueChange = { minStock = it.filter(Char::isDigit) },
                    label = { Text("Min Stock Alert") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = baseUnitName,
                    onValueChange = { baseUnitName = it.uppercase() },
                    label = { Text("Alt Unit (e.g. PCS)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = unitConversionFactor,
                    onValueChange = { unitConversionFactor = it.filter(Char::isDigit) },
                    label = { Text("Units per $selectedUnit") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (errorMsg != null) {
            FormErrorBanner(errorMsg!!)
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) { Text(s.cancel) }
            Button(
                enabled = !isSaving,
                onClick = {
                    val costPaisa = MoneyUtils.parsePkrToPaisa(purchasePrice)
                    val sellPaisa = MoneyUtils.parsePkrToPaisa(sellingPrice)
                    val whPaisa = MoneyUtils.parsePkrToPaisa(wholesalePrice) ?: 0L
                    if (name.isBlank()) { errorMsg = "Product name is required"; return@Button }
                    if (sku.isBlank()) { errorMsg = "SKU is required"; return@Button }
                    if (costPaisa == null || costPaisa < 0L) { errorMsg = "Valid cost price required"; return@Button }
                    if (sellPaisa == null || sellPaisa < 0L) { errorMsg = "Valid selling price required"; return@Button }
                    isSaving = true
                    scope.launch {
                        vm.repo.saveProduct(
                            name = name.trim(),
                            sku = sku.trim().uppercase(),
                            barcode = barcode.trim(),
                            categoryId = selectedCatId,
                            categoryName = selectedCatName,
                            brand = brand.trim(),
                            description = "",
                            purchasePricePaisa = costPaisa,
                            sellingPricePaisa = sellPaisa,
                            wholesalePricePaisa = whPaisa,
                            initialOrCurrentStock = 0L,
                            minStockLevel = minStock.toLongOrNull() ?: 10L,
                            unitName = selectedUnit,
                            expiryDateMillis = null,
                            imageUri = null,
                            baseUnitName = baseUnitName.trim(),
                            unitConversionFactor = unitConversionFactor.toLongOrNull()?.coerceAtLeast(1L) ?: 1L,
                            initialOrCurrentStockMilli = 0L,
                            supportsFractionalQty = QtyUtils.isNaturallyFractionalUnit(selectedUnit)
                        ).onSuccess { newId ->
                            val created = vm.repo.db.inventoryDao().getProductById(newId)
                            if (created != null) {
                                vm.emitMessage("Product created & added to purchase")
                                onCreated(created, costPaisa)
                            } else onCancel()
                        }.onFailure { errorMsg = it.message ?: "Failed to create product" }
                        isSaving = false
                    }
                },
                modifier = Modifier.weight(1.3f).heightIn(min = 48.dp).testTag("quick_product_save")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(saveButtonLabel ?: s.save, maxLines = 1)
            }
        }
    }

    if (showCategoryPicker) {
        SearchablePickerSheet(
            title = "Select Category",
            items = categories,
            itemKey = { it.id },
            itemTitle = { it.name },
            itemSubtitle = { it.description },
            searchQueryPredicate = { cat, q -> cat.name.contains(q, ignoreCase = true) },
            selectedKey = selectedCatId,
            onSelect = { cat ->
                selectedCatId = cat.id
                selectedCatName = cat.name
            },
            onDismiss = { showCategoryPicker = false },
            createActionLabel = "New Category",
            onCreateNew = { showNewCategoryDialog = true }
        )
    }

    if (showNewCategoryDialog) {
        AlertDialog(
            onDismissRequest = { showNewCategoryDialog = false },
            title = { Text("New Category") },
            text = {
                OutlinedTextField(
                    value = newCategoryName,
                    onValueChange = { newCategoryName = it },
                    label = { Text("Category Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_category_name_input")
                )
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = newCategoryName.trim()
                    if (trimmed.isNotEmpty()) {
                        vm.addCategory(trimmed, "") { id ->
                            selectedCatId = id
                            selectedCatName = trimmed
                        }
                        newCategoryName = ""
                        showNewCategoryDialog = false
                    }
                }) { Text(s.save) }
            },
            dismissButton = {
                TextButton(onClick = { showNewCategoryDialog = false }) { Text(s.cancel) }
            }
        )
    }
}

/**
 * Modal bottom sheet wrapper around [ProductMasterCreatorForm] for workflows that prefer a sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddProductSheet(
    vm: ShopFlowViewModel,
    initialBarcode: String = "",
    initialName: String = "",
    onDismiss: () -> Unit,
    onCreated: (ProductEntity, Long) -> Unit // (product, initialPurchaseCostPaisa)
) {
    val s = LocalAppStrings.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(s.createNewProduct, style = MaterialTheme.typography.titleLarge)
            ProductMasterCreatorForm(
                vm = vm,
                initialBarcode = initialBarcode,
                initialName = initialName,
                saveButtonLabel = "Create & Add",
                onCancel = onDismiss,
                onCreated = onCreated
            )
        }
    }
}

/**
 * Reusable searchable product picker dialog with optional "Create New Product" trigger
 * for Purchase & Sale workflows.
 */
@Composable
fun ProductPickerDialog(
    products: List<ProductEntity>,
    title: String,
    showCostPrice: Boolean = false,
    onSelect: (ProductEntity) -> Unit,
    onCreateNew: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val s = LocalAppStrings.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(products, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) products.take(40)
        else products.filter {
            it.name.lowercase().contains(q) || it.sku.lowercase().contains(q) || it.barcode.contains(q)
        }.take(40)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(s.searchHint) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("product_picker_search")
                )
                if (onCreateNew != null) {
                    OutlinedButton(
                        onClick = { onCreateNew(query.trim()) },
                        modifier = Modifier.fillMaxWidth().testTag("product_picker_create_new")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s.createNewProduct)
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.id }) { prod ->
                        val stockMilli = if (prod.currentStockMilli != 0L || prod.currentStock == 0L) prod.currentStockMilli else QtyUtils.toMilli(prod.currentStock)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth().clickable { onSelect(prod) }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        prod.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${prod.sku} · Stock: ${QtyUtils.formatWithUnit(stockMilli, prod.unitName)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                MoneyText(
                                    paisa = if (showCostPrice) prod.purchasePricePaisa else prod.sellingPricePaisa,
                                    fontSize = 13
                                )
                            }
                        }
                    }
                    if (filtered.isEmpty()) {
                        item {
                            Text(
                                s.noRecordsFound,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(s.close) } }
    )
}
