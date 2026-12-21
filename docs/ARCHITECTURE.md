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
- Fingerprinting: fabricante/modelo com grau de confiança e evidências verificáveis.
- Capability registry: protocolos, autenticação, comandos e limitações por família de dispositivos.
- Pairing: fluxo de autorização específico do fabricante.
- Command transport: clientes isolados por protocolo.
- UI: lista de dispositivos, assistente de configuração e controles.

## Estado implementado
- Estrutura Android nativa em Kotlin + Jetpack Compose.
- Descoberta mDNS dos serviços Google Cast, Android TV Remote, AirPlay e RAOP.
- Descoberta SSDP com janela limitada de recepção, timeout, deduplicação por USN e filtragem inicial de endereços locais.
- A varredura pode ser iniciada e interrompida pela interface.
- O aplicativo não consulta o endereço LOCATION anunciado pelo SSDP e não envia comandos a equipamentos nesta fase.
- O resultado é exibido como dispositivo detectado, nunca como compatibilidade confirmada.

## Segurança e permissões
- SSDP/M-SEARCH é executado somente na rede local e as respostas são tratadas como anúncios não confiáveis.
- Nenhuma URL LOCATION é aberta nesta etapa; isso evita requisições a destinos arbitrários e mantém a superfície de ataque reduzida.
- O lock multicast é adquirido apenas em Android 12 e anteriores e liberado ao encerrar a busca.
- O target atual é API 36. A implementação deverá tratar a permissão de rede local antes de elevar o target para API 37, conforme as regras do Android 17.

## Próximas etapas
1. Testes de unidade para parser SSDP, deduplicação e classificação.
2. Resolver descrições UPnP somente após validar LOCATION e restringir o destino ao segmento local.
3. Implementar adaptadores de controle com documentação oficial e pareamento explícito (começando por Roku ECP e Google Cast, conforme disponibilidade).
4. Adicionar descoberta Bluetooth com permissões em tempo de execução.
5. Separar dispositivos encontrados, identificados, autorizados e comandos testados na interface.
