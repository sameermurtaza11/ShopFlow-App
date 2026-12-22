package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.FinancialAccountEntity
import com.example.ui.ShopFlowViewModel
import com.example.ui.components.FormErrorBanner
import com.example.ui.components.FormInfoBanner
import com.example.ui.components.InfoIconButton
import com.example.ui.components.MoneyText
import com.example.ui.components.ShopFlowTopBar
import com.example.ui.components.StatusPill
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.LocalFinancialColors
import com.example.util.MoneyUtils

/**
 * Dynamic Financial Account Management screen (Settings -> Financial Accounts -> Manage Accounts).
 * - Cash Drawer is the only mandatory default account.
 * - Users can create unlimited custom-named Bank, E-Wallet, or Other accounts.
 * - Accounts with history are archived safely rather than deleted.
 */
@Composable
fun FinancialAccountsScreen(
    vm: ShopFlowViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val accounts by vm.accounts.collectAsState()

    var showAddDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<FinancialAccountEntity?>(null) }

    Scaffold(
        topBar = {
            ShopFlowTopBar(
                title = s.manageAccounts,
                subtitle = "${accounts.count { !it.isArchived }} active accounts",
                onBack = onBack,
                actions = {
                    InfoIconButton(
                        title = s.manageAccounts,
                        message = "Your shop starts with a Cash Drawer account. Add any bank, e-wallet, or custom account as needed. Non-default accounts can be archived safely without losing transaction history."
                    )
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = s.addAccount) },
                text = { Text(s.addAccount) },
                modifier = Modifier.testTag("add_financial_account_fab")
            )
        }
    ) { inner ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp)
        ) {
            items(accounts, key = { it.id }) { acc ->
                val icon = when (acc.type.uppercase()) {
                    "CASH" -> Icons.Rounded.Payments
                    "BANK" -> Icons.Rounded.AccountBalance
                    "EASYPAISA", "JAZZCASH", "EWALLET" -> Icons.Rounded.AccountBalanceWallet
                    else -> Icons.Rounded.CreditCard
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().testTag("financial_account_card_${acc.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            icon,
                            contentDescription = acc.type,
                            tint = if (acc.isArchived) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(acc.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                                if (acc.isDefault) StatusPill("Default", fin.profit, fin.profitBg)
                                if (acc.isArchived) StatusPill(s.archived, fin.warning, fin.warningBg)
                            }
                            Text(acc.type, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MoneyText(paisa = acc.balancePaisa, fontSize = 16)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            IconButton(
                                onClick = { editingAccount = acc },
                                modifier = Modifier.testTag("edit_account_${acc.id}")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = s.edit)
                            }
                            if (!acc.isDefault) {
                                TextButton(
                                    onClick = { vm.setFinancialAccountArchived(acc.id, !acc.isArchived) },
                                    modifier = Modifier.testTag("toggle_archive_account_${acc.id}")
                                ) {
                                    Text(if (acc.isArchived) s.restoreAccount else s.archiveAccount)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AccountEditorDialog(
            title = s.addAccount,
            initialName = "",
            initialType = "BANK",
            showOpeningBalance = true,
            onDismiss = { showAddDialog = false },
            onSave = { name, type, openingPaisa ->
                vm.addFinancialAccount(name, type, openingPaisa) { showAddDialog = false }
            }
        )
    }

    editingAccount?.let { acc ->
        AccountEditorDialog(
            title = "Edit Account",
            initialName = acc.name,
            initialType = acc.type,
            showOpeningBalance = false,
            lockType = acc.isDefault,
            onDismiss = { editingAccount = null },
            onSave = { name, type, _ ->
                vm.renameFinancialAccount(acc.id, name, type) { editingAccount = null }
            }
        )
    }
}

@Composable
fun AccountEditorDialog(
    title: String,
    initialName: String,
    initialType: String,
    showOpeningBalance: Boolean,
    lockType: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (String, String, Long) -> Unit
) {
    val s = LocalAppStrings.current
    var name by remember { mutableStateOf(initialName) }
    var type by remember { mutableStateOf(initialType) }
    var openingText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val types = listOf("BANK", "EWALLET", "EASYPAISA", "JAZZCASH", "OTHER")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    label = { Text(s.accountName) },
                    placeholder = { Text("e.g., Meezan Bank, SadaPay") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("account_name_input")
                )
                if (!lockType) {
                    Text(s.accountType, style = MaterialTheme.typography.labelMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        types.forEach { t ->
                            FilterChip(
                                selected = type == t,
                                onClick = { type = t },
                                label = { Text(t, maxLines = 1) }
                            )
                        }
                    }
                }
                if (showOpeningBalance) {
                    FormInfoBanner("Opening balance is recorded as the starting cashbook entry for this account.")
                    OutlinedTextField(
                        value = openingText,
                        onValueChange = { openingText = it.filter { c -> c.isDigit() || c == '.' }; errorMsg = null },
                        label = { Text("Opening Balance (PKR)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth().testTag("account_opening_input")
                    )
                } else {
                    FormInfoBanner("Renaming an account updates future entries only. Past receipts and ledger rows keep their original snapshot name.")
                }
                if (errorMsg != null) {
                    FormErrorBanner(errorMsg!!)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) { errorMsg = "Enter an account name"; return@Button }
                    val openPaisa = if (showOpeningBalance) {
                        MoneyUtils.parsePkrToPaisa(openingText) ?: run { errorMsg = "Invalid balance"; return@Button }
                    } else 0L
                    if (openPaisa < 0L) { errorMsg = "Opening balance cannot be negative"; return@Button }
                    onSave(name.trim(), type, openPaisa)
                },
                modifier = Modifier.testTag("account_save_button")
            ) { Text(s.save) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        }
    )
}
