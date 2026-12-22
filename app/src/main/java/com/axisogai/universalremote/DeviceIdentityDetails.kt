package com.axisogai.universalremote

/** Google Cast DNS-SD TXT identity fields reported by the receiver. */
data class CastDnsSdMetadata(val friendlyName: String?, val modelName: String?)

/** Parses only documented Google Cast TXT fields used for display. */
object CastDnsSdMetadataParser {
    fun parse(attributes: Map<String, ByteArray>): CastDnsSdMetadata? {
        fun read(key: String): String? {
            val bytes = attributes.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
                ?: return null
            if (bytes.isEmpty() || bytes.size > 128) return null
            val value = runCatching {
                Charsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(bytes))
                    .toString()
            }.getOrNull()?.trim() ?: return null
            if (value.isEmpty() || value.any { it.code < 0x20 || it.code in 0x7f..0x9f }) return null
            return value
        }
        val result = CastDnsSdMetadata(read("fn"), read("md"))
        return result.takeIf { it.friendlyName != null || it.modelName != null }
    }
}

/** Merges only identity fields explicitly reported by DIAL or Google Cast DNS-SD. */
data class DeviceIdentityDetails(
    val friendlyName: String?,
    val manufacturer: String?,
    val model: String?,
    val modelCode: String?,
    val sourceLabel: String
) {
    val hasReportedIdentity: Boolean
        get() = friendlyName != null || manufacturer != null || model != null || modelCode != null

    companion object {
        fun from(description: DialDeviceDescription?, castMetadata: CastDnsSdMetadata? = null): DeviceIdentityDetails {
            fun clean(value: String?): String? =
                value?.trim()?.takeIf { it.isNotEmpty() && it.length <= 256 && it.none { character -> character.code < 0x20 || character.code in 0x7f..0x9f } }

            val dialFriendlyName = clean(description?.friendlyName)?.takeUnless { it.equals("unknown device", ignoreCase = true) || it.equals("unknown", ignoreCase = true) }
            val castFriendlyName = clean(castMetadata?.friendlyName)
            val manufacturer = clean(description?.manufacturer)
            val dialModelName = clean(description?.modelName)
            val dialModelNumber = clean(description?.modelNumber)
            val castModelName = clean(castMetadata?.modelName)
            val model = dialModelName ?: dialModelNumber ?: castModelName
            val modelCode = dialModelNumber?.takeIf {
                dialModelName != null && !it.equals(dialModelName, ignoreCase = true)
            }
            val usesDial = dialFriendlyName != null || manufacturer != null || dialModelName != null || dialModelNumber != null
            val usesCast = castFriendlyName != null || castModelName != null
            val sources = buildList {
                if (usesDial) add("DIAL")
                if (usesCast) add("Google Cast DNS-SD")
            }
            return DeviceIdentityDetails(
                friendlyName = dialFriendlyName ?: castFriendlyName,
                manufacturer = manufacturer,
                model = model,
                modelCode = modelCode,
                sourceLabel = sources.joinToString(" + ")
            )
        }
    }
}
