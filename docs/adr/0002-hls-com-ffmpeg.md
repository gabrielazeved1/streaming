# ADR-0002: Streaming adaptativo em HLS gerado com FFmpeg

- **Status:** Aceito
- **Data:** 2026-12-30

## Contexto

Entregar um MP4 inteiro obriga quem tem pouca banda a travar ou baixar um arquivo enorme. Plataformas reais dividem o vídeo em segmentos curtos, em várias qualidades, e o player escolhe a qualidade a cada segmento conforme a banda medida.

## Decisão

1. **HLS** (HTTP Live Streaming): uma *master playlist* (`master.m3u8`) aponta uma playlist por qualidade, e cada uma lista segmentos de ~6 s.
2. **FFmpeg** gera tudo num único comando por filme, com *bitrate ladder* fixa:

   | Qualidade | Resolução | Vídeo (H.264) | Áudio (AAC) |
   | --------- | --------- | ------------- | ----------- |
   | 360p      | 640×360   | ~800 kbps     | 96 kbps     |
   | 720p      | 1280×720  | ~2800 kbps    | 128 kbps    |
   | 1080p     | 1920×1080 | ~5000 kbps    | 128 kbps    |

   Só entram as qualidades menores ou iguais à do original (RN10).
3. Parâmetros que importam: `-hls_time 6`, `-hls_playlist_type vod`, quadro-chave a cada 2 s alinhado entre as qualidades (`-g` fixo e `-sc_threshold 0`), para a troca de qualidade não engasgar. `-preset veryfast` para caber num Mac de 8 GB.
4. A duração vem do `ffprobe` (RN08).
5. Layout no disco: `movies/{id}/master.m3u8`, `movies/{id}/{360p|720p|1080p}/index.m3u8` e os segmentos.

## Alternativas consideradas

- **MP4 progressivo com *range requests*.** Simples, mas sem qualidade adaptativa. Descartado.
- **MPEG-DASH.** Equivalente técnico, mas o HLS tem mais material, ferramentas e suporte. Descartado.
- **Segmentos fMP4/CMAF em vez de `.ts`.** Melhores para servir HLS e DASH juntos, sem ganho aqui. Pode ser evolução.

## Consequências

- O player (hls.js) troca de qualidade sozinho; dá para demonstrar limitando a banda no DevTools.
- Converter custa CPU e tempo (minutos por filme), o que exige processamento assíncrono ([ADR-0005](0005-transcodificacao-assincrona.md)).
- Os arquivos gerados são estáticos e cacheáveis: o mesmo layout serviria uma CDN sem mudança.
