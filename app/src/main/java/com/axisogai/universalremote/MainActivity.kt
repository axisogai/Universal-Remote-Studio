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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        discovery = NetworkDiscovery(this)
        setContent {
            val devices by discovery.devices.collectAsState()
            val scanning by discovery.scanning.collectAsState()
            var pendingRoku by remember { mutableStateOf<DiscoveredDevice?>(null) }
            var rokuBusy by remember { mutableStateOf(false) }
            var rokuResult by remember { mutableStateOf<String?>(null) }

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
                        rokuResult?.let {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Text(it, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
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
                                                Button(
                                                    onClick = { pendingRoku = device },
                                                    enabled = !rokuBusy
                                                ) {
                                                    Text("Verificar informações do Roku")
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
        super.onStop()
    }

    override fun onDestroy() {
        if (::discovery.isInitialized) discovery.close()
        super.onDestroy()
    }
}

@androidx.compose.runtime.Composable
private fun RemoteStudioTheme(content: @androidx.compose.runtime.Composable () -> Unit) {
    MaterialTheme(content = content)
}
