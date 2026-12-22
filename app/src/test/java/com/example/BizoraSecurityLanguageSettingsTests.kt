package com.example

import android.app.KeyguardManager
import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupManager
import com.example.data.local.PreferencesStore
import com.example.data.local.ShopFlowDatabase
import com.example.data.repository.BizoraShopOps
import com.example.data.repository.ShopFlowRepository
import com.example.security.AppLockTimeout
import com.example.security.DeviceAuthAvailability
import com.example.security.DeviceAuthManager
import com.example.ui.ShopFlowViewModel
import com.example.ui.components.BizoraLanguageOptions
import com.example.ui.i18n.EnglishStrings
import com.example.ui.i18n.RomanUrduStrings
import com.example.ui.i18n.UrduStrings
import com.example.ui.i18n.stringsForLanguage
import com.example.util.DateFilter
import com.example.util.DateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BizoraSecurityLanguageSettingsTests {

    private lateinit var context: Context
    private lateinit var db: ShopFlowDatabase
    private lateinit var repo: ShopFlowRepository
    private lateinit var prefsStore: PreferencesStore
    private lateinit var backupManager: BackupManager
    private lateinit var vmStore: ViewModelStore

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        vmStore = ViewModelStore()
        db = Room.inMemoryDatabaseBuilder(context, ShopFlowDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = ShopFlowRepository(db)
        prefsStore = PreferencesStore(context)
        backupManager = BackupManager(context) { db }
    }

    private fun createVm(isDemoMode: Boolean = false): ShopFlowViewModel {
        val factory = ShopFlowViewModel.Factory(repo, prefsStore, backupManager, isDemoMode)
        val key = "vm_${System.nanoTime()}"
        return ViewModelProvider(vmStore, factory)[key, ShopFlowViewModel::class.java]
    }

    @After
    fun tearDown() {
        vmStore.clear()
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `legacy custom PIN migrates safely without locking owner out or deleting business data`() = runBlocking {
        BizoraShopOps.createFreshShop(db, "Legacy PIN Shop", "Owner", "0300-1112222", "Lahore").getOrThrow()
        val catId = repo.addCategory("Grocery").getOrThrow()
        repo.saveProduct(
            name = "Sugar 1kg", sku = "SUG-1", barcode = "896101", categoryId = catId, categoryName = "Grocery",
            brand = "", description = "", purchasePricePaisa = 120_00L, sellingPricePaisa = 140_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 10L, minStockLevel = 2L, unitName = "KG",
            expiryDateMillis = null, imageUri = null
        ).getOrThrow()

        // Seed obsolete legacy custom PIN + active lockout on disk
        prefsStore.seedLegacyPinForMigrationTest(
            pinEnabled = true,
            failedAttempts = 6,
            lockoutUntilMillis = System.currentTimeMillis() + 900_000L
        )
        assertTrue(prefsStore.hasAnyLegacyPinKeys())

        // Simulate app update first launch
        val vm = createVm(isDemoMode = false)
        withTimeout(5_000L) {
            prefsStore.preferences.first { it.legacyPinMigrated }
        }

        // Migration removed ALL legacy keys, kept owner unlocked, did NOT auto-enable new lock
        assertFalse(prefsStore.hasAnyLegacyPinKeys())
        assertTrue(prefsStore.preferences.first().legacyPinMigrated)
        assertFalse(prefsStore.preferences.first().appLockEnabled)
        assertFalse(vm.isLocked.value)

        // Business data preserved 100%
        assertEquals("Legacy PIN Shop", db.businessDao().getBusiness()!!.shopName)
        assertEquals(1, db.inventoryDao().getAllProducts().size)
        assertEquals("Sugar 1kg", db.inventoryDao().getAllProducts().first().name)
    }

    @Test
    fun `app lock enables, disables, locks on cold start, and enforces timeout`() = runBlocking {
        prefsStore.migrateLegacyPinIfNeeded()
        prefsStore.setAppLockEnabled(true)
        prefsStore.setAppLockTimeoutMillis(AppLockTimeout.ONE_MINUTE.millis)

        var fakeClock = 100_000L
        val vm = createVm(isDemoMode = false)
        vm.clockProvider = { fakeClock }

        // Wait deterministically for ViewModel eager prefs + cold-start lock evaluation
        withTimeout(5_000L) {
            vm.preferences.first { it.appLockEnabled && it.appLockTimeoutMillis == AppLockTimeout.ONE_MINUTE.millis }
            vm.isLocked.first { it }
        }

        // Locks on cold start when explicitly enabled
        assertTrue(vm.isLocked.value)
        assertTrue(vm.shouldAutoTriggerAuthPrompt.value)

        // Cancel keeps ShopConsole locked
        vm.onAuthenticationCancelled("Authentication cancelled. ShopConsole remains locked.")
        assertTrue(vm.isLocked.value)
        assertNotNull(vm.authErrorMessage.value)

        // Failure keeps ShopConsole locked
        vm.onAuthenticationFailed("Authentication failed")
        assertTrue(vm.isLocked.value)

        // Success unlocks
        vm.onAuthenticationSucceeded()
        assertFalse(vm.isLocked.value)
        assertNull(vm.authErrorMessage.value)

        // Rotation / config change does NOT lock or trigger prompt
        vm.onAppStopped(isChangingConfigurations = true)
        fakeClock += 300_000L
        vm.onAppResumed()
        assertFalse(vm.isLocked.value)

        // Short background (< 1 min) does NOT lock when timeout is 1 minute
        vm.onAppStopped(isChangingConfigurations = false)
        fakeClock += 30_000L
        vm.onAppResumed()
        assertFalse(vm.isLocked.value)

        // Background >= timeout DOES lock
        vm.onAppStopped(isChangingConfigurations = false)
        fakeClock += 120_000L
        vm.onAppResumed()
        assertTrue(vm.isLocked.value)

        // Disabling app lock clears lock cleanly
        vm.setAppLockEnabled(false)
        withTimeout(5_000L) {
            vm.preferences.first { !it.appLockEnabled }
            vm.isLocked.first { !it }
        }
        assertFalse(vm.isLocked.value)
        assertFalse(prefsStore.preferences.first().appLockEnabled)
    }

    @Test
    fun `auth prompt open suppresses false background lock on resume`() = runBlocking {
        prefsStore.migrateLegacyPinIfNeeded()
        prefsStore.setAppLockEnabled(true)
        prefsStore.setAppLockTimeoutMillis(AppLockTimeout.IMMEDIATELY.millis)

        var fakeClock = 500_000L
        val vm = createVm(isDemoMode = false)
        vm.clockProvider = { fakeClock }
        withTimeout(5_000L) {
            vm.isLocked.first { it }
        }

        vm.onAuthenticationSucceeded()
        assertFalse(vm.isLocked.value)

        // Opening system credential dialog stops the activity briefly — must NOT trigger re-lock loop
        vm.setSuppressNextStopLock(true)
        vm.onAppStopped(isChangingConfigurations = false)
        fakeClock += 10_000L
        vm.onAppResumed()
        assertFalse(vm.isLocked.value)
    }

    @Test
    fun `DeviceAuthManager reports NoScreenLockConfigured when phone has no lock set`() {
        val kg = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        shadowOf(kg).setIsDeviceSecure(false)

        val avail = DeviceAuthManager.checkAvailability(context)
        assertFalse(avail.isAvailable)
        assertEquals(DeviceAuthAvailability.NoScreenLockConfigured, avail)
    }

    @Test
    fun `DeviceAuthManager reports available when phone screen lock is configured`() {
        val kg = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        shadowOf(kg).setIsDeviceSecure(true)

        val avail = DeviceAuthManager.checkAvailability(context)
        assertTrue(avail.isAvailable)
    }

    @Test
    fun `AppLockTimeout maps millis accurately and defaults to IMMEDIATELY`() {
        assertEquals(AppLockTimeout.IMMEDIATELY, AppLockTimeout.fromMillis(0L))
        assertEquals(AppLockTimeout.ONE_MINUTE, AppLockTimeout.fromMillis(60_000L))
        assertEquals(AppLockTimeout.FIVE_MINUTES, AppLockTimeout.fromMillis(300_000L))
        assertEquals(AppLockTimeout.IMMEDIATELY, AppLockTimeout.fromMillis(999L))
    }

    @Test
    fun `three language catalogs are distinct, complete, persist, and preserve ViewModel state`() = runBlocking {
        // Shared selector options match the 3 required languages
        assertEquals(listOf("en", "ur", "ro_ur"), BizoraLanguageOptions.map { it.code })
        assertEquals("English", BizoraLanguageOptions[0].label)
        assertEquals("اردو", BizoraLanguageOptions[1].label)
        assertEquals("Roman Urdu + English", BizoraLanguageOptions[2].label)

        // Check LTR / RTL and distinct catalogs
        assertFalse(EnglishStrings.isUrdu)
        assertTrue(UrduStrings.isUrdu)
        assertFalse(RomanUrduStrings.isUrdu)
        assertNotEquals(EnglishStrings.usePhoneSecurityTitle, UrduStrings.usePhoneSecurityTitle)
        assertNotEquals(EnglishStrings.moreSettingsSub, RomanUrduStrings.moreSettingsSub)
        assertNotEquals(EnglishStrings.navMore, RomanUrduStrings.navMore)
        assertNotEquals(EnglishStrings.navMore, UrduStrings.navMore)

        // Ensure zero technical jargon in localized security/backup labels
        listOf(EnglishStrings, UrduStrings, RomanUrduStrings).forEach { str ->
            assertFalse(str.securityTitle.contains("PIN", ignoreCase = true))
            assertFalse(str.backupIntegrityVerified.contains("SHA-256", ignoreCase = true))
            assertFalse(str.phoneSecurityPrivacyNote.contains("PBKDF2", ignoreCase = true))
            assertFalse(str.storedLocallyLabel.contains("bizora.db", ignoreCase = true))
            // Ensure rebranded ShopConsole name appears across all catalogs without old brand leftovers
            listOf(
                str.securitySub,
                str.usePhoneSecurityTitle,
                str.usePhoneSecurityDesc,
                str.lockAppNow,
                str.bizoraLockedTitle,
                str.authCancelledMsg,
                str.phoneSecurityPrivacyNote,
                str.aboutBizora
            ).forEach { value ->
                assertFalse("Old brand 'Bizora' found in: $value", value.contains("Bizora", ignoreCase = true))
                assertFalse("Old brand 'ShopFlow' found in: $value", value.contains("ShopFlow", ignoreCase = true))
            }
            assertTrue(str.aboutBizora.contains("ShopConsole"))
        }

        // Switching language persists in DataStore and keeps active ViewModel state intact
        val vm = createVm(isDemoMode = false)
        vm.setDateFilter(DateFilter.LAST_7_DAYS)

        vm.setLanguage("ur")
        val afterUr = withTimeout(5_000L) { prefsStore.preferences.first { it.language == "ur" } }
        assertEquals(UrduStrings, stringsForLanguage(afterUr.language))
        assertEquals(DateFilter.LAST_7_DAYS, vm.dateFilter.value)

        vm.setLanguage("ro_ur")
        val afterRo = withTimeout(5_000L) { prefsStore.preferences.first { it.language == "ro_ur" } }
        assertEquals(RomanUrduStrings, stringsForLanguage(afterRo.language))
        assertEquals(DateFilter.LAST_7_DAYS, vm.dateFilter.value)

        vm.setLanguage("en")
        val afterEn = withTimeout(5_000L) { prefsStore.preferences.first { it.language == "en" } }
        assertEquals(EnglishStrings, stringsForLanguage(afterEn.language))
        assertEquals(DateFilter.LAST_7_DAYS, vm.dateFilter.value)
    }

    @Test
    fun `settings preferences update date format and notification toggles accurately`() = runBlocking {
        prefsStore.setDateFormatPattern("dd/MM/yyyy")
        prefsStore.updateNotificationToggle("supp_due", false)
        prefsStore.updateNotificationToggle("daily", true)
        prefsStore.setDarkMode(true)

        val p = prefsStore.preferences.first()
        assertEquals("dd/MM/yyyy", p.dateFormatPattern)
        assertFalse(p.notifySupplierDue)
        assertTrue(p.notifyDailySummary)
        assertTrue(p.darkMode)

        val formatted = DateUtils.formatDate(1_700_000_000_000L, p.dateFormatPattern)
        assertTrue(formatted.contains("/"))
    }

    @Test
    fun `quick create menu covers all add and new actions with localized labels`() {
        val actions = com.example.ui.components.QuickCreateAction.entries
        assertEquals(12, actions.size)
        assertFalse(actions.any { it.name == "ADD_PRODUCT" })
        assertEquals("New Purchase", EnglishStrings.addPurchase)
        assertEquals("Save Purchase", EnglishStrings.completePurchase)
        listOf(EnglishStrings, UrduStrings, RomanUrduStrings).forEach { str ->
            assertTrue(str.addOrNew.isNotBlank())
            assertTrue(str.createNewTitle.isNotBlank())
            assertTrue(str.createNewSubtitle.isNotBlank())
            assertTrue(str.addPurchase.isNotBlank())
            assertTrue(str.quickAddPurchaseSub.isNotBlank())
            assertTrue(str.depositCash.isNotBlank())
            assertTrue(str.withdrawCash.isNotBlank())
            assertTrue(str.transferFunds.isNotBlank())
            assertTrue(str.quickNewCategory.isNotBlank())
            assertTrue(str.selectSupplier.isNotBlank())
        }
        assertNotEquals(EnglishStrings.createNewTitle, UrduStrings.createNewTitle)
        assertNotEquals(EnglishStrings.createNewTitle, RomanUrduStrings.createNewTitle)
    }

    @Test
    fun `english catalog contains no Khata or Udhaar wording and More groups are localized`() {
        val enValues = listOf(
            EnglishStrings.navKhata,
            EnglishStrings.quickGroupInventoryParties,
            EnglishStrings.quickNewCustomerSub,
            EnglishStrings.quickNewSupplierSub,
            EnglishStrings.creditRequiresCustomer,
            EnglishStrings.offlineFirstSub,
            EnglishStrings.preciseRecordsSub,
            EnglishStrings.moreGroupMoneyReports,
            EnglishStrings.moreGroupStockTools,
            EnglishStrings.moreGroupRecordsHelp
        )
        enValues.forEach { text ->
            assertFalse("English string leaked 'Khata': $text", text.contains("khata", ignoreCase = true))
            assertFalse("English string leaked 'Udhaar': $text", text.contains("udhaar", ignoreCase = true))
        }
        assertEquals("Ledger", EnglishStrings.navKhata)
        listOf(EnglishStrings, UrduStrings, RomanUrduStrings).forEach { str ->
            assertTrue(str.moreGroupMoneyReports.isNotBlank())
            assertTrue(str.moreGroupStockTools.isNotBlank())
            assertTrue(str.moreGroupRecordsHelp.isNotBlank())
            assertTrue(str.getStartedTitle.isNotBlank())
            assertTrue(str.stepAddFirstProduct.isNotBlank())
            assertTrue(str.stepAddFirstCustomer.isNotBlank())
            assertTrue(str.stepMakeFirstSale.isNotBlank())
        }
    }
}
