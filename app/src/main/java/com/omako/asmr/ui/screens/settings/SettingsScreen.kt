package com.omako.asmr.ui.screens.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.omako.asmr.BuildConfig
import com.omako.asmr.core.config.AppConfig
import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.config.CustomFxPresetBackup
import com.omako.asmr.core.security.AppLockManager
import com.omako.asmr.core.storage.StoragePathResolver
import com.omako.asmr.core.theme.LocalOmakoPalette
import com.omako.asmr.core.theme.OmakoPalettes
import com.omako.asmr.core.update.AppUpdateInfo
import com.omako.asmr.core.update.AppUpdateManager
import com.omako.asmr.data.repository.AuthRepository
import com.omako.asmr.data.repository.FxPresetRepository
import com.omako.asmr.data.repository.HistoryRepository
import com.omako.asmr.data.repository.OfflineScannerRepository
import com.omako.asmr.player.FloatingLyricOverlayService
import com.omako.asmr.player.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

data class UpdateUiState(
    val isChecking: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val updateInfo: AppUpdateInfo? = null,
    val error: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val configRepository: ConfigRepository,
    private val authRepository: AuthRepository,
    private val appLockManager: AppLockManager,
    private val storagePathResolver: StoragePathResolver,
    private val offlineScannerRepository: OfflineScannerRepository,
    private val appUpdateManager: AppUpdateManager,
    private val playbackController: PlaybackController,
    private val fxPresetRepository: FxPresetRepository,
    private val historyRepository: HistoryRepository
) : ViewModel() {

    val configFlow = configRepository.configFlow

    private val _coverCacheMb = MutableStateFlow(0.0)
    val coverCacheMb: StateFlow<Double> = _coverCacheMb.asStateFlow()

    private val _lrcCacheMb = MutableStateFlow(0.0)
    val lrcCacheMb: StateFlow<Double> = _lrcCacheMb.asStateFlow()

    private val _updateState = MutableStateFlow(UpdateUiState())
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    init {
        refreshCacheSizes()
    }

    fun refreshCacheSizes() {
        val coverBytes = storagePathResolver.getDirectorySizeBytes(storagePathResolver.getCoverCacheDir())
        val lrcBytes = storagePathResolver.getDirectorySizeBytes(storagePathResolver.getLrcCacheDir())
        _coverCacheMb.value = coverBytes / (1024.0 * 1024.0)
        _lrcCacheMb.value = lrcBytes / (1024.0 * 1024.0)
    }

    fun clearCoverCache(onToast: (String) -> Unit) {
        storagePathResolver.clearDirectory(storagePathResolver.getCoverCacheDir())
        refreshCacheSizes()
        onToast("Cover cache cleared")
    }

    fun clearSubtitleCache(onToast: (String) -> Unit) {
        storagePathResolver.clearDirectory(storagePathResolver.getLrcCacheDir())
        refreshCacheSizes()
        onToast("Subtitle translation cache cleared")
    }

    fun saveServerUrl(url: String, onToast: (String) -> Unit) {
        viewModelScope.launch {
            authRepository.setServerUrl(url)
            onToast("Server URL saved")
        }
    }

    fun login(username: String, password: String, onToast: (String) -> Unit) {
        viewModelScope.launch {
            val res = authRepository.login(username, password)
            onToast(if (res.success) "Signed in as ${res.username}" else res.message)
        }
    }

    fun loginWithToken(token: String, onToast: (String) -> Unit) {
        viewModelScope.launch {
            val res = authRepository.loginWithToken(token)
            onToast(res.message)
        }
    }

    fun logout(onToast: (String) -> Unit) {
        viewModelScope.launch {
            authRepository.logout()
            onToast("Signed out")
        }
    }

    fun updateConfig(transform: (AppConfig) -> AppConfig) {
        viewModelScope.launch { configRepository.update(transform) }
    }

    fun setFloatingLyricsEnabled(enabled: Boolean) {
        viewModelScope.launch { playbackController.setFloatingLyricsEnabled(enabled) }
    }

    fun exportConfigBackup(
        uri: Uri,
        contentResolver: android.content.ContentResolver,
        onToast: (String) -> Unit
    ) {
        viewModelScope.launch {
            runCatching {
                val presets = fxPresetRepository.getAllCustomPresets().map {
                    CustomFxPresetBackup(key = it.key, displayName = it.displayName, state = it.state)
                }
                val history = historyRepository.getAllHistory()
                val jsonText = configRepository.exportBackupJson(presets, history)
                contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(jsonText.toByteArray(Charsets.UTF_8))
                } ?: throw IllegalStateException("Cannot write backup file")
            }.onSuccess {
                onToast("Config backup exported")
            }.onFailure { err ->
                onToast("Export failed: ${err.localizedMessage}")
            }
        }
    }

    fun importConfigBackup(
        uri: Uri,
        contentResolver: android.content.ContentResolver,
        onToast: (String) -> Unit
    ) {
        viewModelScope.launch {
            runCatching {
                val raw = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: throw IllegalStateException("Cannot read backup file")
                val backup = configRepository.parseBackupJson(raw)
                // Persisted SAF URI grants do not survive uninstall/reinstall; clear stale URI if ungranted
                val persistedUris = contentResolver.persistedUriPermissions
                    .filter { it.isReadPermission && it.isWritePermission }
                    .map { it.uri.toString() }
                    .toSet()
                val safeTreeUri = backup.config.downloadsTreeUri.takeIf { it.isNotBlank() && it in persistedUris }.orEmpty()
                val safeConfig = backup.config.copy(
                    downloadsTreeUri = safeTreeUri,
                    floatingLyricsEnabled = false
                )
                configRepository.restoreConfig(safeConfig)
                fxPresetRepository.restoreCustomPresets(
                    backup.customPresets.map { it.key to (it.displayName to it.state) }
                )
                historyRepository.restoreHistory(backup.playbackHistory)
            }.onSuccess {
                onToast("Config, FX presets & history restored")
            }.onFailure { err ->
                onToast("Import failed: ${err.localizedMessage}")
            }
        }
    }

    fun setDownloadsTreeUri(uriStr: String) {
        viewModelScope.launch {
            configRepository.update { it.copy(downloadsTreeUri = uriStr) }
            offlineScannerRepository.rescan()
        }
    }

    fun setPin(pin: String, onToast: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { appLockManager.setPin(pin) }
                .onSuccess { onToast("4-digit PIN enabled") }
                .onFailure { onToast(it.localizedMessage ?: "Invalid PIN") }
        }
    }

    fun clearPin(onToast: (String) -> Unit) {
        viewModelScope.launch {
            appLockManager.clearPin()
            onToast("PIN lock removed")
        }
    }

    fun defaultDownloadsPath(): String = storagePathResolver.getDefaultDownloadsRoot().absolutePath

    fun checkForUpdate(onToast: (String) -> Unit) {
        viewModelScope.launch {
            _updateState.update { it.copy(isChecking = true, error = null) }
            appUpdateManager.checkForUpdate()
                .onSuccess { info ->
                    _updateState.update { it.copy(isChecking = false, updateInfo = info) }
                    val msg = if (info.isUpdateAvailable) {
                        "Update available (${info.remoteCommitSha?.take(7) ?: info.tagName})"
                    } else {
                        "You are on the latest nightly build"
                    }
                    onToast(msg)
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "Failed to check update"
                    _updateState.update { it.copy(isChecking = false, error = msg) }
                    onToast(msg)
                }
        }
    }

    fun downloadAndInstallUpdate(onToast: (String) -> Unit) {
        val info = _updateState.value.updateInfo ?: return
        if (!appUpdateManager.canRequestPackageInstalls()) {
            onToast("Allow 'Install unknown apps' for OMAKO ASMR, then tap again")
            appUpdateManager.openInstallPermissionSettings()
            return
        }
        viewModelScope.launch {
            _updateState.update { it.copy(isDownloading = true, downloadProgress = 0f, error = null) }
            appUpdateManager.downloadApk(info.apkDownloadUrl) { prog ->
                _updateState.update { it.copy(downloadProgress = prog) }
            }.onSuccess { apkFile ->
                _updateState.update { it.copy(isDownloading = false, downloadProgress = 1f) }
                appUpdateManager.installApk(apkFile)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "APK download failed"
                _updateState.update { it.copy(isDownloading = false, error = msg) }
                onToast(msg)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onToast: (String) -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val palette = LocalOmakoPalette.current
    val config by viewModel.configFlow.collectAsState(initial = AppConfig())
    val coverCacheMb by viewModel.coverCacheMb.collectAsState()
    val lrcCacheMb by viewModel.lrcCacheMb.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var pendingOverlayEnable by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && pendingOverlayEnable) {
                pendingOverlayEnable = false
                if (Settings.canDrawOverlays(context)) {
                    viewModel.setFloatingLyricsEnabled(true)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var serverUrlInput by remember(config.serverUrl) { mutableStateOf(config.serverUrl) }
    var usernameInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var jwtInput by remember { mutableStateOf("") }
    var showServerDialog by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            viewModel.setDownloadsTreeUri(uri.toString())
            onToast("Downloads folder updated")
        }
    }

    val exportConfigLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.exportConfigBackup(uri, context.contentResolver, onToast)
        }
    }

    val importConfigLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importConfigBackup(uri, context.contentResolver, onToast)
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            containerColor = palette.bgElevated,
            title = { Text("Set 4-Digit PIN", color = palette.textPrimary) },
            text = {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 4) pinInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("4-Digit PIN") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (pinInput.length == 4) {
                            viewModel.setPin(pinInput, onToast)
                            pinInput = ""
                            showPinDialog = false
                        }
                    }
                ) { Text("Save", color = palette.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("Cancel", color = palette.textSecondary) }
            }
        )
    }

    if (showServerDialog) {
        AlertDialog(
            onDismissRequest = { showServerDialog = false },
            containerColor = palette.bgElevated,
            title = { Text("Server Kikoeru", color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = serverUrlInput,
                        onValueChange = { serverUrlInput = it },
                        label = { Text("Server URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "asmr-200" to "https://api.asmr-200.com",
                            "asmr-100" to "https://api.asmr-100.com",
                            "asmr-300" to "https://api.asmr-300.com"
                        ).forEach { (label, mirrorUrl) ->
                            val active = serverUrlInput.equals(mirrorUrl, ignoreCase = true)
                            Surface(
                                color = if (active) palette.accentDim else palette.bgSurface,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { serverUrlInput = mirrorUrl }
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) palette.accent else palette.textSecondary,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.saveServerUrl(serverUrlInput, onToast)
                    showServerDialog = false
                }) { Text("Save", color = palette.accent) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        serverUrlInput = AppConfig.DEFAULT_SERVER_URL
                        viewModel.saveServerUrl(AppConfig.DEFAULT_SERVER_URL, onToast)
                        showServerDialog = false
                    }) { Text("Default", color = palette.textSecondary) }
                    TextButton(onClick = { showServerDialog = false }) { Text("Cancel", color = palette.textSecondary) }
                }
            }
        )
    }

    if (showAccountDialog) {
        val signedIn = config.authToken.isNotBlank() || config.serverCookie.isNotBlank()
        AlertDialog(
            onDismissRequest = { showAccountDialog = false },
            containerColor = palette.bgElevated,
            title = { Text(if (signedIn) "Account" else "Sign In", color = palette.textPrimary) },
            text = {
                if (signedIn) {
                    Text(
                        text = "Signed in as ${config.username.ifBlank { "Authenticated" }}.\nDo you want to sign out?",
                        color = palette.textSecondary,
                        fontSize = 13.sp
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = usernameInput,
                            onValueChange = { usernameInput = it },
                            label = { Text("Username") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = { passwordInput = it },
                            label = { Text("Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = jwtInput,
                            onValueChange = { jwtInput = it },
                            label = { Text("Or Paste JWT Token") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                if (signedIn) {
                    TextButton(onClick = {
                        viewModel.logout(onToast)
                        showAccountDialog = false
                    }) { Text("Logout", color = palette.danger) }
                } else {
                    TextButton(onClick = {
                        if (jwtInput.isNotBlank() && usernameInput.isBlank()) {
                            viewModel.loginWithToken(jwtInput, onToast)
                        } else {
                            viewModel.login(usernameInput, passwordInput, onToast)
                        }
                        showAccountDialog = false
                    }) { Text("Sign In", color = palette.accent) }
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccountDialog = false }) { Text("Cancel", color = palette.textSecondary) }
            }
        )
    }

    if (showThemeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showThemeSheet = false },
            containerColor = palette.bgElevated
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Theme (${OmakoPalettes.all.size} Dark Palettes)",
                    color = palette.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                OmakoPalettes.all.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { pal ->
                            val selected = config.themeKey == pal.key
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(pal.bgSurface)
                                    .border(1.5.dp, if (selected) pal.accent else Color.Transparent, RoundedCornerShape(12.dp))
                                    .clickable {
                                        viewModel.updateConfig { it.copy(themeKey = pal.key) }
                                        showThemeSheet = false
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.size(13.dp).clip(CircleShape).background(pal.accent))
                                Spacer(Modifier.width(4.dp))
                                Box(modifier = Modifier.size(13.dp).clip(CircleShape).background(pal.accentDuo))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = pal.displayName,
                                    color = pal.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 2
                                )
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }

    Scaffold(
        containerColor = palette.bgMain,
        topBar = {
            TopAppBar(
                title = { Text("Settings", color = palette.textPrimary, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.bgMain)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Server & Account
            val signedIn = config.authToken.isNotBlank() || config.serverCookie.isNotBlank()
            SettingsSectionCard("Server & Account") {
                SettingsActionRow(
                    title = "Kikoeru Server",
                    subtitle = config.serverUrl,
                    onClick = {
                        serverUrlInput = config.serverUrl
                        showServerDialog = true
                    }
                )
                SettingsHairlineDivider()
                SettingsActionRow(
                    title = "Account",
                    subtitle = if (signedIn) "Signed in as ${config.username.ifBlank { "Authenticated" }}" else "Not signed in — tap to sign in",
                    subtitleColor = if (signedIn) palette.success else palette.textSecondary,
                    onClick = { showAccountDialog = true }
                )
            }

            // Appearance & Playback
            val activePalette = OmakoPalettes.byKey(config.themeKey)
            SettingsSectionCard("Appearance & Playback") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showThemeSheet = true }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Theme Palette", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(activePalette.displayName, color = palette.textSecondary, fontSize = 12.sp)
                    }
                    Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(activePalette.accent))
                    Spacer(Modifier.width(4.dp))
                    Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(activePalette.accentDuo))
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(18.dp))
                }
                SettingsHairlineDivider()
                SettingsPillSelectorRow(
                    label = "UI Language",
                    options = listOf("en" to "English", "id" to "Indonesia"),
                    selectedKey = config.uiLanguage,
                    onSelect = { code -> viewModel.updateConfig { it.copy(uiLanguage = code) } }
                )
                SettingsHairlineDivider()
                SettingsPillSelectorRow(
                    label = "Seek Step",
                    options = listOf("5" to "5s", "10" to "10s", "15" to "15s", "30" to "30s"),
                    selectedKey = config.seekStepSeconds.toString(),
                    onSelect = { sec -> viewModel.updateConfig { it.copy(seekStepSeconds = sec.toIntOrNull() ?: 10) } }
                )
                SettingsHairlineDivider()
                SettingsPillSelectorRow(
                    label = "Subtitle Target",
                    options = listOf("off" to "Off", "id" to "ID", "en" to "EN"),
                    selectedKey = config.subtitleTranslateTarget,
                    onSelect = { code -> viewModel.updateConfig { it.copy(subtitleTranslateTarget = code) } }
                )
                SettingsHairlineDivider()
                SettingsSwitch("Translate Titles by Default", config.translateTitlesDefault) { v ->
                    viewModel.updateConfig { it.copy(translateTitlesDefault = v) }
                }
                SettingsHairlineDivider()
                SettingsSwitch("Translate File Tree by Default", config.translateTreeDefault) { v ->
                    viewModel.updateConfig { it.copy(translateTreeDefault = v) }
                }
                SettingsHairlineDivider()
                SettingsSwitch("Floating Desktop Lyrics", config.floatingLyricsEnabled) { enabled ->
                    if (enabled && !Settings.canDrawOverlays(context)) {
                        pendingOverlayEnable = true
                        FloatingLyricOverlayService.requestOverlayPermission(context)
                        onToast("Grant 'Display over other apps' permission")
                    } else {
                        viewModel.setFloatingLyricsEnabled(enabled)
                    }
                }
            }

            // Storage & Downloads
            SettingsSectionCard("Storage & Downloads") {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Downloads Folder", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(
                        text = if (config.downloadsTreeUri.isBlank()) "Default: ${viewModel.defaultDownloadsPath()}"
                        else "SAF: ${config.downloadsTreeUri}",
                        color = palette.textSecondary,
                        fontSize = 12.sp
                    )
                    if (config.downloadsTreeUri.isBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Text(
                            text = "Tip (Android 11+): Use 'Pick Folder (SAF)' so .lrc files edited by external apps stay readable.",
                            color = palette.warning,
                            fontSize = 11.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { safLauncher.launch(null) },
                            shape = RoundedCornerShape(20.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.bgMain)
                        ) { Text("Pick Folder (SAF)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                        TextButton(
                            onClick = {
                                viewModel.setDownloadsTreeUri("")
                                onToast("Reset to default Downloads folder")
                            }
                        ) { Text("Reset", color = palette.textSecondary, fontSize = 12.sp) }
                        TextButton(
                            onClick = {
                                val targetUri = if (config.downloadsTreeUri.isNotBlank()) {
                                    Uri.parse(config.downloadsTreeUri)
                                } else {
                                    Uri.fromFile(java.io.File(viewModel.defaultDownloadsPath()))
                                }
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(targetUri, "resource/folder")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                runCatching { context.startActivity(intent) }
                                    .onFailure { onToast("Path: ${viewModel.defaultDownloadsPath()}") }
                            }
                        ) { Text("Open", color = palette.accent, fontSize = 12.sp) }
                    }
                }
                SettingsHairlineDivider()
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Parallel Downloads", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("${config.parallelDownloads}", color = palette.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = config.parallelDownloads.toFloat(),
                        onValueChange = { v -> viewModel.updateConfig { it.copy(parallelDownloads = v.roundToInt().coerceIn(1, 6)) } },
                        valueRange = 1f..6f,
                        steps = 4,
                        colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
                    )
                }
                SettingsHairlineDivider()
                SettingsActionRow(
                    title = "Clear Cover Cache",
                    subtitle = "%.1f MB cached".format(coverCacheMb),
                    trailingLabel = "Clear",
                    trailingColor = palette.accent,
                    onClick = { viewModel.clearCoverCache(onToast) }
                )
                SettingsHairlineDivider()
                SettingsActionRow(
                    title = "Clear Subtitle Cache",
                    subtitle = "%.1f MB cached".format(lrcCacheMb),
                    trailingLabel = "Clear",
                    trailingColor = palette.accent,
                    onClick = { viewModel.clearSubtitleCache(onToast) }
                )
            }

            // Privacy & Security
            SettingsSectionCard("Privacy & App Lock") {
                SettingsSwitch("Blur Covers", config.blurCovers) { v ->
                    viewModel.updateConfig { it.copy(blurCovers = v) }
                }
                SettingsHairlineDivider()
                SettingsActionRow(
                    title = if (config.pinHash.isBlank()) "Set 4-Digit PIN" else "Change 4-Digit PIN",
                    subtitle = if (config.pinHash.isBlank()) "App lock disabled" else "PIN lock active",
                    subtitleColor = if (config.pinHash.isBlank()) palette.textSecondary else palette.success,
                    onClick = { showPinDialog = true }
                )
                if (config.pinHash.isNotBlank()) {
                    SettingsHairlineDivider()
                    SettingsActionRow(
                        title = "Remove PIN Lock",
                        subtitle = "Disable 4-digit lock screen",
                        trailingLabel = "Remove",
                        trailingColor = palette.danger,
                        onClick = { viewModel.clearPin(onToast) }
                    )
                    SettingsHairlineDivider()
                    SettingsSwitch("Auto-Lock in Background", config.autoLockOnBackground) { v ->
                        viewModel.updateConfig { it.copy(autoLockOnBackground = v) }
                    }
                    SettingsHairlineDivider()
                    SettingsSwitch("Pause Playback on Lock", config.pauseOnLock) { v ->
                        viewModel.updateConfig { it.copy(pauseOnLock = v) }
                    }
                }
            }

            // Config Backup & Restore
            SettingsSectionCard("Backup & Restore") {
                SettingsActionRow(
                    title = "Export Config Backup",
                    subtitle = "Save server, login, theme, FX presets & history as JSON",
                    onClick = { exportConfigLauncher.launch("omako-asmr-backup.json") }
                )
                SettingsHairlineDivider()
                SettingsActionRow(
                    title = "Import Config Backup",
                    subtitle = "Restore from a saved backup JSON file",
                    onClick = { importConfigLauncher.launch(arrayOf("application/json", "*/*")) }
                )
            }

            // App Update (GitHub Nightly)
            SettingsSectionCard("App Update (GitHub Nightly)") {
                SettingsSwitch("Auto-check Update (Daily)", config.autoCheckUpdate) { v ->
                    viewModel.updateConfig { it.copy(autoCheckUpdate = v) }
                }
                SettingsHairlineDivider()
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Installed: ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})",
                        color = palette.textSecondary,
                        fontSize = 12.sp
                    )

                    updateState.updateInfo?.let { info ->
                        val sizeMb = info.apkSizeBytes / (1024.0 * 1024.0)
                        val shortSha = info.remoteCommitSha?.take(7) ?: info.tagName
                        Text(
                            text = if (info.isUpdateAvailable) {
                                "Update ready: $shortSha (%.1f MB)".format(sizeMb)
                            } else {
                                "Latest nightly: $shortSha (%.1f MB) — Up to date".format(sizeMb)
                            },
                            color = if (info.isUpdateAvailable) palette.success else palette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    updateState.error?.let { err ->
                        Text(err, color = palette.danger, fontSize = 12.sp)
                    }

                    if (updateState.isDownloading) {
                        LinearProgressIndicator(
                            progress = { updateState.downloadProgress },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = palette.accent,
                            trackColor = palette.border
                        )
                        Text(
                            text = "Downloading APK... ${(updateState.downloadProgress * 100).roundToInt()}%",
                            color = palette.accent,
                            fontSize = 11.sp
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.checkForUpdate(onToast) },
                            enabled = !updateState.isChecking && !updateState.isDownloading,
                            shape = RoundedCornerShape(20.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.bgElevated, contentColor = palette.accent),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (updateState.isChecking) "Checking..." else "Check Update", fontSize = 12.sp)
                        }

                        val info = updateState.updateInfo
                        if (info != null) {
                            Button(
                                onClick = { viewModel.downloadAndInstallUpdate(onToast) },
                                enabled = !updateState.isDownloading,
                                shape = RoundedCornerShape(20.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.bgMain),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (info.isUpdateAvailable) "Download & Install" else "Reinstall APK",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalOmakoPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            color = palette.accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        Surface(
            color = palette.bgSurface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsHairlineDivider() {
    val palette = LocalOmakoPalette.current
    HorizontalDivider(
        color = palette.border.copy(alpha = 0.35f),
        thickness = 0.5.dp,
        modifier = Modifier.padding(horizontal = 14.dp)
    )
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    subtitleColor: androidx.compose.ui.graphics.Color? = null,
    trailingLabel: String? = null,
    trailingColor: androidx.compose.ui.graphics.Color? = null,
    onClick: () -> Unit
) {
    val palette = LocalOmakoPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                color = subtitleColor ?: palette.textSecondary,
                fontSize = 12.sp,
                maxLines = 2
            )
        }
        if (trailingLabel != null) {
            Text(
                text = trailingLabel,
                color = trailingColor ?: palette.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        } else {
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SettingsPillSelectorRow(
    label: String,
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit
) {
    val palette = LocalOmakoPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        options.forEach { (code, title) ->
            val sel = selectedKey == code
            Surface(
                color = if (sel) palette.accentDim else palette.bgElevated,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelect(code) }
            ) {
                Text(
                    text = title,
                    color = if (sel) palette.accent else palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingsSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val palette = LocalOmakoPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = palette.bgMain, checkedTrackColor = palette.accent)
        )
    }
}
