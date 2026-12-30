# syntax=docker/dockerfile:1

# construção: node fica só neste estágio, a imagem final leva só o nginx e os arquivos estáticos
FROM node:26.15.1-alpine3.24 AS build
WORKDIR /app
ENV NG_CLI_ANALYTICS=false

# lockfile antes do código: as dependências ficam numa camada que só muda quando o lockfile muda
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund

COPY angular.json tsconfig.json tsconfig.app.json .postcssrc.json ./
COPY public/ public/
COPY src/ src/
RUN npx ng build

# execução: a variante unprivileged roda como o usuário nginx e escuta na 8080; é a borda de toda a stack (adr-0008)
FROM nginxinc/nginx-unprivileged:1.30.6-alpine3.24
COPY nginx/default.conf /etc/nginx/conf.d/default.conf
COPY nginx/security-headers.conf /etc/nginx/security-headers.conf
COPY --from=build /app/dist/frontend/browser/ /usr/share/nginx/html/

EXPOSE 8080
# 127.0.0.1 e não localhost, que no alpine resolve primeiro para ::1, onde o nginx não escuta
HEALTHCHECK --interval=10s --timeout=3s --start-period=10s --retries=3 \
    CMD wget -q -O /dev/null http://127.0.0.1:8080/ || exit 1
