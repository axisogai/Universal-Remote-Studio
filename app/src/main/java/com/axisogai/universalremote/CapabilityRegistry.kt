package com.axisogai.universalremote

enum class CapabilityStage(val label: String) {
    DISCOVERED("Encontrado na rede"),
    IDENTIFIED("Protocolo/ecossistema identificado"),
    DETAILS_READ("Informações consultáveis"),
    PAIRING_REQUIRED("Pareamento/autorização necessário"),
    CONTROL_NOT_IMPLEMENTED("Controle ainda não implementado"),
    CONTROL_READY("Controle validado")
}

data class DeviceCapabilitySummary(
    val stage: CapabilityStage,
    val availableNow: List<String>,
    val requirements: List<String>,
    val limitations: List<String>
)

/** Describes only capabilities implemented and justified by the discovered service. */
object CapabilityRegistry {
    fun describe(device: DiscoveredDevice, assessment: DeviceAssessment): DeviceCapabilitySummary {
        val signature = "${device.serviceType} ${device.name}".lowercase()
        return when {
            "roku:ecp" in signature || "urn:roku-com:device:player" in signature ->
                DeviceCapabilitySummary(
                    CapabilityStage.DETAILS_READ,
                    listOf("Consultar informações básicas do dispositivo (somente leitura)"),
                    listOf("Dispositivo acessível na rede local", "Confirmação explícita antes da consulta"),
                    listOf("Teclas e navegação ainda não implementadas", "Controle ECP depende da opção de controle por aplicativos móveis no Roku")
                )
            device.dialDescription?.isAmazonFireTv == true || "_amzn-wplay._tcp" in signature || "whisperplay" in signature ||
                "amazon fire tv" in signature || "fire tv stick" in signature ->
                DeviceCapabilitySummary(
                    CapabilityStage.CONTROL_NOT_IMPLEMENTED,
                    listOf("Descoberta Amazon Fire TV por mDNS _amzn-wplay e SSDP DIAL", "Leitura da descrição DIAL para fabricante e modelo quando disponível", "Handshake ADB CNXN/AUTH implementado, ainda sem integração à interface"),
                    listOf("Fire TV e celular na mesma rede local", "Para a futura conexão ADB: ADB Debugging ativado pelo usuário e aprovação da chave RSA na TV"),
                    listOf("DIAL permite descobrir e iniciar somente apps compatíveis; não é controle genérico dos menus", "Conexão ADB e identidade ainda não integradas à interface; nenhum comando remoto é enviado", "ADB legado não cifra o tráfego após autenticação; usar somente em LAN confiável", "A conexão ADB documentada para Fire TV usa TCP autenticado por RSA; não exige pareamento por PIN/TLS do Wireless Debugging Android")
                )
            "urn:dial-multiscreen-org:service:dial" in signature ->
                DeviceCapabilitySummary(
                    CapabilityStage.IDENTIFIED,
                    listOf("Descoberta do serviço DIAL"),
                    listOf("Dispositivo e celular na mesma rede local"),
                    listOf("DIAL sozinho não confirma que o dispositivo é Amazon Fire TV", "DIAL inicia apps compatíveis; não fornece navegação genérica nem controle de todos os menus")
                )
            "_googlecast._tcp" in signature ->
                DeviceCapabilitySummary(
                    CapabilityStage.CONTROL_NOT_IMPLEMENTED,
                    listOf("Descoberta do receptor Google Cast"),
                    listOf("Sessão Cast e autorização do receptor serão necessárias para transmissão"),
                    listOf("Transmissão de mídia ainda não integrada", "Google Cast não equivale a controle genérico dos menus da TV")
                )
            "_androidtvremote2._tcp" in signature ->
                DeviceCapabilitySummary(
                    CapabilityStage.PAIRING_REQUIRED,
                    listOf("Descoberta do serviço Android TV Remote"),
                    listOf("Pareamento criptográfico e autorização no dispositivo"),
                    listOf("Cliente de pareamento e envio de teclas ainda não implementados", "Marca e modelo não confirmados")
                )
            "_airplay._tcp" in signature || "_raop._tcp" in signature ->
                DeviceCapabilitySummary(
                    CapabilityStage.IDENTIFIED,
                    listOf("Identificação do serviço AirPlay/RAOP"),
                    listOf("Autorização/sessão do receptor quando exigida"),
                    listOf("Não representa controle remoto de TV", "Sessões de mídia ainda não implementadas")
                )
            else ->
                DeviceCapabilitySummary(
                    if (assessment.ecosystem == null) CapabilityStage.DISCOVERED else CapabilityStage.IDENTIFIED,
                    listOf("Dispositivo detectado na rede"),
                    listOf("Identificar protocolo e confirmar suporte do fabricante"),
                    listOf("Nenhum comando de controle validado")
                )
        }
    }
}
