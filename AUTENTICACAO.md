# Autenticação JWT

## Configuração local

Use Java 21, Maven e PostgreSQL. Copie os campos de `.env.example` para o `.env`
existente sem sobrescrever suas configurações de banco. A aplicação lê esse arquivo
a partir do diretório de execução; variáveis de ambiente também são aceitas.

Configure `JWT_SECRET` com um segredo aleatório em Base64, de pelo menos 32 bytes.
Para gerar no PowerShell:

```powershell
[Convert]::ToBase64String([System.Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
```

Mantenha o segredo estável entre reinicializações e igual entre instâncias da API.
A troca do segredo invalida os tokens emitidos anteriormente. Não coloque esse
segredo no frontend, nos logs ou no controle de versão.

Inicie a API no diretório `agenda-sa-backend`:

```shell
mvn spring-boot:run
```

### Migrations

- V1 e V2 permanecem intactas. V3 converte `ADMINISTRADOR` em `ADMIN`, preservando
  os usuários existentes e atualizando a restrição de perfis.
- As migrations não criam usuários. O primeiro administrador é criado manualmente
  pelo SQL abaixo; os demais usuários podem ser criados pela API administrativa.

### Criar o administrador no pgAdmin

Após iniciar o backend e aplicar as migrations até V3, abra o Query Tool no banco
da aplicação. Substitua nome, e-mail e senha e execute:

```sql
CREATE EXTENSION IF NOT EXISTS pgcrypto;

INSERT INTO usuario (nome, email, senha_hash, perfil, ativo)
VALUES (
    'Administrador',
    lower(trim('admin@exemplo.com')),
    crypt('SUBSTITUA_PELA_SUA_SENHA', gen_salt('bf', 10)),
    'ADMIN',
    true
)
RETURNING id, nome, email, perfil, ativo;
```

O comando também está em [scripts/criar-admin.sql](scripts/criar-admin.sql), fora
das migrations: ele não é executado automaticamente. A extensão `pgcrypto` gera
um hash BCrypt compatível com o login; o banco recebe apenas o hash na coluna
`senha_hash`. Use senha de 8 a 72 caracteres e no máximo 72 bytes UTF-8. O SQL
manual não executa as validações Java de senha. E-mail duplicado gera erro sem
modificar a conta existente. Depois, entre no frontend com o e-mail e a senha
escolhidos. Não versione o script com credenciais reais.

## Contratos

`POST /api/v1/auth/login` é público:

```json
{"email":"seu-email@exemplo.com","senha":"sua senha"}
```

Retorna 200 com `{accessToken, tokenType: "Bearer", expiresIn: 3600, usuario}`.
`usuario` contém os mesmos campos de `UsuarioResponse`, sem senha ou hash.
O JWT usa HS256, emissor `agenda-sa`, ID do usuário em `sub` e duração de uma hora.
E-mail inexistente, senha incorreta e conta inativa retornam o mesmo erro 401.
Dados de entrada inválidos retornam 400.

`GET /api/v1/auth/me` exige `Authorization: Bearer <token>` e retorna o usuário
atual. A API verifica assinatura, emissor e expiração e consulta o banco para
validar a existência, o status ativo e o perfil atual do usuário em cada requisição.

Todo o CRUD `/api/v1/usuarios`, incluindo POST, exige `ADMIN`. O contrato de criação
continua `{nome, email, senha, perfil}`. Não existe `/auth/register` nem cadastro
anônimo. Os demais perfis são `PACIENTE`, `MEDICO` e `RECEPCIONISTA`.
`ADMINISTRADOR` deixou de ser aceito no contrato.

Erros usam `application/problem+json`: 401 para sessão inválida, 403 para falta
de permissão, 400 para validação, 404 para usuário não encontrado no CRUD e 409
para e-mail duplicado. A API é stateless, sem formulário de login, sessão HTTP
ou autenticação Basic. Não envie CSRF; a autenticação usa apenas Bearer token.

## Frontend

No diretório `frontend-agendamento`, execute `npm ci` e `npm run dev`.
O proxy `/api` aponta para `http://localhost:8080`; configure `API_PROXY_TARGET`
no ambiente do processo ou no `.env` do frontend para mudar o destino. `VITE_API_BASE_URL` permite apontar
diretamente para outra origem e é incorporada durante o build.

`CORS_ALLOWED_ORIGINS` no backend aceita uma lista separada por vírgulas, com
`http://localhost:5173,http://localhost:4173` por padrão. Em produção, configure
as origens reais e use HTTPS; se a URL base ficar vazia, o servidor web deve
encaminhar `/api` para o backend.

A tela pública contém apenas login. Após entrar, mostra nome, perfil e Sair. Token e
prazo de expiração ficam no `sessionStorage`; os dados do usuário ficam na memória
do React e são recuperados por `/auth/me` ao recarregar. Fechar a aba ou sair remove
a sessão local. Expiração e 401 retornam ao login. Um 403 informa falta de permissão.

Não há refresh token, lista de revogação ou endpoint de logout. Uma cópia do JWT
continua válida até expirar enquanto o usuário estiver ativo.

### Administração de usuários

Após entrar como `ADMIN`, acesse **Usuários** no menu ou **Gerenciar usuários**
na página inicial. A listagem inclui contas ativas e inativas, com 20 registros
por página, ordenados por ID. Use **Criar usuário**, **Editar** ou **Inativar**.

O formulário permite escolher `ADMIN`, `PACIENTE`, `MEDICO` ou `RECEPCIONISTA`.
Na edição, deixe a nova senha vazia para manter a atual. O campo **Usuário ativo**
permite inativar ou reativar uma conta. A inativação na listagem exige confirmação
e preserva o registro no banco. Inativar a própria conta encerra a sessão; mudar
o próprio perfil remove o acesso administrativo se ele deixar de ser `ADMIN`.

As telas usam `#/usuarios`, `#/usuarios/novo` e `#/usuarios/{id}/editar`. Somente
administradores acessam esses formulários, inclusive por URL direta. O backend
continua validando a permissão em todas as operações. Não há busca ou filtros
nem bloqueio adicional para alteração do último administrador.

## Testes

Testes sem banco:

```shell
mvn "-Dtest=UsuarioServiceTest,UsuarioControllerTest,AuthControllerTest" test
```

Testes de migrations e persistência usam schemas temporários, removidos ao final.
Configure um PostgreSQL de teste com permissão para criar schemas e a extensão
`btree_gist` e `pgcrypto`. O teste integrado insere o administrador explicitamente
com o mesmo SQL de hash e valida o login. As credenciais abaixo são lidas do ambiente para não expor a senha
na linha de comando:

```properties
TEST_POSTGRES_URL=jdbc:postgresql://localhost:5432/agenda_sa_test
TEST_POSTGRES_USERNAME=postgres
TEST_POSTGRES_PASSWORD=<senha do banco de teste>
```

```shell
mvn "-Dtest=UsuarioPersistenceTest" "-Dusuario.postgres.tests=true" test
```

O teste legado `ApplicationTests` inicia a aplicação com o banco configurado e,
portanto, também aplica migrations. Prefira os comandos específicos acima para
validar sem alterar seu banco de desenvolvimento. Para validar o frontend:

```shell
npm run build
npm test
```

Testes de navegador usam respostas simuladas da API, sem alterar o banco:

```shell
npx playwright install chromium
npm run test:e2e
```

Para usar o Edge instalado no Windows, em vez de instalar o Chromium:

```powershell
$env:PLAYWRIGHT_CHANNEL = 'msedge'
npm run test:e2e
```

O Playwright inicia e encerra seu próprio Vite na porta 5198. A suíte verifica
CRUD, paginação, permissões, erros, sessão, respostas atrasadas e layout mobile.
