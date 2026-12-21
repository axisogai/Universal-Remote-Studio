# Arquitetura inicial

## Princípios
1. Descoberta não equivale a identificação.
2. Identificação não equivale a autorização.
3. Compatibilidade só é marcada após validação do protocolo e dos comandos.
4. Nenhum comando destrutivo ou de pareamento será enviado silenciosamente.
5. Sem IR: não implementar emissor IR fictício nem prometer compatibilidade com aparelhos exclusivamente infravermelhos.

## Camadas planejadas
- Discovery: DNS-SD/mDNS, SSDP/UPnP e descoberta Bluetooth com permissões explícitas.
- Fingerprinting: fabricante/modelo com grau de confiança e evidências.
- Capability registry: protocolos, autenticação, comandos e limitações por família de dispositivos.
- Pairing: fluxo de autorização específico do fabricante.
- Command transport: clientes isolados por protocolo.
- UI: lista de dispositivos, assistente de configuração e controles.

## Primeira entrega
A primeira versão implementa a estrutura Android e uma camada inicial de descoberta DNS-SD via Android NsdManager. Ela exibe serviços encontrados como dispositivos ainda não verificados. Não envia comandos a TVs ou sticks nesta etapa.

## Próximas etapas
- Implementar SSDP/UPnP com escopo de rede local e timeout controlado.
- Fazer parsing seguro de descrições UPnP e headers de identificação.
- Criar adaptadores de protocolos confirmados (por exemplo Google Cast, Roku ECP e Android TV Remote quando aplicável).
- Adicionar fluxo de pareamento e consentimento.
- Implementar testes unitários para classificação e deduplicação.
