# Arquitetura inicial

## Princípios
1. Descoberta não equivale a identificação.
2. Identificação não equivale a autorização.
3. Compatibilidade só é marcada após validação do protocolo e dos comandos.
4. Nenhum comando destrutivo ou de pareamento será enviado silenciosamente.
5. Sem IR: não implementar emissor IR fictício nem prometer compatibilidade com aparelhos exclusivamente infravermelhos.
6. Anúncios de rede são dados não confiáveis; não buscar URLs anunciadas sem validação de endereço, protocolo e escopo local.
7. Clientes de protocolo privilegiados devem ficar atrás de adaptadores estreitos; não expor shell arbitrário à interface.

## Camadas
- Discovery: DNS-SD/mDNS via Android NsdManager e SSDP/UPnP via M-SEARCH.
- Fingerprinting: categoria/ecossistema inferidos a partir de identificadores anunciados, sem adivinhar modelo comercial.
- Capability registry: protocolos, autenticação, comandos e limitações por família de dispositivos.
- Pairing: fluxo de autorização específico do fabricante.
- Command transport: clientes isolados por protocolo, com lista de comandos permitidos e alvo validado.
- UI: lista de dispositivos, assistente de configuração e controles.

## Estado implementado
- Estrutura Android nativa em Kotlin + Jetpack Compose.
- Descoberta mDNS dos serviços Google Cast, Android TV Remote, AirPlay, RAOP e serviço de descoberta Amazon Fire TV.
- Descoberta SSDP com janela limitada, timeout, deduplicação por USN e buscas ssdp:all + roku:ecp + DIAL. O parser rejeita status HTTP fora do formato esperado, cabeçalhos malformados/dobrados/duplicados e respostas acima de 8 KiB.
- Classificação conservadora para Google Cast, Android TV/Google TV, AirPlay, RAOP, Roku ECP, Amazon Fire TV, UPnP MediaRenderer/MediaServer e gateway.
- A interface exibe categoria, ecossistema quando sustentado pelo anúncio e estado de compatibilidade "Não verificada".
- O CapabilityRegistry descreve separadamente o estágio de cada família, recursos disponíveis, requisitos e limitações; descoberta nunca libera comandos.
- Testes unitários cobrem parsers SSDP, HTTP Roku e descrição DIAL, classificação e política de capacidades.
- A varredura pode ser iniciada e interrompida pela interface.
- A consulta Roku usa somente o IP privado numérico recebido como origem da resposta SSDP, porta TCP 8060 e endpoint fixo `/query/device-info`. A ação exige seleção e confirmação; é somente leitura, com timeout, limite de resposta e sem redirecionamentos ou credenciais.
- Fire TV: descoberta SSDP DIAL/mDNS e leitura da descrição DIAL implementadas. A leitura é limitada ao mesmo IPv4 privado que enviou a resposta SSDP; não segue redirecionamentos e limita tamanho da resposta e do XML.
- Fire TV ADB: política preliminar de alvo e comandos criada, mas nenhum transporte ADB conectado. O alvo aceita somente IPv4 privado e portas TCP 5555–5585; não existe varredura automática. As teclas são mapeadas para comandos numéricos fixos, sem entrada de shell livre.
- A chave ADB ainda não foi implementada. O desenho exige armazenamento protegido e aprovação RSA na televisão. Não usar a chave privada em texto claro nem a chave efêmera em memória se isso obrigar o usuário a reautorizar em toda conexão.
- O candidato de biblioteca adb-kt está em avaliação: oferece TCP ADB e autenticação RSA em Kotlin/Android sob Apache-2.0, mas é um projeto recente e expõe operações de shell e manutenção privilegiadas. Antes de integrá-lo, revisar código crítico e implementar um provedor de chaves protegido; não liberar shell arbitrário à UI.
- O target atual é API 36. Antes de elevar para API 37, implementar o fluxo da permissão de rede local exigida no Android 17.

## Segurança e permissões
- SSDP/M-SEARCH é executado somente na rede local e as respostas são tratadas como anúncios não confiáveis.
- O lock multicast é adquirido nas versões Android que exigem bloqueio manual e liberado ao encerrar a busca.
- A consulta DIAL nunca pode conectar a outro host diferente do remetente SSDP.
- ADB Fire TV só poderá conectar após o usuário selecionar um Fire TV descoberto e confirmar. O app não tentará descobrir portas ADB em dispositivos aleatórios, nem ativar opções de desenvolvedor.
- A autorização RSA deve ser concedida no próprio Fire TV. O app deve oferecer desconexão e esquecimento do dispositivo.
- Comandos remotos devem ser enums/ações predefinidas; nunca aceitar texto livre de shell.

## Registro de capacidades
- Roku: consulta de identificação somente leitura; comandos de teclas ainda não implementados e dependentes da configuração do aparelho.
- Amazon Fire TV: descoberta e metadados DIAL; controle ADB ainda em desenvolvimento, exigindo ADB Debugging e aprovação RSA no Fire TV.
- Google Cast: receptor descoberto; integração de sessão de mídia ainda não implementada; não promete navegação genérica da TV.
- Android TV/Google TV: serviço detectado; pareamento criptográfico necessário e ainda não implementado.
- AirPlay/RAOP: protocolo de mídia identificado, sem declarar controle remoto da TV.

## Próximas etapas
1. Revisar e testar o provedor de chaves ADB para persistência protegida.
2. Integrar uma biblioteca ADB somente depois de revisar autenticação, transporte e superfície de comandos.
3. Implementar fluxo explícito de conexão/consentimento e comandos Fire TV allowlisted.
4. Validar em Fire TV físico; somente então marcar os comandos como compatibilidade testada.
5. Expandir os testes de dispositivos reais, integrar Google Cast Sender e Android TV Remote.
6. Adicionar descoberta Bluetooth com permissões em tempo de execução.
