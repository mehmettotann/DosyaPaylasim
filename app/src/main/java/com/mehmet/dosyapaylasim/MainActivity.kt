package com.mehmet.dosyapaylasim

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.mehmet.dosyapaylasim.data.AppPrefs
import com.mehmet.dosyapaylasim.data.SavedSettings
import com.mehmet.dosyapaylasim.data.StorageMode
import com.mehmet.dosyapaylasim.service.ActivityLogEntry
import com.mehmet.dosyapaylasim.service.FileShareService
import com.mehmet.dosyapaylasim.service.ServerStateHolder
import com.mehmet.dosyapaylasim.service.ServerUiState
import com.mehmet.dosyapaylasim.storage.DirectFileStorageProvider
import com.mehmet.dosyapaylasim.storage.SafStorageProvider
import com.mehmet.dosyapaylasim.storage.ShareStorageProvider
import com.mehmet.dosyapaylasim.ui.FileBrowserScreen
import com.mehmet.dosyapaylasim.ui.theme.DosyaPaylasimTheme
import com.mehmet.dosyapaylasim.util.NetworkUtils
import com.mehmet.dosyapaylasim.util.QrCodeGenerator

class MainActivity : ComponentActivity() {

    private lateinit var prefs: AppPrefs
    private var settingsState = mutableStateOf(SavedSettings())
    private var folderDisplayState = mutableStateOf<String?>(null)
    private var storageProviderState = mutableStateOf<ShareStorageProvider?>(null)
    private var pendingStartAfterPermission = false

    private val folderPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { contentResolver.takePersistableUriPermission(uri, flags) }
            prefs.saveSafUri(uri)
            reloadSettings()
            Toast.makeText(this, "Klasör seçildi", Toast.LENGTH_SHORT).show()
            if (pendingStartAfterPermission) {
                pendingStartAfterPermission = false
                startSharingWithChecks()
            }
        }
    }

    private val notificationPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        // Proceed starting even if user denied notifications
        FileShareService.start(this)
    }

    private val legacyStoragePermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.values.all { it }
        if (granted) {
            prefs.saveDirectDownloadsMode()
            reloadSettings()
            Toast.makeText(this, "İndirilenler klasörü seçildi", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Depolama izni verilmedi", Toast.LENGTH_SHORT).show()
        }
    }

    private val allFilesAccessLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (hasDirectDownloadsAccess()) {
            prefs.saveDirectDownloadsMode()
            reloadSettings()
            Toast.makeText(this, "İndirilenler (Downloads) klasörü hazır", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Tüm dosyalara erişim izni verilmedi", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        prefs = AppPrefs(this)
        reloadSettings()

        setContent {
            DosyaPaylasimTheme {
                val serverState by ServerStateHolder.state.collectAsState()
                val settings by settingsState
                val folderDisplay by folderDisplayState
                val storageProvider by storageProviderState

                MainScreen(
                    serverState = serverState,
                    settings = settings,
                    selectedFolderLabel = folderDisplay,
                    storageProvider = storageProvider,
                    onToggleServer = {
                        if (serverState.isRunning) {
                            FileShareService.stop(this)
                        } else {
                            startSharingWithChecks()
                        }
                    },
                    onPickSafFolder = {
                        pendingStartAfterPermission = false
                        folderPickerLauncher.launch(null)
                    },
                    onSelectDirectDownloads = {
                        requestDirectDownloadsAccess()
                    },
                    onTogglePin = { enabled ->
                        prefs.savePinEnabled(enabled)
                        reloadSettings()
                        ServerStateHolder.setPinEnabled(enabled)
                    },
                    onPortChange = { newPort ->
                        prefs.savePort(newPort)
                        reloadSettings()
                    },
                    onRegeneratePin = { ServerStateHolder.regeneratePin() },
                    onRevokeAllSessions = { ServerStateHolder.revokeAllSessions() },
                    onRefreshIp = { ServerStateHolder.refreshIp() },
                    onDismissError = { ServerStateHolder.clearError() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        reloadSettings()
        if (ServerStateHolder.state.value.isRunning) {
            ServerStateHolder.refreshIp()
        }
    }

    private fun reloadSettings() {
        val loaded = prefs.load()
        settingsState.value = loaded
        val provider = resolveStorageProvider(loaded)
        storageProviderState.value = provider
        folderDisplayState.value = provider?.displayName()
        if (!ServerStateHolder.state.value.isRunning) {
            ServerStateHolder.update {
                it.copy(port = loaded.port, pinEnabled = loaded.pinEnabled)
            }
        }
    }

    private fun resolveStorageProvider(settings: SavedSettings): ShareStorageProvider? {
        return when (settings.storageMode) {
            StorageMode.DIRECT_DOWNLOADS -> {
                if (!hasDirectDownloadsAccess()) return null
                val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val provider = DirectFileStorageProvider(downloads, "İndirilenler (Downloads)")
                if (provider.isAccessible()) provider else null
            }
            StorageMode.SAF -> {
                val uriStr = settings.safTreeUri ?: return null
                val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return null
                val provider = SafStorageProvider(this, uri)
                if (provider.isAccessible()) provider else null
            }
        }
    }

    private fun hasDirectDownloadsAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestDirectDownloadsAccess() {
        if (hasDirectDownloadsAccess()) {
            prefs.saveDirectDownloadsMode()
            reloadSettings()
            Toast.makeText(this, "Doğrudan İndirilenler klasörü seçildi", Toast.LENGTH_SHORT).show()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:$packageName")
            }
            val fallback = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            allFilesAccessLauncher.launch(
                if (intent.resolveActivity(packageManager) != null) intent else fallback
            )
        } else {
            legacyStoragePermLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
        }
    }

    private fun startSharingWithChecks() {
        ServerStateHolder.clearError()
        if (folderDisplayState.value == null) {
            Toast.makeText(this, "Önce paylaşılacak klasörü seçin", Toast.LENGTH_LONG).show()
            pendingStartAfterPermission = true
            folderPickerLauncher.launch(null)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }

        FileShareService.start(this)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen(
    serverState: ServerUiState,
    settings: SavedSettings,
    selectedFolderLabel: String?,
    storageProvider: ShareStorageProvider?,
    onToggleServer: () -> Unit,
    onPickSafFolder: () -> Unit,
    onSelectDirectDownloads: () -> Unit,
    onTogglePin: (Boolean) -> Unit,
    onPortChange: (Int) -> Unit,
    onRegeneratePin: () -> Unit,
    onRevokeAllSessions: () -> Unit,
    onRefreshIp: () -> Unit,
    onDismissError: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showLargeQr by remember { mutableStateOf(false) }
    var portInput by remember(settings.port) { mutableStateOf(settings.port.toString()) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = if (selectedTab == 0) "Dosya Paylaşım" else "Klasör İçeriği",
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Rounded.Wifi, contentDescription = null) },
                    label = { Text("Paylaşım") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                    label = { Text("Dosyalar") }
                )
            }
        }
    ) { innerPadding ->
        if (selectedTab == 1) {
            FileBrowserScreen(
                storageProvider = storageProvider,
                onPickSafFolder = onPickSafFolder,
                onSelectDirectDownloads = onSelectDirectDownloads,
                modifier = Modifier.padding(innerPadding)
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Error banner
                AnimatedVisibility(visible = serverState.errorMessage != null) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = serverState.errorMessage.orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onDismissError) {
                                Text("Tamam")
                            }
                        }
                    }
                }

                // 1. Master Start / Stop Card
                StatusControlCard(
                    isRunning = serverState.isRunning,
                    folderLabel = selectedFolderLabel,
                    onToggleServer = onToggleServer
                )

                // 2. Active Connection + One-Time PIN + QR Code Card
                AnimatedVisibility(visible = serverState.isRunning) {
                    ConnectionAndQrCard(
                        serverState = serverState,
                        onCopyUrl = { url -> copyToClipboard(context, "Sunucu Adresi", url) },
                        onShareUrl = { url -> shareText(context, url) },
                        onRegeneratePin = onRegeneratePin,
                        onRevokeAllSessions = onRevokeAllSessions,
                        onRefreshIp = onRefreshIp,
                        onOpenLargeQr = { showLargeQr = true }
                    )
                }

                // 3. Shared Folder Selection Card
                FolderSelectionCard(
                    isRunning = serverState.isRunning,
                    selectedFolderLabel = selectedFolderLabel,
                    storageMode = settings.storageMode,
                    onPickSafFolder = onPickSafFolder,
                    onSelectDirectDownloads = onSelectDirectDownloads,
                    onOpenFilesTab = { selectedTab = 1 }
                )

                // 4. Security & Port Settings Card
                SettingsCard(
                    isRunning = serverState.isRunning,
                    pinEnabled = settings.pinEnabled,
                    portText = portInput,
                    onTogglePin = onTogglePin,
                    onPortTextChange = { text ->
                        val digits = text.filter { it.isDigit() }.take(5)
                        portInput = digits
                        val parsed = digits.toIntOrNull()
                        if (parsed != null && parsed in 1024..65535) {
                            onPortChange(parsed)
                        }
                    }
                )

                // 5. Activity Log Card
                if (serverState.logs.isNotEmpty()) {
                    ActivityLogCard(logs = serverState.logs)
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showLargeQr && serverState.qrUrl != null) {
        LargeQrDialog(
            qrUrl = serverState.qrUrl!!,
            baseUrl = serverState.baseUrl.orEmpty(),
            pin = if (serverState.pinEnabled) serverState.currentPin else null,
            onDismiss = { showLargeQr = false }
        )
    }
}

@Composable
private fun StatusControlCard(
    isRunning: Boolean,
    folderLabel: String?,
    onToggleServer: () -> Unit
) {
    val activeColor = Color(0xFF10B981)
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(if (isRunning) activeColor else inactiveColor.copy(alpha = 0.4f))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isRunning) "Paylaşım Aktif" else "Paylaşım Kapalı",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            isRunning -> "Aynı Wi-Fi veya hotspot ağındaki cihazlar bağlanabilir."
                            folderLabel != null -> "Hazır klasör: $folderLabel"
                            else -> "Başlamak için aşağıdan bir klasör seçin."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = onToggleServer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = if (isRunning) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = Color.White
                    )
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Icon(
                    imageVector = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isRunning) "Paylaşımı Durdur" else "Paylaşımı Başlat",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ConnectionAndQrCard(
    serverState: ServerUiState,
    onCopyUrl: (String) -> Unit,
    onShareUrl: (String) -> Unit,
    onRegeneratePin: () -> Unit,
    onRevokeAllSessions: () -> Unit,
    onRefreshIp: () -> Unit,
    onOpenLargeQr: () -> Unit
) {
    val baseUrl = serverState.baseUrl
    val qrUrl = serverState.qrUrl
    val qrBitmap = remember(qrUrl) {
        qrUrl?.let { QrCodeGenerator.generate(it, 520) }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Address header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Wifi,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Bağlantı Bilgileri",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onRefreshIp) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "IP Yenile")
                }
            }

            if (baseUrl == null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.1f)
                ) {
                    Text(
                        text = "Yerel Wi-Fi IP adresi bulunamadı. Telefonu bir Wi-Fi ağına bağlayın veya Mobil Erişim Noktası (Hotspot) açıp yenile butonuna basın.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                // URL Box
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Tarayıcı Adresi",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = baseUrl,
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = { onCopyUrl(baseUrl) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Kopyala")
                            }
                            OutlinedButton(
                                onClick = { onShareUrl(baseUrl) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Paylaş")
                            }
                        }
                    }
                }

                // One-Time PIN Box
                if (serverState.pinEnabled) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Tek Seferlik PIN Kodu",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = NetworkUtils.formatPin(serverState.currentPin),
                                fontSize = 34.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 4.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Bir cihaz giriş yaptığında güvenlik için yeni PIN otomatik üretilir.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(onClick = onRegeneratePin) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Yeni PIN")
                                }
                                if (serverState.activeSessions > 0) {
                                    OutlinedButton(
                                        onClick = onRevokeAllSessions,
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        )
                                    ) {
                                        Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Kes (${serverState.activeSessions})")
                                    }
                                }
                            }
                        }
                    }
                }

                // QR Code Box
                if (qrBitmap != null) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "QR Kod ile Hızlı Bağlantı",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White,
                            shadowElevation = 2.dp,
                            modifier = Modifier.clickable { onOpenLargeQr() }
                        ) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "Bağlantı QR Kodu",
                                modifier = Modifier
                                    .size(210.dp)
                                    .padding(12.dp)
                            )
                        }
                        Text(
                            text = if (serverState.pinEnabled) {
                                "Diğer telefondan okutunca PIN girmeden tek seferlik bağlanır. Büyütmek için dokunun."
                            } else {
                                "Diğer telefondan okutarak doğrudan açabilirsiniz. Büyütmek için dokunun."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderSelectionCard(
    isRunning: Boolean,
    selectedFolderLabel: String?,
    storageMode: StorageMode,
    onPickSafFolder: () -> Unit,
    onSelectDirectDownloads: () -> Unit,
    onOpenFilesTab: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Paylaşılacak Klasör",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (selectedFolderLabel != null) {
                    TextButton(onClick = onOpenFilesTab) {
                        Text("İçeriği Gör")
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = selectedFolderLabel ?: "Henüz klasör seçilmedi",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = when {
                                selectedFolderLabel == null -> "Aşağıdan klasör seçerek izin verin."
                                storageMode == StorageMode.DIRECT_DOWNLOADS -> "Doğrudan İndirilenler klasörü paylaşılıyor"
                                else -> "Seçilen özel klasör (Güvenli Android erişimi)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onPickSafFolder,
                    enabled = !isRunning,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Klasör Seç")
                }
                OutlinedButton(
                    onClick = onSelectDirectDownloads,
                    enabled = !isRunning,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Downloads")
                }
            }

            if (isRunning) {
                Text(
                    text = "Klasörü değiştirmek için önce paylaşımı durdurun.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(
    isRunning: Boolean,
    pinEnabled: Boolean,
    portText: String,
    onTogglePin: (Boolean) -> Unit,
    onPortTextChange: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Güvenlik ve Ayarlar",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tek Seferlik PIN Koruması",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Her bağlantı için 6 haneli tek kullanımlık PIN ister",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = pinEnabled,
                    onCheckedChange = onTogglePin
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            OutlinedTextField(
                value = portText,
                onValueChange = onPortTextChange,
                enabled = !isRunning,
                label = { Text("Port Numarası (Varsayılan: 8890)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                supportingText = {
                    Text(
                        if (isRunning) "Portu değiştirmek için paylaşımı durdurun."
                        else "1024 - 65535 arası bir değer girin."
                    )
                }
            )
        }
    }
}

@Composable
private fun ActivityLogCard(logs: List<ActivityLogEntry>) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Son Hareketler",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            logs.take(12).forEach { entry ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = entry.timestamp,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = entry.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun LargeQrDialog(
    qrUrl: String,
    baseUrl: String,
    pin: String?,
    onDismiss: () -> Unit
) {
    val bmp = remember(qrUrl) { QrCodeGenerator.generate(qrUrl, 760) }
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "QR Kodu Okutun",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A)
                )
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Büyük QR Kod",
                        modifier = Modifier.size(270.dp)
                    )
                }
                Text(
                    text = baseUrl,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF0F766E)
                )
                if (!pin.isNullOrBlank()) {
                    Text(
                        text = "PIN: ${NetworkUtils.formatPin(pin)}",
                        fontSize = 20.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F172A)
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Kapat")
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "Adres kopyalandı", Toast.LENGTH_SHORT).show()
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Bağlantıyı Paylaş"))
}
