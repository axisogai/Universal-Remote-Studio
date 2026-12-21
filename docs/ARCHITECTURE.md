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
- Descoberta SSDP com janela limitada, timeout, deduplicação por USN e buscas ssdp:all + roku:ecp. O parser rejeita status HTTP fora do formato esperado, cabeçalhos malformados/dobrados/duplicados e respostas acima de 8 KiB.
- Classificação conservadora para Google Cast, Android TV/Google TV, AirPlay, RAOP, Roku ECP, UPnP MediaRenderer/MediaServer e gateway.
- A interface exibe categoria, ecossistema quando sustentado pelo anúncio e estado de compatibilidade "Não verificada".
- O CapabilityRegistry descreve separadamente o estágio de cada família, recursos disponíveis, requisitos e limitações; descoberta nunca libera comandos.
- Testes unitários cobrem parser SSDP (incluindo status ambíguo, cabeçalhos duplicados/malformados e tamanho excessivo), parser HTTP Roku e classificações representativas.
- A varredura pode ser iniciada e interrompida pela interface.
- O aplicativo não consulta o endereço LOCATION anunciado pelo SSDP. A primeira consulta Roku usa somente o IP privado numérico recebido como origem da resposta SSDP, porta TCP 8060 e o endpoint fixo `/query/device-info`.
- A consulta Roku é iniciada somente após o usuário tocar no botão do dispositivo e confirmar o diálogo; usa timeout curto, limite de resposta, sem redirecionamentos, credenciais ou comandos de controle.
- O parser XML da resposta desativa o processamento de declarações de documento/DTD. A resposta continua sendo tratada como dado não confiável.

## Segurança e permissões
- SSDP/M-SEARCH é executado somente na rede local e as respostas são tratadas como anúncios não confiáveis.
- Nenhuma URL LOCATION é aberta nesta etapa; isso evita requisições a destinos arbitrários e mantém a superfície de ataque reduzida.
- O lock multicast é adquirido em Android 12 e anteriores e também no Android 13 quando a extensão do sistema ainda exige bloqueio manual; é liberado ao encerrar a busca.
- O target atual é API 36. Antes de elevar o target para API 37, implementar o fluxo da permissão de rede local exigida no Android 17.

## Registro de capacidades
- Roku: consulta de identificação somente leitura; comandos de teclas ainda não implementados e dependentes da configuração do aparelho.
- Google Cast: receptor descoberto; integração de sessão de mídia ainda não implementada; não promete navegação genérica da TV.
- Android TV/Google TV: serviço detectado; pareamento criptográfico necessário e ainda não implementado.
- AirPlay/RAOP: protocolo de mídia identificado, sem declarar controle remoto da TV.

## Próximas etapas
1. Validar anúncios reais e a classificação em diferentes fabricantes.
2. Resolver descrições UPnP somente após validar LOCATION e restringir o destino ao segmento local, com parser XML protegido contra entidades externas.
3. Expandir os testes e validar a consulta Roku ECP read-only em aparelhos reais; somente depois desenhar autorização e comandos de controle, e então integrar Google Cast Sender SDK.
4. Adicionar descoberta Bluetooth com permissões em tempo de execução.
5. Separar dispositivos encontrados, identificados, autorizados e comandos testados na interface.
