# ADR-0007: Firefox como navegador alvo

- **Status:** Aceito
- **Data:** 2026-12-30

## Contexto

Cada navegador toca HLS de um jeito. O Safari tem HLS nativo, que não deixa a página adicionar cabeçalhos aos pedidos de segmento. Firefox e Chrome não têm HLS nativo e usam Media Source Extensions (MSE) por meio de uma biblioteca como o hls.js. Testar e gravar a demonstração em vários navegadores multiplica o trabalho.

## Decisão

1. **Firefox (estável atual) é o navegador alvo**: desenvolvimento, testes manuais, Playwright e a gravação da demonstração.
2. O player usa **só o hls.js**, sem caminho alternativo para HLS nativo.
3. O token vai no cabeçalho `Authorization` pelo `xhrSetup` ([ADR-0003](0003-entrega-de-video-pelo-nginx.md)).
4. O projeto `firefox` do Playwright é o único no CI.

## Alternativas consideradas

- **Suportar Safari.** Exigiria autenticar os arquivos por cookie ou URL assinada. Fora do escopo da v1.
- **Chrome como alvo.** Funcionaria igual (também usa hls.js), mas o usuário escolheu o Firefox.

## Consequências

- Uma única forma de autenticar os segmentos.
- Chrome provavelmente funciona, sem garantia. Safari não é suportado, o que fica escrito no README.
