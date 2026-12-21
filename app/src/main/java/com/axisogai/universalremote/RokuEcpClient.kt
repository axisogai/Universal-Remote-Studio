package com.axisogai.universalremote

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Socket
import java.nio.charset.StandardCharsets

data class RokuDeviceInfo(
    val fields: Map<String, String>
) {
    fun displaySummary(): String = listOfNotNull(
        fields["model-number"]?.let { "Modelo: $it" },
        fields["model-name"]?.let { "Nome: $it" },
        fields["software-version"]?.let { "Roku OS: $it" },
        fields["serial-number"]?.let { "Série: $it" }
    ).joinToString("\n").ifBlank { "O Roku respondeu, mas não forneceu os campos esperados." }
}

/**
 * Read-only Roku ECP probe. It contacts only the numeric IPv4 address supplied
 * by the SSDP discovery result, on TCP 8060, and requests one fixed endpoint.
 * No redirects, credentials, arbitrary paths, or free-form control commands are used.
 */
class RokuEcpClient {
    /** Sends one fixed ECP keypress selected from the closed key enum. */
    fun sendKeypress(host: String, key: RokuEcpKey) {
        val address = parseAllowedIpv4(host)
        Socket().use { socket ->
            socket.connect(java.net.InetSocketAddress(address, ECP_PORT), CONNECT_TIMEOUT_MS)
            socket.soTimeout = READ_TIMEOUT_MS
            socket.getOutputStream().apply {
                write(
                    ("POST /keypress/${key.endpoint} HTTP/1.1\r\n" +
                        "Host: $host:$ECP_PORT\r\n" +
                        "Content-Length: 0\r\n" +
                        "Connection: close\r\n\r\n")
                        .toByteArray(StandardCharsets.US_ASCII)
                )
                flush()
            }
            RokuHttpResponseParser.requireSuccessfulStatus(readBounded(socket.getInputStream()))
        }
    }

    fun queryDeviceInfo(host: String): RokuDeviceInfo {
        val address = parseAllowedIpv4(host)
        Socket().use { socket ->
            socket.connect(java.net.InetSocketAddress(address, ECP_PORT), CONNECT_TIMEOUT_MS)
            socket.soTimeout = READ_TIMEOUT_MS
            socket.getOutputStream().apply {
                write(
                    ("GET /query/device-info HTTP/1.1\r\n" +
                        "Host: $host:$ECP_PORT\r\n" +
                        "Accept: application/xml\r\n" +
                        "Connection: close\r\n\r\n")
                        .toByteArray(StandardCharsets.US_ASCII)
                )
                flush()
            }
            val response = readBounded(socket.getInputStream())
            val body = RokuHttpResponseParser.requireSuccessfulBody(response)
            return RokuDeviceInfo(parseXmlFields(body))
        }
    }

    private fun parseAllowedIpv4(host: String): Inet4Address {
        require(host.matches(Regex("^[0-9]{1,3}(\\.[0-9]{1,3}){3}$"))) {
            "O endereço anunciado não é um IPv4 numérico válido."
        }
        val address = InetAddress.getByName(host)
        require(address is Inet4Address && address.isSiteLocalAddress) {
            "Por segurança, a consulta Roku só aceita IPv4 privado da rede local."
        }
        return address
    }

    private fun readBounded(input: InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(2048)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(output.size() + count <= MAX_RESPONSE_BYTES) {
                "Resposta do dispositivo excedeu o limite permitido."
            }
            output.write(buffer, 0, count)
        }
        return output.toString(StandardCharsets.UTF_8.name())
    }

    private fun parseXmlFields(xml: String): Map<String, String> {
        // Android's XmlPullParser does not expose FEATURE_EXTERNAL_ENTITIES.
        // Reject DTD/entity declarations before parsing and disable docdecl processing.
        require(!DTD_OR_ENTITY_DECLARATION.containsMatchIn(xml)) {
            "A resposta XML contém declarações DTD/entidade não permitidas."
        }
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        parser.setInput(xml.reader())
        val result = linkedMapOf<String, String>()
        var event = parser.eventType
        var currentTag: String? = null
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> currentTag = parser.name
                XmlPullParser.TEXT -> {
                    val key = currentTag
                    val value = parser.text.trim()
                    if (!key.isNullOrBlank() && value.isNotBlank()) result[key] = value
                }
                XmlPullParser.END_TAG -> currentTag = null
            }
            event = parser.next()
        }
        return result
    }

    companion object {
        private const val ECP_PORT = 8060
        private const val CONNECT_TIMEOUT_MS = 2_000
        private const val READ_TIMEOUT_MS = 2_000
        private const val MAX_RESPONSE_BYTES = 32 * 1024
        private val DTD_OR_ENTITY_DECLARATION =
            Regex("<!\\s*(DOCTYPE|ENTITY)\\b", RegexOption.IGNORE_CASE)
    }
}
