#!/usr/bin/env bash
# confere as rotas da borda web contra os contratos de specs/001-fundacao, 002-autenticacao, 003-catalogo e 004-player
# E13, E15 e E18 dependem do admin e dos filmes de exemplo, que só existem com o perfil dev (ativado pelo compose.yaml)
# a entrega de um vídeo convertido de verdade fica no verificar-conversao.sh, que cria o vídeo antes
# E17 para o backend por alguns segundos e o sobe de novo, por isso precisa do docker compose deste repositório
# uso: scripts/verificar-borda.sh   (usa http://localhost:${WEB_PORT:-8080})
set -euo pipefail

base="http://localhost:${WEB_PORT:-8080}"
raiz=$(cd "$(dirname "$0")/.." && pwd)
falhas=0

ok() { printf '  \033[32m✓\033[0m %s\n' "$1"; }
falha() { printf '  \033[31m✗\033[0m %s\n' "$1"; falhas=$((falhas + 1)); }

arquivo_corpo=$(mktemp)
trap 'rm -f "$arquivo_corpo"' EXIT

# faz o pedido e guarda status, content-type e corpo; o corpo vai para um arquivo porque pode vir vazio
pedir() {
    local caminho=$1 meta
    shift
    meta=$(curl -s -o "$arquivo_corpo" -w '%{http_code} %{content_type}' "$@" "$base$caminho") || meta="000 "
    status=${meta%% *}
    tipo=${meta#* }
    corpo=$(<"$arquivo_corpo")
}

esperar_status() {
    local nome=$1 esperado=$2
    if [[ "$status" =~ ^($esperado)$ ]]; then ok "$nome → $status"; else falha "$nome → $status (esperado $esperado)"; fi
}

echo "borda: $base"

pedir /
esperar_status "E1  GET /" 200
[[ "$corpo" == *"<app-root"* ]] && ok "E1  devolve a aplicação" || falha "E1  não devolveu a aplicação"
# a csp bloqueia script inline, então nada na página pode depender de um
[[ "$corpo" != *"<script>"* ]] && ok "E1  sem script inline" || falha "E1  tem script inline, que a CSP bloqueia"
[[ "$corpo" != *'media="print"'* ]] && ok "E1  folha de estilo carregada direto" || falha "E1  folha de estilo presa em media=print"

pedir /qualquer/rota/do/front
esperar_status "E2  GET /qualquer/rota/do/front" 200
[[ "$corpo" == *"<app-root"* ]] && ok "E2  devolve a aplicação" || falha "E2  não devolveu a aplicação"

pedir /actuator/health
esperar_status "E3  GET /actuator/health" 200
[[ "$tipo" == *json* ]] && ok "E3  content-type json" || falha "E3  content-type '$tipo'"
[[ "$corpo" == '{"status":"UP"}' ]] && ok "E3  corpo só com o status" || falha "E3  corpo '$corpo'"

for caminho in /actuator/env /actuator/info /actuator/health/db; do
    pedir "$caminho"
    esperar_status "E4  GET $caminho" 404
done

pedir /internal/video-access
esperar_status "E5  GET /internal/video-access" 404

pedir /api/v1/qualquer
esperar_status "E6  GET /api/v1/qualquer sem token" 401
[[ "$tipo" == application/problem+json* ]] && ok "E6  problem+json" || falha "E6  content-type '$tipo'"
[[ "$corpo" == *'"title":"Não autenticado"'* ]] && ok "E6  título em português" || falha "E6  corpo '$corpo'"

pedir /v3/api-docs
esperar_status "E7  GET /v3/api-docs" 200

pedir /swagger-ui.html
esperar_status "E8  GET /swagger-ui.html" "200|302"

pedir /videos/movies/1/master.m3u8
esperar_status "E9  GET /videos/movies/1/master.m3u8 sem token" 401
pedir /videos/movies/1/master.m3u8 -H 'Authorization: Bearer qualquer'
esperar_status "E9  GET /videos/movies/1/master.m3u8 com token inválido" 401

pedir /videos/
esperar_status "E10 GET /videos/" 404
[[ "$corpo" != *"Index of"* ]] && ok "E10 /videos/ sem listagem" || falha "E10 /videos/ listou a pasta"
pedir /videos/movies/
esperar_status "E10 GET /videos/movies/ sem token" 401
pedir /covers/
esperar_status "E10 GET /covers/" "403|404"
[[ "$corpo" != *"Index of"* ]] && ok "E10 /covers/ sem listagem" || falha "E10 /covers/ listou a pasta"

pedir /covers/inexistente.jpg
esperar_status "E11 GET /covers/inexistente.jpg" 404

pedir /api/v1/auth/login -X POST -H 'Content-Type: application/json' --data '{}'
esperar_status "E12 POST /api/v1/auth/login vazio" 400
[[ "$tipo" == application/problem+json* ]] && ok "E12 problem+json" || falha "E12 content-type '$tipo'"

pedir /api/v1/auth/login -X POST -H 'Content-Type: application/json' \
    --data '{"email":"admin@streaming.local","password":"admin12345"}'
esperar_status "E13 login do admin de exemplo" 200
token=$(sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p' <<<"$corpo")
if [[ -n "$token" ]]; then
    pedir /videos/movies/999999999/master.m3u8 -H "Authorization: Bearer $token"
    esperar_status "E13 GET /videos/movies/{inexistente}/master.m3u8 com token válido" 403
else
    falha "E13 login não devolveu accessToken"
fi

pedir /api/v1/movies
esperar_status "E14 GET /api/v1/movies sem token" 401
[[ "$tipo" == application/problem+json* ]] && ok "E14 problem+json" || falha "E14 content-type '$tipo'"

if [[ -n "$token" ]]; then
    pedir /api/v1/movies -H "Authorization: Bearer $token"
    esperar_status "E15 GET /api/v1/movies com token" 200
    [[ "$corpo" == *'"totalElements":12'* ]] && ok "E15 12 filmes de exemplo disponíveis" || falha "E15 total de filmes diferente de 12"

    pedir /api/v1/genres -H "Authorization: Bearer $token"
    esperar_status "E16 GET /api/v1/genres com token" 200
    [[ "$corpo" == *'Animação'* ]] && ok "E16 lista os gêneros" || falha "E16 resposta sem o gênero Animação"

    # se o backend recebesse o caminho cru, autorizaria o filme disponível e o nginx entregaria o outro
    pedir /api/v1/movies -H "Authorization: Bearer $token"
    disponivel=$(sed -n 's/^{"content":\[{"id":\([0-9]*\).*/\1/p' <<<"$corpo")
    if [[ -n "$disponivel" ]]; then
        pedir "/videos/movies/$disponivel/../999999999/master.m3u8" --path-as-is -H "Authorization: Bearer $token"
        esperar_status "E18 GET /videos/movies/$disponivel/../999999999/master.m3u8 com token válido" 403
        # com o caminho cru o backend recusaria o ".." com 403, e com o normalizado autoriza o próprio filme
        pedir "/videos/movies/$disponivel/../$disponivel/master.m3u8" --path-as-is -H "Authorization: Bearer $token"
        esperar_status "E18 GET /videos/movies/$disponivel/../$disponivel/master.m3u8 chega normalizado" "200|404"

        # a rota de envio passa da borda sem limite, e quem recusa a capa grande demais é a api, em problem+json
        capa_grande=$(mktemp)
        head -c 6291456 /dev/zero >"$capa_grande"
        pedir "/api/v1/admin/movies/$disponivel/cover" -X POST -H "Authorization: Bearer $token" \
            -H 'Content-Type: application/octet-stream' --data-binary "@$capa_grande"
        rm -f "$capa_grande"
        esperar_status "E20 POST /api/v1/admin/movies/$disponivel/cover com 6 MB" 413
        [[ "$tipo" == application/problem+json* ]] && ok "E20 problem+json da api" || falha "E20 content-type '$tipo'"
    else
        falha "E18 não achou um filme disponível"
    fi
else
    falha "E15/E16/E18 sem token para consultar o catálogo"
fi

cabecalhos=$(curl -s -D - -o /dev/null "$base/" || true)
for cabecalho in 'X-Content-Type-Options: nosniff' 'Referrer-Policy: same-origin' 'Content-Security-Policy:'; do
    grep -qi "^$cabecalho" <<<"$cabecalhos" && ok "cabeçalho $cabecalho" || falha "falta o cabeçalho $cabecalho"
done
if grep -qiE '^server: nginx/[0-9]' <<<"$cabecalhos"; then falha "Server revela a versão do nginx"; else ok "Server sem versão"; fi
# o vídeo do hls.js chega ao <video> por um endereço blob:
grep -qi "^Content-Security-Policy:.*media-src 'self' blob:" <<<"$cabecalhos" \
    && ok "E19 CSP com media-src 'self' blob:" || falha "E19 CSP sem media-src 'self' blob:"
# a prévia da capa na área do admin é um endereço blob: criado pela página
grep -qi "^Content-Security-Policy:.*img-src 'self' data: blob:" <<<"$cabecalhos" \
    && ok "E23 CSP com img-src 'self' data: blob:" || falha "E23 CSP sem img-src blob: para a prévia da capa"

# a rota de envio chega ao backend sem o limite da borda, e a resposta de erro é a da api
pedir /api/v1/admin/movies/1/video -X POST -H 'Content-Type: application/octet-stream' --data-binary 'não é vídeo'
esperar_status "E21 POST /api/v1/admin/movies/1/video sem token" 401
[[ "$tipo" == application/problem+json* ]] && ok "E21 problem+json" || falha "E21 content-type '$tipo'"

# o resto da api continua com o limite padrão de 1 MB da borda
corpo_grande=$(mktemp)
head -c 2097152 /dev/zero >"$corpo_grande"
pedir /api/v1/admin/movies -X POST -H 'Content-Type: application/json' --data-binary "@$corpo_grande"
rm -f "$corpo_grande"
esperar_status "E22 POST /api/v1/admin/movies com 2 MB" 413

# com o backend fora, a borda ainda guarda o ip dele por alguns segundos e precisa desistir logo da conexão
docker compose --project-directory "$raiz" stop backend >/dev/null 2>&1
medida=$(curl -s -o /dev/null -w '%{http_code} %{time_total}' --max-time 20 "$base/api/v1/movies") || medida="000 20"
docker compose --project-directory "$raiz" start backend >/dev/null 2>&1
docker compose --project-directory "$raiz" up -d --wait >/dev/null 2>&1
status=${medida%% *}
segundos=${medida#* }
esperar_status "E17 GET /api/v1/movies com o backend parado" "502|504"
if awk -v s="$segundos" 'BEGIN { exit !(s < 10) }'; then ok "E17 respondeu em ${segundos}s"; else falha "E17 demorou ${segundos}s (esperado menos de 10s)"; fi

if ((falhas > 0)); then
    echo "$falhas verificação(ões) falharam"
    exit 1
fi
echo "todas as verificações passaram"
