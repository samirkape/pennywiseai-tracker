package com.spendly.tracker.ui.screens.settings

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.spendly.tracker.core.Constants.Links
import com.spendly.tracker.connector.data.preferences.ConnectorPreferencesRepository
import com.spendly.tracker.connector.data.security.SecureKeyStore
import com.spendly.tracker.data.contacts.ContactsResolver
import com.spendly.tracker.data.repository.ModelRepository
import com.spendly.tracker.data.repository.ModelState
import com.spendly.tracker.data.repository.UnrecognizedSmsRepository
import com.spendly.tracker.data.preferences.UserPreferencesRepository
import com.spendly.tracker.data.backup.AutoBackupManager
import com.spendly.tracker.data.backup.BackupExporter
import com.spendly.tracker.data.backup.BackupImporter
import com.spendly.tracker.data.backup.ExportResult
import com.spendly.tracker.data.backup.ImportResult
import com.spendly.tracker.data.backup.ImportStrategy
import com.spendly.tracker.data.backup.RestoreOptions
import com.spendly.tracker.R
import com.spendly.tracker.data.manager.PremiumManager
import com.spendly.tracker.data.manager.SmsScanManager
import com.spendly.tracker.data.repository.SalaryMonthOverrideRepository
import com.spendly.tracker.data.repository.TransactionRepository
import com.spendly.tracker.utils.CurrencyUtils
import com.spendly.tracker.utils.DateRangeUtils
import android.content.Intent
import androidx.core.content.FileProvider
import com.spendly.tracker.core.Constants
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.first
import java.io.File
import java.net.URLEncoder
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val modelRepository: ModelRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val unrecognizedSmsRepository: UnrecognizedSmsRepository,
    private val transactionRepository: TransactionRepository,
    private val backupExporter: BackupExporter,
    private val backupImporter: BackupImporter,
    private val autoBackupManager: AutoBackupManager,
    private val salaryMonthOverrideRepository: SalaryMonthOverrideRepository,
    private val smsScanManager: SmsScanManager,
    private val contactsResolver: ContactsResolver,
    private val connectorPreferencesRepository: ConnectorPreferencesRepository,
    private val secureKeyStore: SecureKeyStore,
    premiumManager: PremiumManager
) : ViewModel() {

    /** Drives the Spendly Plus status pill in the settings hub. */
    val isPremium: StateFlow<Boolean> = premiumManager.isPremium

    private val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    
    // Download state
    private val _downloadState = MutableStateFlow(DownloadState.NOT_DOWNLOADED)
    val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()
    
    private val _downloadProgress = MutableStateFlow(0)
    val downloadProgress: StateFlow<Int> = _downloadProgress.asStateFlow()
    
    private val _downloadedMB = MutableStateFlow(0L)
    val downloadedMB: StateFlow<Long> = _downloadedMB.asStateFlow()
    
    private val _totalMB = MutableStateFlow(0L)
    val totalMB: StateFlow<Long> = _totalMB.asStateFlow()
    
    // Import/Export state
    private val _importExportMessage = MutableStateFlow<String?>(null)
    val importExportMessage: StateFlow<String?> = _importExportMessage.asStateFlow()

    private val _postRestoreScanInfo = MutableStateFlow<PostRestoreScanInfo?>(null)
    val postRestoreScanInfo: StateFlow<PostRestoreScanInfo?> = _postRestoreScanInfo.asStateFlow()

    private val _exportedBackupFile = MutableStateFlow<File?>(null)
    val exportedBackupFile: StateFlow<File?> = _exportedBackupFile.asStateFlow()
    
    private var currentDownloadId: Long? = null
    

    // Developer mode state
    val isDeveloperModeEnabled = userPreferencesRepository.isDeveloperModeEnabled
    
    // SMS scan period state
    val smsScanMonths = userPreferencesRepository.smsScanMonths
    val smsScanAllTime = userPreferencesRepository.smsScanAllTime

    // Unified Currency Mode
    val unifiedCurrencyMode = userPreferencesRepository.unifiedCurrencyMode
    val displayCurrency = userPreferencesRepository.displayCurrency
    val compactAnalyticsCardsEnabled = userPreferencesRepository.compactAnalyticsCardsEnabled
    val autoLinkRefundsEnabled = userPreferencesRepository.autoLinkRefundsEnabled

    // Replace UPI VPAs with contact names (gated by READ_CONTACTS).
    val useContactsForVpa = userPreferencesRepository.useContactsForVpa

    val availableCurrencies: StateFlow<List<String>> = transactionRepository.getAllCurrencies()
        .map { transactionCurrencies ->
            val supportedCurrencies = CurrencyUtils.getAllSupportedCurrencies()
            val allCurrencies = (transactionCurrencies + supportedCurrencies).distinct()
            CurrencyUtils.sortCurrencies(allCurrencies)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = CurrencyUtils.getAllSupportedCurrencies()
        )
    
    // Base currency state
    val baseCurrency = userPreferencesRepository.baseCurrency

    // AI connector (ChatGPT / Claude)
    val connectorEnabled = connectorPreferencesRepository.isEnabled

    val connectorProvider = connectorPreferencesRepository.provider

    private val _connectorHasApiKey = MutableStateFlow(false)
    val connectorHasApiKey: StateFlow<Boolean> = _connectorHasApiKey.asStateFlow()

    // Usual salary day (1–28 or DateRangeUtils.LAST_DAY_SENTINEL = 0)
    val monthStartDay = userPreferencesRepository.monthStartDay

    fun updateMonthStartDay(day: Int) {
        viewModelScope.launch {
            userPreferencesRepository.updateMonthStartDay(day)
        }
    }

    // Pay-period mode toggle (true = financial/salary month, false = calendar month)
    val useFinancialMonth = userPreferencesRepository.useFinancialMonth

    fun setUseFinancialMonth(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.updateUseFinancialMonth(enabled)
        }
    }

    val useFixedBudgetPeriodEnd = userPreferencesRepository.useFixedBudgetPeriodEnd

    val budgetPeriodEndDay = userPreferencesRepository.budgetPeriodEndDay

    fun setUseFixedBudgetPeriodEnd(useFixed: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setUseFixedBudgetPeriodEnd(useFixed)
        }
    }

    fun updateBudgetPeriodEndDay(day: Int) {
        viewModelScope.launch {
            userPreferencesRepository.updateBudgetPeriodEndDay(day)
        }
    }

    // Weekend payday convention (prepone/postpone/exact) for the salary day
    val salaryDayAdjustment = userPreferencesRepository.salaryDayAdjustment

    fun setSalaryDayAdjustment(adjustment: DateRangeUtils.SalaryDayAdjustment) {
        viewModelScope.launch {
            userPreferencesRepository.updateSalaryDayAdjustment(adjustment)
        }
    }

    /**
     * Persists a recurring pay-month window from two reference calendar dates.
     * [onResult] is invoked on the main thread with `true` if saved, `false` if the range was invalid.
     */
    fun saveFixedPayPeriodFromDates(
        periodStart: LocalDate,
        periodEnd: LocalDate,
        onResult: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            if (!periodEnd.isAfter(periodStart)) {
                onResult(false)
                return@launch
            }
            val startDom = dayOfMonthToPreference(periodStart)
            val endDom = dayOfMonthToPreference(periodEnd)
            userPreferencesRepository.applyFixedPayMonthDom(startDom, endDom)
            onResult(true)
        }
    }

    /** Switches to implicit period end (day before next start); keeps pay-month mode on. */
    fun clearFixedBudgetPeriodEnd(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            userPreferencesRepository.setUseFixedBudgetPeriodEnd(false)
            onDone()
        }
    }

    private fun dayOfMonthToPreference(date: LocalDate): Int {
        val len = date.lengthOfMonth()
        return if (date.dayOfMonth == len) DateRangeUtils.LAST_DAY_SENTINEL else date.dayOfMonth
    }

    // Per-month salary date overrides (legacy); kept for data import and future use.
    val salaryMonthOverrides = salaryMonthOverrideRepository.overridesMap

    fun setSalaryMonthOverride(yearMonth: String, startDay: Int) {
        viewModelScope.launch {
            salaryMonthOverrideRepository.setOverride(yearMonth, startDay)
        }
    }

    fun clearSalaryMonthOverride(yearMonth: String) {
        viewModelScope.launch {
            salaryMonthOverrideRepository.clearOverride(yearMonth)
        }
    }
    
    // Unrecognized SMS state
    val unreportedSmsCount = unrecognizedSmsRepository.getUnreportedCount()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )
    
    init {
        checkDownloadStatus()
        // Also sync with model repository
        modelRepository.checkModelState()
        refreshConnectorApiKey()
    }

    fun refreshConnectorApiKey() {
        viewModelScope.launch {
            _connectorHasApiKey.value = withContext(Dispatchers.IO) {
                secureKeyStore.hasApiKey()
            }
        }
    }
    
    private fun checkDownloadStatus() {
        viewModelScope.launch {
            // First check for active download
            val savedDownloadId = userPreferencesRepository.getActiveDownloadId()
            Log.d("SettingsViewModel", "Checking download status, saved ID: $savedDownloadId")
            
            if (savedDownloadId != null) {
                // Query DownloadManager for this ID
                val query = DownloadManager.Query().setFilterById(savedDownloadId)
                val cursor = downloadManager.query(query)
                
                if (cursor != null && cursor.moveToFirst()) {
                    val statusIndex = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                    
                    if (statusIndex != -1) {
                        val status = cursor.getInt(statusIndex)
                        Log.d("SettingsViewModel", "Found active download with status: $status")
                        
                        when (status) {
                            DownloadManager.STATUS_RUNNING,
                            DownloadManager.STATUS_PENDING -> {
                                _downloadState.value = DownloadState.DOWNLOADING
                                currentDownloadId = savedDownloadId
                                // Sync ModelRepository state
                                modelRepository.updateModelState(ModelState.DOWNLOADING)
                                // Get current progress
                                val bytesIndex = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                                val totalIndex = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                                if (bytesIndex != -1 && totalIndex != -1) {
                                    val bytes = cursor.getLong(bytesIndex)
                                    val total = cursor.getLong(totalIndex)
                                    _downloadedMB.value = bytes / (1024 * 1024)
                                    _totalMB.value = total / (1024 * 1024)
                                    if (total > 0) {
                                        _downloadProgress.value = (bytes * 100 / total).toInt()
                                    }
                                }
                                monitorDownload(savedDownloadId)
                            }
                            DownloadManager.STATUS_SUCCESSFUL -> {
                                _downloadState.value = DownloadState.COMPLETED
                                _downloadProgress.value = 100
                                userPreferencesRepository.clearActiveDownloadId()
                                modelRepository.updateModelState(ModelState.READY)
                            }
                            DownloadManager.STATUS_FAILED -> {
                                _downloadState.value = DownloadState.FAILED
                                userPreferencesRepository.clearActiveDownloadId()
                                // Sync ModelRepository state
                                modelRepository.updateModelState(ModelState.NOT_DOWNLOADED)
                            }
                            DownloadManager.STATUS_PAUSED -> {
                                _downloadState.value = DownloadState.PAUSED
                                currentDownloadId = savedDownloadId
                                // Sync ModelRepository state - still downloading but paused
                                modelRepository.updateModelState(ModelState.DOWNLOADING)
                            }
                        }
                    }
                    cursor.close()
                } else {
                    // Download ID not found in DownloadManager, clear it and check file
                    Log.d("SettingsViewModel", "Download ID not found in DownloadManager, checking file")
                    userPreferencesRepository.clearActiveDownloadId()
                    checkModelFile()
                }
            } else {
                // No active download, check if model file exists
                checkModelFile()
            }
        }
    }
    
    private fun checkModelFile() {
        val modelFile = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), Constants.ModelDownload.MODEL_FILE_NAME)
        Log.d("SettingsViewModel", "Checking model file at: ${modelFile.absolutePath}")
        Log.d("SettingsViewModel", "Model file exists: ${modelFile.exists()}, size: ${modelFile.length()}, expected: ${Constants.ModelDownload.MODEL_SIZE_BYTES}")
        
        // Check against expected size to ensure it's complete
        // Allow 5% variance in file size as download sizes can vary slightly
        val minSize = (Constants.ModelDownload.MODEL_SIZE_BYTES * 0.95).toLong()
        val maxSize = (Constants.ModelDownload.MODEL_SIZE_BYTES * 1.05).toLong()
        
        if (modelFile.exists() && modelFile.length() in minSize..maxSize) {
            _downloadState.value = DownloadState.COMPLETED
            _totalMB.value = modelFile.length() / (1024 * 1024)
            _downloadedMB.value = _totalMB.value
            _downloadProgress.value = 100
            // Update model repository state
            Log.d("SettingsViewModel", "Model complete (${modelFile.length()} bytes), updating repository state to READY")
            modelRepository.updateModelState(ModelState.READY)
        } else if (modelFile.exists() && modelFile.length() > maxSize) {
            // File is too large, but might still be valid - mark as complete
            _downloadState.value = DownloadState.COMPLETED
            _totalMB.value = modelFile.length() / (1024 * 1024)
            _downloadedMB.value = _totalMB.value
            _downloadProgress.value = 100
            Log.d("SettingsViewModel", "Model file larger than expected (${modelFile.length()} bytes), but marking as complete")
            modelRepository.updateModelState(ModelState.READY)
        } else if (modelFile.exists()) {
            // Partial file exists, delete it
            Log.d("SettingsViewModel", "Partial model file found (${modelFile.length()} bytes), deleting")
            modelFile.delete()
            _downloadState.value = DownloadState.NOT_DOWNLOADED
        } else {
            Log.d("SettingsViewModel", "Model not found")
            _downloadState.value = DownloadState.NOT_DOWNLOADED
        }
    }
    
    fun startModelDownload() {
        viewModelScope.launch {
            // Check if download is already active
            val existingDownloadId = userPreferencesRepository.getActiveDownloadId()
            if (existingDownloadId != null) {
                // Check if this download is still active
                val query = DownloadManager.Query().setFilterById(existingDownloadId)
                val cursor = downloadManager.query(query)
                
                if (cursor != null && cursor.moveToFirst()) {
                    val statusIndex = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                    if (statusIndex != -1) {
                        val status = cursor.getInt(statusIndex)
                        if (status == DownloadManager.STATUS_RUNNING || 
                            status == DownloadManager.STATUS_PENDING ||
                            status == DownloadManager.STATUS_PAUSED) {
                            // Download is already active, just monitor it
                            Log.d("SettingsViewModel", "Download already active with ID: $existingDownloadId")
                            cursor.close()
                            _downloadState.value = DownloadState.DOWNLOADING
                            currentDownloadId = existingDownloadId
                            modelRepository.updateModelState(ModelState.DOWNLOADING)
                            monitorDownload(existingDownloadId)
                            return@launch
                        }
                    }
                    cursor.close()
                }
            }
            
            // Check storage space
            val availableSpace = context.filesDir.usableSpace
            if (availableSpace < Constants.ModelDownload.REQUIRED_SPACE_BYTES) {
                _downloadState.value = DownloadState.ERROR_INSUFFICIENT_SPACE
                return@launch
            }
            
            // Validate model URL before attempting download
            val modelUrl = Constants.ModelDownload.MODEL_URL
            if (modelUrl.isBlank() || !modelUrl.startsWith("http")) {
                Log.e("SettingsViewModel", "Invalid MODEL_URL: '$modelUrl'")
                _downloadState.value = DownloadState.FAILED
                return@launch
            }

            // Clean up any stale partial file — DownloadManager stays PENDING if destination exists
            val existingFile = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), Constants.ModelDownload.MODEL_FILE_NAME)
            if (existingFile.exists()) {
                existingFile.delete()
            }

            try {
                // Create download request
                val request = DownloadManager.Request(Uri.parse(modelUrl))
                    .setTitle("AI Chat Model")
                    .setDescription("Downloading AI chat assistant for Spendly")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, Constants.ModelDownload.MODEL_FILE_NAME)
                    .setAllowedOverMetered(true) // Allow mobile data downloads
                    .setAllowedOverRoaming(false)

                currentDownloadId = downloadManager.enqueue(request)
                _downloadState.value = DownloadState.DOWNLOADING

                // Sync ModelRepository state
                modelRepository.updateModelState(ModelState.DOWNLOADING)

                // Save download ID
                userPreferencesRepository.saveActiveDownloadId(currentDownloadId!!)
                Log.d("SettingsViewModel", "Started download with ID: $currentDownloadId")

                // Start monitoring progress
                monitorDownload(currentDownloadId!!)
            } catch (e: Exception) {
                Log.e("SettingsViewModel", "Failed to start download", e)
                _downloadState.value = DownloadState.FAILED
            }
        }
    }
    
    private fun monitorDownload(downloadId: Long) {
        viewModelScope.launch {
            while (isActive && _downloadState.value == DownloadState.DOWNLOADING) {
                val query = DownloadManager.Query().setFilterById(downloadId)
                val cursor = downloadManager.query(query)
                
                if (cursor != null && cursor.moveToFirst()) {
                    val bytesColumnIndex = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                    val totalBytesColumnIndex = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                    val statusColumnIndex = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                    
                    if (bytesColumnIndex != -1 && totalBytesColumnIndex != -1) {
                        val bytesDownloaded = cursor.getLong(bytesColumnIndex)
                        val rawBytesTotal = cursor.getLong(totalBytesColumnIndex)

                        // Fallback to known model size when DownloadManager reports 0
                        val bytesTotal = if (rawBytesTotal > 0) rawBytesTotal else Constants.ModelDownload.MODEL_SIZE_BYTES

                        val progress = (bytesDownloaded * 100 / bytesTotal).toInt()

                        _downloadProgress.value = progress
                        _downloadedMB.value = bytesDownloaded / (1024 * 1024)
                        _totalMB.value = bytesTotal / (1024 * 1024)
                    }
                    
                    // Check status
                    if (statusColumnIndex != -1) {
                        when (cursor.getInt(statusColumnIndex)) {
                            DownloadManager.STATUS_SUCCESSFUL -> {
                                _downloadState.value = DownloadState.COMPLETED
                                _downloadProgress.value = 100
                                // Clear saved download ID
                                userPreferencesRepository.clearActiveDownloadId()
                                // Update model repository state
                                modelRepository.updateModelState(ModelState.READY)
                                Log.d("SettingsViewModel", "Download completed successfully")
                            }
                            DownloadManager.STATUS_FAILED -> {
                                _downloadState.value = DownloadState.FAILED
                                // Clear saved download ID
                                userPreferencesRepository.clearActiveDownloadId()
                                // Sync ModelRepository state
                                modelRepository.updateModelState(ModelState.NOT_DOWNLOADED)
                                Log.d("SettingsViewModel", "Download failed")
                            }
                            DownloadManager.STATUS_PAUSED -> {
                                _downloadState.value = DownloadState.PAUSED
                            }
                        }
                    }
                }
                cursor?.close()
                delay(1000) // Update every second
            }
        }
    }
    
    fun cancelDownload() {
        viewModelScope.launch {
            currentDownloadId?.let {
                downloadManager.remove(it)
                _downloadState.value = DownloadState.NOT_DOWNLOADED
                _downloadProgress.value = 0
                _downloadedMB.value = 0
                _totalMB.value = 0
                
                // Clear saved download ID
                userPreferencesRepository.clearActiveDownloadId()
                
                // Delete partial file
                val modelFile = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), Constants.ModelDownload.MODEL_FILE_NAME)
                if (modelFile.exists()) {
                    modelFile.delete()
                }
                Log.d("SettingsViewModel", "Download cancelled and cleaned up")
            }
        }
    }
    
    fun deleteModel() {
        viewModelScope.launch {
            val modelFile = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), Constants.ModelDownload.MODEL_FILE_NAME)
            if (modelFile.exists()) {
                modelFile.delete()
                _downloadState.value = DownloadState.NOT_DOWNLOADED
                _downloadProgress.value = 0
                _downloadedMB.value = 0
                _totalMB.value = 0
                // Clear any saved download ID
                userPreferencesRepository.clearActiveDownloadId()
                // Update model repository state
                modelRepository.updateModelState(ModelState.NOT_DOWNLOADED)
                Log.d("SettingsViewModel", "Model deleted")
            }
        }
    }
    
    fun setUnifiedCurrencyMode(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setUnifiedCurrencyMode(enabled)
            com.spendly.tracker.widget.WidgetRefresher.refreshTransactionWidgets(context)
        }
    }

    fun setDisplayCurrency(currency: String) {
        viewModelScope.launch {
            userPreferencesRepository.setDisplayCurrency(currency)
            // Clear first: clearing after the refresh could wipe what its worker just wrote.
            com.spendly.tracker.widget.RecentTransactionsWidgetDataStore.clear(context)
            com.spendly.tracker.widget.WidgetRefresher.refreshTransactionWidgets(context)
        }
    }

    fun setCompactAnalyticsCardsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setCompactAnalyticsCardsEnabled(enabled)
        }
    }

    fun setAutoLinkRefundsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAutoLinkRefundsEnabled(enabled)
        }
    }

    /**
     * Flip the UPI-contact-resolution preference. The screen is responsible
     * for ensuring READ_CONTACTS is granted before passing `true` — this
     * just persists. Toggling either direction wipes the resolver cache so
     * stale results don't leak across the flag flip (and so a re-enable
     * after permission grant picks up the user's contacts immediately).
     */
    fun setUseContactsForVpa(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setUseContactsForVpa(enabled)
            contactsResolver.clearCache()
        }
    }

    fun setConnectorEnabled(enabled: Boolean) {
        viewModelScope.launch {
            connectorPreferencesRepository.setEnabled(enabled)
        }
    }

    fun toggleDeveloperMode(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDeveloperModeEnabled(enabled)
        }
    }
    
    fun updateSmsScanMonths(months: Int) {
        viewModelScope.launch {
            val currentMonths = userPreferencesRepository.getSmsScanMonths()

            // If increasing scan period, reset scan timestamp to force full scan
            if (months > currentMonths) {
                userPreferencesRepository.setLastScanTimestamp(0L)
                Log.d("SettingsViewModel", "Scan period increased from $currentMonths to $months months - will perform full scan")
            }

            userPreferencesRepository.updateSmsScanMonths(months)
        }
    }

    fun updateSmsScanAllTime(allTime: Boolean) {
        viewModelScope.launch {
            // If enabling all time scanning, reset scan timestamp to force full scan
            if (allTime) {
                userPreferencesRepository.setLastScanTimestamp(0L)
                Log.d("SettingsViewModel", "All time scanning enabled - will perform full scan")
            }

            userPreferencesRepository.updateSmsScanAllTime(allTime)
        }
    }
    
    fun openUnrecognizedSmsReport(context: Context) {
        viewModelScope.launch {
            try {
                val firstUnreported = unrecognizedSmsRepository.getFirstUnreported()
                
                if (firstUnreported != null) {
                    // URL encode the parameters
                    val encodedMessage = URLEncoder.encode(firstUnreported.smsBody, "UTF-8")
                    val encodedSender = URLEncoder.encode(firstUnreported.sender, "UTF-8")
                    
                    // Encrypt device data for verification
                    val encryptedDeviceData = com.spendly.tracker.utils.DeviceEncryption.encryptDeviceData(context)
                    Log.d("SettingsViewModel", "Encrypted device data: ${encryptedDeviceData?.take(50)}... (length: ${encryptedDeviceData?.length})")
                    
                    val encodedDeviceData = if (encryptedDeviceData != null) {
                        URLEncoder.encode(encryptedDeviceData, "UTF-8")
                    } else {
                        ""
                    }
                    Log.d("SettingsViewModel", "Encoded device data: ${encodedDeviceData.take(50)}... (length: ${encodedDeviceData.length})")
                    
                    // Create the report URL using hash fragment for privacy
                    val url = "${Constants.Links.WEB_PARSER_URL}/#message=$encodedMessage&sender=$encodedSender&device=$encodedDeviceData&autoparse=true"
                    Log.d("SettingsViewModel", "Full URL length: ${url.length}")
                    
                    // Open in browser
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    context.startActivity(intent)
                    
                    // Mark as reported
                    unrecognizedSmsRepository.markAsReported(listOf(firstUnreported.id))
                    
                    Log.d("SettingsViewModel", "Opened report for unrecognized SMS from: ${firstUnreported.sender}")
                } else {
                    Log.d("SettingsViewModel", "No unreported SMS messages found")
                }
            } catch (e: Exception) {
                Log.e("SettingsViewModel", "Error opening unrecognized SMS report", e)
            }
        }
    }
    
    fun exportBackup() {
        viewModelScope.launch {
            try {
                val result = backupExporter.exportBackup()
                when (result) {
                    is ExportResult.Success -> {
                        // Store the file for later saving
                        _exportedBackupFile.value = result.file
                        _importExportMessage.value = "Backup created successfully! Choose where to save it."
                    }
                    is ExportResult.Error -> {
                        _importExportMessage.value = "Export failed: ${result.message}"
                        Log.e("SettingsViewModel", "Export failed: ${result.message}")
                    }
                    else -> {}
                }
            } catch (e: Exception) {
                _importExportMessage.value = "Export error: ${e.message}"
                Log.e("SettingsViewModel", "Export error", e)
            }
        }
    }
    
    fun saveBackupToFile(uri: android.net.Uri) {
        viewModelScope.launch {
            try {
                _exportedBackupFile.value?.let { file ->
                    context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                        file.inputStream().use { inputStream ->
                            inputStream.copyTo(outputStream)
                        }
                    }
                    _importExportMessage.value = "Backup saved successfully!"
                    _exportedBackupFile.value = null
                }
            } catch (e: Exception) {
                _importExportMessage.value = "Failed to save backup: ${e.message}"
                Log.e("SettingsViewModel", "Error saving backup", e)
            }
        }
    }
    
    fun shareBackup() {
        _exportedBackupFile.value?.let { file ->
            shareBackupFile(file)
        }
    }

    fun saveBackupToDownloads() {
        viewModelScope.launch {
            try {
                _exportedBackupFile.value?.let { file ->
                    autoBackupManager.saveToDownloads(file).onSuccess {
                        _importExportMessage.value = "Backup saved to Downloads/Spendly/"
                        _exportedBackupFile.value = null
                    }.onFailure { e ->
                        _importExportMessage.value = "Failed to save: ${e.message}"
                    }
                }
            } catch (e: Exception) {
                _importExportMessage.value = "Failed to save to Downloads: ${e.message}"
            }
        }
    }
    
    private fun shareBackupFile(file: File) {
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Spendly Backup")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            
            context.startActivity(Intent.createChooser(intent, "Share Backup").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (e: Exception) {
            Log.e("SettingsViewModel", "Error sharing backup file", e)
        }
    }
    
    /** Latest automatic backup (uri and date label), or null when none exists. */
    fun latestAutoBackup(): Pair<android.net.Uri, String>? {
        if (!autoBackupManager.hasAutoBackup()) return null
        val uri = autoBackupManager.getAutoBackupUri() ?: return null
        val label = autoBackupManager.getAutoBackupTimestamp()?.let {
            java.text.SimpleDateFormat("MMM d, yyyy 'at' h:mm a", java.util.Locale.getDefault())
                .format(java.util.Date(it))
        } ?: "Latest backup"
        return uri to label
    }

    fun importBackup(uri: android.net.Uri, strategy: ImportStrategy = ImportStrategy.MERGE) {
        viewModelScope.launch {
            try {
                val restoreStartedAt = System.currentTimeMillis()
                _importExportMessage.value = context.getString(R.string.backup_restore_importing)
                val result = backupImporter.importBackup(uri, strategy)
                when (result) {
                    is ImportResult.Success -> {
                        com.spendly.tracker.widget.WidgetRefresher.refreshTransactionWidgets(context)
                        val message = when (strategy) {
                            ImportStrategy.REPLACE_ALL -> context.getString(
                                R.string.backup_restore_success_overwrite,
                                result.importedTransactions,
                                result.importedCategories,
                            )
                            else -> context.getString(
                                R.string.backup_restore_success_merge,
                                result.importedTransactions,
                                result.importedCategories,
                                result.skippedDuplicates,
                            )
                        }
                        showRestoreSuccess(result, message, restoreStartedAt)
                    }
                    is ImportResult.Error -> {
                        _importExportMessage.value = "Import failed: ${result.message}"
                        Log.e("SettingsViewModel", "Import failed: ${result.message}")
                    }
                }
            } catch (e: Exception) {
                _importExportMessage.value = "Import error: ${e.message}"
                Log.e("SettingsViewModel", "Import error", e)
            }
        }
    }

    /**
     * Selective restore — only imports the data categories specified in [options].
     */
    fun importBackup(uri: android.net.Uri, options: RestoreOptions) {
        viewModelScope.launch {
            try {
                val restoreStartedAt = System.currentTimeMillis()
                _importExportMessage.value = context.getString(R.string.backup_restore_importing)
                val result = backupImporter.importBackup(uri, options)
                when (result) {
                    is ImportResult.Success -> {
                        com.spendly.tracker.widget.WidgetRefresher.refreshTransactionWidgets(context)
                        val message = context.getString(
                            R.string.backup_restore_success_merge,
                            result.importedTransactions,
                            result.importedCategories,
                            result.skippedDuplicates,
                        )
                        showRestoreSuccess(result, message, restoreStartedAt)
                    }
                    is ImportResult.Error -> {
                        _importExportMessage.value = "Import failed: ${result.message}"
                        Log.e("SettingsViewModel", "Import failed: ${result.message}")
                    }
                }
            } catch (e: Exception) {
                _importExportMessage.value = "Import error: ${e.message}"
                Log.e("SettingsViewModel", "Import error", e)
            }
        }
    }

    private fun showRestoreSuccess(
        result: ImportResult.Success,
        message: String,
        restoreStartedAt: Long
    ) {
        val latestTransaction = result.latestTransactionTimestamp
        val backupAge = result.backupCreatedTimestamp?.let { restoreStartedAt - it }
        val recentlyCreated = backupAge != null && backupAge in 0 until TimeUnit.MINUTES.toMillis(1)

        if (latestTransaction != null && !recentlyCreated) {
            _importExportMessage.value = null
            _postRestoreScanInfo.value = PostRestoreScanInfo(message, latestTransaction)
        } else {
            _postRestoreScanInfo.value = null
            _importExportMessage.value = message
        }
    }

    fun dismissPostRestoreScanPrompt() {
        _postRestoreScanInfo.value = null
    }

    fun triggerPostRestoreScan() {
        val info = _postRestoreScanInfo.value ?: return
        smsScanManager.scheduleScanFromTimestamp(info.fromTimestamp)
        _postRestoreScanInfo.value = null
    }

    private val _isReconcilingDates = MutableStateFlow(false)
    val isReconcilingDates: StateFlow<Boolean> = _isReconcilingDates.asStateFlow()

    /**
     * Re-derives past transactions' dates from their stored SMS body text, fixing
     * cases where the saved date reflects the SMS scan/receipt timestamp rather
     * than the date actually printed in the message.
     */
    fun reconcileTransactionDates() {
        if (_isReconcilingDates.value) return
        viewModelScope.launch {
            _isReconcilingDates.value = true
            try {
                val result = transactionRepository.reconcileTransactionDatesFromSms()
                _importExportMessage.value = if (result.updated > 0) {
                    "Updated ${result.updated} of ${result.scanned} transaction date(s) from their original SMS text."
                } else {
                    "Checked ${result.scanned} transactions — all dates already match their SMS text."
                }
            } catch (e: Exception) {
                _importExportMessage.value = "Date reconciliation failed: ${e.message}"
                Log.e("SettingsViewModel", "Date reconciliation error", e)
            } finally {
                _isReconcilingDates.value = false
            }
        }
    }
    
    fun clearImportExportMessage() {
        _importExportMessage.value = null
    }
    
    fun updateBaseCurrency(currency: String) {
        viewModelScope.launch {
            userPreferencesRepository.updateBaseCurrency(currency)
        }
    }

}

enum class DownloadState {
    NOT_DOWNLOADED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    ERROR_INSUFFICIENT_SPACE
}

data class PostRestoreScanInfo(
    val message: String,
    val fromTimestamp: Long
)
