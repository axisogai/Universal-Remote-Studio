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
- Fire TV ADB identity: criada uma identidade RSA de 2048 bits armazenada com a chave privada cifrada por AES-256-GCM; a chave AES fica no Android Keystore. A chave privada é decifrada somente quando a camada ADB solicitar assinatura e permanece disponível em memória durante o uso. O app desativa o backup Android para evitar restaurar o ciphertext sem a chave do Keystore. Esta etapa ainda não estabelece conexão nem pareia com Fire TV.\n- Fire TV ADB RSA auth: implementação isolada de assinatura SHA1withRSA do token de 20 bytes e serialização da chave pública para o blob mincrypt de 524 bytes, Base64 + comentário + NUL. Testes verificam assinatura, tamanho, expoente e rejeição de comentários inválidos.\n- Fire TV ADB packet codec: codificação/decodificação dos cabeçalhos ADB de 24 bytes, little-endian, magic, checksum, leitura integral de InputStream e limite rígido de payload de 1 MiB. Ainda não existe transporte TCP nem máquina de estados de handshake.
- O candidato adb-kt está em avaliação, não integrado. A revisão encontrou APIs amplas de shell, root/unroot, tcpip, instalação, sync e port forwarding. A aplicação não deve expor essas APIs; preferir uma implementação mínima do protocolo ADB ou uma camada adaptadora que só disponibilize o handshake RSA e uma lista fechada de comandos.
- O target atual é API 36. Antes de elevar para API 37, implementar o fluxo da permissão de rede local exigida no Android 17.

## Segurança e permissões
- SSDP/M-SEARCH é executado somente na rede local e as respostas são tratadas como anúncios não confiáveis.
- O lock multicast é adquirido nas versões Android que exigem bloqueio manual e liberado ao encerrar a busca.
- A consulta DIAL nunca pode conectar a outro host diferente do remetente SSDP.
- ADB Fire TV só poderá conectar após o usuário selecionar um Fire TV descoberto e confirmar. O app não tentará descobrir portas ADB em dispositivos aleatórios, nem ativar opções de desenvolvedor.
- A identidade RSA ADB é cifrada em repouso com AES-256-GCM; a chave de cifragem é protegida pelo Android Keystore. A aplicação não armazena a chave privada em texto claro e não inclui o arquivo de identidade no backup Android.
- A autorização RSA deve ser concedida no próprio Fire TV. O app deve oferecer desconexão e esquecimento do dispositivo.
- Comandos remotos devem ser enums/ações predefinidas; nunca aceitar texto livre de shell.

## Registro de capacidades
- Roku: consulta de identificação somente leitura; comandos de teclas ainda não implementados e dependentes da configuração do aparelho.
- Amazon Fire TV: descoberta e metadados DIAL; controle ADB ainda em desenvolvimento, exigindo ADB Debugging e aprovação RSA no Fire TV.
- Google Cast: receptor descoberto; integração de sessão de mídia ainda não implementada; não promete navegação genérica da TV.
- Android TV/Google TV: serviço detectado; pareamento criptográfico necessário e ainda não implementado.
- AirPlay/RAOP: protocolo de mídia identificado, sem declarar controle remoto da TV.

## Próximas etapas
1. Revisar o protocolo ADB RSA legado e implementar handshake TCP restrito, com limites de tamanho e timeouts.
2. Ligar o signer ao armazenamento de identidade protegido por Android Keystore.
3. Implementar somente o serviço shell não interativo com enum de comandos fixos; nunca expor shell genérico.
4. Implementar fluxo explícito de conexão/consentimento, revogação e esquecimento do dispositivo.
5. Validar em Fire TV físico; somente então marcar os comandos como compatibilidade testada.
6. Expandir os testes de dispositivos reais, integrar Google Cast Sender e Android TV Remote.
7. Adicionar descoberta Bluetooth com permissões em tempo de execução.
