# ADR-0008: Execução em três contêineres com um único Nginx na borda

- **Status:** Aceito
- **Data:** 2026-12-30

## Contexto

O sistema precisa subir com um comando numa máquina limpa (RNF01), servir o Angular, a API e os vídeos pela mesma origem (sem CORS) e caber em 8 GB de RAM.

## Decisão

1. `compose.yaml` na raiz com três serviços:

   | Serviço   | Imagem                                                         | Papel                                       |
   | --------- | -------------------------------------------------------------- | ------------------------------------------- |
   | `db`      | `postgres:17`                                                  | metadados                                   |
   | `backend` | estágio Maven + JDK 21 → estágio JRE 21 + FFmpeg, sem root     | API e conversão                             |
   | `web`     | estágio Node (`ng build`) → estágio Nginx com o `nginx.conf`   | borda: Angular, `/api/`, `/videos/`, `/covers/` |

2. O Dockerfile do frontend gera a imagem de borda: um Nginx só, em vez de um para o Angular e outro na frente.
3. Volumes: `db-data` e `media` (o backend escreve, o `web` lê em modo somente leitura).
4. Porta publicada: `${WEB_PORT:-8080}`. Só o `web` fica exposto; `db` e `backend` só na rede interna.
5. Healthchecks: `pg_isready` no `db` e `/actuator/health` no `backend`; `depends_on` com `service_healthy`.
6. Limites de memória nos contêineres e `-XX:MaxRAMPercentage` na JVM (RNF02).
7. No desenvolvimento, `ng serve` com `proxy.conf.json` encaminha `/api` para a porta 8080, também sem CORS.

## Alternativas consideradas

- **Quatro contêineres (frontend com Nginx próprio + Nginx de borda).** Um Nginx a mais sem ganho. Descartado.
- **Porta 80.** Conflita com outros serviços com frequência; 8080 é configurável.

## Consequências

- Uma URL só (<http://localhost:8080>), sem CORS.
- Mudou o `nginx.conf`? Reconstrói a imagem `web`.
