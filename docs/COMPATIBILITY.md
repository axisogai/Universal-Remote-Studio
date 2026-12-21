# Compatibilidade por protocolo

Este documento diferencia descoberta, identificação e controle real. Nenhum dispositivo é considerado controlável apenas por responder a uma busca de rede.

## Roku — primeira integração de controle planejada
- Descoberta: SSDP com `ST: roku:ecp` (além de `ssdp:all`).
- Identificação: assinatura Roku ECP anuncia o protocolo/família; não determina automaticamente o modelo comercial.
- Transporte documentado: ECP é uma API REST local no dispositivo, normalmente na porta TCP 8060.
- Primeira consulta implementada: `GET /query/device-info`, somente leitura, após seleção explícita do dispositivo e confirmação em diálogo.
- A consulta aceita apenas IPv4 privado numérico vindo da descoberta SSDP, conecta à porta TCP 8060, usa endpoint fixo, timeouts curtos e limite de 32 KiB; não segue redirecionamentos nem consulta `LOCATION`.
- A resposta XML é analisada com processamento de DTD/documento desativado. A consulta não envia comandos de controle nem credenciais.
- A implementação ainda precisa ser validada em Roku físico; uma falha de consulta não significa necessariamente incompatibilidade, pois o aparelho pode estar isolado, desligado ou não aceitar conexões ECP.
- Comandos de teclas dependem de "Control by mobile apps" estar habilitado; no Roku OS 14.1+, a configuração é exigida para os comandos ECP de controle remoto indicados pela Roku.
- O app deve mostrar instruções de ativação e pedir autorização explícita antes de enviar comandos. Não habilitar Developer Mode nem contornar autenticação.

Fonte oficial: https://developer.roku.com/dev/docs/external-control-api

## Amazon Fire TV / Fire TV Stick
- Descoberta: mDNS consulta o serviço `_amzn-fireTv._tcp.` e SSDP envia M-SEARCH com o alvo DIAL `urn:dial-multiscreen-org:service:dial:1`, além de `ssdp:all`.
- Amazon documenta que Fire TV implementa DIAL por meio do serviço Whisperplay. Uma resposta DIAL genérica, porém, não prova que o equipamento seja Fire TV; a classificação permanece conservadora até haver assinatura Amazon/Whisperplay confiável.
- DIAL permite descobrir e iniciar aplicativos compatíveis na mesma rede. Não é protocolo de streaming de tela e não oferece navegação universal dos menus do Fire TV.
- Controle remoto completo ainda não implementado.
- ADB por rede é uma via de desenvolvimento, não uma API de controle remoto universal. A documentação Amazon exige ativar ADB Debugging no menu Developer Options e aceitar a autorização exibida no Fire TV. O app não ativará essa opção nem tentará parear silenciosamente.
- Uma integração ADB futura, se aprovada, deverá ser opcional, mostrar claramente o requisito de depuração e exigir autorização do usuário no Fire TV antes de qualquer comando.
- A compatibilidade e o modelo comercial ainda precisam ser confirmados em um Fire TV físico.

Fontes oficiais:
- https://developer.amazon.com/docs/fire-tv/dial-integration
- https://developer.amazon.com/docs/fire-tv/connecting-adb-to-device
- https://www.amazon.com/gp/help/customer/display.html?nodeId=G9SP87358XT6KWDM

## Estado por capacidade (implementação atual)
- Roku: consulta de informações somente leitura implementada; comandos de controle ainda não disponíveis.
- Amazon Fire TV: descoberta mDNS e SSDP DIAL adicionada; controle remoto ainda não implementado.
- Google Cast: descoberta implementada; sessão de mídia e controles ainda não implementados.
- Android TV/Google TV: descoberta implementada; pareamento e comandos ainda não implementados.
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
- A integração deve respeitar o pareamento e os mecanismos de autenticação do sistema. Não tentar abrir sessão sem autorização.
- Marca e modelo da TV permanecem desconhecidos até que metadados confiáveis os confirmem.

## Rede local no Android
- Para apps destinados ao Android 17 (API 37) ou superior, o acesso à LAN exige a permissão de execução `ACCESS_LOCAL_NETWORK`, salvo fluxos de seleção de dispositivo mediados pelo sistema que concedam acesso específico.
- O app permanece em target API 36 enquanto a implementação de permissões API 37 não estiver pronta.
- A descoberta mDNS exige lock multicast manual em Android 12 e anteriores e em Android 13 sem T extension 7; versões mais novas gerenciam a recepção em primeiro plano.

Fonte oficial: https://developer.android.com/reference/android/net/nsd/NsdManager
