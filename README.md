# Streaming

[![CI](https://github.com/gabrielazeved1/streaming/actions/workflows/ci.yml/badge.svg)](https://github.com/gabrielazeved1/streaming/actions/workflows/ci.yml)

Plataforma de vídeo sob demanda feita para portfólio: catálogo, login, upload com conversão automática para HLS, player adaptativo e "continuar assistindo".

## Progresso

| Fase | Situação |
| ---- | -------- |
| 1. Fundação: stack com um comando, borda Nginx, segurança fechada por padrão, CI | ✅ concluída |
| 2. Autenticação: cadastro, login, papéis e área de admin protegida | ✅ concluída |
| 3. Catálogo: lista com busca e filtro por gênero, detalhes do filme | ✅ concluída |
| 4. Player: vídeo protegido na borda, player adaptativo com hls.js, conversão manual para HLS | ✅ concluída |
| 5. Continuar assistindo: posição salva, retomada no player e faixa na página inicial | ✅ concluída |
| 6. Upload e conversão: área do admin com cadastro, capa, envio do vídeo e conversão automática para HLS | ✅ concluída |
| 7. Acabamento | próxima |

## Como rodar

Pré-requisitos: Git e Docker (com Compose). Não é preciso ter Java, Node ou FFmpeg na máquina.

```bash
git clone https://github.com/gabrielazeved1/streaming.git && cd streaming
cp .env.example .env                 # troque DB_PASSWORD e JWT_SECRET (openssl rand -base64 48)
docker compose up -d --build --wait  # db, backend e web
```

Abra <http://localhost:8080>. Para conferir as rotas da borda: `scripts/verificar-borda.sh`. Para testar a conversão de vídeo de ponta a ponta: `scripts/verificar-conversao.sh`.

Para parar: `docker compose down` (mantém os dados) ou `docker compose down -v` (apaga banco e mídia).

**Navegador alvo:** Firefox. O Chrome deve funcionar, mas não é testado. O Safari não é suportado ([ADR-0007](docs/adr/0007-navegador-alvo-firefox.md)).

## Usuários de exemplo

A stack sobe com duas contas prontas para testar:

| E-mail | Senha | Papel |
| ------ | ----- | ----- |
| `admin@streaming.local` | `admin12345` | administrador |
| `usuario@streaming.local` | `usuario12345` | usuário comum |

Elas só existem no modo de desenvolvimento (perfil `dev`, ativado pelo `compose.yaml` e pelo `spring-boot:test-run`). Quem se cadastra pela tela sempre vira usuário comum.

## Filmes de exemplo

No mesmo perfil `dev`, o catálogo nasce com 13 filmes livres: 12 disponíveis e *A General*, que fica em rascunho para mostrar que só filmes prontos aparecem. Eles nascem sem capa nem vídeo: os 4 curtas da Blender ganham vídeo seguindo [Vídeos de exemplo](#vídeos-de-exemplo), e a capa chega com o envio pelo administrador.

| Título | Ano | Autoria | Licença |
| ------ | --- | ------- | ------- |
| Viagem à Lua | 1902 | Georges Méliès | domínio público |
| O Gabinete do Dr. Caligari | 1920 | Robert Wiene | domínio público |
| Nosferatu | 1922 | F. W. Murnau | domínio público |
| Sherlock Jr. | 1924 | Buster Keaton | domínio público |
| Em Busca do Ouro (versão muda) | 1925 | Charles Chaplin | domínio público |
| O Encouraçado Potemkin | 1925 | Sergei Eisenstein | domínio público |
| A General | 1926 | Buster Keaton e Clyde Bruckman | domínio público |
| Metropolis | 1927 | Fritz Lang | domínio público |
| Um Homem com uma Câmera | 1929 | Dziga Vertov | domínio público |
| Big Buck Bunny | 2008 | Blender Foundation | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) |
| Caminandes: Llamigos | 2016 | Blender Foundation | [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) |
| Hero | 2018 | Blender Studio | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |
| Sprite Fright | 2021 | Blender Studio | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |

Os clássicos foram lançados até 1930 e estão em domínio público no Brasil (obra audiovisual, 70 anos após a publicação) e nos EUA. As sinopses foram escritas para este projeto. A classificação indicativa é ilustrativa, atribuída para a demonstração, e não é a oficial.

## Área do administrador

Entre com `admin@streaming.local` e abra **Área administrativa** na página inicial. Lá dá para:

- ver todos os filmes, em qualquer estado, com filtro por status (rascunho, em conversão, disponível, falhou);
- cadastrar, editar e remover filmes. Remover apaga também o progresso de todos e os arquivos. Um filme em conversão não pode ser removido;
- enviar a capa: JPEG, PNG ou WebP até 5 MB, em qualquer estado;
- enviar o vídeo de um filme em rascunho ou com falha: MP4, MOV, MKV, WebM, AVI ou MPEG-TS, até 2 GB. O envio mostra o progresso, e a conversão para 360p, 720p e 1080p (até a resolução do original) começa em seguida. A tela se atualiza sozinha até o filme ficar disponível ou falhar. Se falhar, a mensagem aparece na página do filme, e dá para enviar de novo.

Uma conversão roda por vez, e até 3 esperam na fila. Com a fila cheia, o envio é recusado, e é só tentar de novo minutos depois. Se a aplicação reiniciar no meio de uma conversão, o filme fica como "Falhou", com a mensagem "conversão interrompida por reinício", e aceita um novo envio.

Os limites podem mudar no `.env`, todos opcionais: `STREAMING_MEDIA_MAX_VIDEO_SIZE` (padrão `2GB`), `STREAMING_MEDIA_TRANSCODE_QUEUE_CAPACITY` (`3`) e `STREAMING_MEDIA_TRANSCODE_TIMEOUT` (`2h`).

## Desenvolvimento

Pré-requisitos: JDK 21, Node 26, FFmpeg no `PATH` (os testes de conversão usam o FFmpeg de verdade, com vídeos gerados na hora) e Docker aberto (os testes usam PostgreSQL real via Testcontainers).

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

Os 4 curtas da Blender do catálogo de exemplo podem ser assistidos de verdade. Com a stack de pé:

```bash
scripts/baixar-videos-exemplo.sh            # os quatro, ~580 MB
scripts/baixar-videos-exemplo.sh hero       # só um: bbb, llamigos, hero ou sprite

scripts/converter-video.sh samples/bbb_sunflower_1080p_30fps_normal.mp4 "Big Buck Bunny"
scripts/converter-video.sh samples/caminandes-llamigos-1080p.mp4 "Caminandes: Llamigos"
scripts/converter-video.sh samples/hero.mp4 "Hero"
scripts/converter-video.sh samples/sprite-fright-804p.mp4 "Sprite Fright"
```

O download vai para `samples/`, que o Git ignora, e confere cada arquivo (integridade do zip ou md5) antes de deixá-lo lá. A conversão roda o FFmpeg dentro da imagem do backend, então não precisa de FFmpeg na máquina. Ela gera as qualidades 360p, 720p e 1080p até a resolução do original, liga o vídeo ao filme pelo título (ou pelo id) e faz aparecer o botão "Assistir". Uma conversão por vez; se falhar, o filme fica como estava.

O script é o caminho para preparar os exemplos sem passar pela tela. Não o rode enquanto houver uma conversão em andamento pela área do admin: os dois não dividem a fila, e duas conversões juntas pesam na máquina.

Num Mac com 8 GB, o Big Buck Bunny (10 min 35 s, 1080p) converte em cerca de 4 min e meio, e os quatro juntos em cerca de 12 min. Um filme longo leva bem mais, por isso a conversão tem um tempo limite de 2 h (`CONVERSAO_TEMPO_LIMITE`, em segundos).

| Filme | Arquivo baixado | Fonte | Qualidades |
| ----- | --------------- | ----- | ---------- |
| Big Buck Bunny | `bbb_sunflower_1080p_30fps_normal.mp4` | [download oficial da Blender](https://download.blender.org/demo/movies/BBB/) | 360p, 720p, 1080p |
| Caminandes: Llamigos | `caminandes-llamigos-1080p.mp4` | [Internet Archive](https://archive.org/details/CaminandesLlamigos) | 360p, 720p, 1080p |
| Hero | `hero.mp4` | [Internet Archive](https://archive.org/details/hero_20260106) | 360p, 720p |
| Sprite Fright | `sprite-fright-804p.mp4` | [Internet Archive](https://archive.org/details/sprite-fright) | 360p, 720p |

O player é testado só no Firefox; o Safari não é suportado ([ADR-0007](docs/adr/0007-navegador-alvo-firefox.md)).

## Stack

Java 21 · Spring Boot 4.2 · Spring Modulith · PostgreSQL 17 · FFmpeg/HLS · Angular 22 · Tailwind · hls.js · Docker Compose · Nginx · GitHub Actions

## Documentação

- [Arquitetura](docs/ARCHITECTURE.md)
- [Decisões técnicas (ADRs)](docs/adr/README.md)

## Créditos

Os vídeos de exemplo são curtas livres da Blender: *Big Buck Bunny* (2008) e *Caminandes: Llamigos* (2016), © Blender Foundation, sob [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/); *Hero* (2018) e *Sprite Fright* (2021), © Blender Studio, sob [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Mais em [blender.org](https://www.blender.org). Os vídeos não ficam no repositório.
