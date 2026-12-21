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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {
    private lateinit var discovery: NetworkDiscovery

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        discovery = NetworkDiscovery(this)
        setContent {
            val devices by discovery.devices.collectAsState()
            val scanning by discovery.scanning.collectAsState()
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
                                        Column(Modifier.padding(16.dp)) {
                                            val assessment = DeviceClassifier.assess(device)
                                            Text(device.name, style = MaterialTheme.typography.titleMedium)
                                            Text(assessment.category.label, style = MaterialTheme.typography.labelLarge)
                                            assessment.ecosystem?.let {
                                                Text("Ecossistema: $it", style = MaterialTheme.typography.bodyMedium)
                                            }
                                            Text(device.serviceType, style = MaterialTheme.typography.bodySmall)
                                            device.host?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                            Text("Identificação: ${assessment.identityConfidence}", style = MaterialTheme.typography.labelSmall)
                                            Text("Controle: ${assessment.compatibility}", style = MaterialTheme.typography.labelSmall)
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
