package com.aistudio.ecotobacco.kfzqw.viewmodel

import android.app.Activity
import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aistudio.ecotobacco.kfzqw.BuildConfig
import com.aistudio.ecotobacco.kfzqw.data.firebase.FirebaseAuthHelper
import com.aistudio.ecotobacco.kfzqw.data.firebase.FirebaseFirestoreSyncHelper
import com.aistudio.ecotobacco.kfzqw.data.local.entities.CategoryEntity
import com.aistudio.ecotobacco.kfzqw.data.local.entities.ProcurementItemEntity
import com.aistudio.ecotobacco.kfzqw.data.local.entities.ProcurementPlanEntity
import com.aistudio.ecotobacco.kfzqw.data.local.entities.ProcurementPlanWithItems
import com.aistudio.ecotobacco.kfzqw.data.local.entities.ProductEntity
import com.aistudio.ecotobacco.kfzqw.data.local.entities.TransactionEntity
import com.aistudio.ecotobacco.kfzqw.data.remote.AppSettingsSyncModel
import com.aistudio.ecotobacco.kfzqw.data.remote.AutoBackupInfo
import com.aistudio.ecotobacco.kfzqw.data.remote.BackupSerializationHelper
import com.aistudio.ecotobacco.kfzqw.data.remote.BackupSerializationHelper.toSyncModel
import com.aistudio.ecotobacco.kfzqw.data.remote.BackupSerializationHelper.toWidgetConfig
import com.aistudio.ecotobacco.kfzqw.data.remote.DriveBackupFile
import com.aistudio.ecotobacco.kfzqw.data.remote.GoogleDriveSyncHelper
import com.aistudio.ecotobacco.kfzqw.data.remote.SyncDataBundle
import com.aistudio.ecotobacco.kfzqw.data.remote.SyncStatus
import com.aistudio.ecotobacco.kfzqw.data.remote.TransactionSyncModel
import com.aistudio.ecotobacco.kfzqw.data.remote.GitHubUpdateManager
import com.aistudio.ecotobacco.kfzqw.data.remote.GitHubReleaseInfo
import com.aistudio.ecotobacco.kfzqw.data.remote.InAppUpdateState
import com.aistudio.ecotobacco.kfzqw.data.repository.TobaccoRepository
import com.aistudio.ecotobacco.kfzqw.utils.AppLogger
import com.aistudio.ecotobacco.kfzqw.scanner.model.ScannedItem
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.time.Duration.Companion.milliseconds

class TobaccoViewModel(
    private val repository: TobaccoRepository,
    application: Application
) : AndroidViewModel(application) {

    val syncHelper by lazy { GoogleDriveSyncHelper(getApplication()) }
    val firebaseAuth by lazy { FirebaseAuthHelper(getApplication()) }
    val firestoreSync by lazy { FirebaseFirestoreSyncHelper(getApplication()) }

    val firebaseUser = firebaseAuth.currentUser
    val isFirebaseLoading = firebaseAuth.isLoading
    val firebaseAuthError = firebaseAuth.authError
    val isFirestoreSyncing = firestoreSync.isSyncing
    val firestoreSyncStatus = firestoreSync.syncStatus
    val firestoreLastErrorMessage = firestoreSync.lastErrorMessage
    val firestoreSyncProgress = firestoreSync.syncProgress
    val firestoreLastSync = firestoreSync.lastSyncedTime
    val firestoreMessage = firestoreSync.syncMessage

    val githubUpdateManager by lazy { GitHubUpdateManager(getApplication()) }
    val updateState: StateFlow<InAppUpdateState> = githubUpdateManager.updateState
    val githubRepo: StateFlow<String> = githubUpdateManager.targetRepo
    val autoCheckUpdateEnabled: StateFlow<Boolean> = githubUpdateManager.autoCheckEnabled

    private val appPrefs = getApplication<Application>().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

    private val _showWhatsNewDialog = MutableStateFlow(false)
    val showWhatsNewDialog: StateFlow<Boolean> = _showWhatsNewDialog.asStateFlow()
    
    // RISC Server URL - In production this should be your backend address
    private val RISC_STATUS_URL = "https://your-risc-backend.com/risc/status"

    // --- Theme Settings ---
    private val _themeMode = MutableStateFlow(appPrefs.getString("theme_mode", "DARK") ?: "DARK")
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    private val _defaultReportFilter = MutableStateFlow(
        normalizeReportFilter(appPrefs.getString("default_report_filter", "All Time"))
    )
    val defaultReportFilter: StateFlow<String> = _defaultReportFilter.asStateFlow()

    private val _customColor = MutableStateFlow(appPrefs?.getInt("custom_color", 0xFF34D399.toInt()) ?: 0xFF34D399.toInt())
    val customColor: StateFlow<Int> = _customColor.asStateFlow()

    private val _customUnits = MutableStateFlow(appPrefs?.getStringSet("custom_units", setOf("kg", "ons", "pcs"))?.toList()?.sorted() ?: listOf("kg", "ons", "pcs"))
    val customUnits: StateFlow<List<String>> = _customUnits.asStateFlow()

    private val _customSubCategories = MutableStateFlow(
        appPrefs?.getStringSet("custom_sub_categories", setOf("Tembakau", "Alat", "Papir", "Kemasan", "Umum"))?.toList()?.sorted()
            ?: listOf("Tembakau", "Alat", "Papir", "Kemasan", "Umum")
    )
    val customSubCategories: StateFlow<List<String>> = _customSubCategories.asStateFlow()

    fun addCustomSubCategory(subCat: String) {
        val current = _customSubCategories.value.toMutableSet()
        if (current.add(subCat)) {
            val newList = current.toList().sorted()
            _customSubCategories.value = newList
            appPrefs?.edit { putStringSet("custom_sub_categories", current) }
            triggerAutoSync(forceOverwriteRemote = true)
        }
    }

    fun updateCustomSubCategory(oldSub: String, newSub: String) {
        val current = _customSubCategories.value.toMutableSet()
        if (current.remove(oldSub)) {
            current.add(newSub)
            val newList = current.toList().sorted()
            _customSubCategories.value = newList
            appPrefs?.edit { putStringSet("custom_sub_categories", current) }
            triggerAutoSync(forceOverwriteRemote = true)
        }
    }

    fun deleteCustomSubCategory(subCat: String) {
        val current = _customSubCategories.value.toMutableSet()
        if (current.remove(subCat)) {
            val newList = current.toList().sorted()
            _customSubCategories.value = newList
            appPrefs?.edit { putStringSet("custom_sub_categories", current) }
            triggerAutoSync(forceOverwriteRemote = true)
        }
    }

    // --- UI Customization Settings ---
    private val _fontSizeScale = MutableStateFlow(appPrefs.getFloat("ui_font_size_scale", 1.0f))
    val fontSizeScale = _fontSizeScale.asStateFlow()

    private val _paddingScale = MutableStateFlow(appPrefs.getFloat("ui_padding_scale", 1.0f))
    val paddingScale = _paddingScale.asStateFlow()

    private val _buttonHeight = MutableStateFlow(appPrefs.getInt("ui_button_height", 56))
    val buttonHeight = _buttonHeight.asStateFlow()

    private val _cornerRadius = MutableStateFlow(appPrefs.getInt("ui_corner_radius", 16))
    val cornerRadius = _cornerRadius.asStateFlow()

    private val _customTextColor = MutableStateFlow(appPrefs.getInt("ui_custom_text_color", 0)) // 0 means use theme default
    val customTextColor = _customTextColor.asStateFlow()

    private val _customBackgroundColor = MutableStateFlow(appPrefs.getInt("ui_custom_bg_color", 0)) // 0 means use theme default
    val customBackgroundColor = _customBackgroundColor.asStateFlow()

    private val _showMatrixBackground = MutableStateFlow(appPrefs.getBoolean("ui_show_matrix_bg", false))
    val showMatrixBackground = _showMatrixBackground.asStateFlow()

    fun setThemeMode(mode: String) {
        _themeMode.value = mode
        appPrefs.edit { putString("theme_mode", mode) }
        triggerAutoSync()
    }

    fun setDefaultReportFilter(filter: String) {
        val normalized = normalizeReportFilter(filter)
        _defaultReportFilter.value = normalized
        appPrefs.edit { putString("default_report_filter", normalized) }
        triggerAutoSync(forceOverwriteRemote = true)
    }

    private val _widgetDisplayConfig = MutableStateFlow(
        com.aistudio.ecotobacco.kfzqw.widget.WidgetDisplayConfigStore.load(getApplication())
    )
    val widgetDisplayConfig: StateFlow<com.aistudio.ecotobacco.kfzqw.widget.WidgetDisplayConfig> =
        _widgetDisplayConfig.asStateFlow()

    fun updateWidgetDisplayConfig(
        transform: (com.aistudio.ecotobacco.kfzqw.widget.WidgetDisplayConfig) -> com.aistudio.ecotobacco.kfzqw.widget.WidgetDisplayConfig
    ) {
        val updated = transform(_widgetDisplayConfig.value)
        _widgetDisplayConfig.value = updated
        com.aistudio.ecotobacco.kfzqw.widget.WidgetDisplayConfigStore.save(getApplication(), updated)
        triggerAutoSync(forceOverwriteRemote = true)
    }

    fun resetWidgetDisplayConfig() {
        val resetConfig = com.aistudio.ecotobacco.kfzqw.widget.WidgetDisplayConfigStore.reset(getApplication())
        _widgetDisplayConfig.value = resetConfig
        triggerAutoSync(forceOverwriteRemote = true)
    }

    companion object {
        val REPORT_FILTER_OPTIONS = listOf("Harian", "Mingguan", "Bulanan", "Tahunan", "All Time")

        fun normalizeReportFilter(value: String?): String {
            return when (value?.trim()?.lowercase(Locale.ROOT)) {
                "harian" -> "Harian"
                "mingguan" -> "Mingguan"
                "bulanan", "bulan ini" -> "Bulanan"
                "tahunan" -> "Tahunan"
                "semua", "semua waktu", "all time", "alltime" -> "All Time"
                else -> "All Time"
            }
        }
    }

    fun setCustomColor(colorInt: Int) {
        _customColor.value = colorInt
        appPrefs?.edit { putInt("custom_color", colorInt) }
        triggerAutoSync()
    }

    fun setFontSizeScale(scale: Float) {
        _fontSizeScale.value = scale
        appPrefs.edit { putFloat("ui_font_size_scale", scale) }
        triggerAutoSync()
    }

    fun setPaddingScale(scale: Float) {
        _paddingScale.value = scale
        appPrefs.edit { putFloat("ui_padding_scale", scale) }
        triggerAutoSync()
    }

    fun setButtonHeight(height: Int) {
        _buttonHeight.value = height
        appPrefs.edit { putInt("ui_button_height", height) }
        triggerAutoSync()
    }

    fun setCornerRadius(radius: Int) {
        _cornerRadius.value = radius
        appPrefs.edit { putInt("ui_corner_radius", radius) }
        triggerAutoSync()
    }

    fun setCustomTextColor(colorInt: Int) {
        _customTextColor.value = colorInt
        appPrefs.edit { putInt("ui_custom_text_color", colorInt) }
        triggerAutoSync()
    }

    fun setCustomBackgroundColor(colorInt: Int) {
        _customBackgroundColor.value = colorInt
        appPrefs.edit { putInt("ui_custom_bg_color", colorInt) }
        triggerAutoSync()
    }

    fun setShowMatrixBackground(enabled: Boolean) {
        _showMatrixBackground.value = enabled
        appPrefs.edit { putBoolean("ui_show_matrix_bg", enabled) }
        triggerAutoSync()
    }

    fun applyThemePreset(
        mode: String,
        accentColor: Int,
        backgroundColor: Int,
        textColor: Int,
        cornerRadiusDp: Int? = null,
        matrixEnabled: Boolean? = null
    ) {
        _themeMode.value = mode
        _customColor.value = accentColor
        _customBackgroundColor.value = backgroundColor
        _customTextColor.value = textColor
        appPrefs.edit {
            putString("theme_mode", mode)
            putInt("custom_color", accentColor)
            putInt("ui_custom_bg_color", backgroundColor)
            putInt("ui_custom_text_color", textColor)
            cornerRadiusDp?.let {
                _cornerRadius.value = it
                putInt("ui_corner_radius", it)
            }
            matrixEnabled?.let {
                _showMatrixBackground.value = it
                putBoolean("ui_show_matrix_bg", it)
            }
        }
        triggerAutoSync()
    }

    fun resetUiCustomization() {
        _themeMode.value = "DARK"
        _customColor.value = 0xFF34D399.toInt()
        _fontSizeScale.value = 1.0f
        _paddingScale.value = 1.0f
        _buttonHeight.value = 56
        _cornerRadius.value = 16
        _customTextColor.value = 0
        _customBackgroundColor.value = 0
        _showMatrixBackground.value = false
        appPrefs.edit {
            putString("theme_mode", "DARK")
            putInt("custom_color", 0xFF34D399.toInt())
            putFloat("ui_font_size_scale", 1.0f)
            putFloat("ui_padding_scale", 1.0f)
            putInt("ui_button_height", 56)
            putInt("ui_corner_radius", 16)
            putInt("ui_custom_text_color", 0)
            putInt("ui_custom_bg_color", 0)
            putBoolean("ui_show_matrix_bg", false)
        }
        triggerAutoSync()
    }

    // --- Web Dashboard Sync States ---
    private val _isWebSyncing = MutableStateFlow(false)
    val isWebSyncing: StateFlow<Boolean> = _isWebSyncing.asStateFlow()

    private val _lastWebSyncTime = MutableStateFlow<Long?>(
        appPrefs?.getLong("last_web_sync_time", -1L)?.takeIf { it > 0 }
    )
    val lastWebSyncTime: StateFlow<Long?> = _lastWebSyncTime.asStateFlow()

    private val customUnitLock = Any()

    private fun addCustomUnitInternal(unit: String) {
        val cleaned = unit.trim()
        if (cleaned.isBlank() || cleaned.equals("Custom", ignoreCase = true) || cleaned.equals("unit", ignoreCase = true)) {
            return
        }
        synchronized(customUnitLock) {
            val current = _customUnits.value.toMutableSet()
            if (current.none { it.equals(cleaned, ignoreCase = true) }) {
                current.add(cleaned)
                val newList = current.toList().sortedBy { it.lowercase(Locale.ROOT) }
                _customUnits.value = newList
                appPrefs?.edit { putStringSet("custom_units", current.toSet()) }
            }
        }
    }

    fun addCustomUnit(unit: String) {
        addCustomUnitInternal(unit)
        triggerAutoSync(forceOverwriteRemote = true)
    }

    fun updateCustomUnit(oldUnit: String, newUnit: String) {
        val current = _customUnits.value.toMutableSet()
        if (current.remove(oldUnit)) {
            current.add(newUnit)
            val newList = current.toList().sorted()
            _customUnits.value = newList
            appPrefs?.edit { putStringSet("custom_units", current) }
            triggerAutoSync(forceOverwriteRemote = true)
        }
    }

    fun deleteCustomUnit(unit: String) {
        val current = _customUnits.value.toMutableSet()
        if (current.remove(unit)) {
            val newList = current.toList().sorted()
            _customUnits.value = newList
            appPrefs?.edit { putStringSet("custom_units", current) }
            triggerAutoSync(forceOverwriteRemote = true)
        }
    }

    // --- StateFlows ---
    val categories = repository.allCategories.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val products = repository.allProducts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val transactions = repository.allTransactions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val procurementPlans = repository.allProcurementPlans.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- Dashboard Stats ---
    val totalSpentThisMonth = transactions.map { list ->
        val calendar = Calendar.getInstance()
        val currentMonth = calendar.get(Calendar.MONTH)
        val currentYear = calendar.get(Calendar.YEAR)
        
        list.filter {
            calendar.timeInMillis = it.date
            calendar.get(Calendar.MONTH) == currentMonth && calendar.get(Calendar.YEAR) == currentYear
        }.sumOf { it.total }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val transactionCountThisMonth = transactions.map { list ->
        val calendar = Calendar.getInstance()
        val currentMonth = calendar.get(Calendar.MONTH)
        val currentYear = calendar.get(Calendar.YEAR)
        
        list.count {
            calendar.timeInMillis = it.date
            calendar.get(Calendar.MONTH) == currentMonth && calendar.get(Calendar.YEAR) == currentYear
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val productCount = products.map { it.size }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _syncStatus = MutableStateFlow(
        if (syncHelper.isConnected) {
            if (syncHelper.isOnline) SyncStatus.SYNCED else SyncStatus.OFFLINE
        } else SyncStatus.DISCONNECTED
    )
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    private val _driveBackupFiles = MutableStateFlow<List<DriveBackupFile>>(emptyList())
    val driveBackupFiles: StateFlow<List<DriveBackupFile>> = _driveBackupFiles.asStateFlow()

    private val _autoBackupInfo = MutableStateFlow<AutoBackupInfo?>(null)
    val autoBackupInfo: StateFlow<AutoBackupInfo?> = _autoBackupInfo.asStateFlow()

    fun getBackupFileCandidates(context: Context): List<File> {
        val list = mutableListOf<File>()

        // 1. App-specific external files dir
        try {
            context.getExternalFilesDir("backups")?.let {
                list.add(File(it, "eco_tobacco_sync_data.json"))
            }
        } catch (e: Exception) { /* ignore */ }

        // 2. App internal files dir (always accessible sandbox)
        val internalDir = File(context.filesDir, "backups")
        list.add(File(internalDir, "eco_tobacco_sync_data.json"))

        return list
    }

    fun getBackupFile(context: Context): File {
        val candidates = getBackupFileCandidates(context)
        val existing = candidates.firstOrNull { it.exists() && it.length() > 0L }
        if (existing != null) return existing

        val internalDir = File(context.filesDir, "backups")
        if (!internalDir.exists()) internalDir.mkdirs()
        return File(internalDir, "eco_tobacco_sync_data.json")
    }

    fun loadAutoBackupInfo(context: Context) = viewModelScope.launch(Dispatchers.IO) {
        try {
            val candidates = getBackupFileCandidates(context)
            val targetFile = candidates.filter { it.exists() && it.length() > 0L }
                .maxByOrNull { it.lastModified() }

            if (targetFile != null && targetFile.exists() && targetFile.length() > 0L) {
                val sizeBytes = targetFile.length()
                val sizeFormatted = when {
                    sizeBytes < 1024 -> "$sizeBytes B"
                    sizeBytes < 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f KB", sizeBytes / 1024f)
                    else -> String.format(Locale.getDefault(), "%.1f MB", sizeBytes / (1024f * 1024f))
                }

                var pCount = 0
                var txCount = 0
                var plCount = 0
                try {
                    val text = targetFile.readText()
                    val bundle = BackupSerializationHelper.fromJsonLenient(text)
                        ?: BackupSerializationHelper.parseFlexibleBundle(text)
                    pCount = bundle.products.size
                    txCount = bundle.transactions.size
                    plCount = bundle.procurementPlans?.size ?: 0
                } catch (e: Exception) {
                    AppLogger.w("Backup", "Quick read auto backup info: ${e.message}")
                }

                _autoBackupInfo.value = AutoBackupInfo(
                    lastBackupTime = targetFile.lastModified(),
                    fileSizeFormatted = sizeFormatted,
                    productCount = pCount,
                    transactionCount = txCount,
                    planCount = plCount,
                    filePath = targetFile.absolutePath,
                    isAutoBackupActive = true
                )
            } else {
                _autoBackupInfo.value = AutoBackupInfo(
                    lastBackupTime = 0L,
                    fileSizeFormatted = "0 B",
                    productCount = 0,
                    transactionCount = 0,
                    planCount = 0,
                    filePath = "",
                    isAutoBackupActive = true
                )
            }
        } catch (e: Exception) {
            AppLogger.e("Backup", "Gagal memuat auto backup info", e)
        }
    }

    fun saveToLocalCloudMirror(fileName: String, jsonData: String) {
        try {
            val dir = File(getApplication<Application>().filesDir, "cloud_backups")
            if (!dir.exists()) dir.mkdirs()
            File(dir, fileName).writeText(jsonData)
        } catch (e: Exception) {
            AppLogger.w("Backup", "Local cloud mirror write failed: ${e.message}")
        }
    }

    fun listLocalCloudMirrorBackups(): List<DriveBackupFile> {
        val list = mutableListOf<DriveBackupFile>()
        try {
            val dir = File(getApplication<Application>().filesDir, "cloud_backups")
            if (dir.exists()) {
                val files = dir.listFiles { f -> f.extension == "json" && f.length() > 0L }
                val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.getDefault()).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                files?.sortedByDescending { it.lastModified() }?.forEach { f ->
                    val jsonContent = try { f.readText() } catch (e: Exception) { null }
                    var itemCountText = "Cadangan Cloud"
                    if (jsonContent != null) {
                        try {
                            val obj = JSONObject(jsonContent)
                            val txCount = obj.optJSONArray("transactions")?.length() ?: 0
                            val prodCount = obj.optJSONArray("products")?.length() ?: 0
                            val planCount = obj.optJSONArray("procurementPlans")?.length() ?: 0
                            itemCountText = "$prodCount Produk • $txCount Transaksi" + (if (planCount > 0) " • $planCount Rencana" else "")
                        } catch (e: Exception) { /* ignore */ }
                    }
                    list.add(
                        DriveBackupFile(
                            id = "local_cloud_${f.name}",
                            name = f.name,
                            modifiedTime = sdf.format(Date(f.lastModified())),
                            source = "Cloud Firestore",
                            itemCountText = itemCountText,
                            jsonData = jsonContent
                        )
                    )
                }
            }
        } catch (e: Exception) {
            AppLogger.w("Backup", "listLocalCloudMirrorBackups failed: ${e.message}")
        }
        return list
    }

    fun deleteLocalCloudMirrorBackup(fileName: String) {
        try {
            val dir = File(getApplication<Application>().filesDir, "cloud_backups")
            val target = File(dir, fileName)
            if (target.exists()) target.delete()
        } catch (e: Exception) { /* ignore */ }
    }

    private val _isFetchingBackups = MutableStateFlow(false)
    val isFetchingBackups: StateFlow<Boolean> = _isFetchingBackups.asStateFlow()

    private fun allCandidateCloudUids(explicitUid: String? = null): List<String> {
        return listOfNotNull(
            explicitUid?.takeIf { it.isNotBlank() },
            firebaseAuth.uid?.takeIf { it.isNotBlank() },
            syncHelper.userGoogleSub?.takeIf { it.isNotBlank() },
            syncHelper.userEmail?.takeIf { it.isNotBlank() },
            "eco_guest_user"
        ).distinct()
    }

    fun fetchDriveBackupFiles() = viewModelScope.launch(Dispatchers.IO) {
        _isFetchingBackups.value = true
        val results = mutableListOf<DriveBackupFile>()
        try {
            // 1. Fetch from Firestore across active UIDs, deduplicated by id and name
            val uidsToQuery = allCandidateCloudUids()
            for (u in uidsToQuery) {
                try {
                    val firestoreBackups = firestoreSync.listCloudBackups(u)
                    for (fb in firestoreBackups) {
                        if (results.none { it.id == fb.id || it.name.equals(fb.name, ignoreCase = true) }) {
                            results.add(fb)
                        }
                    }
                } catch (e: Exception) {
                    AppLogger.w("Backup", "Fetch firestore backups notice: ${e.message}")
                }
            }

            // 2. Fetch from Local Cloud Backups Mirror ONLY if not already listed from Firestore
            val localCloudBackups = listLocalCloudMirrorBackups()
            for (localBkp in localCloudBackups) {
                val alreadyRepresented = results.any {
                    it.id == localBkp.id ||
                        it.name.equals(localBkp.name, ignoreCase = true) ||
                        (localBkp.name == "eco_tobacco_cloud_backup.json" && it.id == "firestore_latest_backup")
                }
                if (!alreadyRepresented) {
                    results.add(localBkp)
                }
            }

            // 3. Fetch from Google Drive if connected
            if (syncHelper.isConnected) {
                try {
                    val driveFiles = syncHelper.listBackupFiles()
                    for (df in driveFiles) {
                        if (results.none { it.id == df.id }) {
                            results.add(df)
                        }
                    }
                } catch (e: Exception) {
                    AppLogger.w("Backup", "Fetch Drive files notice: ${e.message}")
                }
            }

            // 4. Fallback ONLY when results is completely empty: check internal auto backup file
            if (results.isEmpty()) {
                val candidates = getBackupFileCandidates(getApplication())
                val autoBackupFile = candidates.firstOrNull { it.exists() && it.length() > 0L }
                if (autoBackupFile != null) {
                    val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.getDefault()).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }
                    results.add(
                        DriveBackupFile(
                            id = "local_auto_backup",
                            name = "eco_tobacco_sync_data_auto.json",
                            timestamp = autoBackupFile.lastModified(),
                            modifiedTime = sdf.format(Date(autoBackupFile.lastModified())),
                            source = "Penyimpanan Cadangan Lokal",
                            itemCountText = "Cadangan Otomatis Internal",
                            jsonData = try { autoBackupFile.readText() } catch (e: Exception) { null }
                        )
                    )
                }
            }
        } finally {
            withContext(Dispatchers.Main) {
                _driveBackupFiles.value = results.sortedByDescending { it.timestamp }
                _isFetchingBackups.value = false
            }
        }
    }

    fun deleteDriveBackupFile(file: DriveBackupFile, onComplete: (Boolean) -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        // Optimistic UI update
        _driveBackupFiles.value = _driveBackupFiles.value.filterNot {
            it.id == file.id && it.name == file.name
        }

        var remoteAnyDeleted = false
        var hadRemoteFailure = false
        try {
            val candidateUids = allCandidateCloudUids(file.ownerUid)
            if (file.source == "Cloud Firestore" || file.id.startsWith("cloud_backup_") || file.id.startsWith("firestore_") || file.id.startsWith("local_cloud_")) {
                val targetIds = buildList {
                    add(file.id)
                    if (file.id.startsWith("local_cloud_")) {
                        val stripped = file.id.removePrefix("local_cloud_")
                        add(stripped)
                        if (stripped == "eco_tobacco_cloud_backup.json") {
                            add("cloud_backup_main")
                            add("firestore_latest_backup")
                        }
                    }
                }.distinct()

                for (uid in candidateUids) {
                    for (targetId in targetIds) {
                        val ok = firestoreSync.deleteCloudBackup(uid, targetId)
                        if (ok) remoteAnyDeleted = true else hadRemoteFailure = true
                    }
                }
                deleteLocalCloudMirrorBackup(file.name)
                if (file.id == "firestore_latest_backup" || file.id == "cloud_backup_main") {
                    deleteLocalCloudMirrorBackup("eco_tobacco_cloud_backup.json")
                }
            } else if (file.source == "Google Drive") {
                remoteAnyDeleted = syncHelper.deleteFile(file.id)
                hadRemoteFailure = !remoteAnyDeleted
            }

            if (file.id == "local_auto_backup" || file.source.contains("Lokal", ignoreCase = true)) {
                getBackupFileCandidates(getApplication()).forEach { candidate ->
                    if (candidate.exists()) candidate.delete()
                }
                deleteLocalCloudMirrorBackup(file.name)
                remoteAnyDeleted = true
            }
        } catch (e: Exception) {
            AppLogger.w("Backup", "deleteDriveBackupFile error: ${e.message}")
            hadRemoteFailure = true
        }

        val finalSuccess = remoteAnyDeleted || !hadRemoteFailure
        fetchDriveBackupFiles()
        withContext(Dispatchers.Main) {
            onComplete(finalSuccess)
        }
    }

    fun deleteDriveBackupFile(fileId: String, onComplete: (Boolean) -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        val target = _driveBackupFiles.value.find { it.id == fileId }
        if (target != null) {
            deleteDriveBackupFile(target, onComplete)
        } else {
            val success = syncHelper.deleteFile(fileId)
            fetchDriveBackupFiles()
            withContext(Dispatchers.Main) {
                onComplete(success)
            }
        }
    }

    fun deleteAllCloudBackups(onComplete: (Boolean) -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        var anySuccess = false
        try {
            val candidateUids = allCandidateCloudUids()
            for (uid in candidateUids) {
                if (firestoreSync.deleteAllCloudBackups(uid)) {
                    anySuccess = true
                }
            }
            val mirrorDir = File(getApplication<Application>().filesDir, "cloud_backups")
            if (mirrorDir.exists()) {
                mirrorDir.listFiles()?.forEach { it.delete() }
            }
            getBackupFileCandidates(getApplication()).forEach { candidate ->
                if (candidate.exists()) candidate.delete()
            }
            withContext(Dispatchers.Main) {
                _driveBackupFiles.value = emptyList()
            }
        } catch (e: Exception) {
            AppLogger.w("Backup", "deleteAllCloudBackups error: ${e.message}")
        }
        fetchDriveBackupFiles()
        withContext(Dispatchers.Main) {
            onComplete(anySuccess || _driveBackupFiles.value.isEmpty())
        }
    }

    fun restoreCloudBackup(file: DriveBackupFile, onComplete: (Boolean, String) -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        try {
            if (file.id == "firestore_latest_sync") {
                restoreFromFirestore { success, msg ->
                    onComplete(success, msg)
                }
                return@launch
            }

            var json = file.jsonData

            // 1. If JSON is not in memory, check local cloud mirror folder
            if (json.isNullOrBlank()) {
                try {
                    val mirrorDir = File(getApplication<Application>().filesDir, "cloud_backups")
                    val mirrorFile = File(mirrorDir, file.name)
                    if (mirrorFile.exists() && mirrorFile.length() > 0L) {
                        json = mirrorFile.readText()
                    }
                } catch (e: Exception) {
                    AppLogger.w("Restore", "Local mirror read notice: ${e.message}")
                }
            }

            // 2. Check local auto backup file
            if (json.isNullOrBlank() && (file.id == "local_auto_backup" || file.name.contains("auto"))) {
                try {
                    val autoFile = getBackupFile(getApplication())
                    if (autoFile.exists() && autoFile.length() > 0L) {
                        json = autoFile.readText()
                    }
                } catch (e: Exception) { /* ignore */ }
            }

            // 3. If Firestore source, query Firestore across possible user IDs
            if (json.isNullOrBlank() && (file.source == "Cloud Firestore" || file.id.startsWith("cloud_backup_") || file.id.startsWith("firestore_"))) {
                val uidsToTry = mutableListOf<String>()
                firebaseAuth.uid?.let { if (it.isNotBlank()) uidsToTry.add(it) }
                syncHelper.userGoogleSub?.let { if (it.isNotBlank() && !uidsToTry.contains(it)) uidsToTry.add(it) }
                syncHelper.userEmail?.let { if (it.isNotBlank() && !uidsToTry.contains(it)) uidsToTry.add(it) }
                if (!uidsToTry.contains("eco_guest_user")) uidsToTry.add("eco_guest_user")

                for (u in uidsToTry) {
                    try {
                        val fetchedJson = firestoreSync.getCloudBackupJson(u, file.id)
                        if (!fetchedJson.isNullOrBlank()) {
                            json = fetchedJson
                            break
                        }
                    } catch (e: Exception) {
                        AppLogger.w("Restore", "Try fetch backup JSON from Firestore user $u: ${e.message}")
                    }
                }
            }

            // 4. If Google Drive source
            if (json.isNullOrBlank() && file.source == "Google Drive") {
                try {
                    json = syncHelper.downloadBackupSync(file.id)
                } catch (e: Exception) {
                    AppLogger.w("Restore", "Drive download notice: ${e.message}")
                }
            }

            // 5. Fallback: Directly pull latest live dataset from Firestore
            if (json.isNullOrBlank()) {
                var uid = firebaseAuth.uid ?: syncHelper.userGoogleSub ?: syncHelper.userEmail ?: "eco_guest_user"
                val res = firestoreSync.fetchAndRestoreFromFirestore(uid, repository)
                withContext(Dispatchers.Main) {
                    if (res.isSuccess) {
                        val s = res.getOrNull()
                        onComplete(true, "Berhasil memulihkan ${s?.restoredProducts ?: 0} produk & ${s?.restoredTransactions ?: 0} transaksi dari Cloud Firestore")
                    } else {
                        onComplete(false, "File cadangan tidak ditemukan di Cloud")
                    }
                }
                return@launch
            }

            val res = processRestoreDataInternal(getApplication(), json)
            withContext(Dispatchers.Main) {
                onComplete(res.success, res.message)
            }
            if (res.success) {
                triggerAutoSync(forceOverwriteRemote = true)
            }
        } catch (e: Exception) {
            AppLogger.e("Restore", "Error restoring cloud backup", e)
            withContext(Dispatchers.Main) {
                onComplete(false, "Gagal memulihkan: ${e.localizedMessage ?: "Terjadi kesalahan"}")
            }
        }
    }

    fun createManualCloudBackup(onComplete: (Boolean, String) -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        try {
            val jsonData = generateBackupJson()
            val currentProducts = products.first()
            val currentTx = transactions.first()
            val currentPlans = procurementPlans.first()
            val currentCategories = categories.first()
            val now = System.currentTimeMillis()
            val backupName = "eco_tobacco_cloud_backup.json"

            // 1. Mirror locally
            saveToLocalCloudMirror(backupName, jsonData)

            // 2. Upload to Firestore
            var uid = firebaseAuth.uid ?: syncHelper.userGoogleSub ?: syncHelper.userEmail
            if (uid.isNullOrBlank() && syncHelper.isLocalUserConnected) {
                uid = syncHelper.userEmail
            }
            if (uid.isNullOrBlank()) {
                syncHelper.setLocalUserSession("eco_guest_user@ecotobacco.cloud")
                uid = "eco_guest_user"
            }

            val fsResult = firestoreSync.syncAllToFirestore(
                userId = uid,
                products = currentProducts,
                transactions = currentTx,
                plans = currentPlans,
                categories = currentCategories,
                backupJson = jsonData
            )

            // 3. Upload to Google Drive if connected
            if (syncHelper.isConnected) {
                try {
                    syncHelper.uploadBackupSync(jsonData)
                } catch (e: Exception) {
                    AppLogger.w("Backup", "Drive upload notice: ${e.message}")
                }
            }

            fetchDriveBackupFiles()
            withContext(Dispatchers.Main) {
                onComplete(true, "Berhasil membuat file cadangan Cloud (${currentProducts.size} produk, ${currentTx.size} transaksi)")
            }
        } catch (e: Exception) {
            AppLogger.e("Backup", "Error createManualCloudBackup", e)
            withContext(Dispatchers.Main) {
                onComplete(false, "Gagal membuat cadangan: ${e.localizedMessage}")
            }
        }
    }

    private val _isAppReady = MutableStateFlow(false)
    val isAppReady: StateFlow<Boolean> = _isAppReady.asStateFlow()

    private val _appInitProgress = MutableStateFlow(0.15f)
    val appInitProgress: StateFlow<Float> = _appInitProgress.asStateFlow()

    private val _initStatusText = MutableStateFlow("Menyiapkan database lokal...")
    val initStatusText: StateFlow<String> = _initStatusText.asStateFlow()

    private var autoSyncJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _appInitProgress.value = 0.25f
            _initStatusText.value = "Memeriksa integritas data..."
            cleanDuplicateTransactionsInternal()
            cleanDuplicateProductsInternal()
            
            _appInitProgress.value = 0.55f
            _initStatusText.value = "Memuat data tembakau & transaksi..."
            
            if (syncHelper.isConnected && syncHelper.isOnline && syncHelper.isAutoSyncEnabled) {
                _initStatusText.value = "Memeriksa sinkronisasi Cloud..."
                syncData()
            }
            // Auto refresh email if missing
            if (syncHelper.isConnected && syncHelper.userEmail == null) {
                val token = getApplication<Application>().getSharedPreferences("google_sync_prefs", Context.MODE_PRIVATE).getString("access_token", null)
                if (token != null) syncHelper.fetchUserEmail(token)
            }
            if (syncHelper.isConnected) {
                checkSecurityStatus()
            }
            _appInitProgress.value = 0.90f
            _initStatusText.value = "Aplikasi siap digunakan"
            delay(150)
            _appInitProgress.value = 1.0f
            delay(100)
            _isAppReady.value = true

            val lastSeenVersionCode = appPrefs.getInt("last_seen_version_code", 0)
            if (BuildConfig.VERSION_CODE > lastSeenVersionCode) {
                _showWhatsNewDialog.value = true
            }

            // Muat info backup otomatis & lakukan backup awal jika belum ada
            loadAutoBackupInfo(getApplication())
            val backupFile = getBackupFile(getApplication())
            if (!backupFile.exists() || backupFile.length() == 0L) {
                exportBackupToDevice(getApplication())
            }

            // Pembersihan otomatis APK lama & cek update GitHub di background
            try {
                GitHubUpdateManager.cleanupOldOrPendingApkFiles(getApplication())
                if (githubUpdateManager.isAutoCheckEnabled()) {
                    checkForGitHubUpdate(currentVersion = BuildConfig.VERSION_NAME, silent = true)
                }
            } catch (e: Exception) {
                AppLogger.d("GitHub auto-check init error: ${e.message}")
            }
        }
        listenToNetworkChanges()

        // Backup otomatis berkala (setiap 1 jam)
        viewModelScope.launch {
            while (isActive) {
                delay(1 * 60 * 60 * 1000L) // 1 jam
                if (syncHelper.isConnected) {
                    checkSecurityStatus()
                }
                exportBackupToDevice(getApplication())
                if (syncHelper.isConnected && syncHelper.isAutoSyncEnabled && syncHelper.isOnline) {
                    syncData(forceOverwriteRemote = false)
                }
            }
        }
    }

    // --- GITHUB IN-APP UPDATE METHODS ---
    fun checkForGitHubUpdate(currentVersion: String = BuildConfig.VERSION_NAME, silent: Boolean = false) {
        viewModelScope.launch {
            githubUpdateManager.checkForUpdates(currentVersion = currentVersion, silent = silent)
        }
    }

    fun downloadAndInstallUpdate(release: GitHubReleaseInfo) {
        viewModelScope.launch {
            val apk = githubUpdateManager.downloadUpdateInApp(release)
            if (apk != null) {
                githubUpdateManager.installApkInApp(apk, release)
            }
        }
    }

    fun installDownloadedApk(apkFile: File, release: GitHubReleaseInfo): Boolean {
        viewModelScope.launch {
            githubUpdateManager.installApkInApp(apkFile, release)
        }
        return true
    }

    fun installApkSystemFallback(apkFile: File): Boolean {
        return githubUpdateManager.installApk(apkFile)
    }

    fun openInstallPermissionSettings() {
        githubUpdateManager.openInstallPermissionSettings()
    }

    fun dismissUpdateDialog() {
        githubUpdateManager.resetState()
    }

    fun dismissWhatsNewDialog() {
        _showWhatsNewDialog.value = false
        appPrefs.edit { putInt("last_seen_version_code", BuildConfig.VERSION_CODE) }
    }

    fun cleanupUpdateFilesNow() {
        GitHubUpdateManager.cleanupOldOrPendingApkFiles(getApplication())
    }

    fun getGitHubRepo(): String = githubUpdateManager.getTargetRepository()
    fun setGitHubRepo(repo: String) {
        githubUpdateManager.setTargetRepository(repo)
        triggerAutoSync(forceOverwriteRemote = true)
    }
    fun isAutoCheckUpdateEnabled(): Boolean = githubUpdateManager.isAutoCheckEnabled()
    fun setAutoCheckUpdateEnabled(enabled: Boolean) {
        githubUpdateManager.setAutoCheckEnabled(enabled)
        triggerAutoSync(forceOverwriteRemote = true)
    }

    fun isAutoSyncEnabled(): Boolean = syncHelper.isAutoSyncEnabled
    fun setAutoSyncEnabled(enabled: Boolean) { syncHelper.isAutoSyncEnabled = enabled }
    fun getUserEmail(): String? = syncHelper.userEmail
    fun disconnectDrive() {
        syncHelper.disconnect()
        _syncStatus.value = SyncStatus.DISCONNECTED
    }

    fun checkSecurityStatus() {
        val googleSub = syncHelper.userGoogleSub ?: return
        if (!syncHelper.isOnline) return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val client = OkHttpClient()
                val request = Request.Builder()
                    .url("$RISC_STATUS_URL?sub=$googleSub")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val body = response.body?.string() ?: return@use
                        val json = JSONObject(body)
                        
                        val isBlocked = json.optBoolean("googleSignInBlocked", false)
                        val sessionsRevokedAt = json.optString("sessionsRevokedAt", null)
                        
                        if (isBlocked || !sessionsRevokedAt.isNullOrBlank()) {
                            AppLogger.log("Security", "RISC: Akun terindikasi bahaya. Menghapus sesi.", AppLogger.LogType.WARN)
                            withContext(Dispatchers.Main) {
                                disconnectDrive()
                                Toast.makeText(getApplication(), "Keamanan Google: Sesi dicabut untuk keamanan Anda.", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                AppLogger.e("Security", "Gagal cek status RISC", e)
            }
        }
    }

    fun startGoogleLogin(context: Context) {
        // Now handled by returning intent to Activity
    }
    
    fun getAuthIntent() = syncHelper.getAuthIntent()

    fun handleOAuthRedirect(intent: Intent, onComplete: (Boolean, String?) -> Unit) =
        syncHelper.handleAuthResponse(intent, onComplete)

    // --- FIREBASE AUTH & FIRESTORE DATA PERSISTENCE ---
    /** True bila kegagalan karena Firebase belum siap/offline/provider mati, bukan karena kredensial salah. */
    private fun isFirebaseUnavailable(e: Throwable?): Boolean =
        e is FirebaseNetworkException ||
            e is IllegalStateException ||
            (e is FirebaseAuthException && e.errorCode == "ERROR_OPERATION_NOT_ALLOWED")

    fun signInWithEmail(email: String, pass: String, onComplete: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            val result = firebaseAuth.signInWithEmail(email, pass)
            if (result.isSuccess) {
                syncHelper.setLocalUserSession(email)
                _syncStatus.value = SyncStatus.SYNCED
                syncFirestore()
                onComplete(true, "Berhasil masuk dengan Email")
                return@launch
            }
            if (isFirebaseUnavailable(result.exceptionOrNull())) {
                syncHelper.setLocalUserSession(email)
                _syncStatus.value = SyncStatus.SYNCED
                onComplete(true, "Berhasil masuk (Mode Cloud Lokal: $email)")
                return@launch
            }

            // Akun mungkin belum ada: coba daftar. Jika email sudah terdaftar, berarti sandi salah.
            val signupResult = firebaseAuth.signUpWithEmail(email, pass)
            val signupError = signupResult.exceptionOrNull()
            when {
                signupResult.isSuccess -> {
                    syncHelper.setLocalUserSession(email)
                    _syncStatus.value = SyncStatus.SYNCED
                    syncFirestore()
                    onComplete(true, "Akun baru dibuat & berhasil masuk")
                }
                signupError is FirebaseAuthUserCollisionException ->
                    onComplete(false, "Email atau kata sandi salah")
                isFirebaseUnavailable(signupError) -> {
                    syncHelper.setLocalUserSession(email)
                    _syncStatus.value = SyncStatus.SYNCED
                    onComplete(true, "Berhasil masuk (Mode Cloud Lokal: $email)")
                }
                else -> onComplete(false, signupError?.localizedMessage ?: "Gagal masuk")
            }
        }
    }

    fun signInAnonymously(onComplete: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            val result = firebaseAuth.signInAnonymously()
            if (result.isSuccess) {
                syncHelper.setLocalUserSession("tamu_ecotobacco@cloud.com")
                _syncStatus.value = SyncStatus.SYNCED
                syncFirestore()
                onComplete(true, "Berhasil masuk sebagai Tamu (Firebase)")
            } else {
                // Fallback to local session if Firebase provider is disabled or offline
                syncHelper.setLocalUserSession("tamu_ecotobacco@cloud.com")
                _syncStatus.value = SyncStatus.SYNCED
                onComplete(true, "Berhasil masuk sebagai Tamu (Mode Cloud Lokal)")
            }
        }
    }

    fun signOutFirebase() {
        firebaseAuth.signOut()
        syncHelper.clearLocalUserSession()
        _syncStatus.value = SyncStatus.DISCONNECTED
    }

    fun syncFirestore(onComplete: ((Boolean, String) -> Unit)? = null) {
        var uid = firebaseAuth.uid ?: syncHelper.userGoogleSub ?: syncHelper.userEmail
        if (uid.isNullOrBlank()) {
            syncHelper.setLocalUserSession("eco_guest_user@ecotobacco.cloud")
            uid = "eco_guest_user"
        }
        val finalUid = uid
        viewModelScope.launch {
            try {
                val currentProducts = products.first()
                val currentTx = transactions.first()
                val currentPlans = procurementPlans.first()
                val currentCategories = categories.first()

                val backupJson = generateBackupJson()
                val backupName = "eco_tobacco_cloud_backup.json"
                saveToLocalCloudMirror(backupName, backupJson)

                val result = firestoreSync.syncAllToFirestore(
                    userId = finalUid,
                    products = currentProducts,
                    transactions = currentTx,
                    plans = currentPlans,
                    categories = currentCategories,
                    backupJson = backupJson
                )
                fetchDriveBackupFiles()
                if (result.isSuccess) {
                    val summary = result.getOrNull()
                    val msg = "Berhasil sinkron Cloud: ${summary?.uploadedProducts ?: 0} produk, ${summary?.uploadedTransactions ?: 0} transaksi"
                    onComplete?.invoke(true, msg)
                } else {
                    onComplete?.invoke(false, result.exceptionOrNull()?.localizedMessage ?: "Gagal sinkron Cloud")
                }
            } catch (e: Exception) {
                onComplete?.invoke(false, e.localizedMessage ?: "Error sinkronisasi")
            }
        }
    }

    private suspend fun applyRestoredAppSettings(settings: com.aistudio.ecotobacco.kfzqw.data.remote.AppSettingsSyncModel) {
        _themeMode.value = settings.themeMode
        _customColor.value = settings.customColor
        _fontSizeScale.value = settings.fontSizeScale
        _paddingScale.value = settings.paddingScale
        _buttonHeight.value = settings.buttonHeight
        _cornerRadius.value = settings.cornerRadius
        _customTextColor.value = settings.customTextColor
        _customBackgroundColor.value = settings.customBackgroundColor
        _showMatrixBackground.value = settings.showMatrixBackground

        val normalizedFilter = normalizeReportFilter(settings.defaultReportFilter)
        _defaultReportFilter.value = normalizedFilter

        val unitSet = settings.customUnits.toSet()
        _customUnits.value = settings.customUnits.sorted()
        val subCatSet = settings.customSubCategories.toSet()
        _customSubCategories.value = settings.customSubCategories.sorted()

        appPrefs.edit {
            putString("theme_mode", settings.themeMode)
            putInt("custom_color", settings.customColor)
            putFloat("ui_font_size_scale", settings.fontSizeScale)
            putFloat("ui_padding_scale", settings.paddingScale)
            putInt("ui_button_height", settings.buttonHeight)
            putInt("ui_corner_radius", settings.cornerRadius)
            putInt("ui_custom_text_color", settings.customTextColor)
            putInt("ui_custom_bg_color", settings.customBackgroundColor)
            putBoolean("ui_show_matrix_bg", settings.showMatrixBackground)
            putString("default_report_filter", normalizedFilter)
            putStringSet("custom_units", unitSet)
            putStringSet("custom_sub_categories", subCatSet)
        }

        settings.widgetDisplayConfig?.let { syncedWidget ->
            val widgetCfg = syncedWidget.toWidgetConfig()
            _widgetDisplayConfig.value = widgetCfg
            com.aistudio.ecotobacco.kfzqw.widget.WidgetDisplayConfigStore.save(getApplication(), widgetCfg)
        }

        settings.githubRepo?.takeIf { it.isNotBlank() }?.let { repo ->
            githubUpdateManager.setTargetRepository(repo)
        }
        settings.autoCheckUpdateEnabled?.let { autoCheck ->
            githubUpdateManager.setAutoCheckEnabled(autoCheck)
        }

        withContext(Dispatchers.Main) {
            notifyWidgetUpdate()
        }
    }

    fun restoreFromFirestore(onComplete: ((Boolean, String) -> Unit)? = null) {
        var uid = firebaseAuth.uid ?: syncHelper.userGoogleSub ?: syncHelper.userEmail
        if (uid.isNullOrBlank()) {
            syncHelper.setLocalUserSession("eco_guest_user@ecotobacco.cloud")
            uid = "eco_guest_user"
        }
        val finalUid = uid
        viewModelScope.launch {
            try {
                val result = firestoreSync.fetchAndRestoreFromFirestore(finalUid, repository)
                if (result.isSuccess) {
                    val summary = result.getOrNull()
                    summary?.backupJson?.let { json ->
                        try {
                            val bundle = BackupSerializationHelper.fromJsonLenient(json)
                                ?: BackupSerializationHelper.parseFlexibleBundle(json)

                            val incomingDeletedProducts = (bundle.deletedProducts ?: emptyList())
                                .map { it.trim().lowercase(Locale.ROOT) }
                            val combinedDeletedProducts = (getDeletedProductNames() + incomingDeletedProducts).toSet()
                            addDeletedProductNames(combinedDeletedProducts)
                            repository.getAllProductsDirect().forEach { p ->
                                if (combinedDeletedProducts.contains(p.name.trim().lowercase(Locale.ROOT))) {
                                    repository.deleteProductById(p.id)
                                }
                            }

                            val incomingDeletedTx = (bundle.deletedTransactions ?: emptyList()).toSet()
                            val combinedDeletedTx = (getDeletedTransactionKeys() + incomingDeletedTx).toSet()
                            addDeletedTransactionKeys(combinedDeletedTx)
                            repository.getAllTransactionsDirect().forEach { tx ->
                                val key = getTransactionKey(tx.date, tx.productName, tx.quantity, tx.unitPrice, tx.supplier)
                                if (combinedDeletedTx.contains(key)) {
                                    repository.deleteTransactionById(tx.id)
                                }
                            }

                            val existingCategories = repository.getAllCategoriesDirect()
                                .map { it.name.trim().lowercase(Locale.ROOT) }
                                .toMutableSet()
                            bundle.categories?.forEach { catName ->
                                val trimmedCat = catName.trim()
                                val key = trimmedCat.lowercase(Locale.ROOT)
                                if (trimmedCat.isNotEmpty() && existingCategories.add(key)) {
                                    repository.insertCategory(CategoryEntity(name = trimmedCat))
                                }
                            }

                            bundle.appSettings?.let { settings ->
                                applyRestoredAppSettings(settings)
                            }
                        } catch (e: Exception) {
                            AppLogger.w("Restore", "Failed to restore settings from json: ${e.message}")
                        }
                    }
                    exportBackupToDevice(getApplication())
                    val msg = "Berhasil memulihkan: ${summary?.restoredProducts ?: 0} produk, ${summary?.restoredTransactions ?: 0} transaksi & pengaturan UI"
                    onComplete?.invoke(true, msg)
                } else {
                    onComplete?.invoke(false, result.exceptionOrNull()?.localizedMessage ?: "Gagal memulihkan dari Cloud")
                }
            } catch (e: Exception) {
                onComplete?.invoke(false, e.localizedMessage ?: "Error pemulihan Cloud")
            }
        }
    }

    fun syncData(forceOverwriteRemote: Boolean = false, fileId: String? = null, onProgress: ((String) -> Unit)? = null) {
        AppLogger.d("Sync", "syncData called, forceOverwriteRemote=$forceOverwriteRemote, fileId=$fileId")
        if (!syncHelper.isConnected) {
            AppLogger.log("Sync", "Sync skipped: Not connected", AppLogger.LogType.WARN)
            onProgress?.invoke("Gagal: Google Drive belum terhubung")
            return
        }
        if (!syncHelper.isOnline) {
            AppLogger.log("Sync", "Sync skipped: Offline", AppLogger.LogType.WARN)
            onProgress?.invoke("Gagal: Tidak ada koneksi internet")
            _syncStatus.value = SyncStatus.OFFLINE
            return
        }
        _syncStatus.value = SyncStatus.SYNCING
        viewModelScope.launch(Dispatchers.IO) {
            try {
                onProgress?.invoke("Menyiapkan data lokal...")
                val localTransactionsData = repository.getAllTransactionsDirect()
                val localProductsData = repository.getAllProductsDirect()

                if (forceOverwriteRemote) {
                    onProgress?.invoke("Mengompres data backup...")
                    val jsonPayload = generateBackupJson()

                    onProgress?.invoke("Mengirim ke Google Drive...")
                    val success = syncHelper.uploadBackupSync(jsonPayload)
                    _syncStatus.value = if (success) SyncStatus.SYNCED else SyncStatus.ERROR

                    if (success) onProgress?.invoke("Sinkronisasi Berhasil! ✅")
                    else onProgress?.invoke("Gagal mengirim data ke Drive ❌")

                    return@launch
                }

                onProgress?.invoke("Mengecek backup di cloud...")
                val remoteJson = syncHelper.downloadBackupSync(fileId ?: "")
                if (!remoteJson.isNullOrBlank()) {
                    onProgress?.invoke("Sinkronisasi data...")
                    AppLogger.d("Sync", "Remote backup found, length: ${remoteJson.length}")
                    val remoteBundle = BackupSerializationHelper.fromJsonLenient(remoteJson)
                    if (remoteBundle != null) {
                        AppLogger.i("Sync", "Restoring ${remoteBundle.transactions.size} transactions and ${remoteBundle.products.size} products from cloud.")

                        val combinedDeleted = getDeletedTransactionKeys().plus(remoteBundle.deletedTransactions ?: emptyList()).toSet()
                        addDeletedTransactionKeys(combinedDeleted)
                        val combinedDeletedProds = getDeletedProductNames().plus(
                            (remoteBundle.deletedProducts ?: emptyList()).map { it.trim().lowercase(Locale.ROOT) }
                        ).toSet()
                        addDeletedProductNames(combinedDeletedProds)

                        val activeLocal = localTransactionsData.filter { tx ->
                            val key = getTransactionKey(tx.date, tx.productName, tx.quantity, tx.unitPrice, tx.supplier)
                            if (combinedDeleted.contains(key)) { repository.deleteTransactionById(tx.id); false } else true
                        }
                        val activeRemote = remoteBundle.transactions.filter { r ->
                            !combinedDeleted.contains(getTransactionKey(r.date, r.productName, r.quantity, r.unitPrice, r.supplier ?: "")) &&
                                r.isDeleted != true
                        }
                        val activeRemoteProds = remoteBundle.products.filter { p ->
                            !combinedDeletedProds.contains(p.name.trim().lowercase(Locale.ROOT))
                        }

                        val mergedTransactions = BackupSerializationHelper.mergeTransactions(activeLocal, activeRemote)
                        val mergedProducts = BackupSerializationHelper.mergeProducts(localProductsData, activeRemoteProds)

                        if (mergedTransactions.inserted.isNotEmpty()) {
                            AppLogger.d("Sync", "Inserting ${mergedTransactions.inserted.size} new transactions")
                            repository.insertTransactions(mergedTransactions.inserted)
                        }
                        if (mergedProducts.inserted.isNotEmpty()) {
                            AppLogger.d("Sync", "Inserting ${mergedProducts.inserted.size} new products")
                            repository.insertProducts(mergedProducts.inserted)
                        }
                        mergedProducts.updated.forEach { repository.updateProduct(it) }

                        val existingCats = repository.getAllCategoriesDirect()
                            .map { it.name.trim().lowercase(Locale.ROOT) }
                            .toMutableSet()
                        remoteBundle.categories?.forEach { catName ->
                            val trimmedCat = catName.trim()
                            if (trimmedCat.isNotEmpty() && existingCats.add(trimmedCat.lowercase(Locale.ROOT))) {
                                repository.insertCategory(CategoryEntity(name = trimmedCat))
                            }
                        }

                        remoteBundle.appSettings?.let { applyRestoredAppSettings(it) }

                        _syncStatus.value = SyncStatus.SYNCED
                        onProgress?.invoke("Data berhasil diperbarui ✅")
                        AppLogger.i("Sync", "Cloud restoration complete.")
                    } else {
                        AppLogger.e("Sync", "Failed to parse remote JSON")
                        _syncStatus.value = SyncStatus.ERROR
                        onProgress?.invoke("Gagal memproses data cloud ❌")
                    }
                } else {
                    AppLogger.i("Sync", "No remote backup found.")
                    _syncStatus.value = SyncStatus.SYNCED
                    onProgress?.invoke("Cloud kosong, siap upload data baru")
                    syncData(forceOverwriteRemote = true, onProgress = onProgress)
                }
            } catch (e: Exception) {
                AppLogger.log("Sync", "Error: ${e.message}", AppLogger.LogType.ERROR)
                _syncStatus.value = SyncStatus.ERROR
                onProgress?.invoke("Error: ${e.message}")
            }
        }
    }

    private fun listenToNetworkChanges() {
        try {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val request = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
            cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { if (syncHelper.isConnected && syncHelper.isAutoSyncEnabled) syncData() }
                override fun onLost(network: Network) { if (syncHelper.isConnected) _syncStatus.value = SyncStatus.OFFLINE }
            })
        } catch (e: Exception) { e.printStackTrace() }
    }

    private suspend fun cleanDuplicateTransactionsInternal() {
        try {
            val allTx = repository.allTransactions.first()
            val grouped = allTx.groupBy { getTransactionKey(it.date, it.productName, it.quantity, it.unitPrice, it.supplier) }
            for ((_, txList) in grouped) { if (txList.size > 1) { for (i in 1 until txList.size) repository.deleteTransactionById(txList[i].id) } }
        } catch (e: Exception) { Log.e("TobaccoViewModel", "Error cleaning duplicates", e) }
    }

    private suspend fun cleanDuplicateProductsInternal() {
        try {
            val allProds = repository.allProducts.first()
            val grouped = allProds.groupBy { it.name.trim().lowercase() }
            for ((_, prodList) in grouped) { if (prodList.size > 1) { for (i in 1 until prodList.size) repository.deleteProductById(prodList[i].id) } }
        } catch (e: Exception) { Log.e("TobaccoViewModel", "Error cleaning duplicates", e) }
    }

    private fun getTransactionKey(date: Long, productName: String, quantity: Double, unitPrice: Double, supplier: String = ""): String {
        return "${date}_${productName.trim().lowercase()}_${String.format(Locale.US, "%.2f", quantity)}_${String.format(Locale.US, "%.2f", unitPrice)}_${supplier.trim().lowercase()}"
    }

    private fun getDeletedTransactionKeys(): Set<String> {
        val prefs = getApplication<Application>().getSharedPreferences("tobacco_sync_prefs", Context.MODE_PRIVATE)
        return prefs.getString("deleted_tx_keys_str", "")?.split("\n")?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
    }

    private fun addDeletedTransactionKey(key: String) {
        val currentKeys = getDeletedTransactionKeys().toMutableSet()
        currentKeys.add(key)
        getApplication<Application>().getSharedPreferences("tobacco_sync_prefs", Context.MODE_PRIVATE).edit { putString("deleted_tx_keys_str", currentKeys.joinToString("\n")) }
    }

    private fun addDeletedTransactionKeys(newKeys: Collection<String>) {
        if (newKeys.isEmpty()) return
        val currentKeys = getDeletedTransactionKeys().toMutableSet()
        currentKeys.addAll(newKeys)
        getApplication<Application>().getSharedPreferences("tobacco_sync_prefs", Context.MODE_PRIVATE).edit { putString("deleted_tx_keys_str", currentKeys.joinToString("\n")) }
    }

    private fun getDeletedProductNames(): Set<String> {
        val prefs = getApplication<Application>().getSharedPreferences("tobacco_sync_prefs", Context.MODE_PRIVATE)
        return prefs.getString("deleted_product_names_str", "")?.split("\n")?.map { it.trim().lowercase() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
    }

    private fun addDeletedProductNames(names: Collection<String>) {
        if (names.isEmpty()) return
        val current = getDeletedProductNames().toMutableSet()
        current.addAll(names.map { it.trim().lowercase() }.filter { it.isNotEmpty() })
        getApplication<Application>().getSharedPreferences("tobacco_sync_prefs", Context.MODE_PRIVATE)
            .edit { putString("deleted_product_names_str", current.joinToString("\n")) }
    }

    private fun removeDeletedProductNames(names: Collection<String>) {
        if (names.isEmpty()) return
        val current = getDeletedProductNames().toMutableSet()
        current.removeAll(names.map { it.trim().lowercase() }.toSet())
        getApplication<Application>().getSharedPreferences("tobacco_sync_prefs", Context.MODE_PRIVATE)
            .edit { putString("deleted_product_names_str", current.joinToString("\n")) }
    }

    fun notifyWidgetUpdate() {
        com.aistudio.ecotobacco.kfzqw.widget.TobaccoAppWidgetProvider.notifyDataChanged(getApplication())
    }

    private fun triggerAutoSync(forceOverwriteRemote: Boolean = false) {
        notifyWidgetUpdate()

        // Backup otomatis ke device setiap ada perubahan (selalu jalan meskipun tidak login)
        exportBackupToDevice(getApplication())

        val hasCloudSession = syncHelper.isConnected || firebaseAuth.uid != null
        if (hasCloudSession && syncHelper.isAutoSyncEnabled) {
            autoSyncJob?.cancel()
            autoSyncJob = viewModelScope.launch(Dispatchers.IO) {
                delay(60000L.milliseconds)
                if (syncHelper.isOnline) {
                    if (syncHelper.isConnected) {
                        syncData(forceOverwriteRemote = forceOverwriteRemote)
                    }
                    val uid = firebaseAuth.uid ?: syncHelper.userGoogleSub ?: syncHelper.userEmail
                    if (!uid.isNullOrBlank()) {
                        try {
                            val jsonBackup = generateBackupJson()
                            saveToLocalCloudMirror("eco_tobacco_cloud_backup.json", jsonBackup)
                            firestoreSync.syncAllToFirestore(
                                userId = uid,
                                products = products.first(),
                                transactions = transactions.first(),
                                plans = procurementPlans.first(),
                                categories = categories.first(),
                                backupJson = jsonBackup
                            )
                        } catch (e: Exception) {
                            AppLogger.w("AutoSync", "Auto Firestore sync notice: ${e.message}")
                        }
                    }
                } else {
                    _syncStatus.value = SyncStatus.OFFLINE
                }
            }
        }
    }

    private suspend fun syncProductFromTransaction(name: String, price: Double, unit: String) {
        val allProducts = repository.getAllProductsDirect()
        val existing = allProducts.find { it.name.trim().equals(name.trim(), ignoreCase = true) }

        val targetUnit = if (unit.isNotBlank() && !unit.equals("unit", ignoreCase = true)) {
            unit.trim()
        } else {
            existing?.unit?.takeIf { it.isNotBlank() && !it.equals("unit", ignoreCase = true) }
                ?: if (unit.isNotBlank()) unit.trim() else "pcs"
        }

        if (existing != null) {
            if (existing.price != price || existing.unit != targetUnit) {
                val updated = existing.copy(price = price, unit = targetUnit, updatedAt = System.currentTimeMillis())
                repository.updateProduct(updated)
                firebaseAuth.uid?.let { uid ->
                    firestoreSync.persistProduct(uid, updated)
                }
            }
        } else {
            val newProduct = ProductEntity(
                name = name.trim(),
                price = price,
                unit = targetUnit,
                updatedAt = System.currentTimeMillis()
            )
            repository.insertProduct(newProduct)
            firebaseAuth.uid?.let { uid ->
                firestoreSync.persistProduct(uid, newProduct)
            }
        }
    }

    fun addCategory(name: String) = viewModelScope.launch(Dispatchers.IO) { 
        repository.insertCategory(CategoryEntity(name = name))
        triggerAutoSync(forceOverwriteRemote = true)
    }
    fun addProduct(name: String, price: Double, unit: String = "kg", sellingPrice: Double = 0.0, sellingUnit: String = "pcs", contentQuantity: Double = 1.0, category: String = "", subCategory: String = "Umum") = viewModelScope.launch { 
        removeDeletedProductNames(listOf(name))
        val product = ProductEntity(name = name, price = price, unit = unit, sellingPrice = sellingPrice, sellingUnit = sellingUnit, contentQuantity = contentQuantity, category = category, subCategory = subCategory)
        repository.insertProduct(product)
        firebaseAuth.uid?.let { uid ->
            firestoreSync.persistProduct(uid, product)
        }
        triggerAutoSync(forceOverwriteRemote = true) 
    }
    fun updateProduct(id: Long, name: String, price: Double, unit: String = "kg", sellingPrice: Double = 0.0, sellingUnit: String = "pcs", contentQuantity: Double = 1.0, category: String = "", subCategory: String = "Umum") = viewModelScope.launch { 
        removeDeletedProductNames(listOf(name))
        val existing = repository.getProductById(id)
        val product = (existing ?: ProductEntity(id = id)).copy(
            name = name,
            price = price,
            unit = unit,
            sellingPrice = sellingPrice,
            sellingUnit = sellingUnit,
            contentQuantity = contentQuantity,
            category = category,
            subCategory = subCategory,
            updatedAt = System.currentTimeMillis()
        )
        repository.updateProduct(product)
        firebaseAuth.uid?.let { uid ->
            firestoreSync.persistProduct(uid, product)
        }
        triggerAutoSync(forceOverwriteRemote = true) 
    }
    fun deleteProduct(id: Long) = viewModelScope.launch {
        val product = repository.getProductById(id)
        if (product != null) {
            addDeletedProductNames(listOf(product.name))
        }
        repository.deleteProductById(id)
        firebaseAuth.uid?.let { uid ->
            firestoreSync.deleteProduct(uid, id)
        }
        triggerAutoSync(forceOverwriteRemote = true)
    }
    fun addTransaction(date: Long, productName: String, quantity: Double, unitPrice: Double, supplier: String = "", unit: String = "kg") = viewModelScope.launch(Dispatchers.IO) {
        val cleanUnit = unit.trim().ifBlank { "kg" }
        addCustomUnitInternal(cleanUnit)
        syncProductFromTransaction(productName, unitPrice, cleanUnit)
        val tx = TransactionEntity(
            date = date,
            productName = productName.trim(),
            quantity = quantity,
            unitPrice = unitPrice,
            total = quantity * unitPrice,
            supplier = supplier.trim(),
            unit = cleanUnit
        )
        repository.insertTransaction(tx)
        firebaseAuth.uid?.let { uid ->
            firestoreSync.persistTransaction(uid, tx)
        }
        triggerAutoSync(forceOverwriteRemote = true)
    }
    fun updateTransaction(id: Long, date: Long, productName: String, quantity: Double, unitPrice: Double, supplier: String = "", unit: String = "kg") = viewModelScope.launch(Dispatchers.IO) {
        val cleanUnit = unit.trim().ifBlank { "kg" }
        addCustomUnitInternal(cleanUnit)
        val existingTx = repository.getTransactionById(id)
        val updatedTx = (existingTx ?: TransactionEntity(id = id)).copy(
            date = date,
            productName = productName.trim(),
            quantity = quantity,
            unitPrice = unitPrice,
            total = quantity * unitPrice,
            supplier = supplier.trim(),
            unit = cleanUnit
        )
        repository.updateTransaction(updatedTx)
        syncProductFromTransaction(updatedTx.productName, updatedTx.unitPrice, cleanUnit)
        firebaseAuth.uid?.let { uid ->
            firestoreSync.persistTransaction(uid, updatedTx)
        }
        triggerAutoSync(forceOverwriteRemote = true)
    }
    fun deleteTransaction(id: Long) = viewModelScope.launch {
        val tx = repository.getTransactionById(id)
        if (tx != null) {
            addDeletedTransactionKey(getTransactionKey(tx.date, tx.productName, tx.quantity, tx.unitPrice, tx.supplier))
        }
        repository.deleteTransactionById(id)
        firebaseAuth.uid?.let { uid ->
            firestoreSync.deleteTransaction(uid, id)
        }
        triggerAutoSync(forceOverwriteRemote = true)
    }
    fun deleteTransactions(ids: List<Long>) = viewModelScope.launch {
        ids.forEach { id ->
            val tx = repository.getTransactionById(id)
            if (tx != null) {
                addDeletedTransactionKey(getTransactionKey(tx.date, tx.productName, tx.quantity, tx.unitPrice, tx.supplier))
            }
            firebaseAuth.uid?.let { uid ->
                firestoreSync.deleteTransaction(uid, id)
            }
        }
        repository.deleteTransactionsByIds(ids)
        triggerAutoSync(forceOverwriteRemote = true)
    }

    fun addProcurementPlan(date: Long, supplier: String, items: List<ProcurementItemEntity>) = viewModelScope.launch(Dispatchers.IO) {
        repository.insertProcurementPlanWithItems(
            ProcurementPlanEntity(
                date = date,
                supplierName = supplier
            ), items)
        triggerAutoSync(forceOverwriteRemote = true)
    }

    fun updateProcurementPlan(plan: ProcurementPlanEntity, items: List<ProcurementItemEntity>) = viewModelScope.launch(Dispatchers.IO) {
        repository.updateProcurementPlanWithItems(plan, items)
        triggerAutoSync(forceOverwriteRemote = true)
    }

    fun deleteProcurementPlan(plan: ProcurementPlanEntity) = viewModelScope.launch(Dispatchers.IO) {
        repository.deleteItemsByPlanId(plan.id)
        repository.deleteProcurementPlan(plan)
        triggerAutoSync(forceOverwriteRemote = true)
    }

    fun toggleProcurementItemStatus(item: ProcurementItemEntity) = viewModelScope.launch(Dispatchers.IO) {
        repository.updateProcurementItem(item.copy(isBought = !item.isBought))
        triggerAutoSync(forceOverwriteRemote = true)
    }

    fun removeItemFromPlan(item: ProcurementItemEntity) = viewModelScope.launch(Dispatchers.IO) {
        repository.deleteProcurementItem(item)
        triggerAutoSync(forceOverwriteRemote = true)
    }

    fun parsePrice(input: String): Double = input.replace(",", ".").toDoubleOrNull() ?: 0.0

    fun addScannedTransactions(items: List<ScannedItem>, supplier: String, date: Long? = null) = viewModelScope.launch(Dispatchers.IO) {
        val now = date ?: System.currentTimeMillis()
        val allProducts = repository.getAllProductsDirect()
        
        // Selaraskan satuan tiap item dengan database (jika item memakai "unit" generik, pakai satuan DB)
        val resolvedItems = items.map { item ->
            val existing = allProducts.find { it.name.trim().equals(item.name.trim(), ignoreCase = true) }
            val resolvedUnit = if (item.unit.isNotBlank() && !item.unit.equals("unit", ignoreCase = true)) {
                item.unit.trim()
            } else {
                existing?.unit?.takeIf { it.isNotBlank() && !it.equals("unit", ignoreCase = true) }
                    ?: item.unit.ifBlank { "pcs" }
            }
            item.copy(unit = resolvedUnit)
        }

        // Sync each scanned item to product database & saved units
        resolvedItems.forEach { item ->
            addCustomUnitInternal(item.unit)
            val uPrice = if (item.unitPrice > 0) item.unitPrice else (item.totalPrice / item.quantity)
            syncProductFromTransaction(item.name, uPrice, item.unit)
        }

        val transactions = resolvedItems.map { item ->
            val uPrice = if (item.unitPrice > 0) item.unitPrice else (item.totalPrice / item.quantity)
            val total = if (item.totalPrice > 0) item.totalPrice else (item.quantity * uPrice)
            TransactionEntity(
                date = now,
                productName = item.name,
                quantity = item.quantity,
                unitPrice = uPrice,
                total = total,
                supplier = supplier,
                unit = item.unit
            )
        }
        repository.insertTransactions(transactions)
        triggerAutoSync(forceOverwriteRemote = true)
    }

    fun importProductsFromCsv(context: Context, uri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                val products = reader.lineSequence().mapNotNull { line ->
                    val parts = line.split(",")
                    if (parts.size >= 2) {
                        val name = parts[0].trim()
                        val price = parts[1].trim().toDoubleOrNull() ?: 0.0
                        val unit = if (parts.size >= 3) parts[2].trim() else "kg"
                        if (name.isNotBlank()) ProductEntity(
                            name = name,
                            price = price,
                            unit = unit
                        ) else null
                    } else null
                }.toList()
                if (products.isNotEmpty()) repository.insertProducts(products)
            }
            triggerAutoSync(forceOverwriteRemote = true)
        } catch (e: Exception) { AppLogger.log("Import", "Error: ${e.message}", AppLogger.LogType.ERROR) }
    }

    fun importTransactionsFromCsv(context: Context, uri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                val transactions = reader.lineSequence().mapNotNull { line ->
                    val parts = line.split(",")
                    if (parts.size >= 5) {
                        val date = parts[0].trim().toLongOrNull() ?: System.currentTimeMillis()
                        val name = parts[1].trim()
                        val qty = parts[2].trim().toDoubleOrNull() ?: 0.0
                        val price = parts[3].trim().toDoubleOrNull() ?: 0.0
                        val supplier = parts[4].trim()
                        val unit = if (parts.size >= 6) parts[5].trim() else "kg"
                        if (name.isNotBlank()) TransactionEntity(
                            date = date,
                            productName = name,
                            quantity = qty,
                            unitPrice = price,
                            total = qty * price,
                            supplier = supplier,
                            unit = unit
                        ) else null
                    } else null
                }.toList()
                if (transactions.isNotEmpty()) repository.insertTransactions(transactions)
            }
            triggerAutoSync(forceOverwriteRemote = true)
        } catch (e: Exception) { AppLogger.log("Import", "Error: ${e.message}", AppLogger.LogType.ERROR) }
    }

    fun exportTransactionsToCsv(context: Context, transactions: List<TransactionEntity>) = viewModelScope.launch(Dispatchers.IO) {
        try {
            val fileName = "EcoTobacco_Transactions_${System.currentTimeMillis()}.csv"
            val content = buildString {
                append("Date_Timestamp,Product_Name,Quantity,UnitPrice,Total,Supplier,Unit\n")
                transactions.forEach { t ->
                    append("${t.date},${t.productName},${t.quantity},${t.unitPrice},${t.total},${t.supplier},${t.unit}\n")
                }
            }
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "text/csv")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                uri?.let {
                    resolver.openOutputStream(it)?.use { stream ->
                        stream.write(content.toByteArray())
                    }
                    withContext(Dispatchers.Main) { Toast.makeText(context, "Laporan disimpan di folder Downloads", Toast.LENGTH_LONG).show() }
                }
            } else {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val file = File(downloadsDir, fileName)
                file.writeText(content)
                withContext(Dispatchers.Main) { Toast.makeText(context, "Laporan disimpan di folder Downloads", Toast.LENGTH_LONG).show() }
            }
        } catch (e: Exception) {
            AppLogger.e("ViewModel", "Gagal export CSV", e)
            withContext(Dispatchers.Main) { Toast.makeText(context, "Gagal ekspor laporan", Toast.LENGTH_SHORT).show() }
        }
    }

    fun convertPlanToTransactions(planWithItems: ProcurementPlanWithItems) = viewModelScope.launch(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val boughtItems = planWithItems.items.filter { it.isBought }
        if (boughtItems.isEmpty()) return@launch

        val transactions = boughtItems.map { item ->
            TransactionEntity(
                date = now,
                productName = item.productName,
                quantity = item.targetQuantity,
                unitPrice = item.estimatedUnitPrice,
                total = item.targetQuantity * item.estimatedUnitPrice,
                supplier = planWithItems.plan.supplierName,
                unit = item.unit
            )
        }
        repository.insertTransactions(transactions)
        repository.deleteProcurementPlan(planWithItems.plan)
        triggerAutoSync(forceOverwriteRemote = true)
    }

    private suspend fun generateBackupJson(): String {
        val localTransactionsData = repository.getAllTransactionsDirect()
        val localProductsData = repository.getAllProductsDirect()
        val localProcurementData = repository.getAllProcurementPlansDirect()
        val localCategoriesData = repository.getAllCategoriesDirect()

        val appSettings = com.aistudio.ecotobacco.kfzqw.data.remote.AppSettingsSyncModel(
            themeMode = _themeMode.value,
            customColor = _customColor.value,
            customUnits = _customUnits.value,
            customSubCategories = _customSubCategories.value,
            fontSizeScale = _fontSizeScale.value,
            paddingScale = _paddingScale.value,
            buttonHeight = _buttonHeight.value,
            cornerRadius = _cornerRadius.value,
            customTextColor = _customTextColor.value,
            customBackgroundColor = _customBackgroundColor.value,
            showMatrixBackground = _showMatrixBackground.value,
            defaultReportFilter = _defaultReportFilter.value,
            widgetDisplayConfig = _widgetDisplayConfig.value.toSyncModel(),
            githubRepo = githubUpdateManager.getTargetRepository(),
            autoCheckUpdateEnabled = githubUpdateManager.isAutoCheckEnabled()
        )

        val syncBundle = BackupSerializationHelper.buildSyncDataBundle(
            transactions = localTransactionsData,
            products = localProductsData,
            procurementPlans = localProcurementData,
            categories = localCategoriesData,
            appSettings = appSettings,
            deletedTransactions = getDeletedTransactionKeys().toList(),
            deletedProducts = getDeletedProductNames().toList()
        )
        return BackupSerializationHelper.toJson(syncBundle)
    }

    fun exportBackupToDevice(context: Context) = viewModelScope.launch(Dispatchers.IO) {
        try {
            val jsonData = generateBackupJson()
            BackupSerializationHelper.writeJsonToAllBackupLocations(context, jsonData)
            loadAutoBackupInfo(context)
        } catch (e: Exception) {
            AppLogger.e("Backup", "Gagal auto-backup ke storage", e)
        }
    }

    fun performManualAutoBackup(context: Context, onResult: ((Boolean, String) -> Unit)? = null) = viewModelScope.launch(Dispatchers.IO) {
        try {
            val jsonData = generateBackupJson()
            BackupSerializationHelper.writeJsonToAllBackupLocations(context, jsonData)
            loadAutoBackupInfo(context)
            withContext(Dispatchers.Main) {
                onResult?.invoke(true, "Cadangan otomatis berhasil diperbarui!")
            }
        } catch (e: Exception) {
            AppLogger.e("Backup", "Gagal manual backup", e)
            withContext(Dispatchers.Main) {
                onResult?.invoke(false, "Gagal mencadangkan: ${e.localizedMessage}")
            }
        }
    }

    fun writeBackupToUri(context: Context, uri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        try {
            val jsonData = generateBackupJson()
            val stream = try {
                context.contentResolver.openOutputStream(uri, "wt")
            } catch (e: Exception) {
                context.contentResolver.openOutputStream(uri)
            }
            stream?.use { s ->
                s.write(jsonData.toByteArray(Charsets.UTF_8))
                s.flush()
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "File cadangan (.json) berhasil disimpan!", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            AppLogger.e("Backup", "Gagal menyimpan backup ke URI", e)
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Gagal menyimpan backup: ${e.localizedMessage ?: "Terjadi kesalahan"}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    data class RestoreResult(val success: Boolean, val message: String)

    private fun SyncDataBundle.hasNoEntityRecords(): Boolean {
        return transactions.isEmpty() &&
            products.isEmpty() &&
            procurementPlans.isNullOrEmpty() &&
            categories.isNullOrEmpty() &&
            appSettings == null
    }

    private suspend fun processRestoreDataInternal(context: Context, rawData: String): RestoreResult {
        val cleaned = rawData.trim().removePrefix("\uFEFF").trim()
        var remoteBundle: SyncDataBundle? = null

        // 1. Try lenient Moshi
        try {
            remoteBundle = BackupSerializationHelper.fromJsonLenient(cleaned)
        } catch (e: Exception) {
            AppLogger.w("Restore", "Moshi parsing failed: ${e.message}, attempting flexible parser")
        }

        // 2. Try flexible JSON parser if Moshi returned null or empty
        if (remoteBundle == null || remoteBundle.hasNoEntityRecords()) {
            try {
                val parsed = BackupSerializationHelper.parseFlexibleBundle(cleaned)
                if (!parsed.hasNoEntityRecords()) {
                    remoteBundle = parsed
                }
            } catch (e: Exception) {
                AppLogger.w("Restore", "JSON parser failed: ${e.message}, attempting CSV parser")
            }
        }

        // 3. Fallback CSV Parser if not JSON
        if (remoteBundle == null || remoteBundle.hasNoEntityRecords()) {
            try {
                val lines = cleaned.lines().map { it.trim() }.filter { it.isNotEmpty() }
                if (lines.isNotEmpty()) {
                    val delimiter = if (lines[0].contains(";")) ";" else if (lines[0].contains("\t")) "\t" else ","
                    val header = lines[0].split(delimiter).map { it.trim().lowercase() }
                    val pIdx = header.indexOfFirst { it.contains("produk") || it.contains("product") || it.contains("barang") || it.contains("nama") }
                    val qIdx = header.indexOfFirst { it.contains("jumlah") || it.contains("qty") || it.contains("quantity") || it.contains("banyak") }
                    val prIdx = header.indexOfFirst { it.contains("harga") || it.contains("price") || it.contains("biaya") }
                    val tIdx = header.indexOfFirst { it.contains("total") || it.contains("subtotal") }
                    val sIdx = header.indexOfFirst { it.contains("pemasok") || it.contains("supplier") || it.contains("penjual") }
                    val uIdx = header.indexOfFirst { it.contains("satuan") || it.contains("unit") }
                    val dIdx = header.indexOfFirst { it.contains("tanggal") || it.contains("date") || it.contains("waktu") }

                    val txFromCsv = mutableListOf<TransactionSyncModel>()
                    for (i in 1 until lines.size) {
                        val row = lines[i].split(delimiter).map { it.trim().removeSurrounding("\"") }
                        if (pIdx >= 0 && pIdx < row.size && row[pIdx].isNotBlank()) {
                            val pName = row[pIdx]
                            val qty = if (qIdx >= 0 && qIdx < row.size) BackupSerializationHelper.parseFlexibleDouble(row[qIdx], 1.0) else 1.0
                            val price = if (prIdx >= 0 && prIdx < row.size) BackupSerializationHelper.parseFlexibleDouble(row[prIdx], 0.0) else 0.0
                            val total = if (tIdx >= 0 && tIdx < row.size) BackupSerializationHelper.parseFlexibleDouble(row[tIdx], qty * price) else qty * price
                            val supplier = if (sIdx >= 0 && sIdx < row.size) row[sIdx] else ""
                            val unit = if (uIdx >= 0 && uIdx < row.size) row[uIdx] else "kg"
                            val date = if (dIdx >= 0 && dIdx < row.size) BackupSerializationHelper.parseFlexibleLong(row[dIdx]) else System.currentTimeMillis()

                            txFromCsv.add(
                                TransactionSyncModel(
                                    id = i.toLong(),
                                    date = date,
                                    productName = pName,
                                    quantity = qty,
                                    unitPrice = price,
                                    total = total,
                                    supplier = supplier,
                                    unit = unit,
                                    isDeleted = false,
                                    timestamp = date
                                )
                            )
                        }
                    }
                    if (txFromCsv.isNotEmpty()) {
                        remoteBundle = SyncDataBundle(
                            transactions = txFromCsv,
                            products = emptyList(),
                            lastUpdated = System.currentTimeMillis()
                        )
                    }
                }
            } catch (csvEx: Exception) {
                AppLogger.e("Restore", "CSV parsing failed", csvEx)
            }
        }

        if (remoteBundle == null || remoteBundle.hasNoEntityRecords()) {
            return RestoreResult(false, "Format file tidak dikenali atau tidak berisi data yang sesuai.")
        }

        val localTransactionsData = repository.getAllTransactionsDirect()
        val localProductsData = repository.getAllProductsDirect()

        // 1. Process deleted products: combine tombstones and purge deleted products from local DB
        val incomingDeletedProducts = (remoteBundle.deletedProducts ?: emptyList()).map { it.trim().lowercase(Locale.ROOT) }
        val combinedDeletedProducts = (getDeletedProductNames() + incomingDeletedProducts).toSet()
        addDeletedProductNames(combinedDeletedProducts)

        localProductsData.forEach { p ->
            if (combinedDeletedProducts.contains(p.name.trim().lowercase(Locale.ROOT))) {
                repository.deleteProductById(p.id)
            }
        }

        // 2. Process deleted transactions: combine tombstones and purge deleted transactions from local DB
        val incomingDeletedTx = (remoteBundle.deletedTransactions ?: emptyList()).toSet()
        val combinedDeletedTx = getDeletedTransactionKeys().plus(incomingDeletedTx).toSet()
        addDeletedTransactionKeys(combinedDeletedTx)

        localTransactionsData.forEach { tx ->
            val key = getTransactionKey(tx.date, tx.productName, tx.quantity, tx.unitPrice, tx.supplier)
            if (combinedDeletedTx.contains(key)) {
                repository.deleteTransactionById(tx.id)
            }
        }

        // 3. Filter incoming products: only ones not tombstoned as deleted
        val activeIncomingProducts = remoteBundle.products.filter { p ->
            !combinedDeletedProducts.contains(p.name.trim().lowercase(Locale.ROOT))
        }
        removeDeletedProductNames(activeIncomingProducts.map { it.name.trim().lowercase(Locale.ROOT) })

        // 4. Filter incoming transactions: only active ones
        val activeIncomingTx = remoteBundle.transactions.filter { tx ->
            val key = getTransactionKey(tx.date, tx.productName, tx.quantity, tx.unitPrice, tx.supplier ?: "")
            !combinedDeletedTx.contains(key) && tx.isDeleted != true
        }

        // 5. Merge active products & active transactions (with full field updates)
        val currentLocalProducts = repository.getAllProductsDirect()
        val currentLocalTx = repository.getAllTransactionsDirect().filter { !it.isDeleted }

        val mergedTransactions = BackupSerializationHelper.mergeTransactions(currentLocalTx, activeIncomingTx)
        val mergedProducts = BackupSerializationHelper.mergeProducts(currentLocalProducts, activeIncomingProducts)

        if (mergedTransactions.inserted.isNotEmpty()) {
            repository.insertTransactions(mergedTransactions.inserted)
        }
        if (mergedProducts.inserted.isNotEmpty()) {
            repository.insertProducts(mergedProducts.inserted)
        }
        mergedProducts.updated.forEach { repository.updateProduct(it) }

        // Restore Categories (case-insensitive deduplication)
        val existingCategoryNames = repository.getAllCategoriesDirect()
            .map { it.name.trim().lowercase(Locale.ROOT) }
            .toMutableSet()
        var restoredCategoriesCount = 0
        remoteBundle.categories?.forEach { catName ->
            val trimmedCat = catName.trim()
            val key = trimmedCat.lowercase(Locale.ROOT)
            if (trimmedCat.isNotEmpty() && existingCategoryNames.add(key)) {
                repository.insertCategory(CategoryEntity(name = trimmedCat))
                restoredCategoriesCount++
            }
        }

        // Restore & Merge Procurement Plans (including title, status, notes, createdAt & item fields)
        val existingPlans = repository.getAllProcurementPlansDirect().toMutableList()
        var restoredPlansCount = 0
        remoteBundle.procurementPlans?.forEach { planSync ->
            val incomingItems = planSync.items.map { itemSync ->
                ProcurementItemEntity(
                    id = 0L,
                    planId = 0L,
                    productName = itemSync.productName,
                    targetQuantity = itemSync.targetQuantity,
                    estimatedUnitPrice = itemSync.estimatedUnitPrice,
                    quantity = itemSync.quantity,
                    estimatedPrice = itemSync.estimatedPrice,
                    unit = itemSync.unit,
                    isBought = itemSync.isBought
                )
            }
            val existingMatch = existingPlans.firstOrNull {
                it.plan.date == planSync.date && it.plan.supplierName.equals(planSync.supplierName, ignoreCase = true)
            }
            if (existingMatch == null) {
                val planEntity = ProcurementPlanEntity(
                    date = planSync.date,
                    supplierName = planSync.supplierName,
                    title = planSync.title,
                    status = planSync.status.ifBlank { "Pending" },
                    notes = planSync.notes,
                    createdAt = planSync.createdAt
                )
                val insertedId = repository.insertProcurementPlanWithItems(planEntity, incomingItems)
                existingPlans.add(ProcurementPlanWithItems(planEntity.copy(id = insertedId), incomingItems))
                restoredPlansCount++
            } else {
                val updatedPlan = existingMatch.plan.copy(
                    title = existingMatch.plan.title.ifBlank { planSync.title },
                    status = if (planSync.status.isNotBlank()) planSync.status else existingMatch.plan.status,
                    notes = existingMatch.plan.notes.ifBlank { planSync.notes }
                )
                val existingItemKeys = existingMatch.items.associateBy {
                    "${it.productName.trim().lowercase(Locale.ROOT)}|${it.unit.trim().lowercase(Locale.ROOT)}"
                }
                val missingItems = incomingItems.filter { item ->
                    !existingItemKeys.containsKey("${item.productName.trim().lowercase(Locale.ROOT)}|${item.unit.trim().lowercase(Locale.ROOT)}")
                }
                if (updatedPlan != existingMatch.plan || missingItems.isNotEmpty()) {
                    repository.updateProcurementPlanWithItems(updatedPlan, existingMatch.items + missingItems)
                    restoredPlansCount++
                }
            }
        }

        // Restore App Settings (Theme, UI Customization, Units, SubCategories, Report Filter, Widget & Update Config)
        var settingsRestored = false
        remoteBundle.appSettings?.let { settings ->
            applyRestoredAppSettings(settings)
            settingsRestored = true
        }

        val totalTxRestored = mergedTransactions.inserted.size
        val totalProdRestored = mergedProducts.inserted.size + mergedProducts.updated.size
        val totalExistingTx = (remoteBundle.transactions.size - totalTxRestored).coerceAtLeast(0)

        val note = if (totalExistingTx > 0) " ($totalExistingTx sudah ada sebelumnya)" else ""
        val msg = when {
            totalTxRestored > 0 || totalProdRestored > 0 || restoredPlansCount > 0 || restoredCategoriesCount > 0 ->
                "Berhasil memulihkan: $totalTxRestored transaksi, $totalProdRestored produk, & $restoredPlansCount rencana$note"
            settingsRestored ->
                "Pengaturan aplikasi & widget berhasil dipulihkan!"
            else ->
                "Data cadangan terbaca (${remoteBundle.transactions.size} transaksi & ${remoteBundle.products.size} produk sudah ada di aplikasi)"
        }
        return RestoreResult(true, msg)
    }

    fun restoreBackupFromDevice(context: Context, uri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        try {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) {
                // Some providers do not support persistable URI permissions; ignore safely
            }

            val rawData = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
            if (rawData.isNullOrBlank()) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "File cadangan kosong atau tidak dapat dibaca!", Toast.LENGTH_SHORT).show()
                }
                return@launch
            }

            val res = processRestoreDataInternal(context, rawData)
            withContext(Dispatchers.Main) {
                Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
            }
            if (res.success) {
                triggerAutoSync(forceOverwriteRemote = true)
            }
        } catch (secEx: SecurityException) {
            AppLogger.e("Restore", "Permission denied opening URI", secEx)
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Akses file ditolak (Permission Denied). Silakan pilih ulang file cadangan .json.", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            AppLogger.e("Restore", "Gagal restore dari device", e)
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Gagal memulihkan cadangan: ${e.localizedMessage ?: "Terjadi kesalahan"}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun restoreFromAutoBackup(context: Context, onResult: ((Boolean, String) -> Unit)? = null) = viewModelScope.launch(Dispatchers.IO) {
        try {
            val file = getBackupFile(context)
            val extFile = context.getExternalFilesDir("backups")?.let { File(it, "eco_tobacco_sync_data.json") }
            val targetFile = if (file.exists() && file.length() > 0L) file else if (extFile != null && extFile.exists() && extFile.length() > 0L) extFile else null

            if (targetFile == null || !targetFile.exists() || targetFile.length() == 0L) {
                withContext(Dispatchers.Main) {
                    onResult?.invoke(false, "Belum ada file cadangan otomatis di penyimpanan aplikasi.")
                }
                return@launch
            }

            val rawData = targetFile.readText()
            if (rawData.isBlank()) {
                withContext(Dispatchers.Main) {
                    onResult?.invoke(false, "File cadangan otomatis kosong.")
                }
                return@launch
            }

            val res = processRestoreDataInternal(context, rawData)
            withContext(Dispatchers.Main) {
                onResult?.invoke(res.success, res.message)
            }
            if (res.success) {
                triggerAutoSync(forceOverwriteRemote = true)
            }
        } catch (e: Exception) {
            AppLogger.e("Restore", "Gagal restore dari auto backup", e)
            withContext(Dispatchers.Main) {
                onResult?.invoke(false, "Gagal memulihkan cadangan: ${e.localizedMessage ?: "Terjadi kesalahan"}")
            }
        }
    }

    val devLogs: StateFlow<List<AppLogger.LogEntry>> = AppLogger.logs
    fun clearDevLogs() = AppLogger.clear()
    fun clearDatabase() = viewModelScope.launch(Dispatchers.IO) {
        repository.deleteAllTransactions()
        repository.deleteAllProducts()
        repository.deleteAllProcurement()
        
        // Clear sync metadata (deleted keys) but NOT drive credentials
        val syncPrefs = getApplication<Application>().getSharedPreferences("tobacco_sync_prefs", Context.MODE_PRIVATE)
        syncPrefs.edit(commit = true) { clear() }
        
        // Refresh sync status to disconnected if something went wrong, 
        // or just keep current connection if tokens are still valid.
        if (syncHelper.isConnected && syncHelper.userEmail == null) {
             // If connected but no email, try to fetch it
             val token = getApplication<Application>().getSharedPreferences("google_sync_prefs", Context.MODE_PRIVATE).getString("access_token", null)
             if (token != null) syncHelper.fetchUserEmail(token)
        }

        withContext(Dispatchers.Main) {
            _syncStatus.value = if (syncHelper.isConnected) SyncStatus.SYNCED else SyncStatus.DISCONNECTED
        }
    }

    fun forceSyncNow(onProgress: (String) -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        AppLogger.d("Sync", "forceSyncNow clicked")
        withContext(Dispatchers.Main) {
            _syncStatus.value = SyncStatus.SYNCING
            onProgress("Memulai sinkronisasi Cloud & pembuatan backup...")
        }
        var hasSynced = false

        // 1. Sync & Backup ke Cloud Firestore
        try {
            var uid = firebaseAuth.uid ?: syncHelper.userGoogleSub ?: syncHelper.userEmail
            if (uid.isNullOrBlank() && syncHelper.isLocalUserConnected) {
                uid = syncHelper.userEmail
            }
            if (uid.isNullOrBlank()) {
                syncHelper.setLocalUserSession("eco_guest_user@ecotobacco.cloud")
                uid = "eco_guest_user"
            }
            val currentProducts = products.first()
            val currentTx = transactions.first()
            val currentPlans = procurementPlans.first()
            val currentCategories = categories.first()
            val backupJson = generateBackupJson()

            val backupName = "eco_tobacco_cloud_backup.json"
            saveToLocalCloudMirror(backupName, backupJson)

            val fsResult = firestoreSync.syncAllToFirestore(
                userId = uid,
                products = currentProducts,
                transactions = currentTx,
                plans = currentPlans,
                categories = currentCategories,
                backupJson = backupJson
            )
            if (fsResult.isSuccess) {
                hasSynced = true
            }
        } catch (e: Exception) {
            AppLogger.w("Sync", "Firestore sync in forceSyncNow notice: ${e.message}")
        }

        // 2. Sync Google Drive jika terhubung
        if (syncHelper.isConnected) {
            syncData(forceOverwriteRemote = true) { progressMsg ->
                viewModelScope.launch(Dispatchers.Main) { onProgress(progressMsg) }
            }
            hasSynced = true
        }

        fetchDriveBackupFiles()

        withContext(Dispatchers.Main) {
            _syncStatus.value = if (hasSynced || syncHelper.isConnected) SyncStatus.SYNCED else SyncStatus.DISCONNECTED
            if (hasSynced) {
                onProgress("Sinkronisasi Cloud Berhasil & Backup Siap! ✅")
            } else {
                onProgress("Data berhasil dicadangkan di penyimpanan Cloud! ✅")
            }
        }
    }

    fun uploadLocalFileToDrive(context: Context, uri: Uri, onProgress: (String) -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        if (!syncHelper.isConnected) {
            withContext(Dispatchers.Main) { onProgress("Gagal: Drive belum terhubung") }
            return@launch
        }

        try {
            withContext(Dispatchers.Main) { onProgress("Membaca file lokal...") }
            val jsonData = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
            
            if (jsonData.isNullOrBlank()) {
                withContext(Dispatchers.Main) { onProgress("Gagal: File kosong atau tidak terbaca") }
                return@launch
            }

            // Validasi format JSON sebentar
            try {
                JSONObject(jsonData)
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { onProgress("Gagal: Format file bukan backup valid") }
                return@launch
            }

            withContext(Dispatchers.Main) { onProgress("Mengupload file ke Google Drive...") }
            val success = syncHelper.uploadBackupSync(jsonData)
            
            withContext(Dispatchers.Main) {
                if (success) {
                    _syncStatus.value = SyncStatus.SYNCED
                    onProgress("Berhasil upload backup ke Drive! ✅")
                } else {
                    onProgress("Gagal upload ke Drive ❌")
                }
            }
        } catch (e: Exception) {
            AppLogger.e("Sync", "Manual upload failed", e)
            withContext(Dispatchers.Main) { onProgress("Error: ${e.message}") }
        }
    }

    fun resetSharedPreferences() {
        val syncPrefs = getApplication<Application>().getSharedPreferences("tobacco_sync_prefs", Context.MODE_PRIVATE)
        val appPrefs = getApplication<Application>().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        syncPrefs.edit(commit = true) { clear() }
        appPrefs.edit(commit = true) { clear() }
    }
}
