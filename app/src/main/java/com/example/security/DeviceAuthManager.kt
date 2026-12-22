package com.example.security

import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Lock timeout options for Android system app lock.
 * Default is [IMMEDIATELY] after the app leaves the foreground.
 */
enum class AppLockTimeout(val millis: Long) {
    IMMEDIATELY(0L),
    ONE_MINUTE(60_000L),
    FIVE_MINUTES(300_000L);

    companion object {
        fun fromMillis(millis: Long): AppLockTimeout = when (millis) {
            ONE_MINUTE.millis -> ONE_MINUTE
            FIVE_MINUTES.millis -> FIVE_MINUTES
            else -> IMMEDIATELY
        }
    }
}

sealed class DeviceAuthAvailability {
    /** Device supports biometric and/or phone PIN, pattern, or password. */
    data object ReadyBiometricAndCredential : DeviceAuthAvailability()

    /** Device has a secure phone PIN, pattern, or password (no biometric enrolled). */
    data object ReadyCredentialOnly : DeviceAuthAvailability()

    /** Device has biometric enrolled without separate credential check. */
    data object ReadyBiometricOnly : DeviceAuthAvailability()

    /** Device has no PIN, pattern, password, or biometric configured. */
    data object NoScreenLockConfigured : DeviceAuthAvailability()

    /** Authentication hardware or OS support is temporarily or permanently unavailable. */
    data class Unavailable(val reason: String) : DeviceAuthAvailability()

    val isAvailable: Boolean
        get() = this is ReadyBiometricAndCredential ||
            this is ReadyCredentialOnly ||
            this is ReadyBiometricOnly
}

sealed class DeviceAuthResult {
    data object Succeeded : DeviceAuthResult()
    data object Cancelled : DeviceAuthResult()
    data class Failed(val message: String) : DeviceAuthResult()
    data object NoCredentialConfigured : DeviceAuthResult()
    data class Unavailable(val message: String) : DeviceAuthResult()
}

/**
 * Abstraction for unit-testing app lock flows with mocked OS authentication.
 */
interface DeviceAuthProvider {
    fun checkAvailability(context: Context): DeviceAuthAvailability
}

/**
 * Native Android device authentication helper supporting:
 * - API 30+ (Android 11+): BiometricPrompt with BIOMETRIC_WEAK | DEVICE_CREDENTIAL.
 * - API 24–29 (Android 7–10): Safe compatibility path using BiometricPrompt (biometric-only)
 *   with an explicit fallback action to KeyguardManager.createConfirmDeviceCredentialIntent(),
 *   avoiding unsupported pre-API-30 authenticator combinations.
 *
 * No custom ShopConsole PIN is ever used or stored.
 */
object DeviceAuthManager : DeviceAuthProvider {

    override fun checkAvailability(context: Context): DeviceAuthAvailability {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val isDeviceSecure = keyguard?.isDeviceSecure == true
        val biometricManager = BiometricManager.from(context)

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!isDeviceSecure) {
                return DeviceAuthAvailability.NoScreenLockConfigured
            }
            when (biometricManager.canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)) {
                BiometricManager.BIOMETRIC_SUCCESS -> DeviceAuthAvailability.ReadyBiometricAndCredential
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> DeviceAuthAvailability.ReadyCredentialOnly
                BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
                BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> DeviceAuthAvailability.ReadyCredentialOnly
                BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED,
                BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED,
                BiometricManager.BIOMETRIC_STATUS_UNKNOWN -> DeviceAuthAvailability.ReadyCredentialOnly
                else -> DeviceAuthAvailability.ReadyCredentialOnly
            }
        } else {
            // API 24–29: NEVER pass DEVICE_CREDENTIAL alone or BIOMETRIC_STRONG | DEVICE_CREDENTIAL.
            val bioStatus = biometricManager.canAuthenticate(BIOMETRIC_WEAK)
            when {
                bioStatus == BiometricManager.BIOMETRIC_SUCCESS && isDeviceSecure ->
                    DeviceAuthAvailability.ReadyBiometricAndCredential
                bioStatus == BiometricManager.BIOMETRIC_SUCCESS ->
                    DeviceAuthAvailability.ReadyBiometricOnly
                isDeviceSecure ->
                    DeviceAuthAvailability.ReadyCredentialOnly
                bioStatus == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
                    DeviceAuthAvailability.NoScreenLockConfigured
                bioStatus == BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ||
                    bioStatus == BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE ->
                    DeviceAuthAvailability.NoScreenLockConfigured
                else ->
                    DeviceAuthAvailability.Unavailable("Phone security authentication is not available on this device.")
            }
        }
    }

    /**
     * Launches the native Android authentication prompt.
     * On API 24–29 without enrolled biometrics (or when user taps the negative fallback button),
     * invokes [onRequestKeyguardFallback] so the caller launches [createKeyguardCredentialIntent].
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        negativeButtonText: String,
        onResult: (DeviceAuthResult) -> Unit,
        onRequestKeyguardFallback: (Intent) -> Unit
    ) {
        val availability = checkAvailability(activity)
        if (!availability.isAvailable) {
            when (availability) {
                is DeviceAuthAvailability.NoScreenLockConfigured -> onResult(DeviceAuthResult.NoCredentialConfigured)
                is DeviceAuthAvailability.Unavailable -> onResult(DeviceAuthResult.Unavailable(availability.reason))
                else -> Unit
            }
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
                .build()
            showBiometricPrompt(
                activity = activity,
                promptInfo = promptInfo,
                allowKeyguardFallback = false,
                title = title,
                subtitle = subtitle,
                onResult = onResult,
                onRequestKeyguardFallback = onRequestKeyguardFallback
            )
        } else {
            // API 24–29 compatibility path
            if (availability == DeviceAuthAvailability.ReadyCredentialOnly) {
                val intent = createKeyguardCredentialIntent(activity, title, subtitle)
                if (intent != null) {
                    onRequestKeyguardFallback(intent)
                } else {
                    onResult(DeviceAuthResult.NoCredentialConfigured)
                }
                return
            }

            // Biometric enrolled on API 24–29: offer negative button to fall back to phone screen lock
            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(BIOMETRIC_WEAK)
                .setNegativeButtonText(negativeButtonText)
                .build()
            showBiometricPrompt(
                activity = activity,
                promptInfo = promptInfo,
                allowKeyguardFallback = availability == DeviceAuthAvailability.ReadyBiometricAndCredential,
                title = title,
                subtitle = subtitle,
                onResult = onResult,
                onRequestKeyguardFallback = onRequestKeyguardFallback
            )
        }
    }

    private fun showBiometricPrompt(
        activity: FragmentActivity,
        promptInfo: BiometricPrompt.PromptInfo,
        allowKeyguardFallback: Boolean,
        title: String,
        subtitle: String,
        onResult: (DeviceAuthResult) -> Unit,
        onRequestKeyguardFallback: (Intent) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onResult(DeviceAuthResult.Succeeded)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    when (errorCode) {
                        BiometricPrompt.ERROR_NEGATIVE_BUTTON -> {
                            if (allowKeyguardFallback) {
                                val intent = createKeyguardCredentialIntent(activity, title, subtitle)
                                if (intent != null) {
                                    onRequestKeyguardFallback(intent)
                                } else {
                                    onResult(DeviceAuthResult.Cancelled)
                                }
                            } else {
                                onResult(DeviceAuthResult.Cancelled)
                            }
                        }
                        BiometricPrompt.ERROR_USER_CANCELED,
                        BiometricPrompt.ERROR_CANCELED -> {
                            onResult(DeviceAuthResult.Cancelled)
                        }
                        BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
                        BiometricPrompt.ERROR_NO_BIOMETRICS -> {
                            val fallbackIntent = if (allowKeyguardFallback) {
                                createKeyguardCredentialIntent(activity, title, subtitle)
                            } else null
                            if (fallbackIntent != null) {
                                onRequestKeyguardFallback(fallbackIntent)
                            } else {
                                onResult(DeviceAuthResult.NoCredentialConfigured)
                            }
                        }
                        BiometricPrompt.ERROR_LOCKOUT,
                        BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> {
                            val fallbackIntent = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && allowKeyguardFallback) {
                                createKeyguardCredentialIntent(activity, title, subtitle)
                            } else null
                            if (fallbackIntent != null) {
                                onRequestKeyguardFallback(fallbackIntent)
                            } else {
                                onResult(
                                    DeviceAuthResult.Failed(
                                        errString.toString().ifBlank {
                                            "Too many attempts. Please unlock using your phone's screen lock or try again shortly."
                                        }
                                    )
                                )
                            }
                        }
                        BiometricPrompt.ERROR_HW_UNAVAILABLE,
                        BiometricPrompt.ERROR_HW_NOT_PRESENT,
                        BiometricPrompt.ERROR_VENDOR -> {
                            val fallbackIntent = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && allowKeyguardFallback) {
                                createKeyguardCredentialIntent(activity, title, subtitle)
                            } else null
                            if (fallbackIntent != null) {
                                onRequestKeyguardFallback(fallbackIntent)
                            } else {
                                onResult(
                                    DeviceAuthResult.Unavailable(
                                        errString.toString().ifBlank {
                                            "Phone authentication is currently unavailable."
                                        }
                                    )
                                )
                            }
                        }
                        else -> {
                            onResult(
                                DeviceAuthResult.Failed(
                                    errString.toString().ifBlank { "Authentication could not be completed." }
                                )
                            )
                        }
                    }
                }

                override fun onAuthenticationFailed() {
                    // System dialog stays open and allows retry; do NOT unlock or close it.
                }
            }
        )
        runCatching {
            prompt.authenticate(promptInfo)
        }.onFailure {
            val fallback = createKeyguardCredentialIntent(activity, title, subtitle)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && fallback != null) {
                onRequestKeyguardFallback(fallback)
            } else {
                onResult(DeviceAuthResult.Unavailable("Could not open phone authentication dialog."))
            }
        }
    }

    @Suppress("DEPRECATION")
    fun createKeyguardCredentialIntent(
        context: Context,
        title: String,
        description: String
    ): Intent? {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return null
        if (!keyguard.isDeviceSecure) return null
        return keyguard.createConfirmDeviceCredentialIntent(title, description)
    }

    fun openDeviceSecuritySettings(context: Context): Boolean {
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(
                    Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
                        putExtra(
                            Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                            BIOMETRIC_WEAK or DEVICE_CREDENTIAL
                        )
                    }
                )
            }
            add(Intent(Settings.ACTION_SECURITY_SETTINGS))
            add(Intent(DevicePolicyManager.ACTION_SET_NEW_PASSWORD))
        }
        for (intent in candidates) {
            val started = runCatching {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (started) return true
        }
        return false
    }
}
