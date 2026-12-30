# ADR-0005: Transcodificação assíncrona com `@Async` e executor dedicado

- **Status:** Aceito
- **Data:** 2026-12-30

## Contexto

Converter um filme leva minutos. A requisição de upload não pode esperar, e a máquina de referência (8 GB de RAM) não aguenta várias conversões ao mesmo tempo.

## Decisão

1. O upload grava o original em disco (em *streaming*, sem carregar na memória), muda o filme para `PROCESSING` e responde **202 Accepted**.
2. A conversão roda num **`ThreadPoolTaskExecutor` dedicado com uma única thread** e fila limitada, via `@Async`. Quando a fila enche, o upload responde 503.
3. O FFmpeg é chamado por `ProcessBuilder`, com saída de erro capturada, tempo limite e argumentos em lista (nunca *shell*). Ao terminar: `READY` com a duração, ou `FAILED` com a mensagem (as últimas linhas do stderr).
4. A saída vai para uma pasta temporária e só é movida para `movies/{id}/` no sucesso, para o Nginx nunca servir uma conversão pela metade.
5. **Recuperação:** ao subir, a aplicação marca como `FAILED` todo filme preso em `PROCESSING` (RN07). O admin reenvia o vídeo.
6. A conversão fica atrás de uma interface (`Transcoder`), e o executor do FFmpeg atrás de outra, para testar a orquestração sem o binário.

## Alternativas consideradas

- **Fila real (RabbitMQ) e worker separado.** É o desenho de produção, mas acrescenta um serviço e um protocolo. Fica como evolução documentada.
- **Tabela de tarefas com *polling*.** Sobrevive a reinícios, mas reinventa uma fila. Descartado para a v1.
- **Spring Batch.** Pesado para uma tarefa por filme.

## Consequências

- Simples e fácil de explicar; o estado do filme é a única fonte de verdade.
- Risco aceito: uma conversão em andamento se perde no reinício; a recuperação a torna visível em vez de silenciosa.
- Teste de integração com o FFmpeg real e um vídeo de 3 s gerado na hora (`-f lavfi testsrc`), sem arquivo de vídeo no repositório.
