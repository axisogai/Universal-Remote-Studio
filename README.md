# Universal Remote Studio

Aplicativo Android de controle remoto universal, com descoberta local de dispositivos e integração por protocolos suportados.

## Objetivos
- Descobrir equipamentos na rede local por DNS-SD/mDNS e SSDP/UPnP.
- Identificar categoria e ecossistema somente quando houver evidência técnica suficiente.
- Separar descoberta, identificação, compatibilidade, autorização e execução de comandos.
- Priorizar comunicação local; internet será usada para atualizações de perfis e recursos opcionais.
- Não depender de emissor infravermelho ou acessório externo.

## Limitações assumidas
Encontrar um dispositivo na rede não significa que ele aceite comandos. O controle depende de protocolo, autorização, pareamento e APIs disponibilizadas pelo fabricante. HDMI-CEC não é acessível diretamente por um celular Android comum; poderá ser usado indiretamente por integrações de TV/receiver. Dispositivos que só aceitam IR não serão controláveis sem hardware IR. O aplicativo não adivinha o modelo comercial a partir de anúncios genéricos.

## Estrutura
- `app/`: aplicativo Android nativo em Kotlin + Jetpack Compose.
- `docs/`: arquitetura, compatibilidade e decisões técnicas.

## Desenvolvimento
Abra o projeto no Android Studio. A compilação usa Android SDK 36, Kotlin 2.2.20 e Android Gradle Plugin 8.13.2. A integração contínua executa `:app:testDebugUnitTest` e `:app:assembleDebug`.

Detalhes dos protocolos e requisitos de compatibilidade: [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md).

## Estado atual
- Base Android e interface inicial.
- Descoberta DNS-SD/mDNS e SSDP/UPnP.
- Classificação conservadora por serviços anunciados.
- Roku: consulta de identificação somente leitura e controle por teclas ECP predefinidas integrados à interface. Validação em Roku físico ainda pendente.
- Fire TV: descoberta e metadados DIAL; conexão ADB com autorização RSA; controle com direcional, OK, Voltar, Início, Menu, mídia e volume por lista fechada de teclas. A compilação do código ADB passou em CI anterior; a execução real das teclas e a revisão integrada desta versão ainda aguardam validação física e CI verde.
- ADB legado não cifra o tráfego após autenticação; usar somente em LAN confiável.
- A compatibilidade dos dispositivos encontrados ainda não foi validada em aparelhos reais.
