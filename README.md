# Universal Remote Studio

Aplicativo Android de controle remoto universal, com descoberta local de dispositivos e integração por protocolos suportados.

## Objetivos
- Descobrir equipamentos na rede local por DNS-SD/mDNS e SSDP/UPnP.
- Identificar fabricante, modelo e capacidades somente quando houver evidência técnica suficiente.
- Separar descoberta, identificação, compatibilidade e execução de comandos.
- Priorizar comunicação local; internet será usada para atualizações de perfis e recursos opcionais.
- Não depender de emissor infravermelho ou acessório externo.

## Limitações assumidas
Encontrar um dispositivo na rede não significa que ele aceite comandos. O controle depende de protocolo, autorização, pareamento e APIs disponibilizadas pelo fabricante. HDMI-CEC não é acessível diretamente por um celular Android comum; poderá ser usado indiretamente por integrações de TV/receiver. Dispositivos que só aceitam IR não serão controláveis sem hardware IR.

## Estrutura
- `app/`: aplicativo Android nativo em Kotlin + Jetpack Compose.
- `docs/`: arquitetura, compatibilidade e decisões técnicas.

## Desenvolvimento
Abra o diretório no Android Studio com Android Gradle Plugin compatível com o Gradle Wrapper do projeto. O SDK Android 36 é usado para compilação.

## Estado
Fase 1: fundação Android e descoberta inicial de serviços de rede (DNS-SD/mDNS). SSDP/UPnP, perfis por fabricante, pareamento e comandos serão adicionados em etapas verificáveis.
