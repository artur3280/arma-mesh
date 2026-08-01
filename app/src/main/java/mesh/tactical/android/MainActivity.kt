package mesh.tactical.android

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color.BLACK
import android.graphics.Color.WHITE
import android.media.AudioAttributes
import android.os.Build
import android.os.Bundle
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.LocalActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.io.File
import java.util.Base64
import java.util.Date
import java.util.Locale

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
    val state by runtime.state.collectAsState()
    var tab by remember { mutableStateOf(Tab.NETWORK) }
    var selectedContactId by remember { mutableStateOf<String?>(null) }
    var showMyQr by remember { mutableStateOf(false) }
    var scanPayload by remember { mutableStateOf("") }
    var scanResultMessage by remember { mutableStateOf<String?>(null) }
    var audioPermissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val snackbarHostState = remember { SnackbarHostState() }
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
    val audioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        audioPermissionGranted = granted
        if (!granted) scanResultMessage = context.getString(R.string.radio_permission_denied)
    }

    LaunchedEffect(runtime) { runtime.setPermissionsGranted(radioGranted()) }

    DisposableEffect(runtime) {
        onDispose { runtime.stop() }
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

    Scaffold(
        modifier = Modifier.clearFocusOnTap(focusManager),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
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
                    state,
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
                ) { contactId, body ->
                    runtime.sendMessage(contactId, body)
                }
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
                )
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

private fun Modifier.clearFocusOnTap(focusManager: FocusManager): Modifier = pointerInput(focusManager) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val up = waitForUpOrCancellation()
        if (up != null && !up.isConsumed) {
            focusManager.clearFocus(force = true)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NetworkScreen(
    state: MeshUiState,
    onRequestPermissions: () -> Unit,
    onRelayChange: (Boolean) -> Unit,
    onStealthModeChange: (StealthMode) -> Unit,
    onOpenStealthWindow: () -> Unit,
) {
    val trustedContacts = state.contacts.count { it.trusted }
    val queued = state.conversations.values.flatten().count { it.state == DeliveryState.QUEUED || it.state == DeliveryState.IN_TRANSIT }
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
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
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
    val activePlayers = remember { mutableStateListOf<MediaPlayer>() }
    var channel by remember { mutableStateOf(state.radioChannel) }
    var channelExpanded by remember { mutableStateOf(false) }
    var privateContactId by remember { mutableStateOf<String?>(null) }
    var privateExpanded by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var operationMessage by remember { mutableStateOf<String?>(null) }
    val trusted = state.contacts.filter { it.trusted }
    val channelRecipients = resolveRadioRecipients(channel, trusted, privateContactId)
    val canSend = channelRecipients.isNotEmpty()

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

    DisposableEffect(Unit) {
        onDispose {
            recorder.stop()
            activePlayers.toList().forEach { runCatching { it.release() } }
            activePlayers.clear()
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
                            .background(if (recording) AlertRed else TacticalGreen, RoundedCornerShape(8.dp))
                            .pointerInput(audioPermissionGranted, channel, privateContactId, canSend, channelRecipients.size) {
                                detectTapGestures(onPress = {
                                    if (!audioPermissionGranted) {
                                        onRequestAudioPermission()
                                        return@detectTapGestures
                                    }
                                    if (!canSend) {
                                        operationMessage = context.getString(R.string.radio_no_recipients)
                                        return@detectTapGestures
                                    }
                                    if (!recorder.start()) {
                                        operationMessage = context.getString(R.string.radio_record_failed)
                                        return@detectTapGestures
                                    }
                                    recording = true
                                    val released = tryAwaitRelease()
                                    val recorded = recorder.stop()
                                    recording = false
                                    if (released && recorded != null) {
                                        val ok = onSend(channel, recorded.bytes, recorded.durationMs, privateContactId)
                                        if (!ok) operationMessage = context.getString(R.string.radio_send_failed)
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
            RadioMessageCard(message = message, onPlay = { playRadioMessage(context, message, activePlayers) })
        }
    }
}

@Composable
private fun RadioMessageCard(message: RadioMessage, onPlay: () -> Unit) {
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
                if (message.audioBase64.isBlank()) {
                    Text(
                        stringResource(R.string.radio_audio_purged_after_delivery),
                        color = androidx.compose.ui.graphics.Color.Gray,
                        fontSize = 12.sp,
                    )
                } else {
                    Button(onClick = onPlay, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.radio_play))
                    }
                }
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

private fun playRadioMessage(context: Context, message: RadioMessage, activePlayers: MutableList<MediaPlayer>) {
    val bytes = runCatching { Base64.getUrlDecoder().decode(message.audioBase64) }.getOrNull() ?: return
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

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ChatScreen(
    state: MeshUiState,
    selectedContactId: String?,
    onSelectContact: (String) -> Unit,
    onBack: () -> Unit,
    onDeleteChat: (String) -> Unit,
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
                items(messages.asReversed()) { MessageBubble(it) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            Button(
                onClick = {
                    if (draft.isNotBlank()) {
                        onSend(selectedContactId, draft.trim())
                        draft = ""
                    }
                },
                modifier = Modifier.heightIn(min = 52.dp)
            ) {
                Icon(Icons.Default.Send, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.chat_send))
            }
        }
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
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
            Text(message.body)
            Text("$status · $ts", fontSize = 12.sp, color = androidx.compose.ui.graphics.Color.Gray)
            message.reason?.let {
                Text(it, color = androidx.compose.ui.graphics.Color.Red, fontSize = 11.sp)
            }
        }
    }
    Spacer(Modifier.height(2.dp))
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
