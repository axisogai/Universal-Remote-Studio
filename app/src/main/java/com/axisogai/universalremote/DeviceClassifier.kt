package com.axisogai.universalremote

enum class DeviceCategory(val label: String) {
    TELEVISION("TV / televisão"),
    STREAMING("Streaming player"),
    AUDIO("Áudio"),
    MEDIA_RENDERER("Reprodutor de mídia"),
    MEDIA_SERVER("Servidor de mídia"),
    NETWORK("Equipamento de rede"),
    UNKNOWN("Dispositivo de rede")
}

data class DeviceAssessment(
    val category: DeviceCategory,
    val ecosystem: String?,
    val identityConfidence: String,
    val compatibility: String = "Não verificada"
)

/**
 * Conservative first-pass fingerprinting based only on advertised service identifiers.
 * It deliberately does not guess a retail model or claim that a device accepts commands.
 */
object DeviceClassifier {
    fun assess(device: DiscoveredDevice): DeviceAssessment {
        val signature = "${device.serviceType} ${device.dialDescription?.manufacturer.orEmpty()} ${device.dialDescription?.friendlyName.orEmpty()} ${device.dialDescription?.modelName.orEmpty()} ${device.dialDescription?.modelNumber.orEmpty()}".lowercase()

        return when {
            "_samsungmsf._tcp" in signature || "samsung.com:device:remotecontrolreceiver" in signature ||
                ("samsung" in signature && ("tizen" in signature || "upnp" in signature || "urn:dial-multiscreen-org:service:dial" in signature)) ->
                DeviceAssessment(DeviceCategory.TELEVISION, "Samsung Smart TV", "Serviço Samsung mDNS anunciado; modelo ainda não confirmado")

            "_googlecast._tcp" in signature ->
                DeviceAssessment(DeviceCategory.STREAMING, "Google Cast", "Ecossistema identificado")

            "_androidtvremote2._tcp" in signature ->
                DeviceAssessment(DeviceCategory.TELEVISION, "Android TV / Google TV", "Plataforma identificada")

            "_airplay._tcp" in signature ->
                DeviceAssessment(DeviceCategory.MEDIA_RENDERER, "AirPlay", "Protocolo identificado")

            "_raop._tcp" in signature ->
                DeviceAssessment(DeviceCategory.AUDIO, "RAOP / AirPlay Audio", "Protocolo identificado")

            ("urn:roku-com:device:player" in signature || "roku:ecp" in signature) ->
                DeviceAssessment(DeviceCategory.STREAMING, "Roku", "Fabricante/protocolo anunciados")

            device.dialDescription?.isAmazonFireTv == true || "_amzn-wplay._tcp" in signature || "whisperplay" in signature ||
                "amazon fire tv" in signature || "fire tv stick" in signature ->
                DeviceAssessment(DeviceCategory.STREAMING, "Amazon Fire TV", "Serviço Amazon mDNS/Whisperplay anunciado")

            "mediarenderer" in signature ->
                DeviceAssessment(DeviceCategory.MEDIA_RENDERER, null, "Tipo UPnP identificado")

            "mediaserver" in signature ->
                DeviceAssessment(DeviceCategory.MEDIA_SERVER, null, "Tipo UPnP identificado")

            "internetgatewaydevice" in signature ->
                DeviceAssessment(DeviceCategory.NETWORK, null, "Tipo UPnP identificado")

            "urn:dial-multiscreen-org:service:dial" in signature ->
                DeviceAssessment(DeviceCategory.STREAMING, "DIAL (Fire TV possível)", "Protocolo de descoberta identificado; fabricante não confirmado")

            else ->
                DeviceAssessment(DeviceCategory.UNKNOWN, null, "Identidade não determinada")
        }
    }
}
