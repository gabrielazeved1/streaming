# Architecture Decision Records (ADRs)

Registro das decisões técnicas do Streaming. Cada ADR descreve o contexto, a decisão, as alternativas descartadas e as consequências aceitas.

| ADR | Título | Status |
| --- | ------ | ------ |
| [0001](0001-monolito-modular.md) | Monólito modular com Spring Modulith | Aceito |
| [0002](0002-hls-com-ffmpeg.md) | Streaming adaptativo em HLS gerado com FFmpeg | Aceito |
| [0003](0003-entrega-de-video-pelo-nginx.md) | Entrega de vídeo pelo Nginx com `auth_request` | Aceito |
| [0004](0004-autenticacao-jwt.md) | Autenticação com JWT sem estado | Aceito |
| [0005](0005-transcodificacao-assincrona.md) | Transcodificação assíncrona com `@Async` e executor dedicado | Aceito |
| [0006](0006-armazenamento-atras-de-interface.md) | Armazenamento de mídia atrás de uma interface | Aceito |
| [0007](0007-navegador-alvo-firefox.md) | Firefox como navegador alvo | Aceito |
| [0008](0008-execucao-em-conteineres.md) | Execução em três contêineres com um único Nginx na borda | Aceito |

## Como escrever um novo ADR

1. Copie o modelo abaixo para `NNNN-titulo-curto.md`, com o próximo número.
2. Um ADR aceito não é reescrito. Se a decisão mudar, crie um novo e marque o antigo como "Substituído por ADR-NNNN".

```markdown
# ADR-NNNN: Título

- **Status:** Proposto | Aceito | Substituído por ADR-NNNN
- **Data:** AAAA-MM-DD

## Contexto
Qual problema ou força motivou a decisão.

## Decisão
O que foi decidido, de forma direta.

## Alternativas consideradas
Opções avaliadas e por que foram descartadas.

## Consequências
O que fica mais fácil, o que fica mais difícil e quais riscos foram aceitos.
```
