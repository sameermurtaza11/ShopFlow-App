package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.ShopFlowViewModel
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalFinancialColors
import com.example.util.MoneyUtils
import kotlin.math.abs

enum class QuickCreateAction {
    NEW_SALE,
    ADD_PURCHASE,
    ADD_EXPENSE,
    NEW_CUSTOMER,
    NEW_SUPPLIER,
    RECEIVE_PAYMENT,
    GIVE_PAYMENT,
    NEW_CATEGORY,
    DEPOSIT_CASH,
    WITHDRAW_CASH,
    TRANSFER_FUNDS,
    ADD_ACCOUNT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickCreateBottomSheet(
    onActionSelected: (QuickCreateAction) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        modifier = Modifier.testTag("quick_create_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = s.createNewTitle,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = s.createNewSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("quick_create_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = s.close
                    )
                }
            }

            // Group 1: High-frequency 2x2 Grid
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickSectionLabel(s.quickGroupTransactions)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickCreateGridCard(
                        title = s.newSale,
                        subtitle = s.quickNewSaleSub,
                        icon = Icons.Rounded.PointOfSale,
                        iconTint = MaterialTheme.colorScheme.onPrimary,
                        iconBg = MaterialTheme.colorScheme.primary,
                        isEmphasized = true,
                        testTag = "quick_create_new_sale",
                        onClick = { onActionSelected(QuickCreateAction.NEW_SALE) },
                        modifier = Modifier.weight(1f)
                    )
                    QuickCreateGridCard(
                        title = s.addPurchase,
                        subtitle = s.quickAddPurchaseSub,
                        icon = Icons.Rounded.ShoppingBag,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        iconBg = MaterialTheme.colorScheme.secondaryContainer,
                        testTag = "quick_create_add_purchase",
                        onClick = { onActionSelected(QuickCreateAction.ADD_PURCHASE) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickCreateGridCard(
                        title = s.addExpense,
                        subtitle = s.quickAddExpenseSub,
                        icon = Icons.Rounded.Receipt,
                        iconTint = fin.loss,
                        iconBg = fin.lossBg,
                        testTag = "quick_create_add_expense",
                        onClick = { onActionSelected(QuickCreateAction.ADD_EXPENSE) },
                        modifier = Modifier.weight(1f)
                    )
                    QuickCreateGridCard(
                        title = s.receivePayment,
                        subtitle = s.quickReceivePaymentSub,
                        icon = Icons.Rounded.SouthWest,
                        iconTint = fin.profit,
                        iconBg = fin.profitBg,
                        testTag = "quick_create_receive_payment",
                        onClick = { onActionSelected(QuickCreateAction.RECEIVE_PAYMENT) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Group 2: Stock & Khata
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickSectionLabel(s.quickGroupInventoryParties)
                QuickCreateGroupCard {
                    QuickCreateListRow(
                        title = s.newCustomer,
                        subtitle = s.quickNewCustomerSub,
                        icon = Icons.Rounded.PersonAdd,
                        iconTint = MaterialTheme.colorScheme.primary,
                        iconBg = MaterialTheme.colorScheme.primaryContainer,
                        testTag = "quick_create_new_customer",
                        onClick = { onActionSelected(QuickCreateAction.NEW_CUSTOMER) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    QuickCreateListRow(
                        title = s.newSupplier,
                        subtitle = s.quickNewSupplierSub,
                        icon = Icons.Rounded.LocalShipping,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        iconBg = MaterialTheme.colorScheme.secondaryContainer,
                        testTag = "quick_create_new_supplier",
                        onClick = { onActionSelected(QuickCreateAction.NEW_SUPPLIER) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    QuickCreateListRow(
                        title = s.givePayment,
                        subtitle = s.quickGivePaymentSub,
                        icon = Icons.Rounded.NorthEast,
                        iconTint = fin.warning,
                        iconBg = fin.warningBg,
                        testTag = "quick_create_give_payment",
                        onClick = { onActionSelected(QuickCreateAction.GIVE_PAYMENT) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    QuickCreateListRow(
                        title = s.quickNewCategory,
                        subtitle = s.quickNewCategorySub,
                        icon = Icons.Rounded.Category,
                        iconTint = fin.neutral,
                        iconBg = fin.neutralBg,
                        testTag = "quick_create_new_category",
                        onClick = { onActionSelected(QuickCreateAction.NEW_CATEGORY) }
                    )
                }
            }

            // Group 3: Cashbook & Accounts
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickSectionLabel(s.quickGroupCashAccounts)
                QuickCreateGroupCard {
                    QuickCreateListRow(
                        title = s.depositCash,
                        subtitle = s.quickDepositSub,
                        icon = Icons.Rounded.Savings,
                        iconTint = fin.profit,
                        iconBg = fin.profitBg,
                        testTag = "quick_create_deposit_cash",
                        onClick = { onActionSelected(QuickCreateAction.DEPOSIT_CASH) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    QuickCreateListRow(
                        title = s.withdrawCash,
                        subtitle = s.quickWithdrawSub,
                        icon = Icons.Rounded.MoneyOff,
                        iconTint = fin.loss,
                        iconBg = fin.lossBg,
                        testTag = "quick_create_withdraw_cash",
                        onClick = { onActionSelected(QuickCreateAction.WITHDRAW_CASH) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    QuickCreateListRow(
                        title = s.transferFunds,
                        subtitle = s.quickTransferSub,
                        icon = Icons.Rounded.SwapHoriz,
                        iconTint = fin.neutral,
                        iconBg = fin.neutralBg,
                        testTag = "quick_create_transfer_funds",
                        onClick = { onActionSelected(QuickCreateAction.TRANSFER_FUNDS) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    QuickCreateListRow(
                        title = s.addAccount,
                        subtitle = s.quickAddAccountSub,
                        icon = Icons.Rounded.AccountBalance,
                        iconTint = MaterialTheme.colorScheme.primary,
                        iconBg = MaterialTheme.colorScheme.primaryContainer,
                        testTag = "quick_create_add_account",
                        onClick = { onActionSelected(QuickCreateAction.ADD_ACCOUNT) }
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun QuickCreateGridCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isEmphasized: Boolean = false
) {
    Surface(
        modifier = modifier
            .heightIn(min = 96.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = if (isEmphasized) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isEmphasized) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun QuickCreateGroupCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(content = content)
    }
}

@Composable
private fun QuickCreateListRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Reusable dialog for logging a Customer payment (Receive Payment) or Supplier payment (Give Payment)
 * directly from the global '+' quick-create menu, including searchable party selection.
 */
@Composable
fun QuickRecordPaymentDialog(
    vm: ShopFlowViewModel,
    isCustomer: Boolean,
    onCreateParty: () -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val customers by vm.customers.collectAsState()
    val suppliers by vm.suppliers.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val activeAccounts = remember(accounts) { accounts.filter { !it.isArchived } }

    var searchQuery by remember { mutableStateOf("") }
    var selectedPartyId by remember { mutableStateOf<Long?>(null) }
    var selectedAccountId by remember(activeAccounts) {
        mutableStateOf(
            activeAccounts.firstOrNull { it.isDefault }?.id
                ?: activeAccounts.firstOrNull { it.type == "CASH" }?.id
                ?: activeAccounts.firstOrNull()?.id
        )
    }
    var amountText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val q = searchQuery.trim().lowercase()
    val filteredParties = remember(customers, suppliers, isCustomer, q) {
        if (isCustomer) {
            customers
                .filter { q.isEmpty() || it.name.lowercase().contains(q) || it.phone.contains(q) }
                .map { Triple(it.id, it.name, it.currentBalancePaisa) }
        } else {
            suppliers
                .filter { q.isEmpty() || it.name.lowercase().contains(q) || it.phone.contains(q) }
                .map { Triple(it.id, it.name, it.currentBalancePaisa) }
        }
    }
    val hasAnyParty = if (isCustomer) customers.isNotEmpty() else suppliers.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isCustomer) s.receivePayment else s.givePayment) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!hasAnyParty) {
                    Text(
                        text = if (isCustomer) s.noCustomersYetAddFirst else s.noSuppliersYetAddFirst,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = if (isCustomer) s.selectCustomer else s.selectSupplier,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(s.searchNameOrPhone) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("quick_payment_search_input")
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 170.dp)
                    ) {
                        if (filteredParties.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    s.noRecordsFound,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn {
                                items(filteredParties, key = { it.first }) { (id, name, balancePaisa) ->
                                    val isSelected = selectedPartyId == id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .background(
                                                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                                else Color.Transparent
                                            )
                                            .clickable {
                                                selectedPartyId = id
                                                errorMsg = null
                                                if (amountText.isBlank() && balancePaisa > 0L) {
                                                    amountText = MoneyUtils.pkrToInputString(balancePaisa)
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                            .testTag("quick_payment_party_$id"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isSelected) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.surfaceVariant
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isSelected) {
                                                Icon(
                                                    Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            } else {
                                                Text(
                                                    name.take(1).uppercase(),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                                                )
                                            }
                                        }
                                        Text(
                                            text = name,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = MoneyUtils.formatPkr(abs(balancePaisa)),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMono,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = when {
                                                balancePaisa > 0L -> if (isCustomer) fin.warning else fin.loss
                                                else -> fin.profit
                                            }
                                        )
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it; errorMsg = null },
                        label = { Text("Amount (Rs.) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("quick_payment_amount_input")
                    )

                    PaymentAccountSelector(
                        accounts = activeAccounts,
                        selectedAccountId = selectedAccountId,
                        onSelect = { selectedAccountId = it.id }
                    )

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (errorMsg != null) {
                        Text(
                            text = errorMsg!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (!hasAnyParty) {
                Button(
                    onClick = {
                        onDismiss()
                        onCreateParty()
                    },
                    modifier = Modifier.testTag("quick_payment_add_party_btn")
                ) {
                    Text(if (isCustomer) s.newCustomer else s.newSupplier)
                }
            } else {
                Button(
                    onClick = {
                        val partyId = selectedPartyId
                        val accId = selectedAccountId
                        val paisa = MoneyUtils.parsePkrToPaisa(amountText) ?: 0L
                        when {
                            partyId == null -> errorMsg = if (isCustomer) s.selectCustomer else s.selectSupplier
                            paisa <= 0L -> errorMsg = "Enter a valid amount"
                            accId == null -> errorMsg = "Select an account"
                            isCustomer -> vm.receiveCustomerPayment(partyId, paisa, accId, notes) { onDismiss() }
                            else -> vm.giveSupplierPayment(partyId, paisa, accId, notes) { onDismiss() }
                        }
                    },
                    modifier = Modifier.testTag("quick_payment_confirm_btn")
                ) {
                    Text(s.confirm)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        }
    )
}
