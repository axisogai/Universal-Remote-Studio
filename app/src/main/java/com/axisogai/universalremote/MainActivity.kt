package com.axisogai.universalremote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
    private var activeFireTvConnection: FireTvAdbConnection? = null
    private var connectedFireTvHost by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        discovery = NetworkDiscovery(this)
        fireTvService = FireTvAdbConnectionService(applicationContext)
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

            fun sendFireTvKey(key: FireTvRemoteKey) {
                val connection = activeFireTvConnection
                if (connection == null || !connection.isConnected) {
                    activeFireTvConnection?.close()
                    activeFireTvConnection = null
                    connectedFireTvHost = null
                    fireTvResult = "A conexão com o Fire TV foi encerrada. Conecte novamente para usar o controle."
                    return
                }
                if (fireTvKeyBusy) return
                fireTvKeyBusy = true
                lifecycleScope.launch {
                    val result = runCatching {
                        withContext(Dispatchers.IO) { connection.sendKey(key) }
                    }
                    result.fold(
                        onSuccess = {
                            fireTvResult = "Comando ${key.name} enviado ao transporte ADB. A execução da tecla ainda depende de validação no Fire TV."
                        },
                        onFailure = { error ->
                            connection.close()
                            if (activeFireTvConnection === connection) {
                                activeFireTvConnection = null
                                connectedFireTvHost = null
                            }
                            fireTvResult = "Falha ao enviar tecla ao Fire TV: ${error.message ?: "erro de comunicação"}. Conecte novamente."
                        }
                    )
                    fireTvKeyBusy = false
                }
            }

            RemoteStudioTheme {
                Scaffold(
                    topBar = { TopAppBar(title = { Text("Universal Remote Studio") }) }
                ) { padding ->
                    Column(
                        modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text("Seus dispositivos", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "Encontre TVs, streaming players e outros equipamentos na rede local.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = { if (scanning) discovery.stopDiscovery() else discovery.startDiscovery() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (scanning) CircularProgressIndicator()
                            else androidx.compose.material3.Icon(Icons.Default.Search, contentDescription = null)
                            Spacer(Modifier.padding(4.dp))
                            Text(if (scanning) "Parar busca" else "Procurar dispositivos")
                        }
                        fireTvResult?.let {
                            Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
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
                                        Button(onClick = { sendFireTvKey(FireTvRemoteKey.VOLUME_DOWN) }, enabled = !fireTvKeyBusy) { Text("Vol −") }
                                        Button(onClick = { sendFireTvKey(FireTvRemoteKey.MUTE) }, enabled = !fireTvKeyBusy) { Text("Mudo") }
                                        Button(onClick = { sendFireTvKey(FireTvRemoteKey.VOLUME_UP) }, enabled = !fireTvKeyBusy) { Text("Vol +") }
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
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(devices, key = { it.id }) { device ->
                                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            val assessment = DeviceClassifier.assess(device)
                                            Text(device.name, style = MaterialTheme.typography.titleMedium)
                                            Text(assessment.category.label, style = MaterialTheme.typography.labelLarge)
                                            assessment.ecosystem?.let {
                                                Text("Ecossistema: $it", style = MaterialTheme.typography.bodyMedium)
                                            }
                                            device.dialDescription?.let { details ->
                                                details.manufacturer?.let { Text("Fabricante: $it", style = MaterialTheme.typography.bodySmall) }
                                                details.modelName?.let { Text("Modelo: $it", style = MaterialTheme.typography.bodySmall) }
                                                details.modelNumber?.let { Text("Código do modelo: $it", style = MaterialTheme.typography.bodySmall) }
                                            }
                                            Text(device.serviceType, style = MaterialTheme.typography.bodySmall)
                                            device.host?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                            device.servicePort?.let { Text("Porta anunciada: $it", style = MaterialTheme.typography.bodySmall) }
                                            Text("Identificação: ${assessment.identityConfidence}", style = MaterialTheme.typography.labelSmall)
                                            Text("Controle: ${assessment.compatibility}", style = MaterialTheme.typography.labelSmall)
                                            val capabilities = CapabilityRegistry.describe(device, assessment)
                                            Text("Etapa: ${capabilities.stage.label}", style = MaterialTheme.typography.labelMedium)
                                            capabilities.availableNow.forEach { item -> Text("Disponível: $item", style = MaterialTheme.typography.bodySmall) }
                                            capabilities.requirements.forEach { item -> Text("Requisito: $item", style = MaterialTheme.typography.bodySmall) }
                                            capabilities.limitations.forEach { item -> Text("Limitação: $item", style = MaterialTheme.typography.bodySmall) }
                                            val isRoku = assessment.ecosystem?.contains("Roku", ignoreCase = true) == true ||
                                                device.serviceType.contains("roku:ecp", ignoreCase = true)
                                            if (isRoku && !device.host.isNullOrBlank()) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(
                                                        onClick = { pendingRoku = device },
                                                        enabled = !rokuBusy
                                                    ) { Text("Verificar informações") }
                                                    Button(
                                                        onClick = { pendingRokuControl = device },
                                                        enabled = !rokuKeyBusy && rokuControlDevice?.host != device.host
                                                    ) { Text(if (rokuControlDevice?.host == device.host) "Controle ativo" else "Ativar controle Roku") }
                                                }
                                            }
                                            val isFireTv = assessment.ecosystem?.contains("Amazon Fire TV", ignoreCase = true) == true ||
                                                device.dialDescription?.isAmazonFireTv == true ||
                                                device.serviceType.contains("_amzn-wplay", ignoreCase = true) ||
                                                device.serviceType.contains("whisperplay", ignoreCase = true)
                                            if (isFireTv && !device.host.isNullOrBlank()) {
                                                Button(onClick = { pendingFireTv = device }, enabled = !fireTvBusy) {
                                                    Text(if (connectedFireTvHost == device.host) "Desconectar Fire TV" else "Conectar ao Fire TV (ADB)")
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
                val alreadyConnected = connectedFireTvHost == device.host
                AlertDialog(
                    onDismissRequest = { if (!fireTvBusy) pendingFireTv = null },
                    title = { Text(if (alreadyConnected) "Desconectar Fire TV?" else "Conectar a este Fire TV?") },
                    text = {
                        Text(
                            if (alreadyConnected) "A conexão ADB com ${device.name} será encerrada."
                            else "O app tentará uma conexão ADB com ${device.name} em ${device.host}, porta TCP 5555. ADB Debugging precisa estar ativado pelo usuário. A TV poderá solicitar autorização da chave RSA. A conexão ADB tradicional não cifra o tráfego após autenticação; use somente uma rede local confiável. Nenhuma tecla ou comando será enviado nesta etapa."
                        )
                    },
                    confirmButton = {
                        TextButton(enabled = !fireTvBusy, onClick = {
                            val selected = device
                            pendingFireTv = null
                            if (alreadyConnected) {
                                activeFireTvConnection?.close()
                                activeFireTvConnection = null
                                connectedFireTvHost = null
                                fireTvResult = "Conexão com ${selected.name} encerrada."
                            } else {
                                fireTvBusy = true
                                fireTvResult = "Conectando a ${selected.name}. Se a TV solicitar, aprove a chave RSA na tela."
                                lifecycleScope.launch {
                                    val result = runCatching {
                                        withContext(Dispatchers.IO) {
                                            fireTvService.connect(FireTvAdbTarget(selected.host!!, 5555))
                                        }
                                    }
                                    result.fold(
                                        onSuccess = { connection ->
                                            activeFireTvConnection?.close()
                                            activeFireTvConnection = connection
                                            connectedFireTvHost = selected.host
                                            fireTvResult = "Conexão ADB autenticada com ${selected.name}. Nenhum comando foi enviado."
                                        },
                                        onFailure = { error ->
                                            fireTvResult = "Não foi possível conectar ao Fire TV: ${error.message ?: "falha de comunicação"}. Confirme ADB Debugging, a mesma rede e a autorização RSA."
                                        }
                                    )
                                    fireTvBusy = false
                                }
                            }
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
        activeFireTvConnection?.close()
        activeFireTvConnection = null
        connectedFireTvHost = null
        super.onStop()
    }

    override fun onDestroy() {
        if (::discovery.isInitialized) discovery.close()
        activeFireTvConnection?.close()
        activeFireTvConnection = null
        connectedFireTvHost = null
        super.onDestroy()
    }
}

@androidx.compose.runtime.Composable
private fun RemoteStudioTheme(content: @androidx.compose.runtime.Composable () -> Unit) {
    MaterialTheme(content = content)
}
