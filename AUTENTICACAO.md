> Cadastro 1.5.0: dados pessoais protegidos em Usuario não substituem nem alteram OAuth. Não existe senha interna. São necessárias chaves AES/HMAC independentes, com configuração persistente e falha segura se ausentes. Consulte ../agendamentos-sa-docs/api/DADOS-PESSOAIS.md.

> Atualização 22/11: perfil atual ADMIN (V6); ADMINISTRADOR abaixo é histórico da V5. Falhas OAuth retornam 302 para FRONTEND_URL?auth_error=login_failed; APIs continuam JSON 401/403. Convite inválido em navegação retorna auth_error=invite_invalid. Guia de execução atual: ../agendamentos-sa-docs/api/INTEGRACAO-OAUTH.md.

# Google SSO — Agenda SA

## Diagnóstico e decisões

Antes desta alteração, `SecurityConfig` desabilitava HTTP Basic e CSRF, operava sem sessão e validava JWT HS256 como Resource Server. `AuthService` comparava hashes BCrypt e emitia tokens com assunto igual ao ID interno. `DatabaseJwtAuthenticationConverter` buscava usuário ativo e perfil no banco. Não existiam filtros JWT próprios, UserDetailsService nem recuperação de senha. O cadastro e a atualização aceitavam senha; `UsuarioPasswordConfig` fornecia BCrypt. A configuração continha `JWT_SECRET` com fallback. Havia somente um teste de contexto.

O projeto já utiliza Flyway (V1–V4), PostgreSQL e Hibernate com `ddl-auto=validate`. V4 introduziu `google_id` único, tornou senha opcional e migrou recepcionistas para ADMIN, mas não implementou login Google. Nenhuma migração histórica foi editada. Existem tabelas de agendas, médicos e consultas; não existem controllers/services desses módulos neste checkout.

A implementação reutiliza a organização por módulos, `ativo`, timestamps e `google_id` (mapeado como `googleSub` em Java). Adota OAuth2 Client e sessões do Spring Security; não emite JWT nem aceita ID token como Bearer da API. O provedor Google é o provedor nativo do Spring e apenas `openid,email,profile` são solicitados. Spring valida assinatura, emissor, público, validade, state e nonce no Authorization Code Flow.

## Sessão, identidade e autorização

- Início: navegação do navegador para `GET /oauth2/authorization/google`.
- Callback: `GET /login/oauth2/code/google`, processado pelo Spring, sem endpoint de troca de código personalizado.
- Identidade: claims do ID token validado. `email_verified` deve ser verdadeiro. Logins posteriores usam `sub`; mudança de e-mail no Google não cria outro cadastro.
- Cadastro não vinculado e sem convite é recusado, mesmo com e-mail igual. Somente o Master pode vincular sua primeira identidade por e-mail verificado previamente configurado.
- Cadastro normal precisa estar ativo e ativado. Não há cadastro público automático.
- O perfil vem sempre do PostgreSQL. Cada requisição de sessão relê o cadastro, recusa bloqueados e atualiza as authorities. Não há atribuição de perfil pelos claims Google.
- Sessão com cookie HttpOnly, Secure por padrão, SameSite=Lax, expiração por inatividade (30 minutos por padrão), rotação do ID no login e encerramento local por POST no logout. Sem autenticação Basic ou Bearer.
- CSRF usa token de sessão; obtenha-o em `/api/v1/auth/csrf` e envie o valor retornado no header indicado para operações de escrita e logout. O valor é mascarado pelo mecanismo padrão do Spring. Obtenha novo token após login/logout.
- CORS permite credenciais somente para as origens explícitas configuradas. Frontend deve usar `credentials: 'include'` (ou `withCredentials: true`). Início do login é uma navegação, não um fetch.
- Sucesso redireciona exclusivamente para `FRONTEND_URL`, definida no servidor. Não se aceita redirect do cliente. Erros OAuth/acesso retornam 401 genérico sem tokens ou detalhes de usuários.
- Use frontend e backend no mesmo site em produção, ou configure SameSite=None + Secure quando cookies entre sites forem necessários. Restrições do navegador a cookies de terceiros continuam aplicáveis. Não confie em headers de proxy enviados pelo público; configure o proxy para removê-los e use callback absoluto HTTPS.
- Não habilite logs de corpo, query string, headers OAuth ou access logs que gravem o caminho completo dos convites. O link é um segredo temporário. `/convite/{token}` responde com no-store e Referrer-Policy=no-referrer.
- As sessões são locais à instância; múltiplas instâncias precisam de afinidade de sessão ou armazenamento compartilhado a ser configurado em etapa posterior.

## Banco e migração V5

A V5 converte ADMIN/RECEPCIONISTA em ADMINISTRADOR e permite exclusivamente ADMINISTRADOR, MEDICO e PACIENTE. Preserva IDs, e-mails, registros, FKs de médicos e agendamentos e vínculos Google existentes. Adiciona `master` e `ativado_em`, marca vínculos Google anteriores como ativados e mantém usuários sem vínculo pendentes. `ativo` representa bloqueio administrativo, independentemente de `statusCadastro` (PENDENTE/ATIVADO).

O identificador externo continua em `google_id`, com a unicidade existente. Há índice parcial de unicidade para um único Master e CHECK que impede seu bloqueio ou rebaixamento. A coluna `senha_hash` é removida após remover os consumidores Java, DTOs, scripts de criação e dados de demonstração. Os hashes antigos deixam de existir intencionalmente; outros dados não são apagados. Faça backup antes do rollout e valide a migração em uma cópia do banco. Não use create/create-drop. Não altere V1–V4 nem execute scripts SQL antigos contra o novo schema. Rollback para o login antigo exigiria backup e reimplantação controlada.

`convite_usuario` contém ID, FKs do usuário e administrador, SHA-256 do token, criação, expiração, utilização e revogação. Um índice parcial permite somente um convite não revogado/não utilizado por usuário. Tokens expirados são revogados ao reemitir. Não há token em texto no banco nem endpoint para recuperá-lo.

Usuários legados sem Google precisam receber convite por um administrador após o primeiro acesso do Master. Usuários já desativados permanecem bloqueados. O script repeatable dev preserva os mesmos dados fictícios e relacionamentos, sem credenciais; os e-mails fictícios não têm acesso Google.

## Provisionamento do Master

Configure `MASTER_EMAIL` com o e-mail da conta Google real, sob controle da administração. O ApplicationRunner transacional adquire advisory lock PostgreSQL, verifica o Master existente e cria um ADMINISTRADOR ativo e pendente caso não exista. Não grava senha nem identidade externa fictícia. O índice parcial impede duplicação entre instâncias.

Reinicializações não sobrescrevem o Master. Se o e-mail mudar, a inicialização falha: mudar o Master exige procedimento administrativo de banco controlado. Um cadastro existente só é aproveitado quando já é ADMINISTRADOR, ativo e sem vínculo Google; situações incompatíveis falham sem promoção silenciosa. O CRUD comum impede exclusão/desativação, troca de e-mail ou rebaixamento do Master. Também impede alterar o próprio perfil e editar e-mail de contas já vinculadas.

No primeiro login, o e-mail verificado vindo do ID token deve coincidir com o cadastro Master. A aplicação bloqueia a linha, associa o sub e registra `ativado_em`. Nos próximos acessos, somente o sub vinculado identifica o Master. Não basta outra conta com o mesmo e-mail após o vínculo.

## Cadastro por convite

1. Administrador autenticado cria usuário por `POST /api/v1/usuarios`, sem senha. Ele nasce PENDENTE e habilitado para receber convite (`ativo=true`).
2. Administrador emite convite por `POST /api/v1/usuarios/{id}/convites`. O servidor gera 32 bytes com SecureRandom, codifica em Base64 URL sem padding e guarda apenas SHA-256. A resposta 201 contém o link; copie e encaminhe por canal externo. Não há envio de e-mail.
3. O convidado abre o link no backend. O servidor valida token e validade, guarda somente seu hash na sessão e redireciona ao Google. O resolver associa esse hash ao state da autorização OAuth; o token não é transmitido ao Google.
4. No callback validado, a transação bloqueia o usuário, relê o convite, verifica validade/revogação/uso, usuário pendente e não bloqueado, e-mail Google verificado igual ao cadastro e sub ainda livre. Vincula sub, registra ativação e consome convite na mesma transação.
5. A sessão recebe apenas o perfil do banco e o navegador segue para o frontend. Uso repetido, disputa concorrente, convite inválido, conta divergente ou identidade já vinculada não concedem acesso.
6. Reemissão revoga os anteriores antes de inserir o novo; revogação e ativação usam o mesmo bloqueio do usuário. Alterar o e-mail pendente revoga seus convites. Nenhum fluxo ativa usuário bloqueado ou altera perfil a partir do Google.

Uma sessão que já iniciou OAuth mantém o contexto somente até concluir ou falhar; o state é de uso único pelo Spring. Uma nova autorização na mesma sessão substitui a autorização OAuth anterior, conforme o comportamento padrão do framework.

## Google Cloud e execução local

1. Crie ou selecione um projeto no Google Cloud Console. Acesse Google Auth Platform / APIs e serviços > Credenciais.
2. Configure a tela de consentimento: nome da aplicação, e-mail de suporte, contato, domínios autorizados. Escolha público Internal apenas para organização Workspace; External para contas fora dela. Em modo de teste, inclua Master e convidados como test users. Publicação/verificação depende das regras do Google para o público escolhido.
3. Crie um OAuth Client ID do tipo Web application. Cadastre o callback exato `http://localhost:8080/login/oauth2/code/google`; em produção, `https://SEU_BACKEND/login/oauth2/code/google`. Sem curingas. O valor deve coincidir com GOOGLE_REDIRECT_URI.
4. Se o Console solicitar origens JavaScript, use as origens exatas do frontend, como `http://localhost:5173` e seu domínio HTTPS. O fluxo é iniciado pelo backend; não coloque client secret no frontend. Configure também domínios da tela de consentimento. Não habilite Calendar ou Gmail.
5. Copie `.env.example` para `.env` e preencha as credenciais, MASTER_EMAIL e DB_PASSWORD. Nunca versione `.env`. São necessários Java 21 e PostgreSQL com permissão para as migrações e extensão btree_gist.
6. Crie o banco vazio uma vez (`CREATE DATABASE agenda_sa;`) ou use uma cópia validada de um banco existente. Execute `./mvnw.cmd spring-boot:run` no Windows ou `./mvnw spring-boot:run` em sistemas compatíveis. Flyway aplica V1–V5 e o runner provisiona o Master.
7. Em HTTP local configure SESSION_COOKIE_SECURE=false. Abra `http://localhost:8080/oauth2/authorization/google` com a conta Master. Não existe mais login por senha, inclusive em dev. O frontend existente precisa adotar os contratos documentados em API-USUARIOS.md.

| Variável | Obrigatoriedade / valor |
| --- | --- |
| GOOGLE_CLIENT_ID / GOOGLE_CLIENT_SECRET | Obrigatórios, OAuth Client Web Google |
| MASTER_EMAIL | Obrigatório, e-mail real e verificado do primeiro administrador |
| DB_PASSWORD | Obrigatório, credencial PostgreSQL |
| DB_HOST / DB_PORT / DB_NAME / DB_USERNAME | localhost / 5432 / agenda_sa / postgres |
| GOOGLE_REDIRECT_URI | Callback absoluto; padrão localhost:8080/login/oauth2/code/google |
| FRONTEND_URL | Destino fixo após login; padrão http://localhost:5173 |
| BACKEND_URL | Base dos links de convite; padrão http://localhost:8080 |
| CORS_ALLOWED_ORIGINS | Origens separadas por vírgula, sem wildcard; padrões localhost:5173 e :4173 |
| SESSION_COOKIE_SECURE | true por padrão; false apenas em HTTP local |
| SESSION_COOKIE_SAME_SITE | lax; none exige HTTPS para frontend em outro site |
| SESSION_TIMEOUT | 30m, expiração por inatividade |
| INVITE_TTL | PT24H, duração ISO-8601 positiva |
| SERVER_PORT | 8080 |
| SPRING_PROFILES_ACTIVE | dev opcional; banco separado DB_NAME_DEMO=agenda_sa_demo |

JWT_SECRET deixa de ter efeito e deve ser removida dos ambientes. Não há senha padrão da aplicação.

## Testes

Execute `./mvnw.cmd test` (ou `./mvnw test`) com JDK 21. Os testes de segurança usam MockMvc e OIDC simulado, sem acesso ao Google. Os testes de banco usam PostgreSQL temporário iniciado por embedded-postgres (dependência somente de teste), sem acessar o DB_NAME configurado. No primeiro uso, Maven baixa também binários PostgreSQL da plataforma. Precisam de permissão para iniciar processos locais. Migrações, preservação de relacionamentos, unicidade, provisionamento e concorrência são verificadas nesse banco.

Os resultados efetivamente obtidos nesta implementação e o inventário de arquivos estão em ENTREGA-SSO.md. O login real precisa ser validado com as credenciais e domínios do ambiente de implantação, que não são fornecidos pelo repositório.