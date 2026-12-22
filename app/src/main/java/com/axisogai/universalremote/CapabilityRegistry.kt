package com.axisogai.universalremote

enum class CapabilityStage(val label: String) {
    DISCOVERED("Encontrado na rede"),
    IDENTIFIED("Protocolo/ecossistema identificado"),
    DETAILS_READ("Informações consultáveis"),
    PAIRING_REQUIRED("Pareamento/autorização necessário"),
    CONTROL_NOT_IMPLEMENTED("Controle ainda não implementado"),
    CONTROL_IMPLEMENTED_UNVERIFIED("Controle implementado; validação física pendente"),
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
        val signature = "${device.serviceType} ${device.dialDescription?.manufacturer.orEmpty()} ${device.dialDescription?.friendlyName.orEmpty()} ${device.dialDescription?.modelName.orEmpty()} ${device.dialDescription?.modelNumber.orEmpty()}".lowercase()
        return when {
            "_samsungmsf._tcp" in signature || "samsung.com:device:remotecontrolreceiver" in signature ||
                ("samsung" in signature && ("tizen" in signature || "upnp" in signature || "urn:dial-multiscreen-org:service:dial" in signature)) ->
                DeviceCapabilitySummary(
                    CapabilityStage.CONTROL_IMPLEMENTED_UNVERIFIED,
                    listOf("Controle remoto Samsung Tizen por WebSocket", "Volume, mudo, navegação e energia por teclas remotas", "Token de autorização salvo criptografado no Android Keystore"),
                    listOf("TV Samsung e celular na mesma rede local", "Autorizar o app uma única vez no aviso exibido pela TV"),
                    listOf("Autorização e controle ainda precisam de validação física na QN55Q70RAG", "Ligar a TV em standby depende de Wake-on-LAN e de a rede informar o endereço MAC", "Canal legado WebSocket da Samsung usa rede local sem TLS; não usar em Wi-Fi público")
                )

            "roku:ecp" in signature || "urn:roku-com:device:player" in signature ->
                DeviceCapabilitySummary(
                    CapabilityStage.CONTROL_IMPLEMENTED_UNVERIFIED,
                    listOf("Consultar informações básicas do dispositivo", "Enviar teclas ECP predefinidas após ativação explícita do controle"),
                    listOf("Dispositivo acessível na rede local", "Ativar controle na interface", "“Control by mobile apps” habilitado no Roku"),
                    listOf("Controle ainda não validado em aparelho físico", "O app não altera a configuração do Roku nem oferece comandos arbitrários")
                )
            device.dialDescription?.isAmazonFireTv == true || "_amzn-wplay._tcp" in signature || "whisperplay" in signature ||
                "amazon fire tv" in signature || "fire tv stick" in signature ->
                DeviceCapabilitySummary(
                    CapabilityStage.CONTROL_IMPLEMENTED_UNVERIFIED,
                    listOf("Descoberta Amazon Fire TV por mDNS _amzn-wplay e SSDP DIAL", "Leitura da descrição DIAL para fabricante e modelo quando disponível", "Conexão ADB autorizada e controle por teclas predefinidas na interface"),
                    listOf("Fire TV e celular na mesma rede local", "ADB Debugging ativado pelo usuário e aprovação da chave RSA na TV"),
                    listOf("DIAL permite descobrir e iniciar somente apps compatíveis; não é controle genérico dos menus", "Controle ADB e execução das teclas ainda não validados em Fire TV físico", "ADB legado não cifra o tráfego após autenticação; usar somente em LAN confiável", "A conexão ADB documentada para Fire TV usa TCP autenticado por RSA; não exige pareamento por PIN/TLS do Wireless Debugging Android")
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
                    CapabilityStage.CONTROL_IMPLEMENTED_UNVERIFIED,
                    listOf("Descoberta e seleção oficial de receptores Google Cast", "Acompanhamento da sessão e identificação do receptor", "Controles de reprodução quando há mídia ativa e RemoteMediaClient disponível", "Volume e mudo do dispositivo Cast"),
                    listOf("Celular e receptor acessíveis na mesma rede", "Selecionar o receptor pelo seletor oficial do Google Cast"),
                    listOf("Avanço/retrocesso dependem de mídia com duração e não são oferecidos para transmissões ao vivo", "Nem todo receptor disponibiliza canal de mídia", "Não controla menus genéricos da TV", "Integração ainda não validada em Chromecast/Google TV físico")
                )
            "_androidtvremote2._tcp" in signature ->
                DeviceCapabilitySummary(
                    CapabilityStage.CONTROL_IMPLEMENTED_UNVERIFIED,
                    listOf("Pareamento Android TV Remote v2 com código exibido na TV", "Sessão remota TLS com validação da impressão digital do certificado", "Controle por teclas predefinidas: direcional, OK, voltar, início, menu, mídia e volume quando anunciado"),
                    listOf("Pareamento explícito e confirmação do código temporário na TV", "Dispositivo acessível na rede local; sessão remota TCP 6466 e pareamento TCP 6467"),
                    listOf("Fluxo integrado, mas ainda não validado em Android TV/Google TV físico", "Somente recursos anunciados pela TV são negociados; voz e entrada de texto não estão implementadas", "Marca e modelo não confirmados apenas pela descoberta do serviço")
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
