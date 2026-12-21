package com.axisogai.universalremote

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.cast.Cast
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManager
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient

/**
 * Tracks the CAF session without taking ownership of its lifetime.
 * The Cast framework remains responsible for connecting and disconnecting receivers.
 */
internal class CastRemoteController(private val castContext: CastContext) {
    private val sessionManager: SessionManager = castContext.sessionManager
    private var castSession: CastSession? = null
    private var remoteMediaClient: RemoteMediaClient? = null

    var connected by mutableStateOf(false)
        private set
    var receiverName by mutableStateOf("")
        private set
    var mediaTitle by mutableStateOf<String?>(null)
        private set
    var playbackState by mutableStateOf("Sem mídia ativa")
        private set
    var hasMediaSession by mutableStateOf(false)
        private set
    var canSeek by mutableStateOf(false)
        private set
    var currentPositionMs by mutableStateOf(0L)
        private set
    var durationMs by mutableStateOf(0L)
        private set
    var deviceVolume by mutableStateOf(0.0)
        private set
    var deviceMuted by mutableStateOf(false)
        private set

    private val mediaCallback = object : RemoteMediaClient.Callback() {
        override fun onStatusUpdated() = refreshMediaState()
        override fun onMetadataUpdated() = refreshMediaState()
    }

    private val castListener = object : Cast.Listener() {
        override fun onVolumeChanged() = refreshDeviceState()
        override fun onDeviceNameChanged() = refreshDeviceState()
        override fun onApplicationStatusChanged() = refreshMediaState()
        override fun onApplicationDisconnected(statusCode: Int) = refreshMediaState()
    }

    private val sessionListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(session: CastSession?) = Unit
        override fun onSessionStarted(session: CastSession?, sessionId: String) = attach(session)
        override fun onSessionStartFailed(session: CastSession?, error: Int) = attach(null)
        override fun onSessionSuspended(session: CastSession?, reason: Int) = attach(session, suspended = true)
        override fun onSessionResuming(session: CastSession?, sessionId: String) = Unit
        override fun onSessionResumed(session: CastSession?, wasSuspended: Boolean) = attach(session)
        override fun onSessionResumeFailed(session: CastSession?, error: Int) = attach(null)
        override fun onSessionEnding(session: CastSession?) = Unit
        override fun onSessionEnded(session: CastSession?, error: Int) = attach(null)
    }

    fun start() {
        sessionManager.addSessionManagerListener(sessionListener, CastSession::class.java)
        attach(sessionManager.currentCastSession)
    }

    fun stop() {
        sessionManager.removeSessionManagerListener(sessionListener, CastSession::class.java)
        detachListeners()
        castSession = null
        remoteMediaClient = null
        clearState()
    }

    private fun attach(session: CastSession?, suspended: Boolean = false) {
        detachListeners()
        castSession = session
        if (session == null) {
            remoteMediaClient = null
            clearState()
            return
        }
        connected = !suspended && session.isConnected
        receiverName = session.castDevice?.friendlyName.orEmpty()
        session.addCastListener(castListener)
        remoteMediaClient = session.remoteMediaClient
        remoteMediaClient?.registerCallback(mediaCallback)
        refreshDeviceState()
        refreshMediaState()
        if (remoteMediaClient == null) {
            playbackState = "Este receptor não oferece o canal de controle de mídia."
        }
    }

    private fun detachListeners() {
        castSession?.removeCastListener(castListener)
        remoteMediaClient?.unregisterCallback(mediaCallback)
    }

    private fun clearState() {
        connected = false
        receiverName = ""
        mediaTitle = null
        playbackState = "Sem sessão Cast"
        hasMediaSession = false
        canSeek = false
        currentPositionMs = 0L
        durationMs = 0L
        deviceVolume = 0.0
        deviceMuted = false
    }

    private fun refreshDeviceState() {
        val session = castSession ?: return
        runCatching {
            deviceVolume = session.volume.coerceIn(0.0, 1.0)
            deviceMuted = session.isMute
            receiverName = session.castDevice?.friendlyName.orEmpty()
        }
    }

    private fun refreshMediaState() {
        val client = remoteMediaClient ?: run {
            hasMediaSession = false
            mediaTitle = null
            canSeek = false
            return
        }
        runCatching {
            val info = client.mediaInfo
            val metadata = info?.metadata
            mediaTitle = metadata?.getString(MediaMetadata.KEY_TITLE)
                ?.takeIf { it.isNotBlank() }
            hasMediaSession = client.hasMediaSession()
            durationMs = client.streamDuration.coerceAtLeast(0L)
            currentPositionMs = client.approximateStreamPosition.coerceAtLeast(0L)
            canSeek = hasMediaSession && !client.isLiveStream && durationMs > 0L
            playbackState = when (client.playerState) {
                MediaStatus.PLAYER_STATE_PLAYING -> "Reproduzindo"
                MediaStatus.PLAYER_STATE_PAUSED -> "Pausado"
                MediaStatus.PLAYER_STATE_BUFFERING -> "Carregando"
                MediaStatus.PLAYER_STATE_IDLE -> "Inativo"
                else -> if (hasMediaSession) "Mídia conectada" else "Aguardando mídia"
            }
        }.onFailure {
            playbackState = "Sessão conectada; estado da mídia indisponível."
        }
    }

    fun playPause() {
        val client = remoteMediaClient ?: return
        if (!hasMediaSession) return
        runCatching { if (client.isPlaying) client.pause() else client.play() }
    }

    fun stopPlayback() {
        if (!hasMediaSession) return
        runCatching { remoteMediaClient?.stop() }
    }

    fun seekBy(deltaMs: Long) {
        val client = remoteMediaClient ?: return
        if (!canSeek) return
        val target = (client.approximateStreamPosition + deltaMs)
            .coerceIn(0L, client.streamDuration.coerceAtLeast(0L))
        runCatching { client.seek(target) }
    }

    fun changeDeviceVolume(delta: Double) {
        val session = castSession ?: return
        runCatching { session.setVolume((session.volume + delta).coerceIn(0.0, 1.0)) }
    }

    fun toggleDeviceMute() {
        val session = castSession ?: return
        runCatching { session.setMute(!session.isMute) }
    }
}

@Composable
internal fun CastRemotePanel(castContext: CastContext?) {
    if (castContext == null) return
    val controller = remember(castContext) { CastRemoteController(castContext) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(controller, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> controller.start()
                Lifecycle.Event.ON_STOP -> controller.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            controller.start()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.stop()
        }
    }

    if (!controller.connected) return
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Google Cast • ${controller.receiverName.ifBlank { "Receptor conectado" }}",
                style = MaterialTheme.typography.titleMedium
            )
            Text(controller.mediaTitle ?: "Nenhuma mídia identificada", style = MaterialTheme.typography.bodyMedium)
            Text(controller.playbackState, style = MaterialTheme.typography.bodySmall)

            if (controller.hasMediaSession) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { controller.seekBy(-10_000L) }, enabled = controller.canSeek) {
                        Text("−10 s")
                    }
                    Button(onClick = { controller.playPause() }) {
                        Text(if (controller.playbackState == "Reproduzindo") "Pausar" else "Reproduzir")
                    }
                    Button(onClick = { controller.seekBy(10_000L) }, enabled = controller.canSeek) {
                        Text("+10 s")
                    }
                    Button(onClick = { controller.stopPlayback() }) { Text("Parar") }
                }
                if (!controller.canSeek) {
                    Text("Avanço e retrocesso indisponíveis para esta mídia (por exemplo, transmissão ao vivo).", style = MaterialTheme.typography.bodySmall)
                }
            } else {
                Text(
                    "A sessão está conectada, mas não há mídia ativa ou o receptor não disponibilizou o canal de mídia. O app não enviará comandos genéricos à TV.",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { controller.changeDeviceVolume(-0.05) }) { Text("Vol −") }
                Button(onClick = { controller.toggleDeviceMute() }) {
                    Text(if (controller.deviceMuted) "Ativar som" else "Mudo")
                }
                Button(onClick = { controller.changeDeviceVolume(0.05) }) { Text("Vol +") }
                Text("Volume ${(controller.deviceVolume * 100).toInt()}%", modifier = Modifier.padding(top = 12.dp))
            }
            Text(
                "Volume do dispositivo Cast; não altera o volume interno do aplicativo que está reproduzindo.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
