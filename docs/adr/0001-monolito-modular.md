# ADR-0001: Monólito modular com Spring Modulith

- **Status:** Aceito
- **Data:** 2026-12-30

## Contexto

O sistema tem um banco, uma equipe de uma pessoa e roda numa máquina local. As partes se conversam muito: o upload muda o status do filme, a reprodução depende do filme estar pronto, o progresso depende da duração. Ao mesmo tempo, queremos fronteiras claras, para cada parte poder ser explicada e, um dia, extraída (o worker de vídeo é o candidato óbvio).

Pacotes por domínio, sozinhos, não impedem dependências indevidas.

## Decisão

1. Um único artefato Spring Boot, com pacotes por domínio em `com.streaming`:

   | Módulo     | Responsabilidade                                                         |
   | ---------- | ------------------------------------------------------------------------ |
   | `identity` | usuários, cadastro, login, emissão e validação do JWT                    |
   | `catalog`  | filmes, gêneros, metadados, capas, status e listagens                    |
   | `playback` | URL de reprodução, verificação de acesso aos arquivos, progresso         |
   | `media`    | upload do vídeo, transcodificação com FFmpeg, armazenamento em disco     |
   | `shared`   | erros (ProblemDetail), configuração de segurança e utilidades comuns     |

2. **Spring Modulith** torna as fronteiras verificáveis: `ApplicationModules.of(...).verify()` roda num teste e falha se um módulo acessar tipos internos de outro ou se houver ciclo. O pacote raiz de cada módulo é a sua API pública; o resto fica em `internal/`.

3. Dependências permitidas (sem ciclos):

   ```
   identity ←  playback, media
   catalog  ←  playback, media
   shared   ←  todos
   ```

   `media` muda o status do filme pela API pública de `catalog`. `catalog` não conhece `media`.

## Alternativas consideradas

- **Microserviços (API e worker separados).** Pediriam fila, descoberta de serviços e consistência entre bancos, desproporcional ao problema. Fica como evolução documentada ("depois da v1").
- **Camadas técnicas (`controller/`, `service/`, `repository/`).** Espalham cada domínio pelo projeto e não expressam fronteiras. Descartado.
- **Módulos Maven.** Garantem fronteiras na compilação, mas complicam o build cedo demais. O Modulith dá a garantia por teste.

## Consequências

- Transações locais simples; um deploy; um processo para depurar.
- Uma violação de fronteira quebra o build.
- Extrair `media` para um worker separado já tem a fronteira desenhada: troca-se a chamada direta por uma fila.
- Custo: disciplina para manter a API pública de cada módulo pequena. Dependência nova: `spring-modulith`.
