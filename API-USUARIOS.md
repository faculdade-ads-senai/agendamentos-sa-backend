# API de usuários — v1

Base: `/api/v1/usuarios`. Usa a tabela `usuario`, criada pela migração V1.
A migração V2 ampliou os perfis usando `ADMINISTRADOR`; a V3 converte esse valor
para `ADMIN`. Os perfis atuais são `ADMIN`, `PACIENTE`, `MEDICO` e `RECEPCIONISTA`.
Todas as operações desta API exigem JWT válido de um usuário ativo com perfil `ADMIN`.

| Método | Caminho | Resultado |
| --- | --- | --- |
| POST | `/api/v1/usuarios` | Cria usuário ativo; retorna 201, representação e cabeçalho Location |
| GET | `/api/v1/usuarios?page=0&size=20&sort=id,asc` | Lista paginada, incluindo inativos |
| GET | `/api/v1/usuarios/{id}` | Busca usuário; retorna 200 |
| PUT | `/api/v1/usuarios/{id}` | Atualiza usuário; retorna 200 |
| DELETE | `/api/v1/usuarios/{id}` | Desativa usuário; retorna 204, inclusive quando já inativo |

## Criação

Todos os campos do exemplo são obrigatórios:

```json
{
  "nome": "Ana Silva",
  "email": "ana@example.com",
  "senha": "minhaSenha123",
  "perfil": "PACIENTE"
}
```

## Atualização

`nome`, `email`, `perfil` e `ativo` são obrigatórios. A senha é opcional;
quando omitida ou `null`, a senha atual é preservada. Senha vazia é inválida.
É possível reativar um usuário com `ativo: true`.

```json
{
  "nome": "Ana Silva",
  "email": "ana@example.com",
  "perfil": "MEDICO",
  "ativo": true
}
```

## Respostas e validações

As representações contêm apenas `id`, `nome`, `email`, `perfil`, `ativo`,
`criadoEm` e `atualizadoEm`. Senha e hash nunca fazem parte das respostas.
As datas são geradas pelo banco.

Nome deve ser não vazio e ter até 120 caracteres; email deve ser válido e ter
até 254 caracteres. Espaços nas extremidades são removidos do nome e do email.
O email é salvo em minúsculas e deve ser único, inclusive entre usuários inativos.
Senhas não são aparadas: devem ter de 8 a 72 caracteres, até 72 bytes UTF-8
e são armazenadas com BCrypt.

IDs devem ser positivos. A listagem usa `page=0`, `size=20` e `sort=id,asc`
por padrão; `size` aceita de 1 a 100. A ordenação aceita um campo e direção
`asc` ou `desc`: `id`, `nome`, `email`, `perfil`, `ativo`, `criadoEm` ou `atualizadoEm`.
O corpo paginado usa este formato:

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0
}
```

Erros usam `application/problem+json` (`ProblemDetail`): 400 para dados inválidos,
404 para usuário inexistente e 409 para email duplicado, inclusive em gravações
concorrentes. Erros de validação incluem `erros` com `campo` e `mensagem`, sem
reproduzir os valores enviados.
A exclusão lógica preserva os relacionamentos existentes no banco.

## Autenticação

Autentique em `POST /api/v1/auth/login` e envie `Authorization: Bearer <token>`.
Não é necessário token CSRF. Requisições anônimas recebem 401; usuários sem perfil
`ADMIN` recebem 403. Não existe cadastro público. Veja [AUTENTICACAO.md](AUTENTICACAO.md)
para configuração do JWT, administrador inicial e integração com o frontend.

## Testes

Testes unitários e MVC, sem PostgreSQL:

```shell
mvn "-Dtest=UsuarioServiceTest,UsuarioControllerTest" test
```

O teste existente `ApplicationTests` depende de um PostgreSQL configurado.

Os testes de persistência e de atualização da migração V1 para V2 são opcionais.
Use um banco PostgreSQL exclusivo para testes, com permissão para criar schemas
e instalar a extensão `btree_gist`. Eles criam schemas com nomes aleatórios e
os removem ao terminar:

```shell
mvn "-Dtest=UsuarioPersistenceTest" "-Dusuario.postgres.tests=true" "-Dtest.postgres.url=jdbc:postgresql://localhost:5432/agenda_sa_test" "-Dtest.postgres.username=postgres" "-Dtest.postgres.password=<senha>" test
```
