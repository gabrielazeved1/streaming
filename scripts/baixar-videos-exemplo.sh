#!/usr/bin/env bash
# baixa para samples/ os 4 curtas da blender do catálogo de exemplo (contrato S1 de specs/004-player)
# o big buck bunny vem do download oficial da blender e os outros de cópias no internet archive, cada uma presa a um md5
# uso: scripts/baixar-videos-exemplo.sh [bbb] [llamigos] [hero] [sprite]    sem argumentos baixa os quatro
set -euo pipefail

raiz=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
destino="$raiz/samples"
parcial="$destino/.parcial"
arquivo_ia="https://archive.org/download"

uso() {
    echo "uso: scripts/baixar-videos-exemplo.sh [bbb] [llamigos] [hero] [sprite]" >&2
    exit 2
}

# nome → url | arquivo dentro do zip, vazio quando vem direto | md5 (vazio quando a fonte não publica) | nome em samples/
filme() {
    case $1 in
        bbb) echo "https://download.blender.org/demo/movies/BBB/bbb_sunflower_1080p_30fps_normal.mp4.zip|bbb_sunflower_1080p_30fps_normal.mp4||bbb_sunflower_1080p_30fps_normal.mp4" ;;
        llamigos) echo "$arquivo_ia/CaminandesLlamigos/Caminandes_%20Llamigos-1080p.mp4||4f2beaf26b945d2a7f35be1278a5d5ec|caminandes-llamigos-1080p.mp4" ;;
        hero) echo "$arquivo_ia/hero_20260106/hero.mp4||2daa37c7940efe3c8e9c276f4ce01bdb|hero.mp4" ;;
        sprite) echo "$arquivo_ia/sprite-fright/Sprite%20Fright%20-%20Open%20Movie%20by%20Blender%20Studio-804p.mp4||7fa0c1f646dabfc339b4c916284278df|sprite-fright-804p.mp4" ;;
        *) return 1 ;;
    esac
}

creditos() {
    case $1 in
        bbb) echo "Big Buck Bunny (2008), Blender Foundation, CC BY 3.0 https://creativecommons.org/licenses/by/3.0/" ;;
        llamigos) echo "Caminandes: Llamigos (2016), Blender Foundation, CC BY 3.0 https://creativecommons.org/licenses/by/3.0/" ;;
        hero) echo "Hero (2018), Blender Studio, CC BY 4.0 https://creativecommons.org/licenses/by/4.0/" ;;
        sprite) echo "Sprite Fright (2021), Blender Studio, CC BY 4.0 https://creativecommons.org/licenses/by/4.0/" ;;
    esac
}

md5_de() {
    if command -v md5sum >/dev/null; then md5sum "$1" | cut -d' ' -f1; else md5 -q "$1"; fi
}

baixar() {
    local nome=$1 url interno md5 local_ baixado extraido
    IFS='|' read -r url interno md5 local_ <<<"$(filme "$nome")"

    if [[ -f "$destino/$local_" ]]; then
        echo "já existe, pulando: $local_"
        return
    fi

    mkdir -p "$parcial"
    baixado="$parcial/$nome.download"
    echo "baixando $nome de $url"
    # -C - retoma um download interrompido a partir do .part
    curl --fail -L -C - --progress-bar -o "$baixado.part" "$url" || { echo "erro: falha ao baixar $url" >&2; return 1; }
    mv "$baixado.part" "$baixado"

    if [[ -n "$interno" ]]; then
        if ! unzip -tq "$baixado" >/dev/null; then
            rm -f "$baixado"
            echo "erro: o zip de $nome veio corrompido e foi apagado; rode de novo" >&2
            return 1
        fi
        extraido="$parcial/$nome"
        rm -rf "$extraido"
        unzip -q -o "$baixado" "$interno" -d "$extraido"
        rm -f "$baixado"
        mv "$extraido/$interno" "$baixado"
        rm -rf "$extraido"
    fi

    # o md5 fixa o arquivo exato: se a cópia mudar, o download falha em vez de trazer outro conteúdo
    if [[ -n "$md5" && "$(md5_de "$baixado")" != "$md5" ]]; then
        rm -f "$baixado"
        echo "erro: md5 de $nome diferente do esperado; o arquivo foi apagado" >&2
        return 1
    fi

    # o arquivo só aparece em samples/ quando está íntegro
    mv "$baixado" "$destino/$local_"
    echo "pronto: samples/$local_"
}

escolhidos=("$@")
((${#escolhidos[@]} > 0)) || escolhidos=(bbb llamigos hero sprite)
for nome in "${escolhidos[@]}"; do
    filme "$nome" >/dev/null || { echo "erro: filme desconhecido '$nome'" >&2; uso; }
done

for programa in curl unzip; do
    command -v "$programa" >/dev/null || { echo "erro: instale o $programa" >&2; exit 1; }
done

for nome in "${escolhidos[@]}"; do
    baixar "$nome"
done

echo "créditos:"
for nome in "${escolhidos[@]}"; do
    echo "  $(creditos "$nome")"
done
