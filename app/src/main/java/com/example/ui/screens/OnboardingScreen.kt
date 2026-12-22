package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.InfoIconButton
import com.example.ui.components.LanguageDropdownButton
import com.example.ui.components.LanguageSelectorList
import com.example.ui.components.ShopFlowTopBar
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.DeepForest
import com.example.ui.theme.PrimaryEmerald

@Composable
fun OnboardingWelcomeScreen(
    currentLanguageCode: String = "en",
    onLanguageSelected: (String) -> Unit = {},
    onCreateShop: (
        shopName: String,
        ownerName: String,
        phone: String,
        address: String,
        country: String,
        currency: String,
        language: String,
        invoicePrefix: String
    ) -> Unit,
    onTryDemo: () -> Unit,
    isBusy: Boolean = false
) {
    val s = LocalAppStrings.current
    var showCreateForm by remember { mutableStateOf(false) }

    if (!showCreateForm) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(DeepForest, Color(0xFF133A31), MaterialTheme.colorScheme.background)
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top quick language selector dropdown shared with Dashboard
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    LanguageDropdownButton(
                        currentCode = currentLanguageCode,
                        onSelect = onLanguageSelected,
                        containerColor = Color.White.copy(alpha = 0.14f),
                        contentColor = Color.White,
                        testTag = "onboarding_language_button"
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color.White,
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f))
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_shopconsole_logo_full),
                            contentDescription = "ShopConsole — Your shop. Under control.",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .widthIn(max = 260.dp)
                                .fillMaxWidth(0.76f)
                                .aspectRatio(1175f / 837f)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OnboardingFeature(s.offlineFirstTitle, s.offlineFirstSub)
                            OnboardingFeature(s.preciseRecordsTitle, s.preciseRecordsSub)
                            OnboardingFeature(s.multilingualTitle, s.multilingualSub)
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = { showCreateForm = true },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryEmerald,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("onboarding_create_shop_btn")
                    ) {
                        Icon(Icons.Rounded.Storefront, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(s.createMyShop, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    }

                    OutlinedButton(
                        onClick = onTryDemo,
                        enabled = !isBusy,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("onboarding_try_demo_btn")
                    ) {
                        Icon(Icons.Rounded.PlayCircleOutline, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(s.tryDemoMode)
                    }
                }
            }
        }
    } else {
        var shopName by remember { mutableStateOf("") }
        var ownerName by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var address by remember { mutableStateOf("") }
        var country by remember { mutableStateOf("Pakistan") }
        var currency by remember { mutableStateOf("PKR") }
        var invoicePrefix by remember { mutableStateOf("INV") }
        var error by remember { mutableStateOf<String?>(null) }

        Scaffold(
            topBar = {
                ShopFlowTopBar(
                    title = s.createMyShop,
                    subtitle = s.storedLocallyLabel,
                    onBack = { showCreateForm = false },
                    actions = {
                        InfoIconButton(
                            title = s.createMyShop,
                            message = "Your shop starts with a Cash Drawer account. You can add bank, e-wallet, or custom accounts anytime in Settings."
                        )
                        LanguageDropdownButton(
                            currentCode = currentLanguageCode,
                            onSelect = onLanguageSelected,
                            modifier = Modifier.padding(end = 8.dp),
                            testTag = "setup_language_button"
                        )
                    }
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    if (error != null) {
                        Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = shopName,
                        onValueChange = { shopName = it; error = null },
                        label = { Text("Business / Shop Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("setup_shop_name_input")
                    )
                }
                item {
                    OutlinedTextField(
                        value = ownerName,
                        onValueChange = { ownerName = it },
                        label = { Text("Owner Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Phone Number") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("Shop Address") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = country,
                            onValueChange = { country = it },
                            label = { Text("Country") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = currency,
                            onValueChange = { currency = it.uppercase() },
                            label = { Text("Currency") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                item {
                    OutlinedTextField(
                        value = invoicePrefix,
                        onValueChange = { invoicePrefix = it.uppercase().take(6) },
                        label = { Text("Invoice Prefix (e.g. INV)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Text(s.languageTitle, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    LanguageSelectorList(
                        currentCode = currentLanguageCode,
                        onSelect = onLanguageSelected
                    )
                }
                item {
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = {
                            if (shopName.isBlank()) {
                                error = "Please enter your business name"
                            } else {
                                onCreateShop(shopName, ownerName, phone, address, country, currency, currentLanguageCode, invoicePrefix)
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("setup_create_confirm_btn")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(s.createMyShop)
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingFeature(title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Rounded.Verified, contentDescription = null, tint = Color(0xFF44C79F), modifier = Modifier.size(18.dp))
        Column {
            Text(title, style = MaterialTheme.typography.labelLarge, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFFD0E3DC))
        }
    }
}
