# API de agendas

Implementação na branch feature/api-agendas. Base: `/api/v1/medicos/{medicoId}`.

| Método | Caminho | Acesso |
|---|---|---|
| GET | /agenda | Autenticado |
| PUT | /agenda | Administrador |
| GET | /bloqueios | Administrador |
| POST | /bloqueios | Administrador |
| DELETE | /bloqueios/{bloqueioId} | Administrador |
| GET | /horarios-disponiveis?data=2026-11-03 | Autenticado |

## Exemplos

PUT agenda substitui todas as janelas ativas; lista vazia desativa a agenda semanal:
```json
{"janelas":[{"diaSemana":2,"horaInicio":"08:00:00","horaFim":"12:00:00","duracaoMinutos":30}]}
```

POST bloqueios:
```json
{"inicio":"2026-11-03T09:00:00-03:00","fim":"2026-11-03T10:00:00-03:00","motivo":"Reunião"}
```

## Regras

- Dia ISO: 1 segunda, 7 domingo. Janelas no mesmo dia não se sobrepõem; janelas adjacentes são aceitas.
- Uma janela precisa comportar ao menos uma consulta completa. Sobras menores que a duração não geram vagas.
- Disponibilidade usa America/Sao_Paulo e considera bloqueios ativos, consultas AGENDADA e instante atual.
- Intervalos são semiabertos: uma consulta pode começar quando outra termina.
- Médico inativo não recebe nova configuração ou bloqueio; disponibilidade fica vazia.
- Bloqueio sobre uma consulta existente retorna 409. Nenhuma consulta é cancelada automaticamente.
- Substituição da agenda mantém consultas existentes; a consulta de disponibilidade ainda as considera.
- DELETE de bloqueio é desativação lógica e é idempotente para um registro existente.
- 400: formato/validação de campos; 404: recurso inexistente; 409: conflito; 422: intervalo/janelas inválidos.
- Respostas de erro usam ProblemDetail, seguindo o CRUD de usuários atual.

## Integração e limites

Medico foi adicionado como entidade e repository de apoio. O CRUD de médicos não está incluído.
A tabela medico precisa ter um registro para testar as rotas. Não foram criados dados no banco.
O módulo consulta reservas via JDBC, sem criar outra entidade Agendamento que conflite com o futuro módulo.
Escritas da agenda adquirem lock no médico. O futuro serviço de agendamento também deve adquirir o mesmo
lock antes de validar/reservar, para serializar reservas com novos bloqueios e alterações de agenda.
A disponibilidade é uma fotografia; a confirmação sempre precisa revalidar dentro da transação.

A autenticação do repositório ainda é a padrão do Spring Security, sem JWT e sem login pela tabela usuario.
As operações de escrita exigem autoridade ADMINISTRADOR/ROLE_ADMINISTRADOR (ou ADMIN legado).
Criar um usuario com perfil administrativo na tabela não o autentica automaticamente.
Não foi removido CSRF nem liberado acesso anônimo para contornar essa dependência.
Para teste local pela configuração padrão, configurar o usuário de desenvolvimento com papel administrativo
via variáveis SPRING_SECURITY_USER_NAME, SPRING_SECURITY_USER_PASSWORD e SPRING_SECURITY_USER_ROLES=ADMINISTRADOR;
operações de escrita precisam do token CSRF. Integrar depois com a autenticação definitiva da equipe.

## Ambiente

Java 21+, PostgreSQL 16+, banco agenda_sa. Defina DB_HOST, DB_PORT, DB_NAME, DB_USERNAME e DB_PASSWORD
no ambiente ou em .env local. As migrações existentes permanecem sem alteração.

## Testes sem banco

`mvn -Dtest=AgendaServiceTest,AgendaValidationTest,AgendaControllerTest test`

O ApplicationTests original depende de PostgreSQL. Os testes do módulo não substituem teste real de
migração, Hibernate validate e integração PostgreSQL. Esses testes reais dependem de conexão configurada.
