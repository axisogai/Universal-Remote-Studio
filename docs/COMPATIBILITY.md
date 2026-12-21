# Compatibilidade por protocolo

Este documento diferencia descoberta, identificação e controle real. Nenhum dispositivo é considerado controlável apenas por responder a uma busca de rede.

## Roku — primeira integração de controle planejada
- Descoberta: SSDP com `ST: roku:ecp` (além de `ssdp:all`).
- Identificação: assinatura Roku ECP anuncia o protocolo/família; não determina automaticamente o modelo comercial.
- Transporte documentado: ECP é uma API REST local no dispositivo, normalmente na porta TCP 8060.
- Consultas não destrutivas podem obter informações do dispositivo antes de habilitar comandos.
- Comandos de teclas dependem de "Control by mobile apps" estar habilitado; no Roku OS 14.1+, a configuração é exigida para os comandos ECP de controle remoto indicados pela Roku.
- O app deve mostrar instruções de ativação e pedir autorização explícita antes de enviar comandos. Não habilitar Developer Mode nem contornar autenticação.

Fonte oficial: https://developer.roku.com/dev/docs/external-control-api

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
