# Compatibilidade por protocolo

Este documento diferencia descoberta, identificação e controle real. Nenhum dispositivo é considerado controlável apenas por responder a uma busca de rede.

## Roku — controle ECP integrado (validação física pendente)
- Descoberta: SSDP com `ST: roku:ecp` (além de `ssdp:all`).
- Identificação: assinatura Roku ECP anuncia o protocolo/família; não determina automaticamente o modelo comercial.
- Transporte documentado: ECP é uma API REST local no dispositivo, normalmente na porta TCP 8060.
- Primeira consulta implementada: `GET /query/device-info`, somente leitura, após seleção explícita do dispositivo e confirmação em diálogo.
- A consulta aceita apenas IPv4 privado numérico vindo da descoberta SSDP, conecta à porta TCP 8060, usa endpoint fixo, timeouts curtos e limite de 32 KiB; não segue redirecionamentos nem consulta `LOCATION`.
- A resposta XML é analisada com processamento de DTD/documento desativado. A consulta não envia comandos de controle nem credenciais.
- A implementação ainda precisa ser validada em Roku físico; uma falha de consulta não significa necessariamente incompatibilidade, pois o aparelho pode estar isolado, desligado ou não aceitar conexões ECP.
- Comandos de teclas dependem de "Control by mobile apps" estar habilitado; no Roku OS 14.1+, a configuração é exigida para os comandos ECP de controle remoto indicados pela Roku.
- O cliente ECP envia POST `/keypress/{key}` somente para uma enumeração fechada de teclas comuns (direcional, seleção, voltar, início, informação e mídia), após ativação explícita do controle na interface. Não há texto livre nem alteração automática das configurações do Roku. A implementação está integrada, mas ainda não foi validada em aparelho físico.
- O app deve mostrar instruções de ativação e pedir autorização explícita antes de enviar comandos. Não habilitar Developer Mode nem contornar autenticação.

Fonte oficial: https://developer.roku.com/dev/docs/external-control-api

## Amazon Fire TV / Fire TV Stick
- Descoberta: mDNS consulta o serviço `_amzn-wplay._tcp.` e SSDP envia M-SEARCH com o alvo DIAL `urn:dial-multiscreen-org:service:dial:1`, além de `ssdp:all`.
- Amazon documenta que Fire TV implementa DIAL por meio do serviço Whisperplay. Uma resposta DIAL genérica, porém, não prova que o equipamento seja Fire TV; a classificação permanece conservadora até haver assinatura Amazon/Whisperplay confiável.
- A consulta de descrição DIAL agora obtém fabricante, nome amigável e modelo quando o equipamento os anuncia. Esses metadados são pistas do próprio dispositivo, não prova de que o controle esteja disponível.
- DIAL permite descobrir e iniciar aplicativos compatíveis na mesma rede. Não é protocolo de streaming de tela e não oferece navegação universal dos menus do Fire TV.
- A Amazon não documenta uma API pública de controle remoto genérico para aplicativos de terceiros. Por isso, a trilha de controle considerada é ADB opcional, como interface de desenvolvimento, e não uma API remota oficial de consumo.
- Para ADB pela rede, a documentação Amazon exige ativar ADB Debugging no Fire TV, conectar à mesma rede e autorizar a chave RSA do host no diálogo exibido na televisão. A Amazon documenta portas TCP entre 5555 e 5585. O app não ativará a depuração, não fará varredura dessas portas e não tentará parear silenciosamente.
- O ADB tradicional do Fire TV usa conexão TCP com autenticação RSA e aprovação na tela; não confundir com o pareamento por PIN/TLS do Wireless Debugging de Android 11+.
- A camada de transporte agora executa o handshake ADB legado CNXN/AUTH e valida a negociação, com assinatura RSA e resposta de chave pública quando solicitada. O TCP aceita apenas IPv4 RFC1918 numérico e portas 5555–5585, com timeouts limitados; não segue redirecionamentos nem resolve nomes.
- A identidade RSA é gerada e armazenada cifrada com AES-GCM; a chave AES fica no Android Keystore. O adaptador `FireTvAdbConnectionService` mantém o par de chaves fora da UI e oferece conexão/desconexão e esquecimento da identidade.
- O app agora oferece ação explícita para conectar ao Fire TV identificado, usando ADB TCP na porta padrão 5555, com confirmação prévia e indicação para aprovar a chave RSA na própria TV. A conexão é encerrada quando a atividade deixa o primeiro plano. O canal ADB abre somente serviços shell derivados de uma enumeração fechada de teclas (direcional, seleção, voltar, home, menu, reprodução, avanço/retrocesso e volume); não aceita texto livre. A interface agora exibe o controle após a conexão e oferece direcional, OK, Voltar, Início, Menu, mídia e volume. A CI 94 executou `:app:testDebugUnitTest` e `:app:assembleDebug` com sucesso; a execução real das teclas ainda depende de validação em Fire TV físico.
- ADB legado não cifra o transporte após autenticação. O uso futuro deve ser restrito a uma LAN confiável, após seleção explícita do dispositivo e aprovação da chave RSA na tela da TV. Os comandos permanecem em lista fechada; nunca aceitar shell arbitrário.
- A compatibilidade e o modelo comercial ainda precisam ser confirmados em um Fire TV físico.

Fontes oficiais:
- https://developer.amazon.com/docs/fire-tv/dial-integration
- https://developer.amazon.com/docs/fire-tv/connecting-adb-to-device

## Estado por capacidade (implementação atual)
- Roku: consulta somente leitura e envio de teclas ECP predefinidas integrados; validação em aparelho físico ainda pendente.
- Amazon Fire TV: descoberta mDNS/SSDP DIAL e descrição implementadas; handshake ADB e armazenamento protegido da identidade implementados; UI de conexão/desconexão e controle com teclas restritas integrados; validação física ainda pendente.
- Google Cast: descoberta implementada; sessão de mídia ainda não integrada.
- Android TV/Google TV: descoberta, pareamento Remote v2 com PIN temporário, identidade RSA no Android Keystore, pinning do certificado da TV e sessão TLS com comandos predefinidos integrados; validação física ainda pendente.
- AirPlay/RAOP: descoberta e identificação do protocolo; nenhuma sessão ou comando de controle implementado.

## Google Cast
- Descoberta: serviço DNS-SD `_googlecast._tcp.` é uma indicação inicial, não autorização.
- Controle futuro: integrar o Google Cast Android Sender SDK. O SDK gerencia descoberta e sessões de transmissão; não presumir que seja um controle remoto genérico para todos os menus da TV.
- A interface deve separar transmitir mídia de navegar/operar o sistema da TV.

Fontes oficiais:
- https://developers.google.com/cast/docs/android_sender
- https://developers.google.com/cast/docs/android_sender/integrate

## Android TV / Google TV Remote
- A presença do serviço `_androidtvremote2._tcp.` indica um endpoint do ecossistema Android TV Remote.
- O serviço mDNS `_androidtvremote2._tcp.` é resolvido e o app conserva o endereço e a porta anunciada (esperada TCP 6466 para a sessão Remote v2).
- O protocolo Remote v2 usa uma conexão TLS de pareamento na porta TCP 6467, com código temporário mostrado na TV, seguida de uma sessão TLS separada para comandos na porta TCP 6466. As mensagens são protobuf com prefixo varint de comprimento.
- O app implementa o pareamento TLS/protobuf: gera uma identidade RSA por TV no Android Keystore, recebe o código temporário de seis caracteres exibido na televisão e valida o segredo antes de armazenar a impressão digital SHA-256 do certificado da TV.
- Após o pareamento, abre uma sessão TLS separada na porta 6466 e valida o certificado pelo fingerprint previamente aprovado. A UI pede confirmação antes de iniciar o pareamento ou conectar e não envia teclas durante a etapa de pareamento.
- O controle usa uma enumeração fechada de teclas: direcional, OK, voltar, início, menu, mídia e volume quando a TV anuncia esse recurso. Não há entrada de texto nem controle por voz.
- A interface oferece “Esquecer pareamento”, com confirmação explícita; a ação encerra sessão/pareamento pendente e remove a identidade local e o fingerprint. Para voltar a controlar, é necessário parear novamente.
- O fluxo está integrado, mas ainda não foi validado em Android TV/Google TV físico. Marca e modelo permanecem desconhecidos até que metadados confiáveis os confirmem.
- Marca e modelo da TV permanecem desconhecidos até que metadados confiáveis os confirmem.

## Rede local no Android
- Para apps destinados ao Android 17 (API 37) ou superior, o acesso à LAN exige a permissão de execução `ACCESS_LOCAL_NETWORK`, salvo fluxos de seleção de dispositivo mediados pelo sistema que concedam acesso específico.
- O app permanece em target API 36 enquanto a implementação de permissões API 37 não estiver pronta.
- A descoberta mDNS exige lock multicast manual em Android 12 e anteriores e em Android 13 sem T extension 7; versões mais novas gerenciam a recepção em primeiro plano.

Fonte oficial: https://developer.android.com/reference/android/net/nsd/NsdManager


### Negociação de recursos Android TV Remote

- A sessão responde à configuração remota usando apenas recursos implementados pelo cliente: keepalive, injeção de teclas, energia e volume. App Link não é anunciado porque o fluxo ainda não está implementado.
- O painel mostra volume/mudo somente quando a TV anuncia o recurso de volume e mostra ligar/desligar somente quando a TV anuncia suporte à tecla de energia. A camada de transporte também valida essas flags antes de aceitar cada comando.
- A tecla de informações é enviada como tecla comum, dentro do recurso KEY. Os recursos negociados são lidos da resposta da TV e não inferidos pelo modelo comercial.


### Integração inicial Google Cast

- O app inclui o Google Cast Sender SDK oficial para Android (CAF) versão 23.0.0 e inicializa o CastContext por meio de um OptionsProvider declarado no manifesto.
- A seleção de receptores usa o Default Media Receiver oficial do Google, que não exige registro de um Receiver Application ID próprio. O seletor é fornecido pelo Cast SDK; a descoberta e a gestão da sessão não são implementadas por sockets próprios.
- A seleção de um receptor e a abertura de uma sessão Cast não equivalem a controle genérico dos menus da TV. Controles de mídia só devem ser exibidos quando houver uma sessão compatível e um RemoteMediaClient disponível. O estado permanece como controle genérico não implementado até essa integração.
- Se o Google Play Services estiver ausente ou indisponível, a integração Cast fica desativada sem impedir o restante do app.
