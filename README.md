# Streaming

[![CI](https://github.com/gabrielazeved1/streaming/actions/workflows/ci.yml/badge.svg)](https://github.com/gabrielazeved1/streaming/actions/workflows/ci.yml)

Plataforma de vídeo sob demanda feita para portfólio: catálogo, login, upload com conversão automática para HLS, player adaptativo e "continuar assistindo".

## Progresso

| Fase | Situação |
| ---- | -------- |
| 1. Fundação: stack com um comando, borda Nginx, segurança fechada por padrão, CI | ✅ concluída |
| 2. Autenticação: cadastro, login, papéis e área de admin protegida | ✅ concluída |
| 3. Catálogo | próxima |
| 4. Player · 5. Continuar assistindo · 6. Upload e conversão · 7. Acabamento | planejadas |

## Como rodar

Pré-requisitos: Git e Docker (com Compose). Não é preciso ter Java, Node ou FFmpeg na máquina.

```bash
git clone https://github.com/gabrielazeved1/streaming.git && cd streaming
cp .env.example .env                 # troque DB_PASSWORD e JWT_SECRET (openssl rand -base64 48)
docker compose up -d --build --wait  # db, backend e web
```

Abra <http://localhost:8080>. Para conferir as rotas da borda: `scripts/verificar-borda.sh`.

Para parar: `docker compose down` (mantém os dados) ou `docker compose down -v` (apaga banco e mídia).

**Navegador alvo:** Firefox. O Chrome deve funcionar, mas não é testado. O Safari não é suportado ([ADR-0007](docs/adr/0007-navegador-alvo-firefox.md)).

## Usuários de exemplo

A stack sobe com duas contas prontas para testar:

| E-mail | Senha | Papel |
| ------ | ----- | ----- |
| `admin@streaming.local` | `admin12345` | administrador |
| `usuario@streaming.local` | `usuario12345` | usuário comum |

Elas só existem no modo de desenvolvimento (perfil `dev`, ativado pelo `compose.yaml` e pelo `spring-boot:test-run`). Quem se cadastra pela tela sempre vira usuário comum.

## Desenvolvimento

Pré-requisitos: JDK 21, Node 26 e Docker aberto (os testes usam PostgreSQL real via Testcontainers).

```bash
cd backend
./mvnw verify                 # testes, incluindo a verificação de fronteiras entre módulos
./mvnw spring-boot:test-run   # api em :8080 com um PostgreSQL descartável

cd frontend
npm ci
npx ng test --watch=false
npx ng serve                  # http://localhost:4200, encaminha /api para a 8080
```

## Vídeos de exemplo

```bash
scripts/baixar-videos-exemplo.sh            # os três filmes, ~2 GB
scripts/baixar-videos-exemplo.sh bbb        # só o Big Buck Bunny, ~275 MB
```

Os arquivos vão para `samples/`, que o Git ignora.

## Stack

Java 21 · Spring Boot 4.2 · Spring Modulith · PostgreSQL 17 · FFmpeg/HLS · Angular 22 · Tailwind · hls.js · Docker Compose · Nginx · GitHub Actions

## Documentação

- [Arquitetura](docs/ARCHITECTURE.md)
- [Decisões técnicas (ADRs)](docs/adr/README.md)

## Créditos

Só vídeos livres da Blender Foundation: *Big Buck Bunny*, *Sintel* e *Tears of Steel*, sob licença [Creative Commons Attribution 3.0](https://creativecommons.org/licenses/by/3.0/). © Blender Foundation, [blender.org](https://www.blender.org). Os vídeos não ficam no repositório.
