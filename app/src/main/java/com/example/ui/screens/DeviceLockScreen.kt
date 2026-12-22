package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.security.DeviceAuthAvailability
import com.example.security.DeviceAuthManager
import com.example.security.DeviceAuthResult
import com.example.ui.ShopFlowViewModel
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.LocalFinancialColors

/**
 * Reusable Compose helper that invokes Android native authentication (BiometricPrompt on API 30+,
 * and BiometricPrompt + KeyguardManager credential fallback on API 24–29).
 *
 * Returns a lambda `(title, subtitle, onResult) -> Unit`.
 */
@Composable
fun rememberDeviceAuthLauncher(
    onAuthWillStart: () -> Unit = {},
    onResult: (DeviceAuthResult) -> Unit
): (title: String, subtitle: String) -> Unit {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val currentOnResult by rememberUpdatedState(onResult)
    val currentOnAuthWillStart by rememberUpdatedState(onAuthWillStart)

    val keyguardLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { activityResult ->
        if (activityResult.resultCode == Activity.RESULT_OK) {
            currentOnResult(DeviceAuthResult.Succeeded)
        } else {
            currentOnResult(DeviceAuthResult.Cancelled)
        }
    }

    return remember(context, s.useScreenLockFallback) {
        { title, subtitle ->
            val activity = context as? FragmentActivity
            if (activity == null) {
                currentOnResult(DeviceAuthResult.Unavailable(s.phoneAuthUnavailable))
            } else {
                currentOnAuthWillStart()
                DeviceAuthManager.authenticate(
                    activity = activity,
                    title = title,
                    subtitle = subtitle,
                    negativeButtonText = s.useScreenLockFallback,
                    onResult = { result -> currentOnResult(result) },
                    onRequestKeyguardFallback = { intent ->
                        runCatching {
                            keyguardLauncher.launch(intent)
                        }.onFailure {
                            currentOnResult(DeviceAuthResult.Unavailable(s.phoneAuthUnavailable))
                        }
                    }
                )
            }
        }
    }
}

/**
 * Native Android device-security lock overlay.
 * Never shows a custom ShopConsole PIN pad and never provides an unauthenticated bypass or erase option.
 */
@Composable
fun DeviceLockScreen(vm: ShopFlowViewModel) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val authError by vm.authErrorMessage.collectAsState()
    val shouldAutoTrigger by vm.shouldAutoTriggerAuthPrompt.collectAsState()
    val isAuthenticating by vm.isAuthenticating.collectAsState()

    var availability by remember { mutableStateOf(DeviceAuthManager.checkAvailability(context)) }

    val launchAuth = rememberDeviceAuthLauncher(
        onAuthWillStart = { vm.onAuthenticationStarted() },
        onResult = { result ->
            when (result) {
                is DeviceAuthResult.Succeeded -> vm.onAuthenticationSucceeded()
                is DeviceAuthResult.Cancelled -> vm.onAuthenticationCancelled(s.authCancelledMsg)
                is DeviceAuthResult.Failed -> vm.onAuthenticationFailed(result.message)
                is DeviceAuthResult.NoCredentialConfigured -> {
                    availability = DeviceAuthAvailability.NoScreenLockConfigured
                    vm.onAuthenticationFailed(s.phoneAuthNotSetDesc)
                }
                is DeviceAuthResult.Unavailable -> {
                    availability = DeviceAuthAvailability.Unavailable(result.message)
                    vm.onAuthenticationFailed(result.message)
                }
            }
        }
    )

    // Automatically launch native prompt once per lock transition (never repeated on rotation/recomposition)
    LaunchedEffect(shouldAutoTrigger, availability) {
        if (shouldAutoTrigger && availability.isAvailable && !isAuthenticating) {
            vm.consumeAutoTriggerAuthPrompt()
            launchAuth(s.bizoraLockedTitle, s.usePhoneSecurityDesc)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = androidx.compose.ui.graphics.Color.White,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(76.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_shopconsole_logo_mark),
                    contentDescription = "ShopConsole",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(6.dp)
                )
            }

            Text(
                text = s.bizoraLockedTitle,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center
            )

            Text(
                text = s.tagline,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            when (availability) {
                is DeviceAuthAvailability.NoScreenLockConfigured -> {
                    Surface(
                        color = fin.warningBg,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, fin.warning.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = s.phoneAuthNotSetTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = fin.warning
                            )
                            Text(
                                text = s.phoneAuthNotSetDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = fin.warning
                            )
                        }
                    }

                    Button(
                        onClick = {
                            vm.setSuppressNextStopLock(true)
                            DeviceAuthManager.openDeviceSecuritySettings(context)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("lock_open_security_settings_btn")
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(s.openSecuritySettings)
                    }

                    OutlinedButton(
                        onClick = {
                            val updated = DeviceAuthManager.checkAvailability(context)
                            availability = updated
                            if (updated.isAvailable) {
                                launchAuth(s.bizoraLockedTitle, s.usePhoneSecurityDesc)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("lock_check_again_btn")
                    ) {
                        Text(s.checkAgain)
                    }
                }

                is DeviceAuthAvailability.Unavailable -> {
                    Surface(
                        color = fin.lossBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = fin.loss)
                            Text(
                                text = (availability as DeviceAuthAvailability.Unavailable).reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = fin.loss
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            vm.setSuppressNextStopLock(true)
                            DeviceAuthManager.openDeviceSecuritySettings(context)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(s.openSecuritySettings)
                    }
                    OutlinedButton(
                        onClick = { availability = DeviceAuthManager.checkAvailability(context) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(s.checkAgain)
                    }
                }

                else -> {
                    if (!authError.isNullOrBlank()) {
                        Surface(
                            color = fin.warningBg,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = authError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = fin.warning,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Button(
                        onClick = { launchAuth(s.bizoraLockedTitle, s.usePhoneSecurityDesc) },
                        enabled = !isAuthenticating,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("unlock_with_device_security_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = s.unlockWithPhoneSecurity,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}
