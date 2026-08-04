package mesh.tactical.android

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color.BLACK
import android.graphics.Color.WHITE
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.LocalActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import java.text.SimpleDateFormat
import java.io.File
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { TacticalMeshApp() }
    }
}

private val Night = androidx.compose.ui.graphics.Color(0xFF101410)
private val Panel = androidx.compose.ui.graphics.Color(0xFF1A211A)
private val TacticalGreen = androidx.compose.ui.graphics.Color(0xFF9BD67D)
private val Amber = androidx.compose.ui.graphics.Color(0xFFFFC857)
private val AlertRed = androidx.compose.ui.graphics.Color(0xFF9F201B)
private val HighContrastText = androidx.compose.ui.graphics.Color(0xFFF2F4F0)
private val RadarDark = androidx.compose.ui.graphics.Color(0xFF0E2A12)
private val RadarGrid = androidx.compose.ui.graphics.Color(0xFF4BD64B)
private val RadarPeerRed = androidx.compose.ui.graphics.Color(0xFFE11B22)

@Composable
private fun TacticalMeshApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE) }
    var callsign by remember { mutableStateOf(prefs.getString("callsign", "").orEmpty()) }
    MaterialTheme(colorScheme = darkColorScheme(
        primary = TacticalGreen,
        onPrimary = Night,
        secondary = Amber,
        onSecondary = Night,
        background = Night,
        onBackground = HighContrastText,
        surface = Panel,
        onSurface = HighContrastText,
        error = AlertRed,
        onError = androidx.compose.ui.graphics.Color.White,
    )) {
        Surface(Modifier.fillMaxSize()) {
            if (callsign.isBlank()) Onboarding {
                prefs.edit().putString("callsign", it).apply()
                callsign = it
            } else MeshHome(callsign, onCallsignChanged = { callsign = it })
        }
    }
}

@Composable
private fun Onboarding(onContinue: (String) -> Unit) {
    var value by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Icon(Icons.Default.Home, null, tint = TacticalGreen, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.app_name), fontSize = 30.sp, fontWeight = FontWeight.Black)
        Text(stringResource(R.string.app_tagline), color = TacticalGreen, fontSize = 18.sp)
        Spacer(Modifier.height(32.dp))
        Text(stringResource(R.string.onboarding_title), fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.onboarding_subtitle), color = androidx.compose.ui.graphics.Color.LightGray)
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = value,
            onValueChange = { value = it.take(32) },
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.onboarding_callsign_label)) },
            singleLine = true
        )
        Spacer(Modifier.height(16.dp))
        Button(
            { onContinue(value.trim()) },
            enabled = value.trim().isNotEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) {
            Text(stringResource(R.string.onboarding_create_node))
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.prototype_note), color = androidx.compose.ui.graphics.Color.Gray, fontSize = 12.sp)
    }
}

private enum class Tab { NETWORK, ALERTS, RADIO, CHAT, DEVICES }

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun MeshHome(callsign: String, onCallsignChanged: (String) -> Unit) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val runtime = remember { MeshRuntime(context.applicationContext, callsign) }
    val wifiDirectTransport = remember { WifiDirectTransport(context.applicationContext) }
    val state by runtime.state.collectAsState()
    val wifiDirectState by wifiDirectTransport.state.collectAsState()
    var tab by remember { mutableStateOf(Tab.NETWORK) }
    var selectedContactId by remember { mutableStateOf<String?>(null) }
    var showDeviceReadiness by remember { mutableStateOf(false) }
    var showRadar by remember { mutableStateOf(false) }
    var showMyQr by remember { mutableStateOf(false) }
    var scanPayload by remember { mutableStateOf("") }
    var scanResultMessage by remember { mutableStateOf<String?>(null) }
    var pendingChatMedia by remember { mutableStateOf<Pair<String, String>?>(null) }
    var audioPermissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var notificationPermissionGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val incomingRadioPlayers = remember { mutableStateListOf<MediaPlayer>() }
    val radioPermissions = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }.toTypedArray()
    }
    fun radioGranted(): Boolean = radioPermissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    val radioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        runtime.setPermissionsGranted(radioGranted())
    }
    val readinessPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        audioPermissionGranted = result[Manifest.permission.RECORD_AUDIO]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        notificationPermissionGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            result[Manifest.permission.POST_NOTIFICATIONS]
                ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
        } else {
            true
        }
        runtime.setPermissionsGranted(radioGranted())
    }
    val scanLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val raw = result.contents
        if (raw.isNullOrBlank()) return@rememberLauncherForActivityResult
        val success = runtime.proposePairing(raw) != null
        scanResultMessage = context.getString(if (success) R.string.pairing_searching else R.string.scan_invalid)
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scanLauncher.launch(ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt(context.getString(R.string.camera_scan_prompt))
            setBeepEnabled(false)
            setOrientationLocked(false)
        }) else scanResultMessage = context.getString(R.string.camera_permission_denied)
    }
    val readinessCameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) scanResultMessage = context.getString(R.string.camera_permission_denied)
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val request = pendingChatMedia
        pendingChatMedia = null
        if (uri == null || request == null) return@rememberLauncherForActivityResult
        val bytes = uriToCompressedImageBytes(context, uri)
        if (bytes == null) {
            scanResultMessage = context.getString(R.string.chat_image_too_large)
        } else if (!runtime.sendImageMessage(request.first, request.second, "image/jpeg", bytes)) {
            scanResultMessage = context.getString(R.string.chat_image_send_failed)
        }
    }
    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        val request = pendingChatMedia
        pendingChatMedia = null
        if (bitmap == null || request == null) return@rememberLauncherForActivityResult
        val bytes = bitmapToCompressedJpegBytes(bitmap)
        if (bytes == null) {
            scanResultMessage = context.getString(R.string.chat_image_too_large)
        } else if (!runtime.sendImageMessage(request.first, request.second, "image/jpeg", bytes)) {
            scanResultMessage = context.getString(R.string.chat_image_send_failed)
        }
    }
    val chatCameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            photoLauncher.launch(null)
        } else {
            pendingChatMedia = null
            scanResultMessage = context.getString(R.string.camera_permission_denied)
        }
    }
    val audioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        audioPermissionGranted = granted
        if (!granted) scanResultMessage = context.getString(R.string.radio_permission_denied)
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationPermissionGranted = granted || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
        if (!notificationPermissionGranted) scanResultMessage = context.getString(R.string.notification_permission_denied)
    }

    LaunchedEffect(runtime) { runtime.setPermissionsGranted(radioGranted()) }
    var wifiChannelTick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            wifiChannelTick = System.currentTimeMillis()
            delay(5_000L)
        }
    }
    val wifiChannelSnapshot = remember(wifiChannelTick) { context.currentWifiChannelSnapshot() }

    DisposableEffect(runtime) {
        onDispose { runtime.stop() }
    }
    DisposableEffect(wifiDirectTransport) {
        onDispose { wifiDirectTransport.close() }
    }
    DisposableEffect(Unit) {
        onDispose {
            incomingRadioPlayers.toList().forEach { runCatching { it.release() } }
            incomingRadioPlayers.clear()
        }
    }

    LaunchedEffect(state.incomingRadioPlayback?.id) {
        val playback = state.incomingRadioPlayback ?: return@LaunchedEffect
        playRadioBase64(context, playback.audioBase64, incomingRadioPlayers)
        runtime.clearIncomingRadioPlayback(playback.id)
    }

    val incomingAlert = state.incomingAlert
    SecureWindowEffect(enabled = state.stealthMode != StealthMode.OFF || tab == Tab.CHAT || showMyQr || incomingAlert != null)
    DisposableEffect(incomingAlert?.alertId) {
        val ringtone = incomingAlert?.sound?.takeUnless { it == AlertSoundType.SILENT }?.let { sound ->
            val type = when (sound) {
                AlertSoundType.ALARM -> RingtoneManager.TYPE_ALARM
                AlertSoundType.NOTIFICATION -> RingtoneManager.TYPE_NOTIFICATION
                AlertSoundType.RINGTONE -> RingtoneManager.TYPE_RINGTONE
                AlertSoundType.SILENT -> return@let null
            }
            val uri = RingtoneManager.getActualDefaultRingtoneUri(context, type) ?: RingtoneManager.getDefaultUri(type)
            RingtoneManager.getRingtone(context, uri)
        }
        incomingAlert?.sound?.let { maximizeAlertVolume(context, it) }
        ringtone?.play()
        onDispose { ringtone?.stop() }
    }

    if (incomingAlert != null) {
        AlertDialog(
            onDismissRequest = {},
            icon = { AlertTypeIcon(incomingAlert.icon, Modifier.size(54.dp), Amber) },
            title = { Text(incomingAlert.title, fontWeight = FontWeight.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(incomingAlert.message, fontSize = 18.sp)
                    Text(stringResource(R.string.alert_from, incomingAlert.senderCallsign), color = androidx.compose.ui.graphics.Color.LightGray)
                }
            },
            confirmButton = {
                Button(onClick = runtime::acceptIncomingAlert, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.alert_accept))
                }
            },
        )
    }

    if (state.pendingPairing != null) {
        AlertDialog(
            onDismissRequest = { runtime.rejectPairing() },
            title = { Text(stringResource(R.string.pairing_title)) },
            text = {
                val proposal = state.pendingPairing!!
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.pairing_desc))
                    Text(stringResource(R.string.pairing_peer, proposal.callsign), fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.pairing_address, proposal.address))
                    Text(stringResource(R.string.pairing_sas, proposal.sas))
                    Text(stringResource(R.string.pairing_sas_note))
                }
            },
            confirmButton = {
                TextButton(onClick = { runtime.acceptPairing(); scanResultMessage = context.getString(R.string.pairing_accepted) }) {
                    Text(stringResource(R.string.pairing_trust))
                }
            },
            dismissButton = {
                TextButton(onClick = { runtime.rejectPairing(); scanResultMessage = context.getString(R.string.pairing_rejected) }) {
                    Text(stringResource(R.string.pairing_reject))
                }
            }
        )
    }

    if (showMyQr) {
        QrDialog(payload = runtime.requestOwnPairingPayload(), onDismiss = { showMyQr = false })
    }

    LaunchedEffect(scanResultMessage) {
        val currentMessage = scanResultMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(currentMessage)
        scanResultMessage = null
    }

    if (showRadar) {
        RadarScreen(
            snapshot = state.radarSnapshot,
            onBack = { showRadar = false },
            onRadarActive = runtime::setRadarActive,
            onScopeChange = runtime::setRadarScope,
            onZoomChange = runtime::setRadarZoom,
        )
        return
    }

    Scaffold(
        modifier = Modifier.clearFocusOnTap(focusManager),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        EditableCallsignTitle(
                            callsign = state.callsign,
                            onSave = { value ->
                                context.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)
                                    .edit()
                                    .putString("callsign", value)
                                    .apply()
                                onCallsignChanged(value)
                                runtime.updateCallsign(value)
                            },
                        )
                        SignalLevelBar(state)
                        HeadsetHeaderIndicator()
                    }
                },
                actions = {
                    Text(
                        stringResource(
                            when {
                        state.activeLinks > 0 -> R.string.network_connected
                        state.stealthMode == StealthMode.PASSIVE && !state.stealthWakeActive -> R.string.stealth_passive_short
                        state.transportHealthy -> R.string.network_searching
                        else -> R.string.network_degraded
                            }
                        ),
                        color = if (state.activeLinks > 0) TacticalGreen else Amber,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = tab == Tab.NETWORK, onClick = { tab = Tab.NETWORK }, icon = { Icon(Icons.Default.Home, null) }, label = { Text(stringResource(R.string.tab_network)) })
                NavigationBarItem(selected = tab == Tab.ALERTS, onClick = { tab = Tab.ALERTS }, icon = { AlertTypeIcon(AlertIconType.AIR_RAID) }, label = { Text(stringResource(R.string.tab_alerts)) })
                NavigationBarItem(selected = tab == Tab.RADIO, onClick = { tab = Tab.RADIO }, icon = { Icon(Icons.Default.Send, null) }, label = { Text(stringResource(R.string.tab_radio)) })
                NavigationBarItem(selected = tab == Tab.CHAT, onClick = { tab = Tab.CHAT }, icon = { Icon(Icons.Default.Email, null) }, label = { Text(stringResource(R.string.tab_chat)) })
                NavigationBarItem(selected = tab == Tab.DEVICES, onClick = { tab = Tab.DEVICES }, icon = { Icon(Icons.Default.Person, null) }, label = { Text(stringResource(R.string.tab_nodes)) })
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (tab) {
                Tab.NETWORK -> NetworkScreen(
                    state = state,
                    wifiDirectState = wifiDirectState,
                    wifiChannelSnapshot = wifiChannelSnapshot,
                    onRequestPermissions = { radioPermissionLauncher.launch(radioPermissions) },
                    onRelayChange = runtime::setRelayEnabled,
                    onStealthModeChange = runtime::setStealthMode,
                    onOpenStealthWindow = runtime::openManualStealthWindow,
                )
                Tab.ALERTS -> AlertsScreen(
                    state = state,
                    onAdd = runtime::addAlertPreset,
                    onTrigger = runtime::triggerAlert,
                    onDelete = runtime::deleteAlertPreset,
                )
                Tab.RADIO -> RadioScreen(
                    state = state,
                    audioPermissionGranted = audioPermissionGranted,
                    onRequestAudioPermission = { audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    onChannelChanged = runtime::setRadioChannel,
                    onSend = runtime::sendRadio,
                )
                Tab.CHAT -> ChatScreen(
                    state = state,
                    selectedContactId = selectedContactId,
                    onSelectContact = { selectedContactId = it },
                    onBack = { selectedContactId = null },
                    onDeleteChat = { contactId ->
                        runtime.deleteChat(contactId)
                        if (selectedContactId == contactId) selectedContactId = null
                    },
                    onRetryMessage = runtime::retryChatMessage,
                    onPickImage = { contactId, caption ->
                        pendingChatMedia = contactId to caption
                        galleryLauncher.launch("image/*")
                    },
                    onTakePhoto = { contactId, caption ->
                        pendingChatMedia = contactId to caption
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                            photoLauncher.launch(null)
                        } else {
                            chatCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    onSend = { contactId, body -> runtime.sendMessage(contactId, body) },
                )
                Tab.DEVICES -> DevicesScreen(
                    state = state,
                    scanPayload = scanPayload,
                    onScanPayloadChange = { scanPayload = it },
                    onApplyPairing = { raw ->
                        val success = runtime.proposePairing(raw.trim()) != null
                        if (success) {
                            scanResultMessage = context.getString(R.string.pairing_pending)
                            scanPayload = ""
                        } else {
                            scanResultMessage = context.getString(R.string.scan_invalid)
                        }
                    },
                    onOpenMyQr = { showMyQr = true },
                    onScanQr = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                            scanLauncher.launch(ScanOptions().apply {
                                setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                setPrompt(context.getString(R.string.camera_scan_prompt))
                                setBeepEnabled(false)
                                setOrientationLocked(false)
                            })
                        } else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    onDisconnect = runtime::disconnectContact,
                    onOpenReadiness = { showDeviceReadiness = true },
                    onOpenRadar = { showRadar = true },
                )
            }
            if (tab == Tab.DEVICES && showDeviceReadiness) {
                Surface(Modifier.fillMaxSize(), color = Night) {
                    DeviceReadinessScreen(
                        state = state,
                        wifiDirectState = wifiDirectState,
                        radioPermissions = radioPermissions,
                        notificationPermissionGranted = notificationPermissionGranted,
                        onBack = { showDeviceReadiness = false },
                        onPreparePermissions = {
                            val notificationPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                arrayOf(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                emptyArray()
                            }
                            readinessPermissionLauncher.launch(
                                (radioPermissions + Manifest.permission.CAMERA + Manifest.permission.RECORD_AUDIO + notificationPermission)
                                    .distinct()
                                    .toTypedArray()
                            )
                        },
                        onRequestRadioPermissions = { radioPermissionLauncher.launch(radioPermissions) },
                        onRequestCameraPermission = { readinessCameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                        onRequestAudioPermission = { audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        onRequestNotificationPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        onOpenBluetoothSettings = { context.openSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS) },
                        onOpenWifiSettings = { context.openSystemSettings(Settings.ACTION_WIFI_SETTINGS) },
                        onOpenLocationSettings = { context.openSystemSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS) },
                        onOpenBatterySettings = { context.openBatteryOptimizationSettings() },
                        onOpenAppSettings = { context.openAppDetailsSettings() },
                        onStartWifiDirect = wifiDirectTransport::start,
                        onConnectWifiDirectPeer = wifiDirectTransport::connectFirstPeer,
                        onStopWifiDirect = wifiDirectTransport::stop,
                    )
                }
            }
        }

    }

}

@Composable
private fun EditableCallsignTitle(callsign: String, onSave: (String) -> Unit) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var draft by remember(callsign) { mutableStateOf(callsign) }
    var focused by remember { mutableStateOf(false) }
    fun commitDraft() {
        val clean = draft.trim()
        if (clean.isNotBlank()) {
            draft = clean
            onSave(clean)
        } else {
            draft = callsign
        }
    }
    Column {
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it.take(32) },
            singleLine = true,
            textStyle = LocalTextStyle.current.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp),
            modifier = Modifier
                .widthIn(min = 120.dp, max = 230.dp)
                .heightIn(min = 52.dp)
                .onPreviewKeyEvent { event ->
                    if (event.key == Key.Enter && event.type == KeyEventType.KeyUp) {
                        commitDraft()
                        keyboardController?.hide()
                        focusManager.clearFocus(force = true)
                        true
                    } else {
                        false
                    }
                }
                .onFocusChanged { state ->
                    if (focused && !state.isFocused) {
                        commitDraft()
                    }
                    focused = state.isFocused
                },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                commitDraft()
                keyboardController?.hide()
                focusManager.clearFocus(force = true)
            }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = TacticalGreen,
                unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
            ),
        )
        Text(stringResource(R.string.top_node_label), fontSize = 11.sp, color = TacticalGreen)
    }
}

@Composable
private fun PressFeedbackScale(interactionSource: MutableInteractionSource): Float {
    val pressed by interactionSource.collectIsPressedAsState()
    return animateFloatAsState(if (pressed) 0.96f else 1f, label = "press-feedback").value
}

@Composable
private fun SignalLevelBar(state: MeshUiState) {
    val level = state.signalLevel.coerceIn(0, 4)
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.height(18.dp).width(46.dp),
    ) {
        repeat(4) { index ->
            val active = index < level
            Box(
                Modifier
                    .width(8.dp)
                    .height((6 + index * 3).dp)
                    .background(
                        if (active) TacticalGreen else androidx.compose.ui.graphics.Color.DarkGray,
                        RoundedCornerShape(2.dp),
                    )
            )
        }
    }
}

@Composable
private fun HeadsetHeaderIndicator() {
    val context = LocalContext.current
    val routeManager = remember { RadioAudioRouteManager(context.applicationContext) }
    var routeSnapshot by remember { mutableStateOf(routeManager.snapshot()) }

    DisposableEffect(routeManager) {
        val callback = routeManager.register {
            routeSnapshot = routeManager.snapshot()
        }
        routeSnapshot = routeManager.snapshot()
        onDispose { routeManager.unregister(callback) }
    }

    if (routeSnapshot.headsetAvailable) {
        Text(
            text = "🎧",
            color = TacticalGreen,
            fontSize = 16.sp,
            modifier = Modifier
                .background(Panel, RoundedCornerShape(8.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

private fun maximizeAlertVolume(context: Context, sound: AlertSoundType) {
    if (sound == AlertSoundType.SILENT) return
    val stream = when (sound) {
        AlertSoundType.ALARM -> AudioManager.STREAM_ALARM
        AlertSoundType.NOTIFICATION -> AudioManager.STREAM_NOTIFICATION
        AlertSoundType.RINGTONE -> AudioManager.STREAM_RING
        AlertSoundType.SILENT -> return
    }
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
    runCatching { audioManager.setStreamVolume(stream, audioManager.getStreamMaxVolume(stream), 0) }
}

private fun playRadioStartTone() {
    playRadioTone(ToneGenerator.TONE_PROP_BEEP, 90)
}

private fun playRadioEndTone() {
    playRadioTone(ToneGenerator.TONE_PROP_ACK, 140)
}

private fun playRadioTone(toneType: Int, durationMs: Int) {
    val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 100) }.getOrNull() ?: return
    tone.startTone(toneType, durationMs)
    Handler(Looper.getMainLooper()).postDelayed({ tone.release() }, durationMs.toLong() + 80L)
}

private fun playRadioBase64(context: Context, audioBase64: String, activePlayers: MutableList<MediaPlayer>) {
    val bytes = runCatching { Base64.getUrlDecoder().decode(audioBase64) }.getOrNull() ?: return
    val file = File.createTempFile("radio-play-", ".ogg", context.cacheDir)
    file.writeBytes(bytes)
    val player = MediaPlayer()
    activePlayers.add(player)
    player.setOnCompletionListener {
        activePlayers.remove(it)
        it.release()
        file.delete()
    }
    player.setOnErrorListener { mediaPlayer, _, _ ->
        activePlayers.remove(mediaPlayer)
        mediaPlayer.release()
        file.delete()
        true
    }
    runCatching {
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        player.setDataSource(file.absolutePath)
        player.setVolume(1.0f, 1.0f)
        player.prepare()
        player.start()
    }.onFailure {
        activePlayers.remove(player)
        player.release()
        file.delete()
    }
}

private fun uriToCompressedImageBytes(context: Context, uri: Uri): ByteArray? =
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input)?.let(::bitmapToCompressedJpegBytes)
        }
    }.getOrNull()

private fun bitmapToCompressedJpegBytes(bitmap: Bitmap): ByteArray? {
    val scaled = scaleBitmapForChat(bitmap)
    var quality = 82
    while (quality >= 42) {
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        val bytes = out.toByteArray()
        if (bytes.size <= MAX_CHAT_IMAGE_BYTES) return bytes
        quality -= 10
    }
    return null
}

private fun scaleBitmapForChat(bitmap: Bitmap): Bitmap {
    val maxSide = 900
    val longest = maxOf(bitmap.width, bitmap.height)
    if (longest <= maxSide) return bitmap
    val scale = maxSide.toFloat() / longest.toFloat()
    val width = (bitmap.width * scale).toInt().coerceAtLeast(1)
    val height = (bitmap.height * scale).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bitmap, width, height, true)
}

private fun Modifier.clearFocusOnTap(focusManager: FocusManager): Modifier = pointerInput(focusManager) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val up = waitForUpOrCancellation()
        if (up != null && !up.isConsumed) {
            focusManager.clearFocus(force = true)
        }
    }
}

@Composable
private fun DeviceReadinessScreen(
    state: MeshUiState,
    wifiDirectState: WifiDirectUiState,
    radioPermissions: Array<String>,
    notificationPermissionGranted: Boolean,
    onBack: (() -> Unit)? = null,
    onPreparePermissions: () -> Unit,
    onRequestRadioPermissions: () -> Unit,
    onRequestCameraPermission: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onStartWifiDirect: () -> Unit,
    onConnectWifiDirectPeer: () -> Unit,
    onStopWifiDirect: () -> Unit,
) {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    val items = remember(refreshTick, state.permissionsGranted, state.stealthMode, state.stealthWakeActive, notificationPermissionGranted) {
        buildReadinessItems(
            context = context,
            state = state,
            radioPermissions = radioPermissions,
            notificationPermissionGranted = notificationPermissionGranted,
            onRequestRadioPermissions = onRequestRadioPermissions,
            onRequestCameraPermission = onRequestCameraPermission,
            onRequestAudioPermission = onRequestAudioPermission,
            onRequestNotificationPermission = onRequestNotificationPermission,
            onOpenBluetoothSettings = onOpenBluetoothSettings,
            onOpenWifiSettings = onOpenWifiSettings,
            onOpenLocationSettings = onOpenLocationSettings,
            onOpenBatterySettings = onOpenBatterySettings,
            onOpenAppSettings = onOpenAppSettings,
        )
    }
    val checks = items.map { DeviceReadinessCheck(it.id, it.status) }
    val actionCount = deviceReadinessActionCount(checks)
    val summary = deviceReadinessSummary(checks)

    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(onClick = onBack, modifier = Modifier.size(52.dp)) {
                        Icon(Icons.Default.ArrowBack, stringResource(R.string.action_back))
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.readiness_title), fontSize = 22.sp, fontWeight = FontWeight.Black)
                    Text(stringResource(R.string.readiness_subtitle), color = androidx.compose.ui.graphics.Color.LightGray)
                }
            }
        }
        item {
            StatusCard(
                stringResource(R.string.readiness_summary_title),
                if (summary == DeviceReadinessStatus.READY) {
                    stringResource(R.string.readiness_summary_ready)
                } else {
                    stringResource(R.string.readiness_summary_action_count, actionCount)
                },
                if (summary == DeviceReadinessStatus.READY) TacticalGreen else Amber,
                Icons.Default.Warning,
            )
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.readiness_prepare_title), fontWeight = FontWeight.Bold, color = TacticalGreen)
                    Text(stringResource(R.string.readiness_prepare_detail), color = androidx.compose.ui.graphics.Color.LightGray)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onPreparePermissions, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.readiness_prepare_action))
                        }
                        OutlinedButton(onClick = { refreshTick++ }, modifier = Modifier.heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.readiness_refresh))
                        }
                    }
                    Text(stringResource(R.string.readiness_android_limit), color = androidx.compose.ui.graphics.Color.Gray, fontSize = 12.sp)
                }
            }
        }
        item {
            WifiDirectCard(
                state = wifiDirectState,
                onStart = onStartWifiDirect,
                onConnectPeer = onConnectWifiDirectPeer,
                onStop = onStopWifiDirect,
            )
        }
        items(items, key = { it.id.name }) { item ->
            ReadinessRow(item)
        }
    }
}

@Composable
private fun WifiDirectCard(
    state: WifiDirectUiState,
    onStart: () -> Unit,
    onConnectPeer: () -> Unit,
    onStop: () -> Unit,
) {
    val color = when (state.status) {
        WifiDirectStatus.CONNECTED, WifiDirectStatus.GROUP_READY, WifiDirectStatus.SOCKET_READY -> TacticalGreen
        WifiDirectStatus.ERROR, WifiDirectStatus.UNSUPPORTED -> AlertRed
        else -> Amber
    }
    Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).background(color.copy(alpha = 0.16f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Share, null, tint = color)
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(stringResource(R.string.wifi_direct_title), color = color, fontWeight = FontWeight.Bold)
                    Text(wifiDirectStatusLabel(state.status), fontWeight = FontWeight.Bold)
                    Text(state.lastEvent, color = androidx.compose.ui.graphics.Color.LightGray, fontSize = 13.sp)
                }
            }
            Metric(stringResource(R.string.wifi_direct_enabled), if (state.enabled) stringResource(R.string.action_yes) else stringResource(R.string.action_no))
            Metric(stringResource(R.string.wifi_direct_socket_port), state.localPort?.toString() ?: "—")
            Metric(stringResource(R.string.wifi_direct_peers), "${state.peerCount} / services ${state.servicePeerCount}")
            Metric(stringResource(R.string.wifi_direct_group), if (state.groupFormed) {
                stringResource(if (state.isGroupOwner) R.string.wifi_direct_group_owner else R.string.wifi_direct_group_client)
            } else "—")
            state.peers.take(4).forEach { peer ->
                Text(
                    stringResource(R.string.wifi_direct_peer_row, peer.deviceName, peer.addressSuffix, peer.port?.toString() ?: "—"),
                    color = androidx.compose.ui.graphics.Color.LightGray,
                    fontSize = 12.sp,
                )
            }
            state.error?.let { Text(it, color = AlertRed, fontSize = 12.sp) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onStart, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.wifi_direct_start))
                }
                OutlinedButton(
                    onClick = onConnectPeer,
                    enabled = state.servicePeerCount > 0,
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                ) {
                    Text(stringResource(R.string.wifi_direct_connect))
                }
                OutlinedButton(onClick = onStop, modifier = Modifier.heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.wifi_direct_stop))
                }
            }
            Text(stringResource(R.string.wifi_direct_limit), color = androidx.compose.ui.graphics.Color.Gray, fontSize = 12.sp)
        }
    }
}

private data class ReadinessUiItem(
    val id: DeviceReadinessCheckId,
    val title: String,
    val detail: String,
    val status: DeviceReadinessStatus,
    val actionLabel: String? = null,
    val action: (() -> Unit)? = null,
)

private fun buildReadinessItems(
    context: Context,
    state: MeshUiState,
    radioPermissions: Array<String>,
    notificationPermissionGranted: Boolean,
    onRequestRadioPermissions: () -> Unit,
    onRequestCameraPermission: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenAppSettings: () -> Unit,
): List<ReadinessUiItem> {
    val radioGranted = radioPermissions.all { context.hasPermission(it) }
    val cameraGranted = context.hasPermission(Manifest.permission.CAMERA)
    val microphoneGranted = context.hasPermission(Manifest.permission.RECORD_AUDIO)
    val playServicesReady = GoogleApiAvailability.getInstance()
        .isGooglePlayServicesAvailable(context.applicationContext) == ConnectionResult.SUCCESS
    val stealthAllowsRadio = state.stealthMode != StealthMode.PASSIVE || state.stealthWakeActive
    return listOf(
        ReadinessUiItem(
            DeviceReadinessCheckId.ANDROID_VERSION,
            context.getString(R.string.readiness_android_title),
            context.getString(R.string.readiness_android_detail, Build.VERSION.SDK_INT),
            if (Build.VERSION.SDK_INT >= 29) DeviceReadinessStatus.READY else DeviceReadinessStatus.ACTION_REQUIRED,
        ),
        ReadinessUiItem(
            DeviceReadinessCheckId.PLAY_SERVICES,
            context.getString(R.string.readiness_play_services_title),
            context.getString(if (playServicesReady) R.string.readiness_play_services_ready else R.string.readiness_play_services_required),
            if (playServicesReady) DeviceReadinessStatus.READY else DeviceReadinessStatus.ACTION_REQUIRED,
            if (playServicesReady) null else context.getString(R.string.action_open_settings),
            if (playServicesReady) null else onOpenAppSettings,
        ),
        ReadinessUiItem(
            DeviceReadinessCheckId.RADIO_PERMISSIONS,
            context.getString(R.string.readiness_radio_permissions_title),
            context.getString(if (radioGranted) R.string.readiness_radio_permissions_ready else R.string.readiness_radio_permissions_required),
            if (radioGranted) DeviceReadinessStatus.READY else DeviceReadinessStatus.ACTION_REQUIRED,
            if (radioGranted) null else context.getString(R.string.permissions_grant),
            if (radioGranted) null else onRequestRadioPermissions,
        ),
        ReadinessUiItem(
            DeviceReadinessCheckId.CAMERA_PERMISSION,
            context.getString(R.string.readiness_camera_title),
            context.getString(if (cameraGranted) R.string.readiness_camera_ready else R.string.readiness_camera_required),
            if (cameraGranted) DeviceReadinessStatus.READY else DeviceReadinessStatus.ACTION_REQUIRED,
            if (cameraGranted) null else context.getString(R.string.permissions_grant),
            if (cameraGranted) null else onRequestCameraPermission,
        ),
        ReadinessUiItem(
            DeviceReadinessCheckId.MICROPHONE_PERMISSION,
            context.getString(R.string.readiness_microphone_title),
            context.getString(if (microphoneGranted) R.string.readiness_microphone_ready else R.string.readiness_microphone_required),
            if (microphoneGranted) DeviceReadinessStatus.READY else DeviceReadinessStatus.ACTION_REQUIRED,
            if (microphoneGranted) null else context.getString(R.string.permissions_grant),
            if (microphoneGranted) null else onRequestAudioPermission,
        ),
        ReadinessUiItem(
            DeviceReadinessCheckId.NOTIFICATION_PERMISSION,
            context.getString(R.string.readiness_notifications_title),
            context.getString(if (notificationPermissionGranted) R.string.readiness_notifications_ready else R.string.readiness_notifications_required),
            if (notificationPermissionGranted) DeviceReadinessStatus.READY else DeviceReadinessStatus.ACTION_REQUIRED,
            if (notificationPermissionGranted) null else context.getString(R.string.permissions_grant),
            if (notificationPermissionGranted) null else onRequestNotificationPermission,
        ),
        ReadinessUiItem(
            DeviceReadinessCheckId.BLUETOOTH_RADIO,
            context.getString(R.string.readiness_bluetooth_title),
            context.getString(if (context.isBluetoothEnabled()) R.string.readiness_bluetooth_ready else R.string.readiness_bluetooth_required),
            if (context.isBluetoothEnabled()) DeviceReadinessStatus.READY else DeviceReadinessStatus.ACTION_REQUIRED,
            if (context.isBluetoothEnabled()) null else context.getString(R.string.action_open_settings),
            if (context.isBluetoothEnabled()) null else onOpenBluetoothSettings,
        ),
        ReadinessUiItem(
            DeviceReadinessCheckId.WIFI_RADIO,
            context.getString(R.string.readiness_wifi_title),
            context.getString(if (context.isWifiEnabled()) R.string.readiness_wifi_ready else R.string.readiness_wifi_required),
            if (context.isWifiEnabled()) DeviceReadinessStatus.READY else DeviceReadinessStatus.ACTION_REQUIRED,
            if (context.isWifiEnabled()) null else context.getString(R.string.action_open_settings),
            if (context.isWifiEnabled()) null else onOpenWifiSettings,
        ),
        ReadinessUiItem(
            DeviceReadinessCheckId.LOCATION_SERVICES,
            context.getString(R.string.readiness_location_title),
            context.getString(if (context.isLocationEnabledForNearby()) R.string.readiness_location_ready else R.string.readiness_location_required),
            if (context.isLocationEnabledForNearby()) DeviceReadinessStatus.READY else DeviceReadinessStatus.ACTION_REQUIRED,
            if (context.isLocationEnabledForNearby()) null else context.getString(R.string.action_open_settings),
            if (context.isLocationEnabledForNearby()) null else onOpenLocationSettings,
        ),
        ReadinessUiItem(
            DeviceReadinessCheckId.BATTERY_OPTIMIZATION,
            context.getString(R.string.readiness_battery_title),
            context.getString(if (context.isIgnoringBatteryOptimizations()) R.string.readiness_battery_ready else R.string.readiness_battery_required),
            if (context.isIgnoringBatteryOptimizations()) DeviceReadinessStatus.READY else DeviceReadinessStatus.ACTION_REQUIRED,
            if (context.isIgnoringBatteryOptimizations()) null else context.getString(R.string.readiness_battery_action),
            if (context.isIgnoringBatteryOptimizations()) null else onOpenBatterySettings,
        ),
        ReadinessUiItem(
            DeviceReadinessCheckId.STEALTH_POLICY,
            context.getString(R.string.readiness_stealth_title),
            context.getString(if (stealthAllowsRadio) R.string.readiness_stealth_ready else R.string.readiness_stealth_required),
            if (stealthAllowsRadio) DeviceReadinessStatus.READY else DeviceReadinessStatus.ACTION_REQUIRED,
        ),
        ReadinessUiItem(
            DeviceReadinessCheckId.NEARBY_PORTS,
            context.getString(R.string.readiness_ports_title),
            context.getString(R.string.readiness_ports_detail),
            DeviceReadinessStatus.INFO,
        ),
    )
}

private fun wifiDirectStatusLabel(status: WifiDirectStatus): String =
    when (status) {
        WifiDirectStatus.IDLE -> "Очікує старту"
        WifiDirectStatus.STARTING -> "Запускається"
        WifiDirectStatus.DISCOVERING -> "Пошук peers/services"
        WifiDirectStatus.GROUP_READY -> "Група готова"
        WifiDirectStatus.SOCKET_READY -> "Socket готовий"
        WifiDirectStatus.CONNECTED -> "Direct socket з’єднано"
        WifiDirectStatus.STOPPED -> "Зупинено"
        WifiDirectStatus.UNSUPPORTED -> "Не підтримується"
        WifiDirectStatus.ERROR -> "Потрібна дія"
    }

@Composable
private fun ReadinessRow(item: ReadinessUiItem) {
    val color = when (item.status) {
        DeviceReadinessStatus.READY -> TacticalGreen
        DeviceReadinessStatus.ACTION_REQUIRED -> Amber
        DeviceReadinessStatus.INFO -> androidx.compose.ui.graphics.Color.LightGray
    }
    Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).background(color.copy(alpha = 0.16f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (item.status == DeviceReadinessStatus.READY) Icons.Default.Lock else Icons.Default.Warning,
                    contentDescription = null,
                    tint = color,
                )
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.title, fontWeight = FontWeight.Bold)
                Text(item.detail, color = androidx.compose.ui.graphics.Color.LightGray, fontSize = 13.sp)
                Text(deviceReadinessStatusLabel(item.status), color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            if (item.action != null && item.actionLabel != null) {
                TextButton(onClick = item.action, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(item.actionLabel)
                }
            }
        }
    }
}

private fun Context.hasPermission(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

private fun Context.isBluetoothEnabled(): Boolean = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !hasPermission(Manifest.permission.BLUETOOTH_CONNECT)) {
        return@runCatching false
    }
    getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
}.getOrDefault(false)

@Suppress("DEPRECATION")
private fun Context.isWifiEnabled(): Boolean = runCatching {
    applicationContext.getSystemService(WifiManager::class.java)?.isWifiEnabled == true
}.getOrDefault(false)

@Suppress("DEPRECATION")
private fun Context.currentWifiChannelSnapshot(): WifiChannelSnapshot = runCatching {
    val wifiManager = applicationContext.getSystemService(WifiManager::class.java)
    val connectionInfo = wifiManager?.connectionInfo
    val frequencyMhz = connectionInfo?.frequency?.takeIf { it > 0 }
    buildWifiChannelSnapshot(
        connected = wifiManager?.isWifiEnabled == true && frequencyMhz != null,
        frequencyMhz = frequencyMhz,
    )
}.getOrDefault(buildWifiChannelSnapshot(connected = false, frequencyMhz = null))

private fun Context.isLocationEnabledForNearby(): Boolean = runCatching {
    val manager = getSystemService(LocationManager::class.java) ?: return@runCatching false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        manager.isLocationEnabled
    } else {
        @Suppress("DEPRECATION")
        manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }
}.getOrDefault(false)

private fun Context.isIgnoringBatteryOptimizations(): Boolean = runCatching {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return@runCatching true
    getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) == true
}.getOrDefault(false)

private fun Context.openSystemSettings(action: String) {
    runCatching { startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun Context.openAppDetailsSettings() {
    runCatching {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

private fun Context.openBatteryOptimizationSettings() {
    val packageUri = Uri.parse("package:$packageName")
    val requestIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val fallbackIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(requestIntent) }
        .recoverCatching { startActivity(fallbackIntent) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NetworkScreen(
    state: MeshUiState,
    wifiDirectState: WifiDirectUiState,
    wifiChannelSnapshot: WifiChannelSnapshot,
    onRequestPermissions: () -> Unit,
    onRelayChange: (Boolean) -> Unit,
    onStealthModeChange: (StealthMode) -> Unit,
    onOpenStealthWindow: () -> Unit,
) {
    val trustedContacts = state.contacts.count { it.trusted }
    val queued = state.conversations.values.flatten().count { it.state == DeliveryState.QUEUED || it.state == DeliveryState.IN_TRANSIT }
    val transportPolicy = selectAutoTransportPolicy(
        activeNearbyLinks = state.activeLinks,
        wifiDirectStatus = wifiDirectState.status,
        wifiDirectServicePeers = wifiDirectState.servicePeerCount,
        wifiConnected = wifiChannelSnapshot.connected,
        pendingQueueCount = queued,
        channel = wifiChannelSnapshot,
    )
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!state.permissionsGranted) item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.permissions_title), fontWeight = FontWeight.Bold, color = Amber)
                    Text(stringResource(R.string.permissions_explanation))
                    Button(onClick = onRequestPermissions, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.permissions_grant))
                    }
                }
            }
        }
        item {
            StatusCard(
                stringResource(R.string.network_transport_title),
                when {
                    state.activeLinks > 0 -> stringResource(R.string.network_transport_connected)
                    state.stealthMode == StealthMode.PASSIVE && !state.stealthWakeActive -> stringResource(R.string.stealth_passive_transport)
                    state.transportHealthy -> stringResource(R.string.network_transport_ready)
                    else -> stringResource(R.string.network_transport_offline)
                },
                if (state.activeLinks > 0) TacticalGreen else Amber,
                Icons.Default.Send
            )
        }
        item {
            TransportPolicyCard(policy = transportPolicy)
        }
        item {
            WifiChannelCard(snapshot = wifiChannelSnapshot)
        }
        item {
            MeshIntelligenceCard(snapshot = state.meshIntelligenceSnapshot)
        }
        item {
            StealthCard(
                state = state,
                onModeChange = onStealthModeChange,
                onOpenWindow = onOpenStealthWindow,
            )
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, null, tint = if (state.relayEnabled) TacticalGreen else Amber, modifier = Modifier.size(48.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(stringResource(R.string.network_relay_title), fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.network_relay_live_detail, state.relayedFrames))
                    }
                    Switch(
                        checked = state.relayEnabled,
                        enabled = state.stealthMode != StealthMode.PASSIVE || state.stealthWakeActive,
                        onCheckedChange = onRelayChange,
                    )
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(18.dp)) {
                    Text(stringResource(R.string.diagnostics_title), color = TacticalGreen, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Metric(stringResource(R.string.metric_peers_label), state.activeLinks.toString())
                    Metric(stringResource(R.string.metric_discovered_label), state.discoveredPeers.toString())
                    Metric(stringResource(R.string.metric_known_discovered_label), state.knownDiscoveredPeers.toString())
                    Metric(stringResource(R.string.metric_trusted_contacts_label), trustedContacts.toString())
                    Metric(stringResource(R.string.metric_stealth_label), stealthModeLabel(state.stealthMode))
                    Metric(stringResource(R.string.metric_stealth_window_label), if (state.stealthWakeActive) stringResource(R.string.action_yes) else stringResource(R.string.action_no))
                    Metric(stringResource(R.string.metric_protocol_label), "v1")
                    Metric(stringResource(R.string.metric_last_event_label), state.lastTransportEvent)
                    Metric(stringResource(R.string.metric_queued_label), queued.toString())
                    Metric(stringResource(R.string.metric_mesh_queue_label), state.meshAiQueueSummary)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.network_endpoint_label, state.endpoint), color = androidx.compose.ui.graphics.Color.Gray, fontSize = 11.sp)
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.diagnostics_note), color = androidx.compose.ui.graphics.Color.Gray, fontSize = 12.sp)
                    state.error?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.error_transport, it), color = androidx.compose.ui.graphics.Color.Red, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun MeshIntelligenceCard(snapshot: MeshIntelligenceSnapshot) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).background(TacticalGreen.copy(alpha = 0.16f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Lock, null, tint = TacticalGreen)
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(stringResource(R.string.mesh_intelligence_title), color = TacticalGreen, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.mesh_intelligence_subtitle), color = androidx.compose.ui.graphics.Color.LightGray, fontSize = 12.sp)
                    Text(snapshot.summary, fontWeight = FontWeight.Bold)
                }
            }
            Metric(stringResource(R.string.mesh_intelligence_model), snapshot.routeModelVersion)
            snapshot.bestLink?.let { best ->
                Metric(stringResource(R.string.mesh_intelligence_best_link), best.callsign)
                Metric(stringResource(R.string.mesh_intelligence_delivery), "${best.predictedDeliveryPercent}%")
                Metric(stringResource(R.string.mesh_intelligence_health), healthLabel(best.health))
                Metric(stringResource(R.string.mesh_intelligence_risk), failureRiskLabel(best.failureRisk))
            }
            Metric(
                stringResource(R.string.mesh_intelligence_next_queue),
                snapshot.queue.nextTrafficClass?.name ?: "STANDBY",
            )
            Text(snapshot.queue.recommendation, color = androidx.compose.ui.graphics.Color.LightGray, fontSize = 13.sp)
            snapshot.linkAssessments.take(3).forEach { link ->
                Text(
                    "${link.callsign}: score ${link.scorePercent}% · delivery ${link.predictedDeliveryPercent}% · risk ${failureRiskLabel(link.failureRisk)}",
                    color = if (link.failureRisk == MeshFailureRisk.HIGH) Amber else androidx.compose.ui.graphics.Color.LightGray,
                    fontSize = 12.sp,
                )
            }
            Text(stringResource(R.string.mesh_intelligence_limit), color = androidx.compose.ui.graphics.Color.Gray, fontSize = 12.sp)
        }
    }
}

@Composable
private fun TransportPolicyCard(policy: AutoTransportSnapshot) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).background(TacticalGreen.copy(alpha = 0.16f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Share, null, tint = TacticalGreen)
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(stringResource(R.string.transport_policy_title), color = TacticalGreen, fontWeight = FontWeight.Bold)
                    Text(transportModeLabel(policy.selected), fontWeight = FontWeight.Black, fontSize = 18.sp)
                    Text(policy.recommendation, color = androidx.compose.ui.graphics.Color.LightGray, fontSize = 13.sp)
                }
            }
            Metric(stringResource(R.string.transport_policy_order), policy.orderedCandidates.joinToString(" → ") { transportModeLabel(it) })
            Text(stringResource(R.string.transport_policy_limit), color = androidx.compose.ui.graphics.Color.Gray, fontSize = 12.sp)
        }
    }
}

@Composable
private fun WifiChannelCard(snapshot: WifiChannelSnapshot) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).background(Amber.copy(alpha = 0.16f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Warning, null, tint = Amber)
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(stringResource(R.string.wifi_channel_title), color = Amber, fontWeight = FontWeight.Bold)
                    Text(wifiBandLabel(snapshot.band), fontWeight = FontWeight.Black, fontSize = 18.sp)
                    Text(snapshot.recommendation, color = androidx.compose.ui.graphics.Color.LightGray, fontSize = 13.sp)
                }
            }
            Metric(stringResource(R.string.wifi_channel_connected), if (snapshot.connected) stringResource(R.string.action_yes) else stringResource(R.string.action_no))
            Metric(stringResource(R.string.wifi_channel_frequency), snapshot.frequencyMhz?.let { "$it MHz" } ?: "—")
            Text(stringResource(R.string.wifi_channel_limit), color = androidx.compose.ui.graphics.Color.Gray, fontSize = 12.sp)
        }
    }
}

private fun transportModeLabel(mode: MeshTransportMode): String = when (mode) {
    MeshTransportMode.NEARBY_DIRECT -> "Nearby direct"
    MeshTransportMode.WIFI_DIRECT_SOCKET -> "Wi‑Fi Direct socket"
    MeshTransportMode.LOCAL_ROUTER_LAN -> "Local router/LAN"
    MeshTransportMode.BLUETOOTH_FALLBACK -> "Bluetooth fallback"
    MeshTransportMode.STORE_AND_FORWARD -> "Store-and-forward"
}

private fun wifiBandLabel(band: WifiBand): String = when (band) {
    WifiBand.TWO_GHZ -> "2.4 GHz"
    WifiBand.FIVE_GHZ -> "5 GHz"
    WifiBand.SIX_GHZ -> "6 GHz"
    WifiBand.UNKNOWN -> "Невідомо"
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun StealthCard(
    state: MeshUiState,
    onModeChange: (StealthMode) -> Unit,
    onOpenWindow: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).background(Amber.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Warning, null, tint = Amber)
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(stringResource(R.string.stealth_title), color = Amber, fontWeight = FontWeight.Bold)
                    Text(state.stealthStatus, color = androidx.compose.ui.graphics.Color.LightGray)
                }
            }
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                OutlinedTextField(
                    value = stealthModeLabel(state.stealthMode),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.stealth_mode_label)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    StealthMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(stealthModeLabel(mode), fontWeight = FontWeight.Bold)
                                    Text(stealthModeDescription(mode), fontSize = 12.sp, color = androidx.compose.ui.graphics.Color.LightGray)
                                }
                            },
                            onClick = { onModeChange(mode); expanded = false },
                        )
                    }
                }
            }
            if (state.stealthMode == StealthMode.PASSIVE) {
                Button(
                    onClick = onOpenWindow,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = Night),
                ) {
                    Text(stringResource(if (state.stealthWakeActive) R.string.stealth_window_active else R.string.stealth_open_window))
                }
            }
            Text(stringResource(R.string.stealth_limit_note), color = androidx.compose.ui.graphics.Color.Gray, fontSize = 12.sp)
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun AlertsScreen(
    state: MeshUiState,
    onAdd: (String, String, AlertIconType, AlertSoundType, Boolean, Set<String>) -> Boolean,
    onTrigger: (String) -> Boolean,
    onDelete: (String) -> Unit,
) {
    var showCreate by remember { mutableStateOf(false) }
    var infoPresetId by remember { mutableStateOf<String?>(null) }
    var operationMessage by remember { mutableStateOf<String?>(null) }
    val trusted = state.contacts.filter { it.trusted }
    val noRecipientsMessage = stringResource(if (trusted.isEmpty()) R.string.alert_no_contacts else R.string.alert_no_recipients)

    operationMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { operationMessage = null },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { operationMessage = null }) { Text(stringResource(R.string.action_close)) } },
        )
    }

    infoPresetId?.let { presetId ->
        val preset = state.alertPresets.firstOrNull { it.id == presetId }
        val latest = state.sentAlerts.firstOrNull { it.presetId == presetId }
        AlertDialog(
            onDismissRequest = { infoPresetId = null },
            title = { Text(preset?.name ?: stringResource(R.string.alert_status_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (latest == null) Text(stringResource(R.string.alert_not_sent_yet))
                    latest?.recipients?.forEach { receipt ->
                        val accepted = receipt.state == AlertReceiptState.ACCEPTED
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (accepted) "●" else "●", color = if (accepted) TacticalGreen else androidx.compose.ui.graphics.Color.Red)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(receipt.callsign, fontWeight = FontWeight.Bold)
                                Text(
                                    stringResource(if (accepted) R.string.alert_status_accepted else R.string.alert_status_not_accepted),
                                    color = if (accepted) TacticalGreen else androidx.compose.ui.graphics.Color.Red,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { infoPresetId = null }) { Text(stringResource(R.string.action_close)) } },
        )
    }

    if (showCreate) {
        CreateAlertDialog(
            contacts = trusted,
            onDismiss = { showCreate = false },
            onSave = { name, message, icon, sound, all, ids ->
                if (onAdd(name, message, icon, sound, all, ids)) {
                    showCreate = false
                }
            },
        )
    }

    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.alert_screen_title), fontSize = 22.sp, fontWeight = FontWeight.Black)
                    Text(stringResource(R.string.alert_screen_hint), color = androidx.compose.ui.graphics.Color.LightGray)
                }
                FilledIconButton(
                    onClick = { showCreate = true },
                    enabled = trusted.isNotEmpty(),
                    modifier = Modifier.size(52.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = TacticalGreen,
                        contentColor = Night,
                    ),
                ) {
                    Icon(Icons.Default.Add, stringResource(R.string.alert_add))
                }
            }
        }
        if (trusted.isEmpty()) item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Text(stringResource(R.string.alert_no_contacts), modifier = Modifier.padding(18.dp), color = Amber)
            }
        }
        if (state.alertPresets.isEmpty() && trusted.isNotEmpty()) item {
            Text(stringResource(R.string.alert_empty), color = androidx.compose.ui.graphics.Color.Gray)
        }
        items(state.alertPresets, key = { it.id }) { preset ->
            val sendInteraction = remember { MutableInteractionSource() }
            val sendScale = PressFeedbackScale(sendInteraction)
            Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AlertTypeIcon(preset.icon, Modifier.size(44.dp), Amber)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(preset.name, fontWeight = FontWeight.Black, fontSize = 18.sp)
                            Text(preset.message, color = androidx.compose.ui.graphics.Color.LightGray, maxLines = 2)
                        }
                        IconButton(onClick = { infoPresetId = preset.id }) { Icon(Icons.Default.Info, stringResource(R.string.alert_info)) }
                        IconButton(onClick = { onDelete(preset.id) }) { Icon(Icons.Default.Delete, stringResource(R.string.alert_delete), tint = androidx.compose.ui.graphics.Color.Gray) }
                    }
                    Button(
                        onClick = {
                            if (!onTrigger(preset.id)) operationMessage = noRecipientsMessage
                        },
                        interactionSource = sendInteraction,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .graphicsLayer {
                                scaleX = sendScale
                                scaleY = sendScale
                            },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AlertRed,
                            contentColor = androidx.compose.ui.graphics.Color.White,
                            disabledContainerColor = AlertRed.copy(alpha = 0.45f),
                            disabledContentColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.65f),
                        ),
                    ) {
                        AlertTypeIcon(preset.icon, Modifier.size(24.dp), androidx.compose.ui.graphics.Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.alert_send_action, preset.name), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun CreateAlertDialog(
    contacts: List<MeshContact>,
    onDismiss: () -> Unit,
    onSave: (String, String, AlertIconType, AlertSoundType, Boolean, Set<String>) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf(AlertIconType.AIR_RAID) }
    var sound by remember { mutableStateOf(AlertSoundType.ALARM) }
    var sendToAll by remember { mutableStateOf(true) }
    var recipients by remember { mutableStateOf(emptySet<String>()) }
    var iconExpanded by remember { mutableStateOf(false) }
    var soundExpanded by remember { mutableStateOf(false) }
    var recipientsExpanded by remember { mutableStateOf(false) }
    val valid = name.trim().isNotEmpty() && message.trim().isNotEmpty() && (sendToAll || recipients.isNotEmpty())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.alert_create_title)) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    ExposedDropdownMenuBox(expanded = iconExpanded, onExpandedChange = { iconExpanded = it }) {
                        OutlinedTextField(
                            value = alertIconLabel(icon), onValueChange = {}, readOnly = true,
                            label = { Text(stringResource(R.string.alert_icon_label)) },
                            leadingIcon = { AlertTypeIcon(icon, Modifier.size(24.dp), Amber) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(iconExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(expanded = iconExpanded, onDismissRequest = { iconExpanded = false }) {
                            AlertIconType.entries.forEach { option -> DropdownMenuItem(
                                text = { Text(alertIconLabel(option)) },
                                leadingIcon = { AlertTypeIcon(option, Modifier.size(24.dp), Amber) },
                                onClick = { icon = option; iconExpanded = false },
                            ) }
                        }
                    }
                }
                item { OutlinedTextField(name, { name = it.take(64) }, label = { Text(stringResource(R.string.alert_name_label)) }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
                item { OutlinedTextField(message, { message = it.take(512) }, label = { Text(stringResource(R.string.alert_message_label)) }, modifier = Modifier.fillMaxWidth(), minLines = 3) }
                item {
                    ExposedDropdownMenuBox(expanded = recipientsExpanded, onExpandedChange = { recipientsExpanded = it }) {
                        OutlinedTextField(
                            value = if (sendToAll) stringResource(R.string.alert_everyone) else stringResource(R.string.alert_selected_count, recipients.size),
                            onValueChange = {}, readOnly = true, label = { Text(stringResource(R.string.alert_recipients_label)) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(recipientsExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(expanded = recipientsExpanded, onDismissRequest = { recipientsExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.alert_everyone)) },
                                leadingIcon = { Checkbox(sendToAll, null) },
                                onClick = { sendToAll = !sendToAll; if (sendToAll) recipients = emptySet() },
                            )
                            contacts.forEach { contact -> DropdownMenuItem(
                                text = { Text(contact.callsign) },
                                leadingIcon = { Checkbox(sendToAll || contact.id in recipients, null) },
                                onClick = {
                                    if (sendToAll) { sendToAll = false; recipients = contacts.map { it.id }.toSet() - contact.id }
                                    else recipients = if (contact.id in recipients) recipients - contact.id else recipients + contact.id
                                },
                            ) }
                        }
                    }
                }
                item {
                    ExposedDropdownMenuBox(expanded = soundExpanded, onExpandedChange = { soundExpanded = it }) {
                        OutlinedTextField(
                            value = alertSoundLabel(sound), onValueChange = {}, readOnly = true,
                            label = { Text(stringResource(R.string.alert_sound_label)) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(soundExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(expanded = soundExpanded, onDismissRequest = { soundExpanded = false }) {
                            AlertSoundType.entries.forEach { option -> DropdownMenuItem(
                                text = { Text(alertSoundLabel(option)) },
                                onClick = { sound = option; soundExpanded = false },
                            ) }
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(name, message, icon, sound, sendToAll, recipients) }, enabled = valid) { Text(stringResource(R.string.alert_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.alert_cancel)) } },
    )
}

@Composable
private fun AlertTypeIcon(type: AlertIconType, modifier: Modifier = Modifier, tint: androidx.compose.ui.graphics.Color = LocalContentColor.current) {
    val icon = when (type) {
        AlertIconType.MISSILE -> R.drawable.ic_alert_missile
        AlertIconType.DRONE -> R.drawable.ic_alert_drone
        AlertIconType.AIR_RAID -> R.drawable.ic_alert_air_raid
    }
    Icon(painterResource(icon), contentDescription = alertIconLabel(type), modifier = modifier, tint = tint)
}

@Composable
private fun alertIconLabel(type: AlertIconType): String = stringResource(when (type) {
    AlertIconType.MISSILE -> R.string.alert_icon_missile
    AlertIconType.DRONE -> R.string.alert_icon_drone
    AlertIconType.AIR_RAID -> R.string.alert_icon_air_raid
})

@Composable
private fun alertSoundLabel(type: AlertSoundType): String = stringResource(when (type) {
    AlertSoundType.ALARM -> R.string.alert_sound_alarm
    AlertSoundType.NOTIFICATION -> R.string.alert_sound_notification
    AlertSoundType.RINGTONE -> R.string.alert_sound_ringtone
    AlertSoundType.SILENT -> R.string.alert_sound_silent
})

@Composable
private fun stealthModeLabel(mode: StealthMode): String = stringResource(when (mode) {
    StealthMode.OFF -> R.string.stealth_mode_off
    StealthMode.QUIET -> R.string.stealth_mode_quiet
    StealthMode.TRUSTED_ONLY -> R.string.stealth_mode_trusted_only
    StealthMode.PASSIVE -> R.string.stealth_mode_passive
})

@Composable
private fun stealthModeDescription(mode: StealthMode): String = stringResource(when (mode) {
    StealthMode.OFF -> R.string.stealth_mode_off_desc
    StealthMode.QUIET -> R.string.stealth_mode_quiet_desc
    StealthMode.TRUSTED_ONLY -> R.string.stealth_mode_trusted_only_desc
    StealthMode.PASSIVE -> R.string.stealth_mode_passive_desc
})

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun RadioScreen(
    state: MeshUiState,
    audioPermissionGranted: Boolean,
    onRequestAudioPermission: () -> Unit,
    onChannelChanged: (RadioChannel) -> Unit,
    onSend: (RadioChannel, ByteArray, Long, String?) -> Boolean,
) {
    val context = LocalContext.current
    val recorder = remember { RadioRecorder(context.applicationContext) }
    val routeManager = remember { RadioAudioRouteManager(context.applicationContext) }
    var routeSnapshot by remember { mutableStateOf(routeManager.snapshot()) }
    var channel by remember { mutableStateOf(state.radioChannel) }
    var channelExpanded by remember { mutableStateOf(false) }
    var privateContactId by remember { mutableStateOf<String?>(null) }
    var privateExpanded by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var operationMessage by remember { mutableStateOf<String?>(null) }
    val trusted = state.contacts.filter { it.trusted }
    val channelRecipients = resolveRadioRecipients(channel, trusted, privateContactId)
    val canSend = channelRecipients.isNotEmpty()
    val pttScale by animateFloatAsState(if (recording) 0.97f else 1f, label = "ptt-press")

    LaunchedEffect(state.radioChannel) {
        channel = state.radioChannel
    }

    operationMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { operationMessage = null },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { operationMessage = null }) { Text(stringResource(R.string.action_close)) } },
        )
    }

    DisposableEffect(routeManager) {
        val callback = routeManager.register {
            routeSnapshot = routeManager.snapshot()
        }
        routeSnapshot = routeManager.snapshot()
        onDispose {
            routeManager.unregister(callback)
            recorder.stop()
        }
    }

    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.radio_title), fontSize = 24.sp, fontWeight = FontWeight.Black)
                    Text(radioChannelLabel(channel), color = TacticalGreen, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.radio_current_channel, radioChannelLabel(state.radioChannel)), color = androidx.compose.ui.graphics.Color.LightGray)
                    Text(if (recording) stringResource(R.string.radio_live) else stringResource(R.string.radio_ready), color = if (recording) AlertRed else androidx.compose.ui.graphics.Color.LightGray)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .graphicsLayer {
                                scaleX = pttScale
                                scaleY = pttScale
                            }
                            .background(if (recording) AlertRed else TacticalGreen, RoundedCornerShape(8.dp))
                            .pointerInput(audioPermissionGranted, channel, privateContactId, canSend, channelRecipients.size, routeSnapshot.selected.id) {
                                detectTapGestures(onPress = {
                                    if (!audioPermissionGranted) {
                                        onRequestAudioPermission()
                                        return@detectTapGestures
                                    }
                                    if (!canSend) {
                                        operationMessage = context.getString(R.string.radio_no_recipients)
                                        return@detectTapGestures
                                    }
                                    routeSnapshot = routeManager.snapshot()
                                    val preferredDevice = routeManager.bestInputDevice()
                                    if (!recorder.start(preferredDevice)) {
                                        operationMessage = context.getString(R.string.radio_record_failed)
                                        return@detectTapGestures
                                    }
                                    playRadioStartTone()
                                    recording = true
                                    val released = tryAwaitRelease()
                                    val recorded = recorder.stop()
                                    recording = false
                                    if (released && recorded != null) {
                                        val ok = onSend(channel, recorded.bytes, recorded.durationMs, privateContactId)
                                        playRadioEndTone()
                                        if (!ok) operationMessage = context.getString(R.string.radio_send_failed)
                                    } else {
                                        playRadioEndTone()
                                    }
                                })
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(if (recording) R.string.radio_release_to_send else R.string.radio_press_to_talk),
                            color = Night,
                            fontWeight = FontWeight.Black,
                            fontSize = 24.sp,
                        )
                    }
                    if (!audioPermissionGranted) {
                        Button(onClick = onRequestAudioPermission, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.radio_grant_microphone))
                        }
                    }
                }
            }
        }
        item {
            ExposedDropdownMenuBox(expanded = channelExpanded, onExpandedChange = { channelExpanded = it }) {
                OutlinedTextField(
                    value = radioChannelLabel(channel),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.radio_channel_label)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(channelExpanded) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(expanded = channelExpanded, onDismissRequest = { channelExpanded = false }) {
                    RadioChannel.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(radioChannelLabel(option)) },
                            onClick = {
                                channel = option
                                channelExpanded = false
                                if (isListeningRadioChannel(option)) onChannelChanged(option)
                            },
                        )
                    }
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.radio_listening_title), color = TacticalGreen, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.radio_listening_hint, radioChannelLabel(state.radioChannel)), color = androidx.compose.ui.graphics.Color.LightGray)
                    val recipientText = if (channelRecipients.isEmpty()) {
                        stringResource(R.string.radio_no_channel_nodes)
                    } else {
                        channelRecipients.joinToString(", ") { "${it.callsign} (${it.radioChannel.name})" }
                    }
                    Text(stringResource(R.string.radio_recipients_on_channel, recipientText), color = if (channelRecipients.isEmpty()) Amber else HighContrastText)
                }
            }
        }
        if (channel == RadioChannel.PRIVATE) item {
            ExposedDropdownMenuBox(expanded = privateExpanded, onExpandedChange = { privateExpanded = it }) {
                OutlinedTextField(
                    value = trusted.firstOrNull { it.id == privateContactId }?.callsign ?: stringResource(R.string.radio_private_select),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.radio_private_label)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(privateExpanded) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(expanded = privateExpanded, onDismissRequest = { privateExpanded = false }) {
                    trusted.forEach { contact ->
                        DropdownMenuItem(
                            text = { Text(contact.callsign) },
                            onClick = { privateContactId = contact.id; privateExpanded = false },
                        )
                    }
                }
            }
        }
        if (state.radioMessages.isEmpty()) item {
            Text(stringResource(R.string.radio_empty), color = androidx.compose.ui.graphics.Color.Gray)
        }
        items(state.radioMessages, key = { it.id }) { message ->
            RadioMessageCard(message = message)
        }
    }
}

@Composable
private fun RadioMessageCard(message: RadioMessage) {
    val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(message.createdAtEpochMs))
    val status = when (message.state) {
        DeliveryState.QUEUED -> stringResource(R.string.chat_status_queued)
        DeliveryState.IN_TRANSIT -> stringResource(R.string.chat_status_in_transit)
        DeliveryState.DELIVERED -> stringResource(R.string.chat_status_delivered)
        DeliveryState.FAILED -> stringResource(R.string.chat_status_failed)
    }
    Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${radioChannelLabel(message.channel)} · ${message.senderCallsign}", fontWeight = FontWeight.Bold)
                    Text("${message.durationMs / 1000.0}s · $status · $ts", color = androidx.compose.ui.graphics.Color.Gray, fontSize = 12.sp)
                }
                Text(
                    stringResource(R.string.radio_audio_not_stored),
                    color = androidx.compose.ui.graphics.Color.Gray,
                    fontSize = 12.sp,
                )
            }
            if (message.recipients.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    message.recipients.forEach { recipient ->
                        Text(
                            "${recipient.callsign}: ${radioReceiptLabel(recipient.state)}",
                            color = if (recipient.state == RadioReceiptState.DELIVERED) TacticalGreen else AlertRed,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun radioChannelLabel(channel: RadioChannel): String = stringResource(when (channel) {
    RadioChannel.GLOBAL -> R.string.radio_channel_global
    RadioChannel.TEAM -> R.string.radio_channel_team
    RadioChannel.DRONE -> R.string.radio_channel_drone
    RadioChannel.MEDIC -> R.string.radio_channel_medic
    RadioChannel.COMMAND -> R.string.radio_channel_command
    RadioChannel.PRIVATE -> R.string.radio_channel_private
})

@Composable
private fun radioReceiptLabel(state: RadioReceiptState): String = stringResource(when (state) {
    RadioReceiptState.PENDING -> R.string.radio_receipt_pending
    RadioReceiptState.DELIVERED -> R.string.radio_receipt_delivered
    RadioReceiptState.NOT_DELIVERED -> R.string.radio_receipt_failed
})

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ChatScreen(
    state: MeshUiState,
    selectedContactId: String?,
    onSelectContact: (String) -> Unit,
    onBack: () -> Unit,
    onDeleteChat: (String) -> Unit,
    onRetryMessage: (String, String) -> Boolean,
    onPickImage: (String, String) -> Unit,
    onTakePhoto: (String, String) -> Unit,
    onSend: (String, String) -> Unit
) {
    val trusted = state.contacts.filter { it.trusted }
    var deleteCandidate by remember { mutableStateOf<MeshContact?>(null) }
    deleteCandidate?.let { contact ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(stringResource(R.string.chat_delete_title)) },
            text = { Text(stringResource(R.string.chat_delete_confirm, contact.callsign)) },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteChat(contact.id)
                    deleteCandidate = null
                }) { Text(stringResource(R.string.chat_delete_action)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text(stringResource(R.string.action_no)) }
            },
        )
    }
    if (selectedContactId == null) {
        Column(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { Text(stringResource(R.string.chat_conversations_title), fontWeight = FontWeight.Bold, fontSize = 20.sp) }
                if (trusted.isEmpty()) {
                    item {
                        Icon(Icons.Default.Lock, null, tint = TacticalGreen, modifier = Modifier.size(52.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.chat_empty_title), fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text(stringResource(R.string.chat_empty_hint), color = androidx.compose.ui.graphics.Color.LightGray)
                    }
                    return@LazyColumn
                }
                items(trusted) { contact ->
                    val latest = state.conversations[contact.id]?.lastOrNull()
                    val messages = state.conversations[contact.id].orEmpty()
                    Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${contact.callsign} (${contact.sas})", fontWeight = FontWeight.Bold)
                                Text(latest?.body ?: stringResource(R.string.chat_none), color = androidx.compose.ui.graphics.Color.Gray)
                            }
                            IconButton(
                                onClick = { deleteCandidate = contact },
                                enabled = canDeleteChat(messages),
                            ) {
                                Icon(Icons.Default.Delete, stringResource(R.string.chat_delete_action), tint = if (canDeleteChat(messages)) AlertRed else androidx.compose.ui.graphics.Color.Gray)
                            }
                            TextButton(onClick = { onSelectContact(contact.id) }) { Text(stringResource(R.string.chat_open)) }
                        }
                    }
                }
            }
        }
        return
    }

    val contact = trusted.firstOrNull { it.id == selectedContactId }
    val messages = state.conversations[selectedContactId].orEmpty()
    var draft by remember(selectedContactId) { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(contact?.callsign ?: stringResource(R.string.chat_unknown)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, null)
                }
            },
            actions = {
                IconButton(
                    onClick = { contact?.let { deleteCandidate = it } },
                    enabled = canDeleteChat(messages),
                ) {
                    Icon(Icons.Default.Delete, stringResource(R.string.chat_delete_action), tint = if (canDeleteChat(messages)) AlertRed else androidx.compose.ui.graphics.Color.Gray)
                }
            },
        )
        if (messages.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.chat_empty_conversation), color = androidx.compose.ui.graphics.Color.Gray)
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                reverseLayout = true,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages.asReversed()) { message ->
                    MessageBubble(message, onRetry = { onRetryMessage(message.contactId, message.id) })
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("👍", "✅", "⚠️", "📍", "🆘", "🔥", "🚑").forEach { emoji ->
                AssistChip(onClick = { draft = (draft + emoji).take(512) }, label = { Text(emoji) })
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(512) },
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.chat_type_placeholder)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (draft.isNotBlank()) {
                        onSend(selectedContactId, draft.trim())
                        draft = ""
                    }
                })
            )
            IconButton(onClick = {
                onPickImage(selectedContactId, draft.trim())
                draft = ""
            }) {
                Icon(Icons.Default.Add, stringResource(R.string.chat_attach_image))
            }
            IconButton(onClick = {
                onTakePhoto(selectedContactId, draft.trim())
                draft = ""
            }) {
                Icon(Icons.Default.Person, stringResource(R.string.chat_take_photo))
            }
            val sendInteraction = remember { MutableInteractionSource() }
            val sendScale = PressFeedbackScale(sendInteraction)
            Button(
                onClick = {
                    if (draft.isNotBlank()) {
                        onSend(selectedContactId, draft.trim())
                        draft = ""
                    }
                },
                interactionSource = sendInteraction,
                modifier = Modifier
                    .heightIn(min = 52.dp)
                    .graphicsLayer {
                        scaleX = sendScale
                        scaleY = sendScale
                    },
            ) {
                Icon(Icons.Default.Send, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.chat_send))
            }
        }
    }
}

@Composable
private fun MessageBubble(message: ChatMessage, onRetry: () -> Unit) {
    val isOutgoing = message.direction == MessageDirection.OUTGOING
    val bg = if (isOutgoing) TacticalGreen.copy(alpha = 0.13f) else Panel.copy(alpha = 0.95f)
    val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(message.createdAtEpochMs))
    val status = when (message.state) {
        DeliveryState.QUEUED -> stringResource(R.string.chat_status_queued)
        DeliveryState.IN_TRANSIT -> stringResource(R.string.chat_status_in_transit)
        DeliveryState.DELIVERED -> stringResource(R.string.chat_status_delivered)
        DeliveryState.FAILED -> stringResource(R.string.chat_status_failed)
    }
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start
    ) {
        Column(
            Modifier
                .widthIn(max = 320.dp)
                .background(bg, RoundedCornerShape(12.dp))
                .padding(10.dp)
        ) {
            message.attachment?.let { attachment ->
                if (attachment.type == ChatAttachmentType.IMAGE) {
                    val bitmap = remember(attachment.dataBase64) {
                        runCatching {
                            val bytes = Base64.getUrlDecoder().decode(attachment.dataBase64)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }.getOrNull()
                    }
                    bitmap?.let {
                        Image(
                            bitmap = it.asImageBitmap(),
                            contentDescription = stringResource(R.string.chat_image_content_description),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 220.dp)
                                .background(Night, RoundedCornerShape(10.dp)),
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
            Text(message.body)
            Text(
                listOfNotNull(status, ts, message.distanceHint).joinToString(" · "),
                fontSize = 12.sp,
                color = androidx.compose.ui.graphics.Color.Gray,
            )
            message.reason?.let {
                Text(it, color = androidx.compose.ui.graphics.Color.Red, fontSize = 11.sp)
            }
            if (isOutgoing && message.state == DeliveryState.FAILED) {
                TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Default.Send, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.chat_retry_send))
                }
            }
        }
    }
    Spacer(Modifier.height(2.dp))
}

@Composable
private fun RadarScreen(
    snapshot: RadarSnapshot,
    onBack: () -> Unit,
    onRadarActive: (Boolean) -> Unit,
    onScopeChange: (RadarScope) -> Unit,
    onZoomChange: (RadarZoom) -> Unit,
) {
    BackHandler {
        onRadarActive(false)
        onBack()
    }
    DisposableEffect(Unit) {
        onRadarActive(true)
        onDispose { onRadarActive(false) }
    }
    val pulse by rememberInfiniteTransition(label = "radar-pulse")
        .animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "radar-pulse",
        )
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(RadarDark),
    ) {
        val density = LocalDensity.current
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        val center = Offset(widthPx / 2f, heightPx / 2f)
        val maxRadiusPx = min(widthPx, heightPx) * 0.43f
        val radarPoints = snapshot.nodes.associate { node ->
            node.deviceId to radarPointForNode(node, center, maxRadiusPx, snapshot.zoom.radiusMeters)
        }
        Canvas(Modifier.fillMaxSize()) {
            drawRadarGrid(center, maxRadiusPx, pulse)
            snapshot.nodes.forEach { node ->
                drawRadarRoutePath(
                    node = node,
                    ownDeviceId = snapshot.ownDeviceId,
                    center = center,
                    nodePoints = radarPoints,
                    pulse = pulse,
                )
            }
        }
        snapshot.nodes.forEach { node ->
            val point = radarPoints.getValue(node.deviceId)
            RadarPeerMarker(node = node, xPx = point.x, yPx = point.y, center = center, maxRadiusPx = maxRadiusPx, pulse = pulse)
        }
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (center.x - with(density) { 8.dp.toPx() }).roundToInt(),
                        (center.y - with(density) { 8.dp.toPx() }).roundToInt(),
                    )
                }
                .size(16.dp)
                .background(TacticalGreen, RoundedCornerShape(50)),
        )
        Text(
            text = snapshot.ownCallsign,
            color = TacticalGreen,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.offset {
                IntOffset(
                    (center.x + with(density) { 12.dp.toPx() }).roundToInt(),
                    (center.y + with(density) { 8.dp.toPx() }).roundToInt(),
                )
            },
        )
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    onRadarActive(false)
                    onBack()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = TacticalGreen),
            ) {
                Icon(Icons.Default.ArrowBack, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_back))
            }
            RadarZoom.values().forEach { zoom ->
                val selected = zoom == snapshot.zoom
                Button(
                    onClick = { onZoomChange(zoom) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selected) TacticalGreen else Panel,
                        contentColor = if (selected) Night else TacticalGreen,
                    ),
                    modifier = Modifier.width(74.dp),
                ) {
                    Text(zoom.label)
                }
            }
        }
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RadarScopeButton(R.string.radar_scope_trusted, snapshot.scope == RadarScope.TRUSTED) {
                onScopeChange(RadarScope.TRUSTED)
            }
            RadarScopeButton(R.string.radar_scope_all, snapshot.scope == RadarScope.ALL) {
                onScopeChange(RadarScope.ALL)
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(stringResource(R.string.radar_title), color = TacticalGreen, fontSize = 24.sp, fontWeight = FontWeight.Black)
            Text(stringResource(R.string.radar_range_label, snapshot.zoom.radiusMeters), color = androidx.compose.ui.graphics.Color.LightGray, fontSize = 12.sp)
            Text(stringResource(R.string.radar_estimate_note), color = androidx.compose.ui.graphics.Color.LightGray, fontSize = 11.sp)
            if (snapshot.nodes.isEmpty()) {
                Text(stringResource(R.string.radar_empty), color = Amber, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun RadarScopeButton(labelRes: Int, selected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) TacticalGreen else Panel,
            contentColor = if (selected) Night else TacticalGreen,
        ),
    ) {
        Text(stringResource(labelRes), fontSize = 12.sp)
    }
}

@Composable
private fun RadarPeerMarker(node: RadarNode, xPx: Float, yPx: Float, center: Offset, maxRadiusPx: Float, pulse: Float) {
    val density = LocalDensity.current
    val dx = xPx - center.x
    val dy = yPx - center.y
    val outsideFade = if (dx * dx + dy * dy >= maxRadiusPx * maxRadiusPx * 0.96f) 0.62f else 1f
    val confidenceFade = (node.confidencePercent / 72f).coerceIn(0.35f, 1f)
    val alpha = outsideFade * confidenceFade
    val color = radarNodeColor(node)
    val markerScale = if (node.direct) 1f else 1f + pulse * 0.12f
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .offset {
                IntOffset(
                    (xPx - with(density) { 78.dp.toPx() }).roundToInt(),
                    (yPx - with(density) { 48.dp.toPx() }).roundToInt(),
                )
            }
            .width(156.dp),
    ) {
        Text(
            text = node.label,
            color = HighContrastText.copy(alpha = alpha),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .background(Night.copy(alpha = 0.70f), RoundedCornerShape(8.dp))
                .padding(horizontal = 6.dp, vertical = 3.dp),
        )
        if (!node.direct || !node.trusted) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = node.routeLabel,
                color = color.copy(alpha = alpha),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(Night.copy(alpha = 0.60f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .size(if (node.direct) 16.dp else (12 * markerScale).dp)
                .background(color.copy(alpha = alpha), RoundedCornerShape(50)),
        )
    }
}

private fun radarNodeColor(node: RadarNode): androidx.compose.ui.graphics.Color = when {
    node.trusted && node.direct -> TacticalGreen
    node.trusted -> Amber
    else -> androidx.compose.ui.graphics.Color(0xFF9AA0A0)
}

private fun radarPointForNode(node: RadarNode, center: Offset, maxRadiusPx: Float, visibleRadiusMeters: Int): Offset {
    val angle = radarAngleForDevice(node.deviceId)
    val distanceRatio = (node.distanceRangeMeters.midMeters.toFloat() / visibleRadiusMeters).coerceAtMost(1f)
    val radius = maxRadiusPx * distanceRatio
    return Offset(
        x = center.x + cos(angle).toFloat() * radius,
        y = center.y + sin(angle).toFloat() * radius,
    )
}

private fun radarAngleForDevice(deviceId: String): Double {
    val bucket = abs(deviceId.hashCode() % 360)
    return bucket * PI / 180.0
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRadarGrid(center: Offset, maxRadiusPx: Float, pulse: Float) {
    drawRect(RadarDark)
    val gridStep = 36.dp.toPx()
    var x = 0f
    while (x <= size.width) {
        drawLine(RadarGrid.copy(alpha = 0.18f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += gridStep
    }
    var y = 0f
    while (y <= size.height) {
        drawLine(RadarGrid.copy(alpha = 0.18f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += gridStep
    }
    drawLine(RadarGrid.copy(alpha = 0.72f), Offset(center.x, 0f), Offset(center.x, size.height), strokeWidth = 2f)
    drawLine(RadarGrid.copy(alpha = 0.72f), Offset(0f, center.y), Offset(size.width, center.y), strokeWidth = 2f)
    for (ring in 1..6) {
        drawCircle(
            color = RadarGrid.copy(alpha = 0.72f),
            radius = maxRadiusPx * ring / 6f,
            center = center,
            style = Stroke(width = 3f),
        )
    }
    drawCircle(
        color = RadarGrid.copy(alpha = 0.28f * (1f - pulse)),
        radius = maxRadiusPx * pulse,
        center = center,
        style = Stroke(width = 5f),
    )
    drawCircle(
        color = TacticalGreen.copy(alpha = 0.9f),
        radius = 18.dp.toPx(),
        center = center,
        style = Stroke(width = 4f),
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRadarRoutePath(
    node: RadarNode,
    ownDeviceId: String,
    center: Offset,
    nodePoints: Map<String, Offset>,
    pulse: Float,
) {
    val routePoints = node.path.mapNotNull { deviceId ->
        when (deviceId) {
            ownDeviceId -> center
            else -> nodePoints[deviceId]
        }
    }.ifEmpty {
        listOfNotNull(center, nodePoints[node.deviceId])
    }
    if (routePoints.size < 2) return
    val color = radarNodeColor(node)
    val confidenceAlpha = (node.confidencePercent / 72f).coerceIn(0.25f, 1f)
    val animatedAlpha = (0.22f + pulse * 0.18f) * confidenceAlpha
    routePoints.zipWithNext().forEach { (start, end) ->
        drawRadarDottedSegment(start, end, color.copy(alpha = animatedAlpha))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRadarDottedSegment(
    start: Offset,
    end: Offset,
    color: androidx.compose.ui.graphics.Color,
) {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val steps = 18
    for (index in 1 until steps) {
        if (index % 2 == 0) continue
        val t = index / steps.toFloat()
        drawCircle(
            color = color,
            radius = 3.dp.toPx(),
            center = Offset(start.x + dx * t, start.y + dy * t),
        )
    }
}

@Composable
private fun DevicesScreen(
    state: MeshUiState,
    scanPayload: String,
    onScanPayloadChange: (String) -> Unit,
    onApplyPairing: (String) -> Unit,
    onOpenMyQr: () -> Unit,
    onScanQr: () -> Unit,
    onDisconnect: (String) -> Boolean,
    onOpenReadiness: () -> Unit,
    onOpenRadar: () -> Unit,
) {
    val contacts = state.contacts
    val pairingAllowed = state.stealthMode == StealthMode.OFF || state.stealthMode == StealthMode.QUIET
    var disconnectCandidate by remember { mutableStateOf<MeshContact?>(null) }
    disconnectCandidate?.let { contact ->
        AlertDialog(
            onDismissRequest = { disconnectCandidate = null },
            title = { Text(stringResource(R.string.contact_disconnect_title)) },
            text = { Text(stringResource(R.string.contact_disconnect_confirm, contact.callsign)) },
            confirmButton = {
                TextButton(onClick = {
                    onDisconnect(contact.id)
                    disconnectCandidate = null
                }) { Text(stringResource(R.string.contact_disconnect_action)) }
            },
            dismissButton = {
                TextButton(onClick = { disconnectCandidate = null }) { Text(stringResource(R.string.action_no)) }
            },
        )
    }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.nodes_my_profile, state.callsign), fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.node_id_hint), color = androidx.compose.ui.graphics.Color.LightGray, fontSize = 12.sp)
                Text(state.deviceId.take(10), color = androidx.compose.ui.graphics.Color.LightGray, fontSize = 12.sp)
                Text(stringResource(R.string.network_endpoint_label, state.endpoint), color = androidx.compose.ui.graphics.Color.Gray, fontSize = 11.sp)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Button(onClick = onOpenMyQr, enabled = pairingAllowed, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                Icon(Icons.Default.Share, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.nodes_my_qr))
            }
            Spacer(Modifier.width(12.dp))
            Button(onClick = onScanQr, enabled = pairingAllowed, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                Icon(Icons.Default.Add, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.nodes_scan))
            }
        }
        OutlinedButton(
            onClick = onOpenReadiness,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) {
            Icon(Icons.Default.Warning, null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.nodes_readiness_action))
        }
        OutlinedButton(
            onClick = onOpenRadar,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = TacticalGreen),
        ) {
            Icon(Icons.Default.Info, null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.nodes_radar_action))
        }
        if (!pairingAllowed) {
            Text(stringResource(R.string.stealth_pairing_blocked), color = Amber, fontSize = 12.sp)
        }
        OutlinedTextField(
            value = scanPayload,
            onValueChange = onScanPayloadChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.scan_placeholder)) },
            singleLine = true
        )

        Button(
            onClick = { onApplyPairing(scanPayload) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            enabled = pairingAllowed && scanPayload.isNotBlank()
        ) {
            Icon(Icons.Default.Add, null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_apply))
        }

        if (contacts.isEmpty()) {
            Text(stringResource(R.string.nodes_empty_hint), color = androidx.compose.ui.graphics.Color.Gray)
        }
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(contacts) { contact ->
                val label = if (contact.trusted) stringResource(R.string.contact_trusted) else stringResource(R.string.contact_untrusted)
                Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${contact.callsign} · $label", fontWeight = FontWeight.Bold)
                            Text(contact.sas, color = androidx.compose.ui.graphics.Color.Gray, fontSize = 12.sp)
                        }
                        Text(stringResource(R.string.radio_contact_channel, radioChannelLabel(contact.radioChannel)), color = TacticalGreen, fontSize = 11.sp)
                        Text(stringResource(R.string.nodes_last_seen_label, formatTime(contact.lastSeenEpochMs)), color = androidx.compose.ui.graphics.Color.Gray, fontSize = 11.sp)
                        Text(stringResource(if (state.activeLinks > 0) R.string.contact_link_available else R.string.contact_link_waiting), color = androidx.compose.ui.graphics.Color.LightGray, fontSize = 11.sp)
                        OutlinedButton(
                            onClick = { disconnectCandidate = contact },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertRed),
                        ) {
                            Icon(Icons.Default.Delete, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.contact_disconnect_action))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QrDialog(payload: String, onDismiss: () -> Unit) {
    val bitmap = remember(payload) { rememberQrBitmap(payload) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.nodes_my_qr)) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                bitmap?.let {
                    Image(bitmap = it.asImageBitmap(), contentDescription = stringResource(R.string.nodes_my_qr), modifier = Modifier.size(280.dp), filterQuality = FilterQuality.None)
                }
                Text(stringResource(R.string.qr_hint), color = androidx.compose.ui.graphics.Color.Gray, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        }
    )
}

@Composable
private fun SecureWindowEffect(enabled: Boolean) {
    val activity = LocalActivity.current
    DisposableEffect(activity, enabled) {
        if (enabled) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            if (enabled) activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

@Composable
private fun StatusCard(title: String, detail: String, color: androidx.compose.ui.graphics.Color, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).background(color.copy(alpha = 0.16f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = color)
            }
            Spacer(Modifier.width(16.dp))
            Column {
                Text(title, color = color, fontWeight = FontWeight.Bold)
                Text(detail)
            }
        }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Text(value, fontWeight = FontWeight.Bold)
    }
}

private fun rememberQrBitmap(payload: String): Bitmap? {
    return try {
        val matrix = QRCodeWriter().encode(
            payload,
            BarcodeFormat.QR_CODE,
            640,
            640,
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 3),
        )
        val bmp = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        for (x in 0 until matrix.width) {
            for (y in 0 until matrix.height) {
                bmp.setPixel(x, y, if (matrix[x, y]) BLACK else WHITE)
            }
        }
        bmp
    } catch (_: Throwable) {
        null
    }
}

@Composable
private fun formatTime(epochMs: Long?): String {
    if (epochMs == null) return stringResource(R.string.nodes_never_seen)
    return remember(epochMs) { SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(epochMs)) }
}
