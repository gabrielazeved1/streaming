# ADR-0003: Entrega de vídeo pelo Nginx com `auth_request`

- **Status:** Aceito
- **Data:** 2026-12-30

## Contexto

Um filme gera centenas de arquivos pequenos. Passar esses bytes pela JVM desperdiça threads e memória e não é o que plataformas reais fazem: lá, quem entrega é uma CDN, e a aplicação só decide quem pode assistir. Ao mesmo tempo, o vídeo não pode ficar aberto para quem não está logado.

Uma URL assinada só para o `.m3u8` não basta: o player depois pede dezenas de segmentos, e todos precisam ser liberados.

## Decisão

1. **O vídeo nunca passa pela API nem fica no banco.** O Nginx serve os arquivos direto do volume de mídia.
2. Para cada pedido em `/videos/movies/{id}/...`, o Nginx faz um **`auth_request`** para `/internal/video-access` no backend, repassando o cabeçalho `Authorization` e a URI original. O backend valida o JWT e confere se o filme está `READY`; responde 204 (libera), 401 ou 403/404.
3. O hls.js envia o token em cada pedido pelo `xhrSetup` ([ADR-0004](0004-autenticacao-jwt.md)). Isso funciona porque o navegador alvo usa hls.js, e não HLS nativo ([ADR-0007](0007-navegador-alvo-firefox.md)).
4. `/internal/` é marcado como `internal` no Nginx: não pode ser chamado de fora.
5. **Capas são públicas** em `/covers/`: são pouco sensíveis, e uma `<img>` não envia cabeçalho de autenticação.
6. Cabeçalhos de cache (fase de acabamento): segmentos com cache longo, playlists com cache curto.

## Alternativas consideradas

- **Servir pelo Spring (`ResourceRegion`).** Simples de proteger, mas coloca a JVM no caminho de cada byte. Descartado.
- **`secure_link` do Nginx (URL assinada por diretório).** Tira o backend do caminho de cada segmento, mas exige reescrever as playlists ou embutir o token na URL. Fica documentado como o caminho para produção com CDN (cookies ou tokens assinados por pasta).
- **Cookie HttpOnly.** Necessário só para HLS nativo (Safari), fora do escopo.

## Consequências

- Cada segmento custa uma chamada leve ao backend (JWT + consulta por chave primária). Aceitável localmente; em produção, a CDN com token assinado resolve.
- A regra "quem pode assistir" fica num lugar só, testável no backend.
