package com.axisogai.universalremote

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.net.InetAddress
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal enum class SamsungRemoteKey(val samsungKey: String) {
    VOLUME_UP("KEY_VOLUP"),
    VOLUME_DOWN("KEY_VOLDOWN"),
    MUTE("KEY_MUTE"),
    POWER("KEY_POWER"),
    HOME("KEY_HOME"),
    BACK("KEY_RETURN"),
    UP("KEY_UP"),
    DOWN("KEY_DOWN"),
    LEFT("KEY_LEFT"),
    RIGHT("KEY_RIGHT"),
    ENTER("KEY_ENTER"),
    MENU("KEY_MENU"),
    INFO("KEY_INFO"),
    SOURCE("KEY_SOURCE"),
    CHANNEL_UP("KEY_CHUP"),
    CHANNEL_DOWN("KEY_CHDOWN"),
    GUIDE("KEY_GUIDE"),
    EXIT("KEY_EXIT"),
    PLAY_PAUSE("KEY_PLAY"),
    REWIND("KEY_REWIND"),
    FAST_FORWARD("KEY_FF"),
    STOP("KEY_STOP"),
    RED("KEY_RED"), GREEN("KEY_GREEN"), YELLOW("KEY_YELLOW"), BLUE("KEY_BLUE"),
    DIGIT_0("KEY_0"), DIGIT_1("KEY_1"), DIGIT_2("KEY_2"), DIGIT_3("KEY_3"),
    DIGIT_4("KEY_4"), DIGIT_5("KEY_5"), DIGIT_6("KEY_6"), DIGIT_7("KEY_7"),
    DIGIT_8("KEY_8"), DIGIT_9("KEY_9")
}

/** Stores the Samsung authorization token encrypted with an Android Keystore AES key. */
internal class SamsungRemoteIdentityStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("samsung_remote_identity", Context.MODE_PRIVATE)

    @Synchronized
    fun token(host: String): String? {
        val encoded = prefs.getString(key(host), null) ?: return null
        val bytes = android.util.Base64.decode(encoded, android.util.Base64.NO_WRAP)
        require(bytes.size > IV_SIZE) { "Stored Samsung authorization is malformed" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, bytes.copyOfRange(0, IV_SIZE)))
        return String(cipher.doFinal(bytes.copyOfRange(IV_SIZE, bytes.size)), Charsets.UTF_8)
    }

    @Synchronized
    fun saveToken(host: String, token: String) {
        require(token.isNotBlank() && token.length <= 512)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val encrypted = cipher.iv + cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        check(prefs.edit().putString(key(host), android.util.Base64.encodeToString(encrypted, android.util.Base64.NO_WRAP)).commit())
    }

    @Synchronized
    fun forget(host: String) {
        check(prefs.edit().remove(key(host)).commit())
    }

    private fun key(host: String) = "token_" + host.replace(Regex("[^A-Za-z0-9_.-]"), "_")

    private fun secretKey(): SecretKey {
        val store = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "universal_remote_samsung_token_v1"
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private companion object { const val IV_SIZE = 12 }
}

/**
 * Samsung Tizen legacy remote channel. Authorization is initiated only when no token
 * exists; the token is encrypted at rest and reused on every subsequent connection.
 */
internal class SamsungRemoteClient(private val identities: SamsungRemoteIdentityStore) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .build()

    fun connect(host: String): Connection {
        val savedToken = identities.token(host)
        val name = android.util.Base64.encodeToString(
            "Universal Remote Studio".toByteArray(Charsets.UTF_8),
            android.util.Base64.NO_WRAP
        )
        val tokenQuery = savedToken?.let { "&token=" + java.net.URLEncoder.encode(it, "UTF-8") }.orEmpty()
        val request = Request.Builder()
            .url("ws://$host:8001/api/v2/channels/samsung.remote.control?name=$name$tokenQuery")
            .build()
        val ready = CountDownLatch(1)
        val failure = java.util.concurrent.atomic.AtomicReference<Throwable?>(null)
        val socketRef = java.util.concurrent.atomic.AtomicReference<WebSocket?>()
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                // Samsung emits ms.channel.connect (and the one-time token) after the socket opens.
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching {
                    val root = JSONObject(text)
                    val event = root.optString("event")
                    if (event == "ms.channel.connect") {
                        val token = root.optJSONObject("data")?.optString("token").orEmpty()
                        if (token.isNotBlank()) identities.saveToken(host, token)
                        ready.countDown()
                    } else if (event.contains("unauthorized", ignoreCase = true)) {
                        failure.compareAndSet(null, SecurityException("A Samsung TV recusou a autorização. Confirme o aviso na televisão."))
                        ready.countDown()
                    }
                }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                failure.compareAndSet(null, t)
                ready.countDown()
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                failure.compareAndSet(null, IllegalStateException("Canal Samsung encerrado: $reason"))
                ready.countDown()
            }
        }
        socketRef.set(http.newWebSocket(request, listener))
        if (!ready.await(20, TimeUnit.SECONDS)) {
            socketRef.get()?.cancel()
            throw java.net.SocketTimeoutException("A Samsung não concluiu a autorização/conexão em 20 segundos.")
        }
        failure.get()?.let { socketRef.get()?.cancel(); throw it }
        return Connection(host, socketRef.get() ?: error("Samsung WebSocket não foi criado"))
    }

    class Connection internal constructor(val host: String, private val socket: WebSocket) {
        @Volatile var isConnected: Boolean = true
            private set
        @Synchronized fun send(key: SamsungRemoteKey) {
            check(isConnected) { "A conexão Samsung não está ativa." }
            val message = JSONObject()
                .put("method", "ms.remote.control")
                .put("params", JSONObject()
                    .put("Cmd", "Click")
                    .put("DataOfCmd", key.samsungKey)
                    .put("Option", "false")
                    .put("TypeOfRemote", "SendRemoteKey"))
            check(socket.send(message.toString())) { "Não foi possível enviar a tecla à Samsung." }
        }
        fun close() {
            isConnected = false
            socket.close(1000, "User disconnected")
        }
    }
}

/** Wake-on-LAN helper; requires a MAC address learned from the local neighbor table. */
internal object SamsungWakeOnLan {
    fun send(host: String): Boolean {
        val mac = runCatching {
            java.io.File("/proc/net/arp").readLines().drop(1)
                .firstOrNull { it.trim().startsWith("$host ") }
                ?.trim()?.split(Regex("\\s+"))?.getOrNull(3)
                ?.takeIf { it.matches(Regex("(?i)([0-9a-f]{2}:){5}[0-9a-f]{2}")) }
        }.getOrNull() ?: return false
        val address = mac.split(":").map { it.toInt(16).toByte() }.toByteArray()
        val packet = ByteArray(6 + 16 * address.size)
        for (i in 0 until 6) packet[i] = 0xff.toByte()
        for (i in 0 until 16) System.arraycopy(address, 0, packet, 6 + i * address.size, address.size)
        DatagramSocket().use { socket ->
            socket.broadcast = true
            socket.send(DatagramPacket(packet, packet.size, InetAddress.getByName("255.255.255.255"), 9))
        }
        return true
    }
}
