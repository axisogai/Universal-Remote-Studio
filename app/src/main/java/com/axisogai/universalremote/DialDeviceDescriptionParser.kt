package com.axisogai.universalremote

import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.net.URI
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * Validates an untrusted SSDP LOCATION before any description request is made.
 * Only plain HTTP to the exact IPv4 address that sent the SSDP response is allowed.
 */
data class DialDescriptionTarget(val host: String, val port: Int, val path: String)

data class DialDeviceDescription(
    val friendlyName: String?,
    val manufacturer: String?,
    val modelName: String?,
    val modelNumber: String?,
    val udn: String?
) {
    val isAmazonFireTv: Boolean
        get() = listOfNotNull(manufacturer, friendlyName, modelName, modelNumber)
            .any { it.contains("amazon", ignoreCase = true) || it.contains("fire tv", ignoreCase = true) ||
                Regex("\\bAFT[A-Z0-9]+\\b", RegexOption.IGNORE_CASE).containsMatchIn(it) }
}

internal object DialDeviceDescriptionParser {
    fun validateLocation(location: String, sourceAddress: String): DialDescriptionTarget? {
        if (location.length !in 1..2048 || location.any { it.isISOControl() }) return null
        if (!isPrivateIpv4(sourceAddress)) return null

        return runCatching {
            val uri = URI(location)
            if (!uri.scheme.equals("http", ignoreCase = true)) return null
            if (uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) return null
            val host = uri.host ?: return null
            if (!host.equals(sourceAddress, ignoreCase = true)) return null
            if (uri.port !in 1..65535) return null
            val path = uri.rawPath?.takeIf { it.startsWith("/") && it.length <= 1024 } ?: return null
            if (path.contains("\\") || path.contains("%0d", true) || path.contains("%0a", true)) return null
            DialDescriptionTarget(host, uri.port, path)
        }.getOrNull()
    }

    fun parse(xml: ByteArray): DialDeviceDescription? {
        if (xml.isEmpty() || xml.size > MAX_DESCRIPTION_BYTES) return null
        val text = xml.toString(Charsets.UTF_8)
        if (text.contains("<!DOCTYPE", true) || text.contains("<!ENTITY", true)) return null

        return runCatching {
            val factory = DocumentBuilderFactory.newInstance().apply {
                setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                setFeature("http://xml.org/sax/features/external-general-entities", false)
                setFeature("http://xml.org/sax/features/external-parameter-entities", false)
                isXIncludeAware = false
                isExpandEntityReferences = false
                setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
                setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
            }
            val builder = factory.newDocumentBuilder()
            builder.setEntityResolver { _, _ -> throw IllegalArgumentException("External entities are disabled") }
            val document = builder.parse(ByteArrayInputStream(xml))
            val root = document.documentElement ?: return null
            fun value(tag: String): String? {
                val nodes = root.getElementsByTagName(tag)
                if (nodes.length == 0) return null
                return nodes.item(0)?.textContent?.trim()?.takeIf { it.isNotEmpty() && it.length <= 256 }
            }
            DialDeviceDescription(
                friendlyName = value("friendlyName"),
                manufacturer = value("manufacturer"),
                modelName = value("modelName"),
                modelNumber = value("modelNumber"),
                udn = value("UDN")
            )
        }.getOrNull()
    }

    private fun isPrivateIpv4(value: String): Boolean {
        if (!value.matches(Regex("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}"))) return false
        val bytes = value.split('.').map { it.toIntOrNull()?.takeIf { n -> n in 0..255 } ?: return false }
        if (bytes[0] == 10 || bytes[0] == 127 || bytes[0] == 192 && bytes[1] == 168 ||
            bytes[0] == 172 && bytes[1] in 16..31 || bytes[0] == 169 && bytes[1] == 254) return true
        return false
    }

    private const val MAX_DESCRIPTION_BYTES = 16 * 1024
}
