# Arquitetura

## Princípios
1. Descoberta não equivale a identificação.
2. Identificação não equivale a autorização.
3. Compatibilidade só é marcada após validação do protocolo e dos comandos.
4. Nenhum comando ou pareamento é enviado silenciosamente.
5. O app não depende de infravermelho e não promete controlar dispositivos exclusivamente IR.
6. Anúncios de rede são dados não confiáveis; conexões devem validar protocolo, endereço, porta e escopo.
7. Clientes de protocolos privilegiados ficam atrás de adaptadores estreitos; a interface nunca recebe shell arbitrário.

## Camadas
- Discovery: DNS-SD/mDNS via Android NsdManager e SSDP/UPnP via M-SEARCH.
- Fingerprinting: categoria/ecossistema inferidos a partir de identificadores anunciados.
- Capability registry: protocolos, autenticação, comandos e limitações por família.
- Pairing: autorização específica do fabricante, sempre explícita.
- Command transport: clientes isolados, com destino validado e comandos permitidos.
- UI: descoberta, seleção, consentimento e controles compatíveis.
- Preferências de dispositivo: favoritos, apelidos e ignorados persistidos em armazenamento local separado das identidades criptográficas; ignorados são excluídos das buscas exibidas e podem ser restaurados pela interface.

## Estado implementado
- Aplicativo Android nativo em Kotlin + Jetpack Compose.
- Descoberta mDNS de Google Cast, Android TV Remote, AirPlay, RAOP e serviço Amazon Fire TV; para Android TV Remote, conserva a porta anunciada pelo serviço.
- Descoberta SSDP com timeout, deduplicação, alvos Roku ECP e DIAL; respostas e descrições são limitadas e validadas.
- Classificação conservadora de Roku, Amazon Fire TV, Google Cast, Android TV/Google TV, AirPlay/RAOP e serviços UPnP.
- CapabilityRegistry diferencia recursos, requisitos e limitações; encontrar um serviço não libera comandos.
- Android TV Remote v2: endpoint candidato validado somente quando a descoberta anuncia `_androidtvremote2._tcp.`, IPv4 RFC1918 e porta remota 6466; porta de pareamento 6467. O framing protobuf por varint aceita mensagens de 1 a 65.536 bytes. O codec Polo implementa PairingRequest, Options, Configuration e Secret; valida versão/status, ACKs, corpo oneof único, comprimentos e varints canônicos. `AndroidTvPairingSecret` calcula SHA-256 a partir dos componentes RSA mínimos sem sinal dos certificados cliente/TV e dos dois últimos bytes do PIN hexadecimal de seis caracteres, validando o byte de conferência. A identidade cliente por endereço é gerada no Android Keystore (RSA 2048, chave privada não exportável). O transporte de pareamento TLS na porta 6467 usa somente o alias do dispositivo selecionado; a confiança provisória no certificado da TV é limitada ao pareamento e o PIN hexadecimal valida os certificados antes do envio do segredo. O pin SHA-256 só é persistido após SecretAck; implementações que ecoam o segredo são comparadas, e ACKs válidos sem eco também são aceitos. Um pin existente é verificado antes de qualquer mensagem Polo e nunca é substituído silenciosamente. A sessão remota TLS na porta 6466 usa pinning estrito, negocia recursos suportados, responde a keepalives e envia teclas de uma enumeração fechada. A UI permite parear/conectar explicitamente e oferece direcional, OK, Voltar, Início, Menu, mídia e volume. O app fecha sessões ao sair do primeiro plano. Compatibilidade física ainda não foi validada.
- Roku ECP: consulta somente leitura em `/query/device-info` e envio de teclas predefinidas via POST `/keypress/{key}` após ativação explícita do controle. Destino é o IPv4 privado que originou a resposta SSDP, porta fixa 8060, com timeout e limite de resposta.
- Fire TV: descoberta SSDP DIAL/mDNS e leitura limitada da descrição DIAL, restrita ao endereço IPv4 privado de origem.
- Fire TV ADB: política de destino limitada a IPv4 privado RFC1918 e portas TCP 5555–5585; nenhuma varredura de portas.
- Fire TV ADB identity: RSA 2048 armazenada com a chave privada cifrada por AES-256-GCM e chave AES no Android Keystore; backup Android desativado para evitar restaurar ciphertext sem a chave.
- Fire TV ADB RSA auth: assinatura SHA1withRSA de tokens de 20 bytes e serialização de chave pública no formato mincrypt.
- Fire TV ADB packet codec: cabeçalho ADB de 24 bytes, little-endian, validação de magic/checksum e limite de payload de 1 MiB.
- Fire TV ADB handshake: negociação CNXN/AUTH limitada, envia uma assinatura para o primeiro token e a chave pública após novo desafio; rejeita ciclos adicionais e pacotes inesperados. Testes unitários cobrem os caminhos principais.
- Fire TV ADB TCP client: conecta somente ao destino privado/porta permitida informado pela camada chamadora, com timeout de conexão/leitura e fecha o socket em caso de falha. Retorna uma conexão após CNXN.
- Fire TV ADB shell channel: abre somente serviços `shell:` gerados a partir de `FireTvRemoteKey`, valida IDs de fluxo e sequência OPEN/OKAY/WRTE/CLSE, confirma dados recebidos e não expõe shell livre. A saída é descartada com limite de 16 KiB; o canal legado não fornece exit code estruturado, portanto a confirmação de envio não equivale à confirmação da ação na TV.
- A UI oferece conexão explícita, desconexão e um controle com direcional, OK, Voltar, Início, Menu, mídia e volume; fecha a conexão quando a Activity deixa o primeiro plano e limpa o estado visual junto com o socket.
- O transporte ADB legado não cifra os dados após autenticação. Só deve ser usado em uma LAN confiável.
- Target Android permanece API 36; antes de elevar para API 37, implementar `ACCESS_LOCAL_NETWORK`.

## Segurança
- SSDP/mDNS ocorre na rede local; anúncios recebidos são dados não confiáveis.
- DIAL só conecta ao mesmo IPv4 privado que enviou a resposta SSDP; não segue redirecionamentos.
- A consulta Roku usa IP numérico privado, porta fixa e endpoint fixo.
- A conexão ADB exige escolha explícita do Fire TV e confirmação do usuário; nunca ativar Developer Options nem varrer dispositivos.
- No pareamento Android TV, o certificado do servidor é provisoriamente aceito apenas no canal de pareamento e autenticado pelo código exibido na TV; sessões remotas posteriores exigem correspondência exata do pin SHA-256 armazenado.
- A aprovação da chave RSA ocorre no próprio Fire TV. O app deverá oferecer desconexão e esquecimento da identidade.
- Não expor shell genérico, instalação de APK, root, port forwarding ou comandos destrutivos.
- ADB legado não é criptografado; não utilizar em Wi-Fi público ou LAN não confiável.

## Próximas etapas
1. Corrigir e manter a CI verde para o controle Roku e o transporte ADB.
2. Acrescentar cancelamento seguro da conexão ADB e uma ação explícita para esquecer a identidade RSA.
3. Validar handshake e comandos em Fire TV físico antes de declarar compatibilidade.
4. Validar consulta e comandos Roku em aparelho físico.
5. Acrescentar à UI a opção explícita de esquecer a identidade Android TV, apagando o alias do Keystore e o pin.
6. Validar pareamento, reconexão e teclas Android TV/Google TV em aparelho físico antes de declarar compatibilidade.
7. Adicionar descoberta Bluetooth e fluxo de permissões de rede local do Android 17.

- Google Cast: integração CAF Sender oficial inicializada com Default Media Receiver e seletor de saída; não equivale a controle genérico de menus e ainda não expõe comandos de mídia no painel principal.
