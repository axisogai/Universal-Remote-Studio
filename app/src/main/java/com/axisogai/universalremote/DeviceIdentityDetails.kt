package com.axisogai.universalremote

/**
 * Identity metadata explicitly reported by a DIAL device description.
 * Missing fields remain absent; a model number is used as the visible model
 * only when the device did not provide a separate model name.
 */
data class DeviceIdentityDetails(
    val manufacturer: String?,
    val model: String?,
    val modelCode: String?
) {
    val hasReportedIdentity: Boolean
        get() = manufacturer != null || model != null || modelCode != null

    companion object {
        fun from(description: DialDeviceDescription?): DeviceIdentityDetails {
            if (description == null) return DeviceIdentityDetails(null, null, null)

            fun clean(value: String?): String? =
                value?.trim()?.takeIf { it.isNotEmpty() && it.length <= 256 }

            val manufacturer = clean(description.manufacturer)
            val modelName = clean(description.modelName)
            val modelNumber = clean(description.modelNumber)
            val model = modelName ?: modelNumber
            val modelCode = modelNumber?.takeIf { modelName != null && !it.equals(modelName, ignoreCase = true) }

            return DeviceIdentityDetails(manufacturer, model, modelCode)
        }
    }
}
