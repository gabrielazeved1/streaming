# ADR-0006: Armazenamento de mídia atrás de uma interface, com caminhos relativos

- **Status:** Aceito
- **Data:** 2026-12-30

## Contexto

Localmente, os arquivos ficam num volume Docker compartilhado entre o backend (escreve) e o Nginx (lê). Em produção, ficariam num armazenamento de objetos (S3, R2) com uma CDN na frente. O código não deve precisar mudar para isso.

## Decisão

1. Interface `MediaStorage` (no módulo `media`) com operações de gravar, mover, apagar e resolver caminhos. Implementação única na v1: disco local, com raiz em `MEDIA_DIR` (`/data/media`).
2. Layout: `originals/{id}.{ext}`, `movies/{id}/...` (HLS), `covers/{id}.{ext}`, `tmp/`.
3. O banco guarda **só caminhos relativos** (`movies/42/master.m3u8`).
4. As URLs públicas são montadas com uma base configurável (`media.public-base-url`, padrão vazio = mesma origem). Trocar para a URL da CDN é configuração.
5. Caminhos são sempre montados pela aplicação a partir do id, nunca a partir de nome enviado pelo usuário (evita *path traversal*).

## Alternativas consideradas

- **Guardar o vídeo no banco (BLOB).** Inviável para arquivos grandes. Descartado.
- **MinIO local imitando S3.** Mais fiel à produção, mas é um serviço a mais e o Nginx deixaria de servir direto do disco. Pode ser evolução.

## Consequências

- Em entrevista: "em produção, troco a implementação do `MediaStorage` e a URL base".
- O volume `media` é o único estado fora do banco; `docker compose down -v` apaga os dois.
