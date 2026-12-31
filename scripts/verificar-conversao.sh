#!/usr/bin/env bash
# teste de integração da conversão contra o contrato S3 de specs/004-player, com o ffmpeg real e vídeos gerados na hora
# precisa da stack de pé (docker compose up -d --wait) e do admin de exemplo do perfil dev
# cria um filme de teste no banco e o apaga no fim, junto com a pasta de vídeo dele, mesmo quando algo falha
# uso: scripts/verificar-conversao.sh   (usa http://localhost:${WEB_PORT:-8080})
set -euo pipefail

base="http://localhost:${WEB_PORT:-8080}"
raiz=$(cd "$(dirname "$0")/.." && pwd)
conversor="$raiz/scripts/converter-video.sh"
trava=/data/media/tmp/conversao.lock
titulo="Filme de teste da conversão"
falhas=0

ok() { printf '  \033[32m✓\033[0m %s\n' "$1"; }
falha() { printf '  \033[31m✗\033[0m %s\n' "$1"; falhas=$((falhas + 1)); }

compose() { docker compose --project-directory "$raiz" "$@"; }

# roda um programa da imagem do backend com o volume de mídia, sem shell no contêiner
na_imagem() {
    local programa=$1
    shift
    compose run --rm --no-deps -T --entrypoint "$programa" backend "$@"
}

usuario_db=$(compose exec -T db printenv POSTGRES_USER)
sql() { compose exec -T db psql -U "$usuario_db" -d streaming -v ON_ERROR_STOP=1 -qtA "$@"; }

pasta=$(mktemp -d)
# o ffmpeg do contêiner roda como 10001 e precisa gravar os vídeos de teste aqui
chmod 777 "$pasta"
id=""
nome_trava="trava-conversao-$$"

limpar() {
    docker stop "$nome_trava" >/dev/null 2>&1 || true
    if [[ -n "$id" ]]; then
        sql -v id="$id" <<<'delete from movies where id = :id;' >/dev/null || true
        na_imagem rm -rf "/data/media/movies/$id" >/dev/null 2>&1 || true
    fi
    rm -rf "$pasta"
}
trap limpar EXIT

converter() {
    local codigo=0
    "$conversor" "$@" >"$pasta/saida.txt" 2>&1 || codigo=$?
    echo "$codigo"
}

echo "conversão: $base"

gerar() { compose run --rm --no-deps -T -v "$pasta:/trabalho" --entrypoint ffmpeg backend -nostdin -v error "$@"; }
gerar -f lavfi -i testsrc=duration=3:size=1280x720:rate=30 -f lavfi -i sine=duration=3 \
    -c:v libx264 -pix_fmt yuv420p -c:a aac -shortest /trabalho/teste-720p.mp4
gerar -f lavfi -i testsrc=duration=3:size=320x180:rate=30 -c:v libx264 -pix_fmt yuv420p /trabalho/teste-180p.mp4
echo "isto é texto e não vídeo" >"$pasta/nao-e-video.mp4"

id=$(sql -v titulo="$titulo" <<'SQL'
insert into movies (title, synopsis, release_year, age_rating, status)
values (:'titulo', 'Criado e apagado pelo verificar-conversao.sh.', 2026, 'L', 'READY') returning id;
SQL
)
sql -v id="$id" <<<"insert into movie_genres (movie_id, genre_id) select :id, id from genres where name = 'Animação';"

token=$(curl -s -X POST -H 'Content-Type: application/json' \
    --data '{"email":"admin@streaming.local","password":"admin12345"}' "$base/api/v1/auth/login" \
    | sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')
[[ -n "$token" ]] || { falha "login do admin de exemplo"; exit 1; }

status_de() { curl -s -o /dev/null -w '%{http_code}' "$@"; }
mestre="/data/media/movies/$id/master.m3u8"

codigo=$(converter "$pasta/teste-720p.mp4" "$id")
[[ $codigo == 0 ]] && ok "C1  conversão do vídeo 1280×720 termina com 0 (saiu $codigo)" || falha "C1  conversão do vídeo 1280×720 termina com 0 (saiu $codigo)"
lista=$(na_imagem cat "$mestre" 2>/dev/null || true)
[[ $lista == *360p/index.m3u8* && $lista == *720p/index.m3u8* ]] && ok "C1  master.m3u8 com 360p e 720p" || falha "C1  master.m3u8 com 360p e 720p"
[[ $lista != *1080p* ]] && ok "C1  sem 1080p para um original de 720p (RN10)" || falha "C1  sem 1080p para um original de 720p (RN10)"

na_imagem test -f "/data/media/movies/$id/360p/seg_00000.ts" && na_imagem test -f "/data/media/movies/$id/720p/seg_00000.ts" && ok "C2  trechos em 360p e 720p" || falha "C2  trechos em 360p e 720p"
caminho=$(sql -v id="$id" <<<'select hls_path from movies where id = :id;')
[[ $caminho == "movies/$id/master.m3u8" ]] && ok "C2  hls_path = movies/$id/master.m3u8 (veio $caminho)" || falha "C2  hls_path = movies/$id/master.m3u8 (veio $caminho)"

linha=$(sql -v id="$id" <<<"select duration_seconds || ' ' || status from movies where id = :id;")
[[ $linha == "3 READY" ]] && ok "C3  duração de 3 s e status READY inalterado (veio $linha)" || falha "C3  duração de 3 s e status READY inalterado (veio $linha)"

resposta=$(curl -s -H "Authorization: Bearer $token" "$base/api/v1/movies/$id/playback")
[[ $resposta == *"\"hlsUrl\":\"/videos/movies/$id/master.m3u8\""* ]] && ok "C4  /playback devolve o endereço do vídeo" || falha "C4  /playback devolve o endereço do vídeo"

[[ $(status_de -H "Authorization: Bearer $token" "$base/videos/movies/$id/master.m3u8") == 200 ]] && ok "C5  playlist com token → 200" || falha "C5  playlist com token → 200"
[[ $(status_de "$base/videos/movies/$id/master.m3u8") == 401 ]] && ok "C5  playlist sem token → 401" || falha "C5  playlist sem token → 401"
[[ $(status_de -H "Authorization: Bearer $token" "$base/videos/movies/$id/720p/seg_00000.ts") == 200 ]] && ok "C6  trecho com token → 200" || falha "C6  trecho com token → 200"

# o ffmpeg marca cada playlist de qualidade como de trechos independentes
marcadas=0
for q in 360p 720p; do
    na_imagem cat "/data/media/movies/$id/$q/index.m3u8" 2>/dev/null | grep -q '^#EXT-X-INDEPENDENT-SEGMENTS' \
        && marcadas=$((marcadas + 1))
done
[[ $marcadas == 2 ]] && ok "C11 #EXT-X-INDEPENDENT-SEGMENTS em cada qualidade" \
    || falha "C11 #EXT-X-INDEPENDENT-SEGMENTS em $marcadas de 2 qualidades"
duracoes_360=$(na_imagem cat "/data/media/movies/$id/360p/index.m3u8" 2>/dev/null | grep '^#EXTINF' || true)
duracoes_720=$(na_imagem cat "/data/media/movies/$id/720p/index.m3u8" 2>/dev/null | grep '^#EXTINF' || true)
[[ -n $duracoes_360 && $duracoes_360 == "$duracoes_720" ]] && ok "C11 mesmas durações de trecho em 360p e 720p" \
    || falha "C11 durações de trecho diferentes entre 360p e 720p"
# sem quadro-chave forçado a cada 2 s o x264 poria um só nos 3 s, e as qualidades poderiam se desalinhar
quadros_chave() {
    na_imagem ffprobe -v error -select_streams v:0 -skip_frame nokey -show_entries frame=pts_time -of csv=p=0 \
        "/data/media/movies/$id/$1/seg_00000.ts" 2>/dev/null | tr -d ',' || true
}
chaves_360=$(quadros_chave 360p)
chaves_720=$(quadros_chave 720p)
[[ $(grep -c . <<<"$chaves_360") == 2 && $chaves_360 == "$chaves_720" ]] \
    && ok "C11 quadros-chave a cada 2 s, nos mesmos instantes em 360p e 720p" \
    || falha "C11 quadros-chave em 360p ($(tr '\n' ' ' <<<"$chaves_360")) e 720p ($(tr '\n' ' ' <<<"$chaves_720"))"

codigo=$(converter "$pasta/teste-180p.mp4" "$titulo")
[[ $codigo == 0 ]] && ok "C7  conversão do vídeo 320×180 pelo título termina com 0 (saiu $codigo)" || falha "C7  conversão do vídeo 320×180 pelo título termina com 0 (saiu $codigo)"
lista=$(na_imagem cat "$mestre" 2>/dev/null || true)
[[ $(grep -c "^#EXT-X-STREAM-INF" <<<"$lista") == 1 ]] && ok "C7  uma só qualidade" || falha "C7  uma só qualidade"
[[ $lista != *mp4a* ]] && ok "C7  sem faixa de áudio" || falha "C7  sem faixa de áudio"

codigo=$(converter "$pasta/nao-e-video.mp4" "$id")
[[ $codigo == 3 ]] && ok "C8  arquivo de texto termina com 3 (saiu $codigo)" || falha "C8  arquivo de texto termina com 3 (saiu $codigo)"
[[ $(status_de -H "Authorization: Bearer $token" "$base/videos/movies/$id/master.m3u8") == 200 ]] && ok "C8  o vídeo anterior continua tocando" || falha "C8  o vídeo anterior continua tocando"
restos=$(na_imagem ls /data/media/tmp | grep -v '^conversao.lock$' || true)
[[ -z $restos ]] && ok "C8  nada sobra em tmp/" || falha "C8  nada sobra em tmp/"

compose run -d --rm --no-deps --name "$nome_trava" --entrypoint flock backend "$trava" sleep 60 >/dev/null
for _ in 1 2 3 4 5 6 7 8 9 10; do
    na_imagem flock -n "$trava" true 2>/dev/null || break
    sleep 1
done
codigo=$(converter "$pasta/teste-720p.mp4" "$id")
[[ $codigo == 4 ]] && ok "C9  com outra conversão em andamento termina com 4 (saiu $codigo)" || falha "C9  com outra conversão em andamento termina com 4 (saiu $codigo)"
docker stop "$nome_trava" >/dev/null 2>&1 || true

limpar
trap - EXIT
restante=$(sql -v id="$id" <<<'select count(*) from movies where id = :id;')
[[ $restante == 0 ]] && ok "C10 o filme de teste foi apagado" || falha "C10 o filme de teste foi apagado"
! na_imagem test -e "/data/media/movies/$id" && ok "C10 a pasta de vídeo do filme de teste foi apagada" || falha "C10 a pasta de vídeo do filme de teste foi apagada"

if ((falhas > 0)); then
    echo "$falhas verificação(ões) falharam"
    exit 1
fi
echo "todas as verificações passaram"
