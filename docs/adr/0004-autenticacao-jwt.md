# ADR-0004: Autenticação com JWT sem estado

- **Status:** Aceito
- **Data:** 2026-12-30

## Contexto

A API é REST e sem telas no servidor. O mesmo token precisa autenticar as chamadas da API e os pedidos de segmento que o Nginx confere ([ADR-0003](0003-entrega-de-video-pelo-nginx.md)). Um filme pode durar mais que uma sessão curta.

## Decisão

1. **JWT assinado com HS256**, emitido no login, usando o `NimbusJwtEncoder`/`NimbusJwtDecoder` do `spring-boot-starter-security-oauth2-resource-server` (mesma abordagem já usada em outros projetos, sem biblioteca extra).
2. Claims: `sub` (id do usuário), `email`, `role`, `iat`, `exp`. Validade configurável, padrão de **4 horas**, para cobrir uma sessão de filmes sem *refresh token*.
3. Chave só em variável de ambiente (`JWT_SECRET`, mínimo de 32 caracteres). A aplicação não sobe sem ela.
4. Senhas com BCrypt (RN02). Erro de login genérico (RN03).
5. No Angular: token em `localStorage`, interceptor que adiciona o `Authorization`, interceptor que trata 401 (volta ao login) e 403, guards para rotas logadas e de admin.
6. Sem estado no servidor e sem CSRF (não há cookie de sessão).

## Alternativas consideradas

- **Sessão com cookie.** Exigiria CSRF e não se encaixa no `xhrSetup` do hls.js. Descartado.
- **Access token curto + refresh token.** Mais seguro, mas dobra a superfície (rotação, revogação, tabela de tokens). Fica para depois da v1.
- **Biblioteca jjwt.** Funciona, mas é dependência nova para algo que o Spring já oferece.

## Consequências

- Simples de testar e de usar no Nginx.
- Risco aceito: token em `localStorage` fica exposto se houver XSS. Mitigação: Angular escapa o conteúdo por padrão e não usamos `innerHTML`. Sem revogação antes do vencimento.
