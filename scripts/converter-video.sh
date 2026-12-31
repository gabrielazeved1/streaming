#!/usr/bin/env bash
# converte um vídeo para hls (adr-0002) e o liga a um filme do catálogo (contrato S2 de specs/004-player)
# roda o ffprobe e o ffmpeg na imagem do backend, então basta docker e a stack de pé
# cada programa vai como entrypoint do contêiner com lista de argumentos, sem shell lá dentro (constituição, princípio IV)
# uso: scripts/converter-video.sh <arquivo> <id-ou-título>
set -euo pipefail
export LC_ALL=C

raiz=$(cd "$(dirname "$0")/.." && pwd)
midia=/data/media
trava="$midia/tmp/conversao.lock"
tempo_limite=${CONVERSAO_TEMPO_LIMITE:-7200}

uso() {
    echo "uso: scripts/converter-video.sh <arquivo> <id-ou-título>" >&2
    echo "exemplo: scripts/converter-video.sh samples/hero.mp4 \"Hero\"" >&2
    exit 2
}

erro() {
    echo "erro: $2" >&2
    exit "$1"
}

compose() { docker compose --project-directory "$raiz" "$@"; }

# o volume de mídia já vem do serviço; extras de montagem vão antes do programa
na_imagem() {
    local montagem=() programa
    if [[ $1 == --entrada ]]; then
        montagem=(-v "$2:/entrada:ro")
        shift 2
    fi
    programa=$1
    shift
    compose run --rm --no-deps -T ${montagem[@]+"${montagem[@]}"} --entrypoint "$programa" backend "$@"
}

sql() { compose exec -T db psql -U "$usuario_db" -d streaming -v ON_ERROR_STOP=1 -qtA "$@"; }

(($# == 2)) || uso
arquivo=$1
alvo=$2
[[ $tempo_limite =~ ^[0-9]+$ ]] || erro 2 "CONVERSAO_TEMPO_LIMITE precisa ser um número de segundos"

[[ -f $arquivo ]] || erro 3 "arquivo não encontrado: $arquivo"
pasta_entrada=$(cd "$(dirname "$arquivo")" && pwd)
nome_entrada=$(basename "$arquivo")

ativos=$(compose ps --status running --services 2>/dev/null || true)
grep -qx db <<<"$ativos" && grep -qx backend <<<"$ativos" || erro 5 "suba a stack antes (docker compose up -d --wait)"

usuario_db=$(compose exec -T db printenv POSTGRES_USER)

# um título só com algarismos é tratado como id, e um id longo demais não cabe em bigint
if [[ $alvo =~ ^[0-9]{1,18}$ ]]; then
    filmes=$(sql -F $'\t' -v id="$alvo" <<<'select id, title from movies where id = :id;')
elif [[ $alvo =~ ^[0-9]+$ ]]; then
    filmes=""
else
    filmes=$(sql -F $'\t' -v titulo="$alvo" <<<"select id, title from movies where title = :'titulo';")
fi
quantos=$(grep -c . <<<"$filmes" || true)
((quantos > 0)) || erro 3 "filme não encontrado: $alvo"
((quantos == 1)) || erro 3 "há mais de um filme com o título $alvo, use o id"
IFS=$'\t' read -r id titulo <<<"$filmes"

sonda=$(na_imagem --entrada "$pasta_entrada" ffprobe -v error -show_entries stream=codec_type,height \
    -show_entries format=duration -of default=noprint_wrappers=1 "/entrada/$nome_entrada" 2>/dev/null) \
    || erro 3 "$arquivo não tem faixa de vídeo"
altura="" duracao="" tem_audio=0 tipo=""
while IFS='=' read -r chave valor; do
    case $chave in
        codec_type) tipo=$valor; [[ $tipo == audio ]] && tem_audio=1 ;;
        height) [[ $tipo == video && -z $altura && $valor =~ ^[0-9]+$ ]] && altura=$valor ;;
        duration) duracao=$valor ;;
    esac
done <<<"$sonda"
[[ -n $altura ]] || erro 3 "$arquivo não tem faixa de vídeo"

# rn08: a duração vem do próprio arquivo, em segundos inteiros e no mínimo 1 (CHECK > 0 no banco)
segundos=$(printf '%.0f' "${duracao:-0}" 2>/dev/null || echo 0)
((segundos >= 1)) || segundos=1

# escada do adr-0002 só até a altura do original (rn10), ou uma qualidade na altura original abaixo de 360p
alturas=() videos=() audios=()
for degrau in "360 800 96" "720 2800 128" "1080 5000 128"; do
    read -r h v a <<<"$degrau"
    if ((h <= altura)); then
        alturas+=("$h") videos+=("$v") audios+=("$a")
    fi
done
if ((${#alturas[@]} == 0)); then
    alturas=($((altura - altura % 2))) videos=(800) audios=(96)
fi

na_imagem flock -n "$trava" true 2>/dev/null || erro 4 "já há uma conversão em andamento"

sufixo="$id-$(date +%s)-$RANDOM"
temporaria="$midia/tmp/hls-$sufixo"
antiga="$midia/tmp/old-$sufixo"
destino="$midia/movies/$id"
etapa=convertendo

# na falha o filme fica como estava: apaga o temporário e devolve a pasta antiga se ela já saiu do lugar
limpar() {
    local codigo=$?
    ((codigo == 0)) && return
    case $etapa in
        convertendo) na_imagem rm -rf "$temporaria" >/dev/null 2>&1 || true ;;
        trocando)
            na_imagem rm -rf "$temporaria" >/dev/null 2>&1 || true
            if na_imagem test -d "$antiga" 2>/dev/null; then
                na_imagem rm -rf "$destino" >/dev/null 2>&1 || true
                na_imagem mv "$antiga" "$destino" >/dev/null 2>&1 || true
            fi
            ;;
    esac
}
trap limpar EXIT

filtro="[0:v]split=${#alturas[@]}"
for i in "${!alturas[@]}"; do filtro+="[v$i]"; done
mapa=() argumentos=()
for i in "${!alturas[@]}"; do
    filtro+=";[v$i]scale=-2:${alturas[$i]}[s$i]"
    v=${videos[$i]}
    argumentos+=(-map "[s$i]" "-c:v:$i" libx264 "-b:v:$i" "${v}k" "-maxrate:v:$i" "$((v * 107 / 100))k"
        "-bufsize:v:$i" "$((v * 3 / 2))k")
    if ((tem_audio)); then
        argumentos+=(-map 0:a:0 "-c:a:$i" aac "-b:a:$i" "${audios[$i]}k" "-ac:a:$i" 2)
        mapa+=("v:$i,a:$i,name:${alturas[$i]}p")
    else
        mapa+=("v:$i,name:${alturas[$i]}p")
    fi
done
qualidades=$(printf '%sp ' "${alturas[@]}")
qualidades=${qualidades% }

echo "convertendo $titulo (id $id) em ${qualidades// /, }"
log=$(mktemp)
codigo=0
# quadros-chave a cada 2 s alinham os trechos entre as qualidades, e a troca de qualidade não engasga
# o erro do ffmpeg aparece na tela e fica no log para as últimas linhas na falha
{ na_imagem --entrada "$pasta_entrada" flock -n "$trava" timeout "$tempo_limite" ffmpeg -nostdin -hide_banner \
    -loglevel error -stats -i "/entrada/$nome_entrada" -filter_complex "$filtro" "${argumentos[@]}" \
    -preset veryfast -profile:v main -force_key_frames 'expr:gte(t,n_forced*2)' \
    -f hls -hls_time 6 -hls_playlist_type vod -hls_flags independent_segments \
    -hls_segment_filename "$temporaria/%v/seg_%05d.ts" -master_pl_name master.m3u8 \
    -var_stream_map "${mapa[*]}" "$temporaria/%v/index.m3u8" 2>&1 1>&3 | tee "$log" >&2; } 3>&1 || codigo=$?
if ((codigo == 124)); then
    rm -f "$log"
    erro 1 "a conversão passou do tempo limite de $((tempo_limite / 60)) min, o filme continua como estava"
fi
if ((codigo != 0)) || ! na_imagem test -f "$temporaria/master.m3u8"; then
    echo "erro: a conversão falhou, o filme continua como estava" >&2
    tr '\r' '\n' <"$log" | grep -v '^frame=' | tail -n 5 >&2 || true
    rm -f "$log"
    exit 1
fi
rm -f "$log"

etapa=trocando
if na_imagem test -d "$destino"; then
    na_imagem mv "$destino" "$antiga"
fi
na_imagem mv "$temporaria" "$destino"
sql -v id="$id" -v caminho="movies/$id/master.m3u8" -v duracao="$segundos" \
    <<<"update movies set hls_path = :'caminho', duration_seconds = :duracao, updated_at = now() where id = :id;"
etapa=pronto
na_imagem rm -rf "$antiga"

porta=$(compose port web 8080 2>/dev/null | sed 's/.*://' || true)
if ((segundos >= 60)); then tempo="$((segundos / 60)) min $((segundos % 60)) s"; else tempo="$segundos s"; fi
echo "pronto: $titulo tem vídeo em ${qualidades// /, } ($tempo). Abra http://localhost:${porta:-8080}/filmes/$id"
