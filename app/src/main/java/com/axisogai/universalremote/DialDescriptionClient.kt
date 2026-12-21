package com.axisogai.universalremote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets

/**
 * Fetches a DIAL device description only from the SSDP sender's own private IPv4 address.
 * Raw HTTP is intentionally used for this narrowly scoped local-network protocol request;
 * redirects, TLS downgrade, arbitrary hosts, and unbounded responses are not followed.
 */
internal object DialDescriptionClient {
    suspend fun fetch(sourceAddress: String, location: String): DialDeviceDescription? =
        withContext(Dispatchers.IO) {
            val target = DialDeviceDescriptionParser.validateLocation(location, sourceAddress)
                ?: return@withContext null
            runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(InetAddress.getByName(target.host), target.port), CONNECT_TIMEOUT_MS)
                    socket.soTimeout = READ_TIMEOUT_MS
                    socket.tcpNoDelay = true
                    val request = buildString {
                        append("GET ${target.path} HTTP/1.1\r\n")
                        append("Host: ${target.host}:${target.port}\r\n")
                        append("Accept: application/xml, text/xml\r\n")
                        append("Connection: close\r\n")
                        append("User-Agent: UniversalRemoteStudio/0.1\r\n")
                        append("\r\n")
                    }
                    socket.getOutputStream().write(request.toByteArray(StandardCharsets.US_ASCII))
                    socket.getOutputStream().flush()

                    val response = ByteArrayOutputStream()
                    val buffer = ByteArray(2048)
                    val input = socket.getInputStream()
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (response.size() + count > MAX_HTTP_RESPONSE_BYTES) return@use null
                        response.write(buffer, 0, count)
                    }
                    parseHttpResponse(response.toByteArray())
                }
            }.getOrNull()
        }

    private fun parseHttpResponse(response: ByteArray): DialDeviceDescription? {
        if (response.isEmpty() || response.size > MAX_HTTP_RESPONSE_BYTES) return null
        val headerEnd = findHeaderEnd(response)
        if (headerEnd < 0) return null
        val headerText = String(response, 0, headerEnd, StandardCharsets.ISO_8859_1)
        val lines = headerText.split("\r\n")
        if (!HTTP_OK.matches(lines.firstOrNull().orEmpty())) return null

        val headers = linkedMapOf<String, String>()
        for (line in lines.drop(1)) {
            val separator = line.indexOf(':')
            if (separator <= 0) return null
            val name = line.substring(0, separator).trim().lowercase()
            val value = line.substring(separator + 1).trim()
            if (!HEADER_NAME.matches(name) || value.any { it.isISOControl() && it != '\t' }) return null
            if (headers.putIfAbsent(name, value) != null) return null
        }
        if (headers["transfer-encoding"]?.let { !it.equals("identity", true) } == true) return null
        val bodyStart = headerEnd + 4
        val bodySize = response.size - bodyStart
        val contentLength = headers["content-length"]?.toIntOrNull()
        if (headers.containsKey("content-length") && (contentLength == null || contentLength !in 1..MAX_DESCRIPTION_BYTES)) {
            return null
        }
        if (contentLength != null && bodySize < contentLength) return null
        val actualSize = contentLength ?: bodySize
        if (actualSize !in 1..MAX_DESCRIPTION_BYTES) return null
        return DialDeviceDescriptionParser.parse(response.copyOfRange(bodyStart, bodyStart + actualSize))
    }

    private fun findHeaderEnd(bytes: ByteArray): Int {
        for (index in 0 until bytes.size - 3) {
            if (bytes[index] == 13.toByte() && bytes[index + 1] == 10.toByte() &&
                bytes[index + 2] == 13.toByte() && bytes[index + 3] == 10.toByte()) return index
        }
        return -1
    }

    private const val CONNECT_TIMEOUT_MS = 2_000
    private const val READ_TIMEOUT_MS = 2_000
    private const val MAX_HTTP_RESPONSE_BYTES = 32 * 1024
    private const val MAX_DESCRIPTION_BYTES = 16 * 1024
    private val HTTP_OK = Regex("HTTP/1\\.[01] 200(?: [^\\r\\n]*)?")
    private val HEADER_NAME = Regex("[!#$%&'*+.^_`|~0-9a-z-]+")
}
