# Arquitetura inicial

## Princípios
1. Descoberta não equivale a identificação.
2. Identificação não equivale a autorização.
3. Compatibilidade só é marcada após validação do protocolo e dos comandos.
4. Nenhum comando destrutivo ou de pareamento será enviado silenciosamente.
5. Sem IR: não implementar emissor IR fictício nem prometer compatibilidade com aparelhos exclusivamente infravermelhos.
6. Anúncios de rede são dados não confiáveis; não buscar URLs anunciadas sem validação de endereço, protocolo e escopo local.

## Camadas
- Discovery: DNS-SD/mDNS via Android NsdManager e SSDP/UPnP via M-SEARCH.
- Fingerprinting: categoria/ecossistema inferidos a partir de identificadores anunciados, sem adivinhar modelo comercial.
- Capability registry: protocolos, autenticação, comandos e limitações por família de dispositivos.
- Pairing: fluxo de autorização específico do fabricante.
- Command transport: clientes isolados por protocolo.
- UI: lista de dispositivos, assistente de configuração e controles.

## Estado implementado
- Estrutura Android nativa em Kotlin + Jetpack Compose.
- Descoberta mDNS dos serviços Google Cast, Android TV Remote, AirPlay e RAOP.
- Descoberta SSDP com janela limitada de recepção, timeout, deduplicação por USN e filtragem inicial de endereços locais.
- Classificação conservadora para Google Cast, Android TV/Google TV, AirPlay, RAOP, Roku anunciado por tipo UPnP, UPnP MediaRenderer/MediaServer e gateway.
- A interface exibe categoria, ecossistema quando sustentado pelo anúncio e estado de compatibilidade "Não verificada".
- Testes unitários cobrem parser SSDP e classificações representativas.
- A varredura pode ser iniciada e interrompida pela interface.
- O aplicativo não consulta o endereço LOCATION anunciado pelo SSDP e não envia comandos a equipamentos nesta fase.

## Segurança e permissões
- SSDP/M-SEARCH é executado somente na rede local e as respostas são tratadas como anúncios não confiáveis.
- Nenhuma URL LOCATION é aberta nesta etapa; isso evita requisições a destinos arbitrários e mantém a superfície de ataque reduzida.
- O lock multicast é adquirido em Android 12 e anteriores e também no Android 13 quando a extensão do sistema ainda exige bloqueio manual; é liberado ao encerrar a busca.
- O target atual é API 36. Antes de elevar o target para API 37, implementar o fluxo da permissão de rede local exigida no Android 17.

## Próximas etapas
1. Validar anúncios reais e a classificação em diferentes fabricantes.
2. Resolver descrições UPnP somente após validar LOCATION e restringir o destino ao segmento local, com parser XML protegido contra entidades externas.
3. Implementar adaptadores de controle com documentação oficial e pareamento explícito (começando por Roku ECP e Google Cast, conforme disponibilidade).
4. Adicionar descoberta Bluetooth com permissões em tempo de execução.
5. Separar dispositivos encontrados, identificados, autorizados e comandos testados na interface.
