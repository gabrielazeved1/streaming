# Arquitetura

Visão técnica do Streaming. As decisões, com alternativas e consequências, estão nos [ADRs](adr/README.md).

## Visão geral

```
                 ┌─────────────────────────────────────┐
 Firefox ──────► │ web: Nginx (porta 8080)             │
                 │  /          → Angular (estático)    │
                 │  /api/      → backend               │
                 │  /videos/   → volume media          │──auth_request──┐
                 │  /covers/   → volume media (público)│                │
                 └──────┬──────────────────────────────┘                │
                        │ /api/                                         │
                        ▼                                               ▼
              ┌──────────────────────┐   escreve   ┌───────────────────────────┐
              │ backend: Spring Boot │ ──────────► │ volume media              │
              │  API REST            │             │  originals/ movies/ covers│
              │  conversão (FFmpeg)  │             └───────────────────────────┘
              └──────────┬───────────┘
                         ▼
                  ┌────────────┐
                  │ PostgreSQL │  só metadados e caminhos relativos
                  └────────────┘
```

**Regra principal:** os bytes de vídeo nunca passam pela API nem ficam no banco. O backend só decide quem pode assistir; o Nginx entrega ([ADR-0003](adr/0003-entrega-de-video-pelo-nginx.md)).

## Rotas da borda

O Nginx de borda nasce da imagem do frontend: o mesmo contêiner serve o Angular e faz o proxy ([ADR-0008](adr/0008-execucao-em-conteineres.md)). Só ele publica porta, e só no `127.0.0.1`.

| Caminho | Destino | Acesso |
| ------- | ------- | ------ |
| `/` e rotas do Angular | arquivos estáticos (fallback para `index.html`) | público |
| `/api/`, `/v3/api-docs`, `/swagger-ui` | backend | API exige token, exceto cadastro e login; `/api/v1/admin/**` só para ADMIN; documentação pública |
| `/actuator/health` | backend | público, só `{"status":"UP"}` ou `DOWN` |
| `/actuator/*`, `/internal/*` | — | 404 na borda |
| `/videos/` | volume `media/movies/` | `auth_request` no backend; nega tudo até a fase de player (401 sem token, 403 com token) |
| `/covers/` | volume `media/covers/` | público |

A CSP da borda (`script-src 'self'`) bloqueia script inline. Por isso o build do Angular não embute o CSS crítico: esse recurso carrega a folha de estilo com `media="print"` e depende de um script inline para ativá-la.

## Módulos do backend

Pacote raiz `com.streaming`, verificado pelo Spring Modulith ([ADR-0001](adr/0001-monolito-modular.md)).

| Módulo     | Responsabilidade                                                     |
| ---------- | -------------------------------------------------------------------- |
| `identity` | usuários, cadastro, login, JWT                                       |
| `catalog`  | filmes, gêneros, metadados, capas, status                            |
| `playback` | URL de reprodução, verificação de acesso aos arquivos, progresso     |
| `media`    | upload, transcodificação com FFmpeg, armazenamento                   |
| `shared`   | erros, segurança, configuração                                       |

```
identity ←  playback, media
catalog  ←  playback, media
```

## Fluxos principais

### Autenticação

```
Angular                         backend (identity)                     PostgreSQL
  │ POST /api/v1/auth/login ──────► confere a senha (BCrypt) ─────────► users
  │ ◄── 200 {accessToken, expiresAt, user}
  │     guarda a sessão no localStorage
  │
  │ GET /api/v1/... + Authorization: Bearer <token>
  │                                 o resource server valida a assinatura HS256 e o exp
  │                                 papel vem da claim role (ROLE_ADMIN | ROLE_USER)
```

- **Token** ([ADR-0004](adr/0004-autenticacao-jwt.md)): JWT HS256 de 4 horas, sem refresh token. Claims `sub` (id), `email`, `role`, `iat` e `exp`. A chave vem só de `JWT_SECRET`.
- **Onde mora cada peça**: `identity` emite o token e expõe o `JwtDecoder` como bean; `shared` liga o resource server e as regras de rota usando só tipos do Spring, sem importar `identity`.
- **Regras**: cadastro, login, saúde e documentação são públicos e **ignoram** o cabeçalho `Authorization`, para que um token vencido não impeça o login. `/api/v1/admin/**` exige ADMIN, inclusive nas rotas que ainda não existem. `/internal/**` fica negado até a fase do player.
- **Erros**: 401 e 403 em Problem Details. O login com e-mail inexistente e o com senha errada devolvem o mesmo corpo e custam o mesmo tempo, porque o e-mail inexistente também passa por uma comparação BCrypt.
- **Frontend**: o interceptor manda o token só para `/api/v1`. Com a sessão vencida, ele nem envia o pedido e leva ao login com o aviso de sessão expirada. Num 401 de um pedido que levou token, encerra a sessão; num 403, mostra "acesso negado". Os guards cuidam só da navegação; quem autoriza é o servidor.
- **Usuários de exemplo**: o perfil `dev`, ativado pelo Compose, cria um admin e um usuário comum com as credenciais do README.

### Catálogo

```
Angular                         backend (catalog)                      PostgreSQL
  │ GET /api/v1/movies?search=&genreId=&page=&size=
  │                                 status = READY
  │                                 AND lower(unaccent) LIKE ───────────► movies
  │                                 AND EXISTS (movie_genres) ─────────► movie_genres
  │ ◄── 200 {content, page, size, totalElements, totalPages}
  │ GET /api/v1/movies/{id}   ────► READY e id, senão 404
  │ GET /api/v1/genres        ────► ordem alfabética (collation pt-BR) ─► genres
  │
  │ <img src="/covers/..."> ───────────────────────────────► borda (Nginx) ► volume media/covers/
```

- **Visibilidade** (RN04): o catálogo mostra só filmes `READY`, para qualquer papel, inclusive o admin. Um filme em outro estado devolve o mesmo 404 de um id inexistente, então a resposta não revela o que existe em preparação.
- **Busca**: o termo é aparado, os curingas `%`, `_` e `\` viram texto comum e a comparação passa por `unaccent` e `lower`, para que "camera" encontre "Câmera". O filtro por gênero usa `EXISTS` em vez de `JOIN`: um filme com três gêneros aparece uma vez só e o total da página fica certo.
- **Ordem estável**: do mais novo para o mais antigo por `created_at`, com o `id` desempatando, para que nenhum filme repita ou suma entre páginas. O índice `(status, created_at DESC, id DESC)` cobre essa ordem. Os gêneros usam a collation ICU `pt-BR-x-icu`, porque a libc do PostgreSQL Alpine compara bytes e poria "Ação" depois de "Terror".
- **Paginação**: `page` a partir de 0 e `size` de 1 a 100 (acima disso, vale 100). Parâmetros inválidos dão 400 em Problem Details, com a lista `errors` por campo.
- **Capa**: o banco guarda só `cover_path`. A API monta `coverUrl` com `streaming.media.public-base-url` + `/` + `cover_path`; vazio significa mesma origem, e a borda serve `/covers/` direto do volume ([ADR-0006](adr/0006-armazenamento-atras-de-interface.md)). Sem capa, o Angular mostra um quadro neutro com o título.
- **Frontend**: a busca, o gênero e a página vivem no endereço (`?busca=&genero=&pagina=`), então voltar, recarregar e compartilhar o link mantêm o estado. A busca espera 300 ms sem digitação e substitui a entrada do histórico; o detalhe recebe o endereço do catálogo no estado da navegação para o "Voltar".
- **Filmes de exemplo**: o perfil `dev` cria 13 filmes livres (12 `READY` e um `DRAFT`), sem capa nem duração. O seeder só insere o que falta, pelo título, então reiniciar não duplica nada.

### Assistir a um filme

```
Firefox ──GET /api/v1/movies/42/playback (Bearer)──► backend
        ◄── { hlsUrl: "/videos/movies/42/master.m3u8", positionSeconds: 312 }

hls.js ──GET /videos/movies/42/master.m3u8 (Bearer)──► Nginx
                     Nginx ──auth_request /internal/video-access──► backend
                           ◄── 204 (token válido e filme READY)
        ◄── arquivo servido direto do volume

hls.js escolhe a qualidade e pede os segmentos (~6 s cada), cada um conferido do mesmo jeito
player ──PUT /api/v1/progress/42 a cada ~10 s, ao pausar e ao sair
```

### Upload e conversão

```
admin ──POST /api/v1/admin/movies/42/video──► backend
        grava o original em disco, status = PROCESSING, responde 202
        executor dedicado (1 thread) ──► ffprobe + ffmpeg (360p/720p/1080p)
             sucesso: move para movies/42/, status = READY, grava a duração
             falha:   status = FAILED, grava a mensagem
        ao subir a aplicação: PROCESSING restante vira FAILED
```

## Stack

| Camada    | Tecnologia                                                                 |
| --------- | -------------------------------------------------------------------------- |
| Backend   | Java 21, Spring Boot 4.2, Spring Security (JWT), Spring Data JPA, Spring Modulith, Flyway, springdoc |
| Banco     | PostgreSQL 17                                                              |
| Vídeo     | FFmpeg, HLS                                                                |
| Frontend  | Angular (standalone), Tailwind, hls.js                                     |
| Testes    | JUnit 5, Mockito, AssertJ, Testcontainers, Vitest, Playwright (Firefox)    |
| Infra     | Docker Compose, Nginx, GitHub Actions                                      |
