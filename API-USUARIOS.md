> Contrato 1.5.0: dados pessoais dos três perfis em Usuario. [Guia completo](../agendamentos-sa-docs/api/DADOS-PESSOAIS.md). Configure as chaves obrigatórias; migrações V1–V7.

# Contratos de autenticação, usuários e convites

A autenticação é exclusivamente Google OIDC com sessão JSESSIONID. Todas as respostas de identidade e token CSRF usam Cache-Control: no-store. Frontends devem enviar cookies com credentials: include e obter GET /api/v1/auth/csrf antes das escritas. Use o headerName e token retornados; após login/logout obtenha outro token. Não envie Authorization Basic/Bearer.

## Autenticação

| Método | URL | Permissão | Resposta |
| --- | --- | --- | --- |
| GET | /oauth2/authorization/google | Público | 302 para Google (openid/email/profile, state/nonce) |
| GET | /login/oauth2/code/google | Callback do framework | Sucesso 302 para FRONTEND_URL; falha 302 para FRONTEND_URL?auth_error=login_failed |
| GET | /api/v1/auth/status | Público | 200: `{"autenticado":false}` ou true |
| GET | /api/v1/auth/csrf | Público | 200: `{"headerName":"X-CSRF-TOKEN","token":"..."}`; cria sessão se necessário |
| GET | /api/v1/auth/me | Sessão de usuário ativo/ativado | 200 UsuarioResponse; sem sessão válida 401 |
| POST | /api/v1/auth/logout | Sessão + CSRF | 204, invalida sessão e cookie; sem CSRF 403 |

POST /api/v1/auth/login e seus contratos de e-mail/senha/accessToken foram removidos. Não existe troca de JWT, autenticação alternativa dev nem endpoint de cadastro público. O logout encerra apenas a sessão Agenda SA, sem desconectar a conta Google do navegador.

## Usuários

Todos os endpoints abaixo exigem ADMIN. Escritas exigem CSRF. Perfis MEDICO/PACIENTE recebem 403. Sem sessão, leituras recebem 401; escritas sem CSRF podem receber 403 antes da autorização. O perfil enviado por um administrador é validado pelo enum e nunca vem do Google.

| Método | URL | Request | Response |
| --- | --- | --- | --- |
| POST | /api/v1/usuarios | CriarUsuarioRequest | 201 UsuarioResponse + Location |
| GET | /api/v1/usuarios | page=0,size=20,sort=id,asc | 200 UsuarioPageResponse |
| GET | /api/v1/usuarios/{id} | Nenhum | 200 UsuarioResponse; 404 inexistente |
| PUT | /api/v1/usuarios/{id} | AtualizarUsuarioRequest | 200 UsuarioResponse |
| DELETE | /api/v1/usuarios/{id} | Nenhum | 204; desativa sem apagar |

CriarUsuarioRequest:

```json
{"nome":"Pessoa","email":"pessoa@example.com","perfil":"PACIENTE","dadosPessoais":{"cpf":"52998224725","dataNascimento":"1990-05-20","telefone":null,"endereco":null}}
```

AtualizarUsuarioRequest:

```json
{"nome":"Pessoa","email":"pessoa@gmail.com","perfil":"PACIENTE","ativo":true}
```

dadosPessoais é obrigatório na criação de ADMIN, MEDICO e PACIENTE; CPF e nascimento são obrigatórios e contatos opcionais. Na atualização, dadosPessoais omitido preserva os valores; enviado substitui o conjunto completo. Nome obrigatório (até 120), e-mail válido obrigatório (até 254), perfil obrigatório: ADMIN, MEDICO ou PACIENTE. Na atualização, ativo também é obrigatório. Nome e e-mail são normalizados conforme os DTOs existentes. Senha foi removida de ambos os contratos. Não envie senha nem googleSub: a vinculação é feita exclusivamente pelo fluxo OIDC. Convite é uma operação separada do cadastro.

UsuarioResponse mantém id, nome, email, perfil, ativo, criadoEm e atualizadoEm e acrescenta statusCadastro (PENDENTE/ATIVADO), master (boolean) e ativadoEm (data ISO-8601 ou null). googleSub não é exposto.

Paginação mantém o formato anterior (content, page, size, totalElements, totalPages etc., conforme UsuarioPageResponse); page >=0, size de 1 a 100. Sort aceita id,nome,email,perfil,ativo,criadoEm,atualizadoEm e direção asc/desc.

Erros: 400 validação/enum/ordenação, 404 usuário inexistente, 409 e-mail duplicado ou alteração protegida. O Master não pode ser desativado nem ter e-mail/perfil alterados pelo CRUD. Um administrador não pode mudar o próprio perfil. E-mail de usuário vinculado é protegido; mudança do e-mail de um pendente revoga convites existentes. Reativar ativo=true não ativa um cadastro pendente nem dispensa convite.

## Convites

| Método | URL | Permissão / Request | Response |
| --- | --- | --- | --- |
| POST | /api/v1/usuarios/{usuarioId}/convites | ADMIN + CSRF, sem body | 201 ConviteResponse com link; revoga anteriores |
| GET | /api/v1/usuarios/{usuarioId}/convites | ADMIN | 200 lista ConviteResponse, link=null |
| DELETE | /api/v1/usuarios/{usuarioId}/convites/{id} | ADMIN + CSRF | 204, revoga; vínculo inválido ou convite consumido 409 |
| GET | /convite/{token} | Público, navegação no browser | 302 para fluxo Google; inválido/expirado/usado/revogado 302 para FRONTEND_URL?auth_error=invite_invalid |

ConviteResponse:

```json
{"id":10,"usuarioId":2,"administradorId":1,"criadoEm":"2026-11-21T12:00:00Z","expiraEm":"2026-11-22T12:00:00Z","status":"PENDENTE","link":"https://backend.example.com/convite/TOKEN"}
```

Status: PENDENTE, EXPIRADO, UTILIZADO ou REVOGADO. Link em texto é retornado somente na emissão; não há recuperação do token. Para outro link, reemita. Não enviar/armazenar links em logs ou analytics. Não existe envio automático por e-mail.

Emissão para usuário bloqueado, Master ou já vinculado/ativado retorna 409 genérico. Consulta de usuário sem convites retorna lista vazia. Callback com conta divergente, identidade já usada, bloqueio, convite expirado/revogado/reutilizado ou disputa perdida redireciona com auth_error=login_failed e invalida a sessão. Nenhum desses casos cria usuário ou eleva privilégio. A tentativa simultânea vencedora consome o convite junto com o vínculo, e as demais falham.

Para frontend separado, o backend deve ser o destino inicial do link de convite e do botão Entrar com Google. Após o callback, o frontend consulta /auth/me com cookie. Consulte AUTENTICACAO.md para Google Cloud, variáveis, segurança e migração dos cadastros legados.
## Dados pessoais e edição própria

GET /api/v1/usuarios/{id}/dados-pessoais é restrito a ADMIN; GET /api/v1/usuarios/me/dados-pessoais consulta somente o proprietário autenticado. Ambos retornam id,nome,email,cpf,dataNascimento,telefone,endereco,cadastroCompleto, com no-store. CPF/nascimento ausentes de legados retornam null.

PATCH /api/v1/usuarios/me continua exigindo nome e agora aceita telefone/endereco: omitidos preservam, null/vazio remove. CPF/nascimento/email/perfil/estado são rejeitados, inclusive para ADMIN nessa operação. ADMIN corrige identidade pelo PUT administrativo. Respostas gerais acrescentam apenas cadastroCompleto. Escritas continuam exigindo CSRF.
