package com.axisogai.universalremote

import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.viewinterop.AndroidView
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.framework.CastButtonFactory
import com.google.android.gms.cast.framework.CastContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {
    private lateinit var discovery: NetworkDiscovery
    private lateinit var fireTvService: FireTvAdbConnectionService
    private lateinit var androidTvIdentityStore: AndroidTvIdentityStore
    private lateinit var samsungIdentityStore: SamsungRemoteIdentityStore
    private var activeSamsungConnection: SamsungRemoteClient.Connection? = null
    private var connectedSamsungHost by mutableStateOf<String?>(null)
    private lateinit var devicePreferencesStore: DevicePreferencesStore
    private var castContext: CastContext? = null
    private var activeAndroidTvConnection: AndroidTvRemoteTlsClient.Connection? = null
    private var connectedAndroidTvHost by mutableStateOf<String?>(null)
    private var pendingAndroidTvPairing: AndroidTvPairingTlsClient.PendingPairing? = null
    private var pendingAndroidTvTarget: AndroidTvRemoteTarget? = null
    private var activeFireTvConnection: FireTvAdbConnection? = null
    private var connectedFireTvHost by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val previousCrash = CrashReportStore.read(applicationContext)
        if (previousCrash != null) {
            setContent {
                RemoteStudioTheme {
                    CrashReportScreen(
                        report = previousCrash,
                        onShare = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Universal Remote Studio — relatório de falha")
                                putExtra(Intent.EXTRA_TEXT, previousCrash)
                            }
                            startActivity(Intent.createChooser(send, "Compartilhar relatório"))
                        },
                        onDismiss = {
                            CrashReportStore.clear(applicationContext)
                            recreate()
                        }
                    )
                }
            }
            return
        }
        discovery = NetworkDiscovery(this)
        fireTvService = FireTvAdbConnectionService(applicationContext)
        androidTvIdentityStore = AndroidTvIdentityStore(applicationContext)
        samsungIdentityStore = SamsungRemoteIdentityStore(applicationContext)
        devicePreferencesStore = DevicePreferencesStore(applicationContext)
        castContext = runCatching { CastContext.getSharedInstance(applicationContext) }.getOrNull()
        setContent {
            val devices by discovery.devices.collectAsState()
            val scanning by discovery.scanning.collectAsState()
            var pendingRoku by remember { mutableStateOf<DiscoveredDevice?>(null) }
            var pendingRokuControl by remember { mutableStateOf<DiscoveredDevice?>(null) }
            var rokuControlDevice by remember { mutableStateOf<DiscoveredDevice?>(null) }
            var rokuBusy by remember { mutableStateOf(false) }
            var rokuKeyBusy by remember { mutableStateOf(false) }
            var rokuResult by remember { mutableStateOf<String?>(null) }
            var pendingFireTv by remember { mutableStateOf<DiscoveredDevice?>(null) }
            var pendingForgetFireTvIdentity by remember { mutableStateOf(false) }
            var fireTvBusy by remember { mutableStateOf(false) }
            var fireTvResult by remember { mutableStateOf<String?>(null) }
            var fireTvKeyBusy by remember { mutableStateOf(false) }
            var samsungBusy by remember { mutableStateOf(false) }
            var samsungKeyBusy by remember { mutableStateOf(false) }
            var samsungResult by remember { mutableStateOf<String?>(null) }
            var selectedRemote by remember { mutableStateOf<String?>(null) }
            var showOnlyConnectable by remember { mutableStateOf(true) }
            var deviceSearchQuery by remember { mutableStateOf("") }
            var expandedDeviceIds by remember { mutableStateOf(setOf<String>()) }
            var favoriteDeviceIds by remember { mutableStateOf(devices.map { it.id }.filter { devicePreferencesStore.isFavorite(it) }.toSet()) }
            var ignoredDeviceIds by remember { mutableStateOf(devicePreferencesStore.ignoredDevices().keys) }
            var pendingRenameDevice by remember { mutableStateOf<DiscoveredDevice?>(null) }
            var renameValue by remember { mutableStateOf("") }
            var showIgnoredDevices by remember { mutableStateOf(false) }
            var pendingAndroidTv by remember { mutableStateOf<DiscoveredDevice?>(null) }
            var androidTvBusy by remember { mutableStateOf(false) }
            var androidTvKeyBusy by remember { mutableStateOf(false) }
            var androidTvResult by remember { mutableStateOf<String?>(null) }
            var androidTvPinDialog by remember { mutableStateOf(false) }
            var androidTvPin by remember { mutableStateOf("") }
            var pendingForgetAndroidTv by remember { mutableStateOf<AndroidTvRemoteTarget?>(null) }
            var androidTvIdentityRevision by remember { mutableStateOf(0) }
            var androidTvActiveFeatures by remember { mutableStateOf(0L) }


            LaunchedEffect(devices) {
                favoriteDeviceIds = devices.filter { devicePreferencesStore.isFavorite(it.id) }.map { it.id }.toSet()
            }

            fun sendAndroidTvKey(key: AndroidTvRemoteKey) {
                val connection = activeAndroidTvConnection
                if (connection == null || !connection.isConnected) {
                    connection?.close()
                    activeAndroidTvConnection = null
                    connectedAndroidTvHost = null
                    androidTvActiveFeatures = 0L
                    androidTvResult = "A conexão Android TV foi encerrada. Conecte novamente."
                    return
                }
                if (androidTvKeyBusy) return
                androidTvKeyBusy = true
                lifecycleScope.launch {
                    val result = runCatching {
                        withContext(Dispatchers.IO) { connection.sendKey(key) }
                    }
                    result.fold(
                        onSuccess = { androidTvResult = "Comando ${key.name} enviado ao Android TV." },
                        onFailure = { error ->
                            connection.close()
                            if (activeAndroidTvConnection === connection) {
                                activeAndroidTvConnection = null
                                connectedAndroidTvHost = null
                                androidTvActiveFeatures = 0L
                            }
                            androidTvResult = "Falha no controle Android TV: ${error.message ?: "erro de comunicação"}."
                        }
                    )
                    androidTvKeyBusy = false
                }
            }

            fun startAndroidTvConnection(device: DiscoveredDevice) {
                val target = AndroidTvRemoteTargetPolicy.fromDiscovered(device)
                if (target == null) {
                    androidTvResult = "O serviço Android TV Remote não anunciou um endpoint compatível."
                    return
                }
                if (connectedAndroidTvHost == target.host) {
                    activeAndroidTvConnection?.close()
                    activeAndroidTvConnection = null
                    connectedAndroidTvHost = null
                    androidTvActiveFeatures = 0L
                    androidTvResult = "Conexão com ${device.name} encerrada."
                    return
                }
                androidTvBusy = true
                lifecycleScope.launch {
                    val paired = withContext(Dispatchers.IO) {
                        androidTvIdentityStore.pinnedServerFingerprint(target) != null
                    }
                    if (paired) {
                        val result = runCatching {
                            withContext(Dispatchers.IO) {
                                AndroidTvRemoteTlsClient(androidTvIdentityStore).connect(target)
                            }
                        }
                        result.fold(
                            onSuccess = { connection ->
                                activeAndroidTvConnection?.close()
                                activeAndroidTvConnection = connection
                                connectedAndroidTvHost = target.host
                                selectedRemote = "android"
                                androidTvActiveFeatures = connection.activeFeatures
                                androidTvResult = "Conectado com segurança a ${device.name}."
                            },
                            onFailure = { error ->
                                androidTvResult = "Não foi possível conectar ao Android TV: ${error.message ?: "erro de comunicação"}."
                            }
                        )
                        androidTvBusy = false
                    } else {
                        val result = runCatching {
                            withContext(Dispatchers.IO) {
                                AndroidTvPairingTlsClient(androidTvIdentityStore)
                                    .beginPairing(target, "Universal Remote Studio")
                            }
                        }
                        result.fold(
                            onSuccess = { pending ->
                                pendingAndroidTvPairing?.close()
                                pendingAndroidTvPairing = pending
                                pendingAndroidTvTarget = target
                                androidTvPin = ""
                                androidTvPinDialog = true
                                androidTvResult = "A TV iniciou o pareamento. Digite no app o código hexadecimal exibido na tela da televisão."
                            },
                            onFailure = { error ->
                                androidTvResult = "Não foi possível iniciar o pareamento: ${error.message ?: "erro de comunicação"}."
                            }
                        )
                        androidTvBusy = false
                    }
                }
            }

            fun sendRokuKey(device: DiscoveredDevice, key: RokuEcpKey) {
                if (rokuKeyBusy) return
                val host = device.host ?: return
                rokuKeyBusy = true
                lifecycleScope.launch {
                    val result = runCatching {
                        withContext(Dispatchers.IO) { RokuEcpClient().sendKeypress(host, key) }
                    }
                    rokuResult = result.fold(
                        onSuccess = { "Tecla ${key.endpoint} enviada ao Roku em $host." },
                        onFailure = { "Falha ao enviar tecla ao Roku: ${it.message ?: "erro de comunicação"}. Verifique a rede e a opção de controle por aplicativos móveis." }
                    )
                    rokuKeyBusy = false
                }
            }


            fun sendSamsungKey(key: SamsungRemoteKey) {
                val connection = activeSamsungConnection
                if (connection == null || !connection.isConnected) {
                    samsungResult = "A conexão Samsung não está ativa. Reconecte pela lista de dispositivos."
                    connectedSamsungHost = null
                    activeSamsungConnection = null
                    return
                }
                if (samsungKeyBusy) return
                samsungKeyBusy = true
                lifecycleScope.launch {
                    val result = runCatching { withContext(Dispatchers.IO) { connection.send(key) } }
                    result.fold(
                        onSuccess = { samsungResult = "Comando ${key.samsungKey} enviado à Samsung." },
                        onFailure = { error ->
                            connection.close()
                            if (activeSamsungConnection === connection) {
                                activeSamsungConnection = null
                                connectedSamsungHost = null
                            }
                            samsungResult = "Falha no controle Samsung: ${error.message ?: "erro de comunicação"}."
                        }
                    )
                    samsungKeyBusy = false
                }
            }

            fun connectSamsung(device: DiscoveredDevice) {
                val host = device.host ?: return
                if (connectedSamsungHost == host && activeSamsungConnection?.isConnected == true) {
                    activeSamsungConnection?.close()
                    activeSamsungConnection = null
                    connectedSamsungHost = null
                    samsungResult = "Conexão Samsung encerrada. A autorização foi preservada."
                    return
                }
                if (samsungBusy) return
                samsungBusy = true
                samsungResult = if (runCatching { samsungIdentityStore.token(host) }.getOrNull() == null)
                    "Aguardando autorização única na tela da Samsung. Confirme o aviso na TV."
                else "Reconectando com a autorização já salva; a TV não deve solicitar novo pareamento."
                lifecycleScope.launch {
                    val result = runCatching {
                        withContext(Dispatchers.IO) { SamsungRemoteClient(samsungIdentityStore).connect(host) }
                    }
                    result.fold(
                        onSuccess = { connection ->
                            activeSamsungConnection?.close()
                            activeSamsungConnection = connection
                            connectedSamsungHost = host
                            selectedRemote = "samsung"
                            samsungResult = "Conectado à Samsung. Autorização salva para as próximas conexões."
                        },
                        onFailure = { error ->
                            samsungResult = "Não foi possível conectar à Samsung: ${error.message ?: "erro de comunicação"}. Se a TV exibir autorização, confirme uma única vez."
                        }
                    )
                    samsungBusy = false
                }
            }

            fun wakeSamsung(host: String) {
                if (samsungBusy) return
                samsungBusy = true
                lifecycleScope.launch {
                    val sent = runCatching { withContext(Dispatchers.IO) { SamsungWakeOnLan.send(host) } }.getOrDefault(false)
                    samsungResult = if (sent) "Pacote Wake-on-LAN enviado. A inicialização depende de a TV aceitar despertar pela rede."
                        else "Não foi possível obter o MAC da TV na tabela de rede. Ligue a TV e conecte uma vez antes de testar o despertar."
                    samsungBusy = false
                }
            }

            val fireTvKeyQueue = remember { mutableListOf<FireTvRemoteKey>() }
            var fireTvQueueRunning by remember { mutableStateOf(false) }

            fun sendFireTvKey(key: FireTvRemoteKey) {
                val connection = activeFireTvConnection
                if (connection == null || !connection.isConnected) {
                    activeFireTvConnection?.close()
                    activeFireTvConnection = null
                    fireTvResult = "A sessão ADB do Fire TV não está ativa. O controle continuará visível; use Reconectar no dispositivo para restabelecer a sessão."
                    return
                }

                // Never drop rapid taps: serialize them through the persistent ADB stream.
                fireTvKeyQueue.add(key)
                if (fireTvQueueRunning) return
                fireTvQueueRunning = true
                fireTvKeyBusy = true
                lifecycleScope.launch {
                    while (fireTvKeyQueue.isNotEmpty()) {
                        val nextKey = fireTvKeyQueue.removeAt(0)
                        val current = activeFireTvConnection
                        if (current == null || !current.isConnected) {
                            fireTvKeyQueue.clear()
                            fireTvResult = "A sessão ADB foi encerrada antes do envio de todas as teclas."
                            break
                        }
                        val result = runCatching {
                            withContext(Dispatchers.IO) { current.sendKey(nextKey) }
                        }
                        val error = result.exceptionOrNull()
                        if (error != null) {
                            current.close()
                            if (activeFireTvConnection === current) activeFireTvConnection = null
                            fireTvKeyQueue.clear()
                            fireTvResult = "Falha ao enviar tecla ao Fire TV (${error.javaClass.simpleName}): ${error.message ?: "erro de comunicação"}. A identidade RSA foi preservada e o controle continua aberto."
                            break
                        }
                        fireTvResult = "Comando ${nextKey.name} enviado ao Fire TV."
                    }
                    fireTvKeyBusy = false
                    fireTvQueueRunning = false
                }
            }

            fun sendFireTvControlKey(key: FireTvRemoteKey) {
                val samsungKey = when (key) {
                    FireTvRemoteKey.POWER -> SamsungRemoteKey.POWER
                    FireTvRemoteKey.VOLUME_UP -> SamsungRemoteKey.VOLUME_UP
                    FireTvRemoteKey.VOLUME_DOWN -> SamsungRemoteKey.VOLUME_DOWN
                    FireTvRemoteKey.MUTE -> SamsungRemoteKey.MUTE
                    else -> null
                }
                if (samsungKey != null && activeSamsungConnection?.isConnected == true) {
                    sendSamsungKey(samsungKey)
                } else {
                    sendFireTvKey(key)
                }
            }

            fun connectFireTv(device: DiscoveredDevice) {
                val host = device.host ?: return
                if (connectedFireTvHost == host && activeFireTvConnection?.isConnected == true) {
                    activeFireTvConnection?.close()
                    activeFireTvConnection = null
                    connectedFireTvHost = null
                    fireTvResult = "Conexão com ${device.name} encerrada. A aprovação foi preservada."
                    return
                }
                if (fireTvBusy) return
                fireTvBusy = true
                fireTvResult = if (devicePreferencesStore.isFireTvAuthorized(device.id))
                    "Reconectando a ${device.name} com a aprovação já salva."
                else "Conectando a ${device.name}. Se a TV solicitar, aprove a chave RSA e marque Sempre permitir."
                lifecycleScope.launch {
                    val result = runCatching {
                        withContext(Dispatchers.IO) {
                            fireTvService.connect(FireTvAdbTarget(host, 5555))
                        }
                    }
                    result.fold(
                        onSuccess = { connection ->
                            activeFireTvConnection?.close()
                            activeFireTvConnection = connection
                            connectedFireTvHost = host
                            runCatching { devicePreferencesStore.setFireTvAuthorized(device.id, true) }
                            selectedRemote = "fire"
                            fireTvResult = "Conectado a ${device.name}. A aprovação deste dispositivo foi salva para as próximas conexões."
                        },
                        onFailure = { error ->
                            val detail = error.message.orEmpty()
                            if (detail.contains("rejected the saved ADB identity", ignoreCase = true)) {
                                devicePreferencesStore.setFireTvAuthorized(device.id, false)
                                fireTvResult = "O Fire TV não reconheceu a identidade RSA salva. A aprovação deste dispositivo será solicitada novamente; a identidade local foi preservada."
                            } else {
                                val reason = when (error) {
                                    is java.net.ConnectException ->
                                        "A porta TCP 5555 recusou a conexão. Verifique se a Depuração ADB está ativada e se o IP pertence ao Stick."
                                    is java.net.SocketTimeoutException ->
                                        "O Fire TV não respondeu dentro do prazo. Deixe-o ligado e aceite a autorização RSA se aparecer."
                                    is java.net.UnknownHostException ->
                                        "O endereço do Fire TV não pôde ser resolvido. Execute uma nova busca de dispositivos."
                                    else -> detail.ifBlank { "falha de comunicação ou autorização ADB" }
                                }
                                fireTvResult = "Não foi possível conectar ao Fire TV: $reason A identidade RSA salva não foi apagada."
                            }
                        }
                    )
                    fireTvBusy = false
                }
            }

            RemoteStudioTheme {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Text(
                                    when (selectedRemote) {
                                        "samsung" -> "Controle Samsung"
                                        "fire" -> "Controle Fire TV"
                                        "android" -> "Controle Android TV"
                                        "roku" -> "Controle Roku"
                                        else -> "Universal Remote Studio"
                                    }
                                )
                            },
                            navigationIcon = {
                                if (selectedRemote != null) {
                                    TextButton(onClick = { selectedRemote = null }) { Text("‹ Voltar") }
                                }
                            }
                        )
                    }
                ) { padding ->
                    if (selectedRemote != null) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(padding)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            when (selectedRemote) {
                                "samsung" -> {
                                    Text("Samsung Smart TV", style = MaterialTheme.typography.titleLarge)
                                    samsungResult?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                    RemoteButtonRow(listOf(
                                        "⏻ Energia" to { sendSamsungKey(SamsungRemoteKey.POWER) },
                                        "Fonte" to { sendSamsungKey(SamsungRemoteKey.SOURCE) },
                                        "Menu" to { sendSamsungKey(SamsungRemoteKey.MENU) }
                                    ), !samsungKeyBusy)
                                    RemoteDirectionPad(
                                        enabled = !samsungKeyBusy,
                                        up = { sendSamsungKey(SamsungRemoteKey.UP) },
                                        left = { sendSamsungKey(SamsungRemoteKey.LEFT) },
                                        center = { sendSamsungKey(SamsungRemoteKey.ENTER) },
                                        right = { sendSamsungKey(SamsungRemoteKey.RIGHT) },
                                        down = { sendSamsungKey(SamsungRemoteKey.DOWN) }
                                    )
                                    RemoteButtonRow(listOf(
                                        "Voltar" to { sendSamsungKey(SamsungRemoteKey.BACK) },
                                        "Início" to { sendSamsungKey(SamsungRemoteKey.HOME) },
                                        "Sair" to { sendSamsungKey(SamsungRemoteKey.EXIT) }
                                    ), !samsungKeyBusy)
                                    RemoteButtonRow(listOf(
                                        "Vol −" to { sendSamsungKey(SamsungRemoteKey.VOLUME_DOWN) },
                                        "Mudo" to { sendSamsungKey(SamsungRemoteKey.MUTE) },
                                        "Vol +" to { sendSamsungKey(SamsungRemoteKey.VOLUME_UP) }
                                    ), !samsungKeyBusy)
                                    RemoteButtonRow(listOf(
                                        "Canal −" to { sendSamsungKey(SamsungRemoteKey.CHANNEL_DOWN) },
                                        "Guia" to { sendSamsungKey(SamsungRemoteKey.GUIDE) },
                                        "Canal +" to { sendSamsungKey(SamsungRemoteKey.CHANNEL_UP) }
                                    ), !samsungKeyBusy)
                                    Text("Teclado numérico", style = MaterialTheme.typography.titleSmall)
                                    listOf(
                                        listOf(SamsungRemoteKey.DIGIT_1 to "1", SamsungRemoteKey.DIGIT_2 to "2", SamsungRemoteKey.DIGIT_3 to "3"),
                                        listOf(SamsungRemoteKey.DIGIT_4 to "4", SamsungRemoteKey.DIGIT_5 to "5", SamsungRemoteKey.DIGIT_6 to "6"),
                                        listOf(SamsungRemoteKey.DIGIT_7 to "7", SamsungRemoteKey.DIGIT_8 to "8", SamsungRemoteKey.DIGIT_9 to "9"),
                                        listOf(SamsungRemoteKey.INFO to "Info", SamsungRemoteKey.DIGIT_0 to "0", SamsungRemoteKey.EXIT to "Sair")
                                    ).forEach { row ->
                                        RemoteButtonRow(row.map { (key, label) -> label to { sendSamsungKey(key) } }, !samsungKeyBusy)
                                    }
                                    RemoteButtonRow(listOf(
                                        "⏪" to { sendSamsungKey(SamsungRemoteKey.REWIND) },
                                        "⏯" to { sendSamsungKey(SamsungRemoteKey.PLAY_PAUSE) },
                                        "⏹" to { sendSamsungKey(SamsungRemoteKey.STOP) },
                                        "⏩" to { sendSamsungKey(SamsungRemoteKey.FAST_FORWARD) }
                                    ), !samsungKeyBusy)
                                    RemoteButtonRow(listOf(
                                        "Verm." to { sendSamsungKey(SamsungRemoteKey.RED) },
                                        "Verde" to { sendSamsungKey(SamsungRemoteKey.GREEN) },
                                        "Amar." to { sendSamsungKey(SamsungRemoteKey.YELLOW) },
                                        "Azul" to { sendSamsungKey(SamsungRemoteKey.BLUE) }
                                    ), !samsungKeyBusy)
                                    RemoteButtonRow(listOf("Ligar pela rede" to {
                                        connectedSamsungHost?.let { wakeSamsung(it) }
                                    }), !samsungBusy)
                                }
                                "fire" -> {
                                    Text("Amazon Fire TV", style = MaterialTheme.typography.titleLarge)
                                    fireTvResult?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                    if (activeSamsungConnection?.isConnected == true) {
                                        samsungResult?.let { Text("TV Samsung: $it", style = MaterialTheme.typography.bodySmall) }
                                    }
                                    RemoteButtonRow(listOf(
                                        "⏻ Energia" to { sendFireTvControlKey(FireTvRemoteKey.POWER) },
                                        "Config." to { sendFireTvKey(FireTvRemoteKey.SETTINGS) }
                                    ), activeFireTvConnection?.isConnected == true)
                                    RemoteDirectionPad(
                                        enabled = !fireTvKeyBusy,
                                        up = { sendFireTvKey(FireTvRemoteKey.DPAD_UP) },
                                        left = { sendFireTvKey(FireTvRemoteKey.DPAD_LEFT) },
                                        center = { sendFireTvKey(FireTvRemoteKey.DPAD_CENTER) },
                                        right = { sendFireTvKey(FireTvRemoteKey.DPAD_RIGHT) },
                                        down = { sendFireTvKey(FireTvRemoteKey.DPAD_DOWN) }
                                    )
                                    RemoteButtonRow(listOf(
                                        "Voltar" to { sendFireTvKey(FireTvRemoteKey.BACK) },
                                        "Início" to { sendFireTvKey(FireTvRemoteKey.HOME) },
                                        "Menu" to { sendFireTvKey(FireTvRemoteKey.MENU) }
                                    ), activeFireTvConnection?.isConnected == true)
                                    RemoteButtonRow(listOf(
                                        "⏪" to { sendFireTvKey(FireTvRemoteKey.REWIND) },
                                        "⏯" to { sendFireTvKey(FireTvRemoteKey.PLAY_PAUSE) },
                                        "⏩" to { sendFireTvKey(FireTvRemoteKey.FAST_FORWARD) }
                                    ), activeFireTvConnection?.isConnected == true)
                                    RemoteButtonRow(listOf(
                                        "Vol −" to { sendFireTvControlKey(FireTvRemoteKey.VOLUME_DOWN) },
                                        "Mudo" to { sendFireTvControlKey(FireTvRemoteKey.MUTE) },
                                        "Vol +" to { sendFireTvControlKey(FireTvRemoteKey.VOLUME_UP) }
                                    ), activeFireTvConnection?.isConnected == true)
                                    RemoteButtonRow(listOf(
                                        "Canal −" to { sendFireTvKey(FireTvRemoteKey.CHANNEL_DOWN) },
                                        "Info" to { sendFireTvKey(FireTvRemoteKey.INFO) },
                                        "Canal +" to { sendFireTvKey(FireTvRemoteKey.CHANNEL_UP) }
                                    ), activeFireTvConnection?.isConnected == true)
                                    TextButton(onClick = { pendingForgetFireTvIdentity = true }, enabled = !fireTvBusy && !fireTvKeyBusy) { Text("Esquecer identidade ADB") }
                                }
                                "android" -> {
                                    Text("Android TV / Google TV", style = MaterialTheme.typography.titleLarge)
                                    androidTvResult?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                    RemoteButtonRow(listOfNotNull(
                                        if ((androidTvActiveFeatures and AndroidTvRemoteMessageCodec.FEATURE_POWER) != 0L)
                                            "⏻ Energia" to { sendAndroidTvKey(AndroidTvRemoteKey.POWER) } else null,
                                        "Config." to { sendAndroidTvKey(AndroidTvRemoteKey.SETTINGS) },
                                        "TV" to { sendAndroidTvKey(AndroidTvRemoteKey.TV) }
                                    ), !androidTvKeyBusy)
                                    RemoteDirectionPad(
                                        enabled = !androidTvKeyBusy,
                                        up = { sendAndroidTvKey(AndroidTvRemoteKey.DPAD_UP) },
                                        left = { sendAndroidTvKey(AndroidTvRemoteKey.DPAD_LEFT) },
                                        center = { sendAndroidTvKey(AndroidTvRemoteKey.DPAD_CENTER) },
                                        right = { sendAndroidTvKey(AndroidTvRemoteKey.DPAD_RIGHT) },
                                        down = { sendAndroidTvKey(AndroidTvRemoteKey.DPAD_DOWN) }
                                    )
                                    RemoteButtonRow(listOf(
                                        "Voltar" to { sendAndroidTvKey(AndroidTvRemoteKey.BACK) },
                                        "Início" to { sendAndroidTvKey(AndroidTvRemoteKey.HOME) },
                                        "Menu" to { sendAndroidTvKey(AndroidTvRemoteKey.MENU) }
                                    ), !androidTvKeyBusy)
                                    if ((androidTvActiveFeatures and AndroidTvRemoteMessageCodec.FEATURE_VOLUME) != 0L) {
                                        RemoteButtonRow(listOf(
                                            "Vol −" to { sendAndroidTvKey(AndroidTvRemoteKey.VOLUME_DOWN) },
                                            "Mudo" to { sendAndroidTvKey(AndroidTvRemoteKey.MUTE) },
                                            "Vol +" to { sendAndroidTvKey(AndroidTvRemoteKey.VOLUME_UP) }
                                        ), !androidTvKeyBusy)
                                    }
                                    RemoteButtonRow(listOf(
                                        "Canal −" to { sendAndroidTvKey(AndroidTvRemoteKey.CHANNEL_DOWN) },
                                        "Guia" to { sendAndroidTvKey(AndroidTvRemoteKey.GUIDE) },
                                        "Canal +" to { sendAndroidTvKey(AndroidTvRemoteKey.CHANNEL_UP) }
                                    ), !androidTvKeyBusy)
                                    RemoteButtonRow(listOf(
                                        "⏪" to { sendAndroidTvKey(AndroidTvRemoteKey.REWIND) },
                                        "⏯" to { sendAndroidTvKey(AndroidTvRemoteKey.PLAY_PAUSE) },
                                        "⏩" to { sendAndroidTvKey(AndroidTvRemoteKey.FAST_FORWARD) }
                                    ), !androidTvKeyBusy)
                                    Text("Teclado numérico", style = MaterialTheme.typography.titleSmall)
                                    listOf(
                                        listOf(AndroidTvRemoteKey.DIGIT_1 to "1", AndroidTvRemoteKey.DIGIT_2 to "2", AndroidTvRemoteKey.DIGIT_3 to "3"),
                                        listOf(AndroidTvRemoteKey.DIGIT_4 to "4", AndroidTvRemoteKey.DIGIT_5 to "5", AndroidTvRemoteKey.DIGIT_6 to "6"),
                                        listOf(AndroidTvRemoteKey.DIGIT_7 to "7", AndroidTvRemoteKey.DIGIT_8 to "8", AndroidTvRemoteKey.DIGIT_9 to "9"),
                                        listOf(AndroidTvRemoteKey.INFO to "Info", AndroidTvRemoteKey.DIGIT_0 to "0", AndroidTvRemoteKey.CAPTIONS to "CC")
                                    ).forEach { row ->
                                        RemoteButtonRow(row.map { (key, label) -> label to { sendAndroidTvKey(key) } }, !androidTvKeyBusy)
                                    }
                                }
                                "roku" -> {
                                    val roku = rokuControlDevice
                                    Text("Roku", style = MaterialTheme.typography.titleLarge)
                                    rokuResult?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                    if (roku != null) {
                                        RemoteButtonRow(listOf(
                                            "⏻ Desligar" to { sendRokuKey(roku, RokuEcpKey.POWER_OFF) },
                                            "Ligar" to { sendRokuKey(roku, RokuEcpKey.POWER_ON) },
                                            "Info" to { sendRokuKey(roku, RokuEcpKey.INFO) }
                                        ), !rokuKeyBusy)
                                        RemoteDirectionPad(
                                            enabled = !rokuKeyBusy,
                                            up = { sendRokuKey(roku, RokuEcpKey.UP) },
                                            left = { sendRokuKey(roku, RokuEcpKey.LEFT) },
                                            center = { sendRokuKey(roku, RokuEcpKey.SELECT) },
                                            right = { sendRokuKey(roku, RokuEcpKey.RIGHT) },
                                            down = { sendRokuKey(roku, RokuEcpKey.DOWN) }
                                        )
                                        RemoteButtonRow(listOf(
                                            "Voltar" to { sendRokuKey(roku, RokuEcpKey.BACK) },
                                            "Início" to { sendRokuKey(roku, RokuEcpKey.HOME) },
                                            "Buscar" to { sendRokuKey(roku, RokuEcpKey.SEARCH) }
                                        ), !rokuKeyBusy)
                                        RemoteButtonRow(listOf(
                                            "⏪" to { sendRokuKey(roku, RokuEcpKey.REV) },
                                            "⏯" to { sendRokuKey(roku, RokuEcpKey.PLAY) },
                                            "⏩" to { sendRokuKey(roku, RokuEcpKey.FWD) },
                                            "Replay" to { sendRokuKey(roku, RokuEcpKey.INSTANT_REPLAY) }
                                        ), !rokuKeyBusy)
                                        RemoteButtonRow(listOf(
                                            "Vol −" to { sendRokuKey(roku, RokuEcpKey.VOLUME_DOWN) },
                                            "Mudo" to { sendRokuKey(roku, RokuEcpKey.VOLUME_MUTE) },
                                            "Vol +" to { sendRokuKey(roku, RokuEcpKey.VOLUME_UP) }
                                        ), !rokuKeyBusy)
                                        RemoteButtonRow(listOf(
                                            "Canal −" to { sendRokuKey(roku, RokuEcpKey.CHANNEL_DOWN) },
                                            "Guia" to { sendRokuKey(roku, RokuEcpKey.GUIDE) },
                                            "Canal +" to { sendRokuKey(roku, RokuEcpKey.CHANNEL_UP) }
                                        ), !rokuKeyBusy)
                                        RemoteButtonRow(listOf(
                                            "HDMI 1" to { sendRokuKey(roku, RokuEcpKey.INPUT_HDMI_1) },
                                            "HDMI 2" to { sendRokuKey(roku, RokuEcpKey.INPUT_HDMI_2) },
                                            "TV" to { sendRokuKey(roku, RokuEcpKey.INPUT_TUNER) }
                                        ), !rokuKeyBusy)
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = { selectedRemote = null }) { Text("Voltar à lista de dispositivos") }
                        }
                    } else {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Dispositivos", style = MaterialTheme.typography.titleLarge)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FilterChip(
                                    selected = false,
                                    onClick = { showIgnoredDevices = true },
                                    label = { Text("Ignorados (${ignoredDeviceIds.size})") }
                                )
                                InfoPopupButton("Dispositivos ignorados ficam ocultos nas próximas buscas. Você pode restaurá-los por aqui; isso não apaga o pareamento.")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = { if (scanning) discovery.stopDiscovery() else discovery.startDiscovery() },
                                modifier = Modifier.weight(1f)
                            ) {
                                if (scanning) CircularProgressIndicator()
                                else androidx.compose.material3.Icon(Icons.Default.Search, contentDescription = null)
                                Spacer(Modifier.padding(2.dp))
                                Text(if (scanning) "Parar busca" else "Buscar na rede")
                            }
                            InfoPopupButton("A busca procura TVs e aparelhos compatíveis conectados à mesma rede Wi-Fi. Nem todos anunciam serviços detectáveis.")
                        }
                        if (castContext != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AndroidView(
                                    factory = { context ->
                                        // Compose host contexts may expose transparent colorPrimary.
                                        // Supply explicit opaque AppCompat/Android theme colors to MediaRouter.
                                        val castContext = android.view.ContextThemeWrapper(
                                            context,
                                            R.style.CastButtonTheme
                                        )
                                        MediaRouteButton(castContext).also {
                                            CastButtonFactory.setUpMediaRouteButton(castContext, it)
                                        }
                                    },
                                    modifier = Modifier.padding(4.dp)
                                )
                                Text(
                                    "Chromecast / Google Cast",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                InfoPopupButton("Abre o seletor oficial do Google Cast para iniciar uma sessão de transmissão. Não é um controle remoto genérico dos menus da TV.")
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Google Cast indisponível", style = MaterialTheme.typography.bodySmall)
                                InfoPopupButton("O seletor Cast depende do Google Play Services instalado e atualizado neste celular.")
                            }
                        }
                        CastRemotePanel(castContext)
                        fireTvResult?.let {
                            Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                                Text(it, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        androidTvResult?.let {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Text(it, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        rokuResult?.let {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Text(it, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        rokuControlDevice?.let { roku ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("Controle Roku • ${roku.name}", style = MaterialTheme.typography.titleMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendRokuKey(roku, RokuEcpKey.UP) }, enabled = !rokuKeyBusy) { Text("↑") }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendRokuKey(roku, RokuEcpKey.LEFT) }, enabled = !rokuKeyBusy) { Text("←") }
                                        Button(onClick = { sendRokuKey(roku, RokuEcpKey.SELECT) }, enabled = !rokuKeyBusy) { Text("OK") }
                                        Button(onClick = { sendRokuKey(roku, RokuEcpKey.RIGHT) }, enabled = !rokuKeyBusy) { Text("→") }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendRokuKey(roku, RokuEcpKey.DOWN) }, enabled = !rokuKeyBusy) { Text("↓") }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendRokuKey(roku, RokuEcpKey.BACK) }, enabled = !rokuKeyBusy) { Text("Voltar") }
                                        Button(onClick = { sendRokuKey(roku, RokuEcpKey.HOME) }, enabled = !rokuKeyBusy) { Text("Início") }
                                        Button(onClick = { sendRokuKey(roku, RokuEcpKey.INFO) }, enabled = !rokuKeyBusy) { Text("Info") }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendRokuKey(roku, RokuEcpKey.REV) }, enabled = !rokuKeyBusy) { Text("⏪") }
                                        Button(onClick = { sendRokuKey(roku, RokuEcpKey.PLAY) }, enabled = !rokuKeyBusy) { Text("▶") }
                                        Button(onClick = { sendRokuKey(roku, RokuEcpKey.FWD) }, enabled = !rokuKeyBusy) { Text("⏩") }
                                    }
                                    Button(onClick = { sendRokuKey(roku, RokuEcpKey.INSTANT_REPLAY) }, enabled = !rokuKeyBusy) { Text("Repetição instantânea") }
                                    TextButton(onClick = { rokuControlDevice = null }) { Text("Fechar controle Roku") }
                                    Text(
                                        "Se as teclas não responderem, habilite “Control by mobile apps” nas configurações de rede do Roku. O app não altera essa opção.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }

                        if (connectedAndroidTvHost != null) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("Controle Android TV / Google TV", style = MaterialTheme.typography.titleMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendAndroidTvKey(AndroidTvRemoteKey.DPAD_UP) }, enabled = !androidTvKeyBusy) { Text("↑") }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendAndroidTvKey(AndroidTvRemoteKey.DPAD_LEFT) }, enabled = !androidTvKeyBusy) { Text("←") }
                                        Button(onClick = { sendAndroidTvKey(AndroidTvRemoteKey.DPAD_CENTER) }, enabled = !androidTvKeyBusy) { Text("OK") }
                                        Button(onClick = { sendAndroidTvKey(AndroidTvRemoteKey.DPAD_RIGHT) }, enabled = !androidTvKeyBusy) { Text("→") }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendAndroidTvKey(AndroidTvRemoteKey.DPAD_DOWN) }, enabled = !androidTvKeyBusy) { Text("↓") }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendAndroidTvKey(AndroidTvRemoteKey.BACK) }, enabled = !androidTvKeyBusy) { Text("Voltar") }
                                        Button(onClick = { sendAndroidTvKey(AndroidTvRemoteKey.HOME) }, enabled = !androidTvKeyBusy) { Text("Início") }
                                        Button(onClick = { sendAndroidTvKey(AndroidTvRemoteKey.MENU) }, enabled = !androidTvKeyBusy) { Text("Menu") }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendAndroidTvKey(AndroidTvRemoteKey.REWIND) }, enabled = !androidTvKeyBusy) { Text("⏪") }
                                        Button(onClick = { sendAndroidTvKey(AndroidTvRemoteKey.PLAY_PAUSE) }, enabled = !androidTvKeyBusy) { Text("⏯") }
                                        Button(onClick = { sendAndroidTvKey(AndroidTvRemoteKey.FAST_FORWARD) }, enabled = !androidTvKeyBusy) { Text("⏩") }
                                    }
                                    if ((androidTvActiveFeatures and AndroidTvRemoteMessageCodec.FEATURE_VOLUME) != 0L) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(onClick = { sendAndroidTvKey(AndroidTvRemoteKey.VOLUME_DOWN) }, enabled = !androidTvKeyBusy) { Text("Vol −") }
                                            Button(onClick = { sendAndroidTvKey(AndroidTvRemoteKey.MUTE) }, enabled = !androidTvKeyBusy) { Text("Mudo") }
                                            Button(onClick = { sendAndroidTvKey(AndroidTvRemoteKey.VOLUME_UP) }, enabled = !androidTvKeyBusy) { Text("Vol +") }
                                        }
                                    }
                                    if ((androidTvActiveFeatures and AndroidTvRemoteMessageCodec.FEATURE_POWER) != 0L) {
                                        Button(onClick = { sendAndroidTvKey(AndroidTvRemoteKey.POWER) }, enabled = !androidTvKeyBusy) { Text("Ligar / desligar") }
                                    }
                                    Button(onClick = { sendAndroidTvKey(AndroidTvRemoteKey.INFO) }, enabled = !androidTvKeyBusy) { Text("Informações") }
                                    Button(onClick = {
                                        activeAndroidTvConnection?.close()
                                        activeAndroidTvConnection = null
                                        connectedAndroidTvHost = null
                                        androidTvActiveFeatures = 0L
                                        androidTvResult = "Conexão Android TV encerrada."
                                    }, enabled = !androidTvBusy && !androidTvKeyBusy) { Text("Desconectar Android TV") }
                                }
                            }
                        }


                        if (connectedSamsungHost != null) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("Controle Samsung • ${connectedSamsungHost}", style = MaterialTheme.typography.titleMedium)
                                    samsungResult?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendSamsungKey(SamsungRemoteKey.UP) }, enabled = !samsungKeyBusy) { Text("↑") }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendSamsungKey(SamsungRemoteKey.LEFT) }, enabled = !samsungKeyBusy) { Text("←") }
                                        Button(onClick = { sendSamsungKey(SamsungRemoteKey.ENTER) }, enabled = !samsungKeyBusy) { Text("OK") }
                                        Button(onClick = { sendSamsungKey(SamsungRemoteKey.RIGHT) }, enabled = !samsungKeyBusy) { Text("→") }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendSamsungKey(SamsungRemoteKey.DOWN) }, enabled = !samsungKeyBusy) { Text("↓") }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendSamsungKey(SamsungRemoteKey.BACK) }, enabled = !samsungKeyBusy) { Text("Voltar") }
                                        Button(onClick = { sendSamsungKey(SamsungRemoteKey.HOME) }, enabled = !samsungKeyBusy) { Text("Início") }
                                        Button(onClick = { sendSamsungKey(SamsungRemoteKey.POWER) }, enabled = !samsungKeyBusy) { Text("Ligar / desligar") }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendSamsungKey(SamsungRemoteKey.VOLUME_DOWN) }, enabled = !samsungKeyBusy) { Text("Vol −") }
                                        Button(onClick = { sendSamsungKey(SamsungRemoteKey.MUTE) }, enabled = !samsungKeyBusy) { Text("Mudo") }
                                        Button(onClick = { sendSamsungKey(SamsungRemoteKey.VOLUME_UP) }, enabled = !samsungKeyBusy) { Text("Vol +") }
                                    }
                                    Button(onClick = { wakeSamsung(connectedSamsungHost!!) }, enabled = !samsungBusy) { Text("Tentar ligar pela rede") }
                                    Button(onClick = {
                                        activeSamsungConnection?.close()
                                        activeSamsungConnection = null
                                        connectedSamsungHost = null
                                        samsungResult = "Desconectado. Autorização única preservada."
                                    }, enabled = !samsungBusy && !samsungKeyBusy) { Text("Desconectar Samsung") }
                                }
                            }
                        }

                        if (connectedFireTvHost != null) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("Controle Fire TV", style = MaterialTheme.typography.titleMedium)
                                    fireTvResult?.let {
                                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendFireTvKey(FireTvRemoteKey.DPAD_UP) }, enabled = !fireTvKeyBusy) { Text("↑") }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendFireTvKey(FireTvRemoteKey.DPAD_LEFT) }, enabled = !fireTvKeyBusy) { Text("←") }
                                        Button(onClick = { sendFireTvKey(FireTvRemoteKey.DPAD_CENTER) }, enabled = !fireTvKeyBusy) { Text("OK") }
                                        Button(onClick = { sendFireTvKey(FireTvRemoteKey.DPAD_RIGHT) }, enabled = !fireTvKeyBusy) { Text("→") }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendFireTvKey(FireTvRemoteKey.DPAD_DOWN) }, enabled = !fireTvKeyBusy) { Text("↓") }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendFireTvKey(FireTvRemoteKey.BACK) }, enabled = !fireTvKeyBusy) { Text("Voltar") }
                                        Button(onClick = { sendFireTvKey(FireTvRemoteKey.HOME) }, enabled = !fireTvKeyBusy) { Text("Início") }
                                        Button(onClick = { sendFireTvKey(FireTvRemoteKey.MENU) }, enabled = !fireTvKeyBusy) { Text("Menu") }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendFireTvKey(FireTvRemoteKey.REWIND) }, enabled = !fireTvKeyBusy) { Text("⏪") }
                                        Button(onClick = { sendFireTvKey(FireTvRemoteKey.PLAY_PAUSE) }, enabled = !fireTvKeyBusy) { Text("⏯") }
                                        Button(onClick = { sendFireTvKey(FireTvRemoteKey.FAST_FORWARD) }, enabled = !fireTvKeyBusy) { Text("⏩") }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { sendFireTvControlKey(FireTvRemoteKey.VOLUME_DOWN) }, enabled = !fireTvKeyBusy) { Text("Vol −") }
                                        Button(onClick = { sendFireTvControlKey(FireTvRemoteKey.MUTE) }, enabled = !fireTvKeyBusy) { Text("Mudo") }
                                        Button(onClick = { sendFireTvControlKey(FireTvRemoteKey.VOLUME_UP) }, enabled = !fireTvKeyBusy) { Text("Vol +") }
                                    }
                                    Button(
                                        onClick = { pendingForgetFireTvIdentity = true },
                                        enabled = !fireTvBusy && !fireTvKeyBusy
                                    ) { Text("Esquecer identidade ADB") }
                                    Text(
                                        "ADB tradicional não cifra o tráfego. Use somente em rede local confiável.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                        if (devices.isEmpty()) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.large
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    androidx.compose.material3.Icon(
                                        Icons.Default.Devices, contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(if (scanning) "Buscando serviços anunciados na rede..." else "Nenhum dispositivo encontrado ainda.")
                                    Text(
                                        "A descoberta inicial usa serviços de rede. Alguns aparelhos não anunciam sua presença.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        } else {
                            val visibleDevices = devices.filterNot { it.id in ignoredDeviceIds }
                            val prioritizedDevices = visibleDevices.map { device ->
                                val assessment = DeviceClassifier.assess(device)
                                val capabilities = CapabilityRegistry.describe(device, assessment)
                                Triple(device, assessment, capabilities)
                            }.filter { (_, _, capabilities) ->
                                !showOnlyConnectable ||
                                    capabilities.stage == CapabilityStage.CONTROL_IMPLEMENTED_UNVERIFIED ||
                                    capabilities.stage == CapabilityStage.CONTROL_READY ||
                                    capabilities.stage == CapabilityStage.PAIRING_REQUIRED
                            }.sortedWith(
                                compareByDescending<Triple<DiscoveredDevice, DeviceAssessment, DeviceCapabilitySummary>> { favoriteDeviceIds.contains(it.first.id) }
                                    .thenByDescending { it.third.stage == CapabilityStage.CONTROL_READY }
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilterChip(
                                        selected = showOnlyConnectable,
                                        onClick = { showOnlyConnectable = true },
                                        label = { Text("Conectáveis primeiro") }
                                    )
                                    FilterChip(
                                        selected = !showOnlyConnectable,
                                        onClick = { showOnlyConnectable = false },
                                        label = { Text("Todos") }
                                    )
                                    InfoPopupButton("Conectáveis primeiro mostra no topo aparelhos para os quais há um fluxo de controle ou pareamento implementado. Todos também exibe dispositivos detectados sem controle disponível.")
                                }
                                Text(
                                    "${prioritizedDevices.size} de ${visibleDevices.size} dispositivos exibidos • ${favoriteDeviceIds.size} favoritos",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            if (prioritizedDevices.isEmpty()) {
                                Text(
                                    when {
                                        visibleDevices.isEmpty() && ignoredDeviceIds.isNotEmpty() -> "Todos os dispositivos encontrados estão ignorados. Abra “Ignorados” para restaurar algum."
                                        showOnlyConnectable -> "Nenhum dispositivo com controle implementado foi encontrado. Selecione “Todos” para ver os demais."
                                        else -> "Nenhum dispositivo encontrado."
                                    },
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(prioritizedDevices, key = { it.first.id }) { (device, assessment, capabilities) ->
                                        val reportedIdentity = DeviceIdentityDetails.from(device.dialDescription, device.castMetadata)
                                        val displayName = devicePreferencesStore.alias(device.id) ?: reportedIdentity.friendlyName ?: device.name
                                        val expanded = device.id in expandedDeviceIds
                                        val androidTvTarget = AndroidTvRemoteTargetPolicy.fromDiscovered(device)
                                        val paired = androidTvTarget != null && remember(androidTvIdentityRevision, androidTvTarget) {
                                            androidTvIdentityStore.pinnedServerFingerprint(androidTvTarget) != null
                                        }
                                        val isRoku = assessment.ecosystem?.contains("Roku", ignoreCase = true) == true ||
                                            device.serviceType.contains("roku:ecp", ignoreCase = true)
                                        val isSamsung = assessment.ecosystem?.contains("Samsung Smart TV", ignoreCase = true) == true ||
                                            device.serviceType.contains("_samsungmsf", ignoreCase = true)
                                        val isFireTv = assessment.ecosystem?.contains("Amazon Fire TV", ignoreCase = true) == true ||
                                            device.dialDescription?.isAmazonFireTv == true ||
                                            device.serviceType.contains("_amzn-wplay", ignoreCase = true) ||
                                            device.serviceType.contains("whisperplay", ignoreCase = true)
                                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        Text(displayName, style = MaterialTheme.typography.titleMedium)
                                                        if (devicePreferencesStore.alias(device.id) != null) Text(device.name, style = MaterialTheme.typography.labelSmall)
                                                        Text(
                                                            listOfNotNull(assessment.ecosystem, assessment.category.label).joinToString(" • "),
                                                            style = MaterialTheme.typography.labelSmall
                                                        )
                                                        Text(capabilities.stage.label, style = MaterialTheme.typography.labelSmall)
                                                    }
                                                    Column(horizontalAlignment = Alignment.End) {
                                                        TextButton(onClick = {
                                                            val favorite = device.id !in favoriteDeviceIds
                                                            devicePreferencesStore.setFavorite(device.id, favorite)
                                                            favoriteDeviceIds = if (favorite) favoriteDeviceIds + device.id else favoriteDeviceIds - device.id
                                                        }) { Text(if (device.id in favoriteDeviceIds) "★" else "☆") }
                                                        TextButton(onClick = {
                                                            renameValue = devicePreferencesStore.alias(device.id).orEmpty()
                                                            pendingRenameDevice = device
                                                        }) { Text("Apelido") }
                                                        TextButton(onClick = {
                                                            devicePreferencesStore.ignore(device.id, device.name)
                                                            ignoredDeviceIds = devicePreferencesStore.ignoredDevices().keys
                                                        }) { Text("Ignorar") }
                                                        TextButton(onClick = {
                                                            expandedDeviceIds = if (expanded) expandedDeviceIds - device.id else expandedDeviceIds + device.id
                                                        }) { Text(if (expanded) "Recolher" else "Detalhes") }
                                                    }
                                                }
                                                if (androidTvTarget != null) {
                                                    Button(
                                                        onClick = { if (connectedAndroidTvHost == androidTvTarget.host) selectedRemote = "android" else pendingAndroidTv = device },
                                                        enabled = !androidTvBusy && !androidTvKeyBusy
                                                    ) {
                                                        Text(
                                                            when {
                                                                connectedAndroidTvHost == androidTvTarget.host -> "Abrir controle Android TV"
                                                                paired -> "Conectar Android TV"
                                                                else -> "Parear Android TV / Google TV"
                                                            }
                                                        )
                                                    }
                                                    if (paired) TextButton(
                                                        onClick = { pendingForgetAndroidTv = androidTvTarget },
                                                        enabled = !androidTvBusy && !androidTvKeyBusy
                                                    ) { Text("Esquecer pareamento") }
                                                }
                                                if (isRoku && !device.host.isNullOrBlank()) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Button(onClick = { pendingRoku = device }, enabled = !rokuBusy) { Text("Verificar informações") }
                                                        Button(
                                                            onClick = {
                                                                if (rokuControlDevice?.host == device.host) selectedRemote = "roku"
                                                                else pendingRokuControl = device
                                                            },
                                                            enabled = !rokuKeyBusy
                                                        ) { Text(if (rokuControlDevice?.host == device.host) "Abrir controle Roku" else "Ativar controle Roku") }
                                                    }
                                                }

                                                if (isSamsung && !device.host.isNullOrBlank()) {
                                                    Button(onClick = { if (connectedSamsungHost == device.host && activeSamsungConnection?.isConnected == true) selectedRemote = "samsung" else connectSamsung(device) }, enabled = !samsungBusy) {
                                                        Text(
                                                            when {
                                                                connectedSamsungHost == device.host && activeSamsungConnection?.isConnected == true -> "Abrir controle Samsung"
                                                                connectedSamsungHost == device.host -> "Reconectar Samsung"
                                                                else -> if (runCatching { samsungIdentityStore.token(device.host!!) }.getOrNull() != null)
                                                                    "Conectar Samsung (autorização salva)"
                                                                else "Autorizar Samsung (uma vez)"
                                                            }
                                                        )
                                                    }
                                                    Button(onClick = { wakeSamsung(device.host!!) }, enabled = !samsungBusy) {
                                                        Text("Ligar TV pela rede")
                                                    }
                                                }
                                                if (isFireTv && !device.host.isNullOrBlank()) {
                                                    val fireTvSessionActive = connectedFireTvHost == device.host && activeFireTvConnection?.isConnected == true
                                                    Button(onClick = {
                                                        when {
                                                            fireTvSessionActive -> selectedRemote = "fire"
                                                            devicePreferencesStore.isFireTvAuthorized(device.id) -> connectFireTv(device)
                                                            else -> pendingFireTv = device
                                                        }
                                                    }, enabled = !fireTvBusy) {
                                                        Text(
                                                            when {
                                                                fireTvSessionActive -> "Abrir controle Fire TV"
                                                                devicePreferencesStore.isFireTvAuthorized(device.id) -> "Reconectar Fire TV"
                                                                else -> "Conectar ao Fire TV (ADB)"
                                                            }
                                                        )
                                                    }
                                                }
                                                if (expanded) {
                                                    androidx.compose.material3.HorizontalDivider()
                                                    Text(assessment.identityConfidence, style = MaterialTheme.typography.bodySmall)
                                                    reportedIdentity.manufacturer?.let { Text("Fabricante: $it", style = MaterialTheme.typography.bodySmall) }
                                                    reportedIdentity.model?.let { Text("Modelo: $it", style = MaterialTheme.typography.bodySmall) }
                                                    reportedIdentity.modelCode?.let { Text("Código do modelo: $it", style = MaterialTheme.typography.bodySmall) }
                                                    if (reportedIdentity.friendlyName == null && device.serviceType.startsWith("mDNS")) {
                                                        Text("Nome mDNS; fabricante/modelo não confirmados", style = MaterialTheme.typography.labelSmall)
                                                    }
                                                    Text(device.serviceType, style = MaterialTheme.typography.bodySmall)
                                                    device.host?.let { Text("IP: $it", style = MaterialTheme.typography.bodySmall) }
                                                    device.servicePort?.let { Text("Porta anunciada: $it", style = MaterialTheme.typography.bodySmall) }
                                                    Text("Etapa: ${capabilities.stage.label}", style = MaterialTheme.typography.labelMedium)
                                                    capabilities.availableNow.forEach { Text("Disponível: $it", style = MaterialTheme.typography.bodySmall) }
                                                    capabilities.requirements.forEach { Text("Requisito: $it", style = MaterialTheme.typography.bodySmall) }
                                                    capabilities.limitations.forEach { Text("Limitação: $it", style = MaterialTheme.typography.bodySmall) }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            "Sem infravermelho • Rede local • Compatibilidade verificada por etapas",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    }
                }
            }



            pendingRenameDevice?.let { device ->
                AlertDialog(
                    onDismissRequest = { pendingRenameDevice = null },
                    title = { Text("Apelido do dispositivo") },
                    text = {
                        OutlinedTextField(
                            value = renameValue,
                            onValueChange = { renameValue = it.take(48) },
                            label = { Text("Nome personalizado") },
                            placeholder = { Text(device.name) },
                            singleLine = true
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            devicePreferencesStore.setAlias(device.id, renameValue)
                            pendingRenameDevice = null
                        }) { Text("Salvar") }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            renameValue = ""
                            devicePreferencesStore.setAlias(device.id, null)
                            pendingRenameDevice = null
                        }) { Text("Remover apelido") }
                    }
                )
            }

            if (showIgnoredDevices) {
                val ignored = devicePreferencesStore.ignoredDevices()
                AlertDialog(
                    onDismissRequest = { showIgnoredDevices = false },
                    title = { Text("Dispositivos ignorados") },
                    text = {
                        if (ignored.isEmpty()) {
                            Text("Nenhum dispositivo ignorado.")
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ignored.forEach { (id, name) ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                        TextButton(onClick = {
                                            devicePreferencesStore.restore(id)
                                            ignoredDeviceIds = devicePreferencesStore.ignoredDevices().keys
                                        }) { Text("Restaurar") }
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showIgnoredDevices = false }) { Text("Fechar") }
                    }
                )
            }

            pendingAndroidTv?.let { device ->
                val target = AndroidTvRemoteTargetPolicy.fromDiscovered(device)
                val alreadyConnected = target != null && connectedAndroidTvHost == target.host
                val alreadyPaired = target != null &&
                    androidTvIdentityStore.pinnedServerFingerprint(target) != null
                AlertDialog(
                    onDismissRequest = { if (!androidTvBusy) pendingAndroidTv = null },
                    title = { Text(if (alreadyConnected) "Desconectar Android TV?" else if (alreadyPaired) "Conectar Android TV?" else "Parear Android TV / Google TV?") },
                    text = {
                        Text(
                            when {
                                alreadyConnected -> "A conexão segura com ${device.name} será encerrada."
                                alreadyPaired -> "O app usará a identidade criptográfica já pareada e verificará o certificado da TV antes de enviar qualquer tecla."
                                else -> "O app iniciará o pareamento oficial Android TV Remote v2 com ${device.name}. A TV exibirá um código de seis caracteres hexadecimais. Nenhuma tecla será enviada durante o pareamento."
                            }
                        )
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !androidTvBusy,
                            onClick = {
                                val selected = device
                                pendingAndroidTv = null
                                startAndroidTvConnection(selected)
                            }
                        ) { Text(if (alreadyConnected) "Desconectar" else "Continuar") }
                    },
                    dismissButton = {
                        TextButton(onClick = { pendingAndroidTv = null }, enabled = !androidTvBusy) { Text("Cancelar") }
                    }
                )
            }

            if (androidTvPinDialog) {
                AlertDialog(
                    onDismissRequest = {
                        if (!androidTvBusy) {
                            pendingAndroidTvPairing?.close()
                            pendingAndroidTvPairing = null
                            pendingAndroidTvTarget = null
                            androidTvPinDialog = false
                        }
                    },
                    title = { Text("Código exibido na TV") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Digite os seis caracteres hexadecimais exibidos na tela da Android TV / Google TV.")
                            OutlinedTextField(
                                value = androidTvPin,
                                onValueChange = { value ->
                                    androidTvPin = value.filter { it in "0123456789abcdefABCDEF" }.take(6).uppercase()
                                },
                                label = { Text("Código de pareamento") },
                                singleLine = true
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !androidTvBusy && androidTvPin.length == 6,
                            onClick = {
                                val pending = pendingAndroidTvPairing
                                val target = pendingAndroidTvTarget
                                if (pending == null || target == null) {
                                    androidTvPinDialog = false
                                    return@TextButton
                                }
                                val code = androidTvPin
                                androidTvBusy = true
                                lifecycleScope.launch {
                                    val pairing = runCatching {
                                        withContext(Dispatchers.IO) { pending.complete(code) }
                                    }
                                    if (pairing.isSuccess) {
                                        pendingAndroidTvPairing = null
                                        androidTvPinDialog = false
                                        val connection = runCatching {
                                            withContext(Dispatchers.IO) {
                                                AndroidTvRemoteTlsClient(androidTvIdentityStore).connect(target)
                                            }
                                        }
                                        connection.fold(
                                            onSuccess = { connected ->
                                                activeAndroidTvConnection?.close()
                                                activeAndroidTvConnection = connected
                                                connectedAndroidTvHost = target.host
                                                selectedRemote = "android"
                                                androidTvActiveFeatures = connected.activeFeatures
                                                androidTvResult = "Pareamento concluído e conexão segura estabelecida com ${target.host}."
                                            },
                                            onFailure = { error ->
                                                androidTvResult = "Pareamento concluído, mas não foi possível abrir o controle: ${error.message ?: "erro de comunicação"}. Tente conectar novamente."
                                            }
                                        )
                                        pendingAndroidTvTarget = null
                                    } else {
                                        pendingAndroidTvPairing = null
                                        pendingAndroidTvTarget = null
                                        androidTvPinDialog = false
                                        androidTvResult = "Pareamento não concluído: ${pairing.exceptionOrNull()?.message ?: "código incorreto ou falha de comunicação"}."
                                    }
                                    androidTvBusy = false
                                }
                            }
                        ) { Text("Confirmar código") }
                    },
                    dismissButton = {
                        TextButton(
                            enabled = !androidTvBusy,
                            onClick = {
                                pendingAndroidTvPairing?.close()
                                pendingAndroidTvPairing = null
                                pendingAndroidTvTarget = null
                                androidTvPinDialog = false
                            }
                        ) { Text("Cancelar") }
                    }
                )
            }

            pendingForgetAndroidTv?.let { target ->
                AlertDialog(
                    onDismissRequest = { if (!androidTvBusy) pendingForgetAndroidTv = null },
                    title = { Text("Esquecer pareamento Android TV?") },
                    text = {
                        Text(
                            "A identidade criptográfica deste celular e a impressão digital confiável da TV em ${target.host} serão apagadas. A conexão ou o pareamento pendente deste aparelho será encerrado. Para usar novamente, será necessário parear e confirmar o código exibido na TV."
                        )
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !androidTvBusy && !androidTvKeyBusy,
                            onClick = {
                                val selected = target
                                pendingForgetAndroidTv = null
                                androidTvBusy = true
                                lifecycleScope.launch {
                                    val result = runCatching {
                                        withContext(Dispatchers.IO) {
                                            if (connectedAndroidTvHost == selected.host) {
                                                activeAndroidTvConnection?.close()
                                                activeAndroidTvConnection = null
                                                connectedAndroidTvHost = null
                                                androidTvActiveFeatures = 0L
                                            }
                                            if (pendingAndroidTvTarget?.host == selected.host) {
                                                pendingAndroidTvPairing?.close()
                                                pendingAndroidTvPairing = null
                                                pendingAndroidTvTarget = null
                                            }
                                            androidTvIdentityStore.forget(selected)
                                        }
                                    }
                                    result.fold(
                                        onSuccess = {
                                            androidTvIdentityRevision++
                                            androidTvResult = "Pareamento e identidade local de ${selected.host} apagados. Será necessário parear novamente."
                                        },
                                        onFailure = { error ->
                                            androidTvResult = "Não foi possível esquecer o pareamento: ${error.message ?: "erro interno"}."
                                        }
                                    )
                                    androidTvBusy = false
                                }
                            }
                        ) { Text("Esquecer") }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { pendingForgetAndroidTv = null },
                            enabled = !androidTvBusy
                        ) { Text("Cancelar") }
                    }
                )
            }

            if (pendingForgetFireTvIdentity) {
                AlertDialog(
                    onDismissRequest = { if (!fireTvBusy) pendingForgetFireTvIdentity = false },
                    title = { Text("Esquecer identidade ADB?") },
                    text = {
                        Text(
                            "A chave RSA armazenada neste celular será apagada e a conexão atual será encerrada. Para autorizar novamente, será necessário conectar ao Fire TV e aprovar uma nova chave na televisão. Esta ação não altera as configurações de depuração do Fire TV."
                        )
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !fireTvBusy && !fireTvKeyBusy,
                            onClick = {
                                pendingForgetFireTvIdentity = false
                                fireTvBusy = true
                                lifecycleScope.launch {
                                    runCatching {
                                        withContext(Dispatchers.IO) {
                                            activeFireTvConnection?.close()
                                            activeFireTvConnection = null
                                            fireTvService.forgetIdentity()
                                            devicePreferencesStore.clearFireTvAuthorizations()
                                        }
                                    }.fold(
                                        onSuccess = {
                                            connectedFireTvHost = null
                                            fireTvResult = "Identidade ADB local apagada. Uma nova autorização RSA será necessária na próxima conexão."
                                        },
                                        onFailure = { error ->
                                            connectedFireTvHost = null
                                            fireTvResult = "Não foi possível apagar a identidade ADB: ${error.message ?: "erro interno"}."
                                        }
                                    )
                                    fireTvBusy = false
                                }
                            }
                        ) { Text("Esquecer identidade") }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { pendingForgetFireTvIdentity = false },
                            enabled = !fireTvBusy
                        ) { Text("Cancelar") }
                    }
                )
            }

            pendingFireTv?.let { device ->
                val alreadyConnected = connectedFireTvHost == device.host && activeFireTvConnection?.isConnected == true
                AlertDialog(
                    onDismissRequest = { if (!fireTvBusy) pendingFireTv = null },
                    title = { Text(if (alreadyConnected) "Desconectar Fire TV?" else if (connectedFireTvHost == device.host) "Reconectar Fire TV?" else "Conectar a este Fire TV?") },
                    text = {
                        Text(
                            if (alreadyConnected) "A conexão ADB com ${device.name} será encerrada."
                            else if (connectedFireTvHost == device.host) "A sessão anterior foi interrompida. O app tentará restabelecer a conexão ADB sem apagar a identidade RSA salva. Se a TV solicitar autorização, aprove somente se reconhecer este celular."
                            else "Antes de continuar, confirme no Fire TV: Configurações > Meu Fire TV (ou Dispositivo e software) > Opções do desenvolvedor > Depuração ADB = ATIVADA. O Fire TV Stick e o celular precisam estar na mesma rede Wi-Fi. Ao conectar, mantenha a tela do Fire TV ligada e aceite a autorização da chave RSA; marque Sempre permitir apenas se confiar neste celular. O app tentará ADB TCP na porta 5555 do IP descoberto. A conexão ADB tradicional não cifra o tráfego após autenticação; use somente uma rede local confiável. Nenhuma tecla será enviada nesta etapa."
                        )
                    },
                    confirmButton = {
                        TextButton(enabled = !fireTvBusy, onClick = {
                            val selected = device
                            pendingFireTv = null
                            connectFireTv(selected)
                        }) { Text(if (alreadyConnected) "Desconectar" else "Continuar") }
                    },
                    dismissButton = {
                        TextButton(onClick = { pendingFireTv = null }, enabled = !fireTvBusy) { Text("Cancelar") }
                    }
                )
            }

            pendingRokuControl?.let { device ->
                AlertDialog(
                    onDismissRequest = { pendingRokuControl = null },
                    title = { Text("Ativar controle deste Roku?") },
                    text = {
                        Text(
                            "Você autorizou o app a enviar teclas ECP ao dispositivo ${device.name} (${device.host}) na rede local. O app enviará somente teclas predefinidas, sem texto livre. No Roku, “Control by mobile apps” precisa estar habilitado; no Roku OS 14.1 ou posterior, essa opção é necessária para comandos de controle. O app não altera essa configuração."
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            rokuControlDevice = device
                            selectedRemote = "roku"
                            pendingRokuControl = null
                            rokuResult = "Controle local ativado para ${device.name}. Nenhuma tecla foi enviada ainda."
                        }) { Text("Ativar") }
                    },
                    dismissButton = {
                        TextButton(onClick = { pendingRokuControl = null }) { Text("Cancelar") }
                    }
                )
            }

            pendingRoku?.let { device ->
                AlertDialog(
                    onDismissRequest = { pendingRoku = null },
                    title = { Text("Consultar este Roku?") },
                    text = {
                        Text(
                            "O app fará uma única consulta somente de leitura ao endereço local ${device.host}, " +
                                "na porta 8060, para obter informações do aparelho. Nenhum comando do controle remoto será enviado."
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                val selected = device
                                pendingRoku = null
                                rokuBusy = true
                                rokuResult = "Consultando informações de ${selected.name}…"
                                lifecycleScope.launch {
                                    val result = runCatching {
                                        withContext(Dispatchers.IO) {
                                            RokuEcpClient().queryDeviceInfo(selected.host!!)
                                        }
                                    }
                                    rokuResult = result.fold(
                                        onSuccess = { "Roku encontrado:\n${it.displaySummary()}" },
                                        onFailure = { "Não foi possível consultar o Roku: ${it.message ?: "erro de comunicação"}" }
                                    )
                                    rokuBusy = false
                                }
                            }
                        ) { Text("Consultar") }
                    },
                    dismissButton = {
                        TextButton(onClick = { pendingRoku = null }) { Text("Cancelar") }
                    }
                )
            }
        }
    }

    override fun onStop() {
        if (::discovery.isInitialized) discovery.stopDiscovery()
        // Keep the authenticated Fire TV ADB socket while the Activity is stopped.
        // System UI / transient focus changes must not discard the remote or force RSA approval again.
        activeAndroidTvConnection?.close()
        activeAndroidTvConnection = null
        connectedAndroidTvHost = null
        pendingAndroidTvPairing?.close()
        pendingAndroidTvPairing = null
        pendingAndroidTvTarget = null
        super.onStop()
    }

    override fun onDestroy() {
        if (::discovery.isInitialized) discovery.close()
        activeFireTvConnection?.close()
        activeFireTvConnection = null
        connectedFireTvHost = null
        activeSamsungConnection?.close()
        activeSamsungConnection = null
        connectedSamsungHost = null
        activeAndroidTvConnection?.close()
        activeAndroidTvConnection = null
        connectedAndroidTvHost = null
        pendingAndroidTvPairing?.close()
        pendingAndroidTvPairing = null
        pendingAndroidTvTarget = null
        super.onDestroy()
    }
}


@androidx.compose.runtime.Composable
private fun RemoteButtonRow(
    buttons: List<Pair<String, () -> Unit>>,
    enabled: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        buttons.forEach { (label, action) ->
            Button(onClick = action, enabled = enabled, modifier = Modifier.weight(1f)) {
                Text(label, maxLines = 1)
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun RemoteDirectionPad(
    enabled: Boolean,
    up: () -> Unit,
    left: () -> Unit,
    center: () -> Unit,
    right: () -> Unit,
    down: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Button(onClick = up, enabled = enabled) { Text("▲") }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = left, enabled = enabled) { Text("◀") }
            Button(onClick = center, enabled = enabled) { Text("OK") }
            Button(onClick = right, enabled = enabled) { Text("▶") }
        }
        Button(onClick = down, enabled = enabled) { Text("▼") }
    }
}

@androidx.compose.runtime.Composable
private fun InfoPopupButton(description: String) {
    var expanded by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            androidx.compose.material3.Icon(
                imageVector = Icons.Default.Info,
                contentDescription = "Informações",
                tint = MaterialTheme.colorScheme.primary
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = {
                    Text(
                        description,
                        modifier = Modifier.fillMaxWidth(0.78f),
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                onClick = { expanded = false }
            )
        }
    }
}

@androidx.compose.runtime.Composable
private fun RemoteStudioTheme(content: @androidx.compose.runtime.Composable () -> Unit) {
    MaterialTheme(content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@androidx.compose.runtime.Composable
private fun CrashReportScreen(
    report: String,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("Diagnóstico de inicialização") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "O app registrou uma falha na execução anterior. Compartilhe este relatório para identificarmos a causa.",
                style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onShare) { Text("Compartilhar relatório") }
                TextButton(onClick = onDismiss) { Text("Tentar abrir normalmente") }
            }
            Text(
                report,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
