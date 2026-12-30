#!/usr/bin/env bash
# baixa os curtas livres da blender foundation para samples/ (contrato: specs/001-fundacao/contracts/sample-videos-cli.md)
# uso: scripts/baixar-videos-exemplo.sh [bbb] [sintel] [tos]    sem argumentos baixa os três
set -euo pipefail

raiz=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
destino="$raiz/samples"
parcial="$destino/.parcial"

uso() {
    echo "uso: scripts/baixar-videos-exemplo.sh [bbb] [sintel] [tos]" >&2
    exit 2
}

for programa in curl unzip; do
    command -v "$programa" >/dev/null || { echo "erro: instale o $programa" >&2; exit 1; }
done

# nome → url do zip oficial | arquivo dentro do zip | md5 publicado (vazio quando a blender não publica)
filme() {
    case $1 in
        bbb) echo "https://download.blender.org/demo/movies/BBB/bbb_sunflower_1080p_30fps_normal.mp4.zip|bbb_sunflower_1080p_30fps_normal.mp4|" ;;
        sintel) echo "https://download.blender.org/durian/movies/Sintel.2010.1080p.mkv.zip|Sintel.2010.1080p.mkv|89b52d27a509629dbbdf22bb69a8250f" ;;
        tos) echo "https://download.blender.org/demo/movies/ToS/tears_of_steel_1080p.mov.zip|tears_of_steel_1080p.mov|" ;;
        *) return 1 ;;
    esac
}

md5_de() {
    if command -v md5sum >/dev/null; then md5sum "$1" | cut -d' ' -f1; else md5 -q "$1"; fi
}

baixar() {
    local nome=$1 url arquivo md5 zip extraido
    IFS='|' read -r url arquivo md5 <<<"$(filme "$nome")"

    if [[ -f "$destino/$arquivo" ]]; then
        echo "já existe, pulando: $arquivo"
        return
    fi

    mkdir -p "$parcial"
    zip="$parcial/$nome.zip"
    echo "baixando $nome de $url"
    # -C - retoma um download interrompido a partir do .part
    curl --fail -L -C - --progress-bar -o "$zip.part" "$url" || { echo "erro: falha ao baixar $url" >&2; return 1; }
    mv "$zip.part" "$zip"

    if ! unzip -tq "$zip" >/dev/null; then
        rm -f "$zip"
        echo "erro: o zip de $nome veio corrompido e foi apagado; rode de novo" >&2
        return 1
    fi

    extraido="$parcial/$nome"
    rm -rf "$extraido"
    unzip -q -o "$zip" "$arquivo" -d "$extraido"

    if [[ -n "$md5" && "$(md5_de "$extraido/$arquivo")" != "$md5" ]]; then
        rm -rf "$zip" "$extraido"
        echo "erro: md5 de $arquivo diferente do publicado; arquivos apagados" >&2
        return 1
    fi

    # o arquivo só aparece em samples/ quando está íntegro
    mv "$extraido/$arquivo" "$destino/$arquivo"
    rm -rf "$zip" "$extraido"
    echo "pronto: samples/$arquivo"
}

escolhidos=("$@")
((${#escolhidos[@]} > 0)) || escolhidos=(bbb sintel tos)
for nome in "${escolhidos[@]}"; do
    filme "$nome" >/dev/null || { echo "erro: filme desconhecido '$nome'" >&2; uso; }
done

for nome in "${escolhidos[@]}"; do
    baixar "$nome"
done

echo "Filmes da Blender Foundation, licença CC BY 3.0 (https://creativecommons.org/licenses/by/3.0/)"
