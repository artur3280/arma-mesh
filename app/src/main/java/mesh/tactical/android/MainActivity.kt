package mesh.tactical.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { TacticalMeshApp() }
    }
}

private val Night = Color(0xFF101410)
private val Panel = Color(0xFF1A211A)
private val TacticalGreen = Color(0xFF9BD67D)
private val Amber = Color(0xFFFFC857)

@Composable
fun TacticalMeshApp() {
    var callsign by remember { mutableStateOf("") }
    MaterialTheme(colorScheme = darkColorScheme(primary = TacticalGreen, secondary = Amber, background = Night, surface = Panel)) {
        Surface(Modifier.fillMaxSize()) {
            if (callsign.isBlank()) Onboarding { callsign = it } else MeshHome(callsign)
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
        Text(stringResource(R.string.onboarding_subtitle), color = Color.LightGray)
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(value, { value = it.take(32) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.onboarding_callsign_label)) }, singleLine = true)
        Spacer(Modifier.height(16.dp))
        Button({ onContinue(value.trim()) }, enabled = value.trim().isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.onboarding_create_node))
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.prototype_note), color = Color.Gray, fontSize = 12.sp)
    }
}

private enum class Tab { NETWORK, CHAT, DEVICES }
private data class Contact(val name: String, val detail: String, val online: Boolean)

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun MeshHome(callsign: String) {
    var tab by remember { mutableStateOf(Tab.NETWORK) }
    Scaffold(
        topBar = { TopAppBar(title = { Column { Text(callsign, fontWeight = FontWeight.Bold); Text(stringResource(R.string.top_node_label), fontSize = 11.sp, color = TacticalGreen) } }) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = tab == Tab.NETWORK, onClick = { tab = Tab.NETWORK }, icon = { Icon(Icons.Default.Home, null) }, label = { Text(stringResource(R.string.tab_network)) })
                NavigationBarItem(selected = tab == Tab.CHAT, onClick = { tab = Tab.CHAT }, icon = { Icon(Icons.Default.Email, null) }, label = { Text(stringResource(R.string.tab_chat)) })
                NavigationBarItem(selected = tab == Tab.DEVICES, onClick = { tab = Tab.DEVICES }, icon = { Icon(Icons.Default.Person, null) }, label = { Text(stringResource(R.string.tab_nodes)) })
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (tab) { Tab.NETWORK -> NetworkScreen(); Tab.CHAT -> ChatScreen(); Tab.DEVICES -> DevicesScreen() }
        }
    }
}

@Composable
private fun NetworkScreen() = LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    item { StatusCard(stringResource(R.string.network_transport_title), stringResource(R.string.network_transport_detail), Amber, Icons.Default.Warning) }
    item { StatusCard(stringResource(R.string.network_relay_title), stringResource(R.string.network_relay_detail), TacticalGreen, Icons.Default.Send) }
    item { StatusCard(stringResource(R.string.network_internet_title), stringResource(R.string.network_internet_detail), TacticalGreen, Icons.Default.CheckCircle) }
    item {
        Card(colors = CardDefaults.cardColors(containerColor = Panel)) { Column(Modifier.padding(18.dp)) {
            Text(stringResource(R.string.diagnostics_title), color = TacticalGreen, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Metric(stringResource(R.string.metric_peers_label), "0")
            Metric(stringResource(R.string.metric_trusted_contacts_label), "0")
            Metric(stringResource(R.string.metric_protocol_label), "v1")
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.diagnostics_note), color = Color.Gray, fontSize = 12.sp)
        } }
    }
}

@Composable
private fun StatusCard(title: String, detail: String, color: Color, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel)) { Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).background(color.copy(alpha=.15f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = color) }
        Spacer(Modifier.width(16.dp)); Column { Text(title, color = color, fontWeight = FontWeight.Bold); Text(detail) }
    } }
}

@Composable private fun Metric(label: String, value: String) = Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) { Text(label); Text(value, fontWeight = FontWeight.Bold) }

@Composable
private fun ChatScreen() {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Default.Lock, null, tint = TacticalGreen, modifier = Modifier.size(52.dp)); Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.chat_empty_title), fontWeight = FontWeight.Bold, fontSize = 20.sp)
        Text(stringResource(R.string.chat_empty_hint), Modifier.padding(28.dp), color = Color.LightGray)
        Button({}, Modifier.heightIn(min = 52.dp)) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.chat_scan_qr)) }
    }
}

@Composable
private fun DevicesScreen() {
    val contacts = listOf<Contact>()
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button({}, Modifier.weight(1f).heightIn(min = 52.dp)) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.nodes_my_qr)) }
            OutlinedButton({}, Modifier.weight(1f).heightIn(min = 52.dp)) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.nodes_scan)) }
        } }
        if (contacts.isEmpty()) item { Text(stringResource(R.string.nodes_empty_hint), Modifier.padding(top = 32.dp), color = Color.Gray) }
        items(contacts) { Text(it.name) }
    }
}
