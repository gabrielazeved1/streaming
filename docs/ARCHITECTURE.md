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
| `/api/`, `/v3/api-docs`, `/swagger-ui` | backend | API exige token; documentação pública |
| `/actuator/health` | backend | público, só `{"status":"UP"}` ou `DOWN` |
| `/actuator/*`, `/internal/*` | — | 404 na borda |
| `/videos/` | volume `media/movies/` | `auth_request` no backend; nega tudo até a fase de player |
| `/covers/` | volume `media/covers/` | público |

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
