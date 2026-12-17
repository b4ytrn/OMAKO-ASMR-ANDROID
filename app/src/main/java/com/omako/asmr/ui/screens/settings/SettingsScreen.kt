package com.omako.asmr.ui.screens.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.omako.asmr.core.config.AppConfig
import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.security.AppLockManager
import com.omako.asmr.core.storage.StoragePathResolver
import com.omako.asmr.core.theme.LocalOmakoPalette
import com.omako.asmr.core.theme.OmakoPalettes
import com.omako.asmr.data.repository.AuthRepository
import com.omako.asmr.data.repository.OfflineScannerRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val configRepository: ConfigRepository,
    private val authRepository: AuthRepository,
    private val appLockManager: AppLockManager,
    private val storagePathResolver: StoragePathResolver,
    private val offlineScannerRepository: OfflineScannerRepository
) : ViewModel() {

    val configFlow = configRepository.configFlow

    private val _coverCacheMb = MutableStateFlow(0.0)
    val coverCacheMb: StateFlow<Double> = _coverCacheMb.asStateFlow()

    private val _lrcCacheMb = MutableStateFlow(0.0)
    val lrcCacheMb: StateFlow<Double> = _lrcCacheMb.asStateFlow()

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
    val context = LocalContext.current

    var serverUrlInput by remember(config.serverUrl) { mutableStateOf(config.serverUrl) }
    var usernameInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var jwtInput by remember { mutableStateOf("") }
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
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.bgSidebar)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Server & Account
            SectionHeader("Server & Account")
            OutlinedTextField(
                value = serverUrlInput,
                onValueChange = { serverUrlInput = it },
                label = { Text("Kikoeru Server URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.saveServerUrl(serverUrlInput, onToast) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.bgMain)
                ) { Text("Save URL") }
                OutlinedButton(
                    onClick = {
                        serverUrlInput = AppConfig.DEFAULT_SERVER_URL
                        viewModel.saveServerUrl(AppConfig.DEFAULT_SERVER_URL, onToast)
                    }
                ) { Text("Reset Default", color = palette.textPrimary) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "asmr-200" to "https://api.asmr-200.com",
                    "asmr-100" to "https://api.asmr-100.com",
                    "asmr-300" to "https://api.asmr-300.com"
                ).forEach { (label, mirrorUrl) ->
                    val active = config.serverUrl.equals(mirrorUrl, ignoreCase = true)
                    Surface(
                        color = if (active) palette.accentDim else palette.bgSurface,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .border(1.dp, if (active) palette.accent else palette.border, RoundedCornerShape(8.dp))
                            .clickable {
                                serverUrlInput = mirrorUrl
                                viewModel.saveServerUrl(mirrorUrl, onToast)
                            }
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

            if (config.authToken.isNotBlank() || config.serverCookie.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.bgSurface)
                        .border(1.dp, palette.success, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Signed in: ${config.username.ifBlank { "Authenticated" }}",
                        color = palette.success,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = { viewModel.logout(onToast) }) {
                        Text("Logout", color = palette.danger)
                    }
                }
            } else {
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
                Button(
                    onClick = { viewModel.login(usernameInput, passwordInput, onToast) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.bgMain),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Sign In") }

                OutlinedTextField(
                    value = jwtInput,
                    onValueChange = { jwtInput = it },
                    label = { Text("Or Paste JWT Token") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { viewModel.loginWithToken(jwtInput, onToast) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Sign In with JWT", color = palette.accent) }
            }

            HorizontalDivider(color = palette.border)

            // Appearance: 11 Dark Themes
            SectionHeader("Theme (11 Dark Palettes)")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OmakoPalettes.all.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { pal ->
                            val selected = config.themeKey == pal.key
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(pal.bgSurface)
                                    .border(1.5.dp, if (selected) pal.accent else pal.border, RoundedCornerShape(10.dp))
                                    .clickable { viewModel.updateConfig { it.copy(themeKey = pal.key) } }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(pal.accent))
                                Spacer(Modifier.width(4.dp))
                                Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(pal.accentDuo))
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

            HorizontalDivider(color = palette.border)

            // Translation & Behavior
            SectionHeader("Language & Translation")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Subtitle Target:", color = palette.textSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                listOf("off" to "Off", "id" to "ID", "en" to "EN").forEach { (code, label) ->
                    val sel = config.subtitleTranslateTarget == code
                    Surface(
                        color = if (sel) palette.accentDim else palette.bgSurface,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .border(1.dp, if (sel) palette.accent else palette.border, RoundedCornerShape(8.dp))
                            .clickable { viewModel.updateConfig { it.copy(subtitleTranslateTarget = code) } }
                    ) {
                        Text(label, color = if (sel) palette.accent else palette.textPrimary, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                }
            }
            SettingsSwitch("Translate Titles by Default", config.translateTitlesDefault) { v ->
                viewModel.updateConfig { it.copy(translateTitlesDefault = v) }
            }
            SettingsSwitch("Translate File Tree by Default", config.translateTreeDefault) { v ->
                viewModel.updateConfig { it.copy(translateTreeDefault = v) }
            }

            HorizontalDivider(color = palette.border)

            // Storage & Downloads
            SectionHeader("Storage & Downloads")
            Text(
                text = if (config.downloadsTreeUri.isBlank()) "Default: ${viewModel.defaultDownloadsPath()}"
                else "SAF Folder: ${config.downloadsTreeUri}",
                color = palette.textSecondary,
                fontSize = 12.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { safLauncher.launch(null) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.bgMain)
                ) { Text("Pick Folder (SAF)") }
                OutlinedButton(
                    onClick = {
                        viewModel.setDownloadsTreeUri("")
                        onToast("Reset to default Downloads folder")
                    }
                ) { Text("Reset Default", color = palette.textPrimary) }
            }

            Text("Parallel Downloads: ${config.parallelDownloads}", color = palette.textPrimary, fontSize = 13.sp)
            Slider(
                value = config.parallelDownloads.toFloat(),
                onValueChange = { v -> viewModel.updateConfig { it.copy(parallelDownloads = v.roundToInt().coerceIn(1, 6)) } },
                valueRange = 1f..6f,
                steps = 4,
                colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { viewModel.clearCoverCache(onToast) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Clear Covers (%.1f MB)".format(coverCacheMb), color = palette.textPrimary, fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = { viewModel.clearSubtitleCache(onToast) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Clear Subs (%.1f MB)".format(lrcCacheMb), color = palette.textPrimary, fontSize = 11.sp)
                }
            }

            HorizontalDivider(color = palette.border)

            // Privacy & Security
            SectionHeader("Privacy & App Lock")
            SettingsSwitch("Blur Covers", config.blurCovers) { v ->
                viewModel.updateConfig { it.copy(blurCovers = v) }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { showPinDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.bgElevated, contentColor = palette.accent)
                ) {
                    Text(if (config.pinHash.isBlank()) "Set 4-Digit PIN" else "Change PIN")
                }
                if (config.pinHash.isNotBlank()) {
                    OutlinedButton(onClick = { viewModel.clearPin(onToast) }) {
                        Text("Remove PIN", color = palette.danger)
                    }
                }
            }

            if (config.pinHash.isNotBlank()) {
                SettingsSwitch("Auto-Lock in Background", config.autoLockOnBackground) { v ->
                    viewModel.updateConfig { it.copy(autoLockOnBackground = v) }
                }
                SettingsSwitch("Pause Playback on Lock", config.pauseOnLock) { v ->
                    viewModel.updateConfig { it.copy(pauseOnLock = v) }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    val palette = LocalOmakoPalette.current
    Text(title, color = palette.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun SettingsSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val palette = LocalOmakoPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = palette.textPrimary, fontSize = 13.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = palette.bgMain, checkedTrackColor = palette.accent)
        )
    }
}
