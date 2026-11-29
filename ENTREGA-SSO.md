# Entrega atual — históricos e Google Agenda (28/11/2026)

Contrato vigente: REST 1.6.1, perfis ADMIN/MEDICO/PACIENTE, Google OIDC, sessão HTTP e CSRF. Migrações V1–V12; o PostgreSQL mantém a autorização e a disponibilidade. O registro original da entrega SSO/V5 abaixo é histórico e não substitui os contratos atuais em `agendamentos-sa-docs`.

## Alterações desta entrega

- Consultas e convites expõem histórico administrativo com ação, responsável registrado e data. Listagens, detalhes e alterações preservam as permissões existentes; não foi criado endpoint público de auditoria.
- V12 adiciona autor e instante das novas revogações de convites, incluindo reemissão e troca administrativa de e-mail. Registros antigos permanecem sem autoria fictícia e revogação repetida preserva a autoria original.
- Google Agenda envia início e fim com `DateTimeFormatter.ISO_OFFSET_DATE_TIME`, mantendo segundos explícitos mesmo quando são zero. Testes cobrem criação e reagendamento, além de autoria, propriedade, idempotência e atualização de schema.
- As alterações de desenvolvimento preexistentes foram preservadas: exclusão do cache Maven local no Git e ajuste do banco padrão do perfil dev. Configure `DB_NAME_DEMO` explicitamente para usar um banco de demonstração; produção não deve ativar o perfil dev. Arquivos `.env` e caches não fazem parte dos commits.

## Validação e limites atuais

A execução `mvn package` desta entrega terminou com 161 testes encontrados: 158 aprovados, 3 opcionais ignorados, zero falhas e zero erros. Os relatórios Surefire e logs de execução ficam em `target/`, ignorado pelo Git. Testes de integração usam PostgreSQL temporário, dados fictícios e gateway Google simulado; não comprovam consentimento ou sincronização em conta real.

A migração V12 é aditiva e será aplicada pelo Flyway na próxima inicialização do ambiente que ainda não a possui. O banco existente não foi recriado para esta entrega. O frontend implementa o painel e o PWA do paciente; os arquivos e o roteiro de hospedagem estão preparados na seção abaixo, enquanto publicação HTTPS e aceite com Google/dispositivos reais permanecem pendentes. O fluxo de login, os callbacks e o consentimento separado do Calendar continuam os mesmos.

## Preparação de publicação Render/Neon

Diagnóstico posterior de login: os handlers existentes agora emitem `oidc_login_failed` com etapa, código OAuth permitido/SQLState e presença do contexto de convite. Não registram mensagens de exceção, stack traces, dados pessoais ou parâmetros secretos. Respostas públicas, regras de identidade, sessão e permissões continuam iguais. Foram aprovados 54 testes locais de autenticação/convites, incluindo entrada pelo convite até `/auth/me` com identidade Google simulada para os três perfis. Para obter a causa de uma falha real, é necessário publicar esse commit no Render e consultar a linha sanitizada após uma nova tentativa; o procedimento está no guia OAuth da documentação.

Correção subsequente: a navegação após abrir um convite usa `/oauth2/authorization/google` na origem pública `BACKEND_URL` por URL absoluta. O caminho relativo anterior podia ser convertido para o host Render pelo tratamento de forwarded headers, iniciando a sessão em um domínio e retornando pelo Google em outro. A regressão com forwarded host Render falhou antes da correção e passou depois; 59 testes de autenticação/convites aprovados, preservando localhost:8080 e as regras de ativação. A alteração requer novo deploy do backend e aceite real pelo convite.

Foram adicionados `Dockerfile` multi-stage Java 21, `.dockerignore` restritivo, `docker/start.sh`, `render.yaml` e `deployment.env.example`. A execução usa usuário não privilegiado e a porta do Render (`PORT`), com fallback para `SERVER_PORT`/8080. Nenhum controller, fluxo de login, callback ou permissão foi reescrito. Variáveis de sessão, banco e URLs são configuradas no serviço, e o health check usa `GET /api/v1/auth/status` já existente.

O Blueprint cria somente a API, inicialmente com plano free, deploy automático desativado e Calendar desabilitado; banco Neon e frontend Vercel são configurados separadamente. O plano inicial serve à validação/apresentação; operação contínua requer um plano compatível com a execução permanente dos workers. O endereço público do usuário, inclusive convites e callbacks, será o domínio fixo do frontend, com proxy para a API. O roteiro e as variáveis estão em `agendamentos-sa-docs/banco-de-dados/AMBIENTES.md`, seção Render/Vercel/Neon.

Validação local da preparação: JAR compilado com testes omitidos como no estágio Docker, sintaxe POSIX e precedência de portas verificadas, Blueprint lido por parser YAML e aprovado no schema oficial Render. Docker não está instalado nesta máquina; build/execução da imagem e aceite real em nuvem permanecem pendentes. Templates preenchidos, `.env`, caches e dados locais não entram no contexto de build ou nos commits.

## Histórico — entrega de autenticação Google SSO/V5

As seções abaixo descrevem a entrega original e suas 36 verificações da época. Referências a ADMINISTRADOR/V5 e ausência de integração Calendar são históricas; o estado vigente é o descrito acima.

## Resultado implementado

O login local por e-mail/senha e JWT foi substituído pelo OAuth2 Authorization Code/OIDC nativo do Spring, com sessão local, CSRF, cookies seguros e logout. O banco continua responsável por perfis e autorização. Basic já estava desabilitado e continua indisponível. Não existe login alternativo em dev.

Somente ADMINISTRADOR, MEDICO e PACIENTE são aceitos. Usuários não cadastrados ou bloqueados não recebem acesso. Identidades são vinculadas por sub único, sem cadastro público. O Master é provisionado de forma transacional e idempotente por MASTER_EMAIL, com proteção no CRUD e no banco. Convites têm token aleatório de 256 bits, hash SHA-256, prazo, revogação, reemissão e consumo atômico com a ativação.

## Banco, fluxos, configuração e contratos

- A migração [V5](src/main/resources/db/migration/V5__google_sso_convites.sql) preserva IDs e relacionamentos, migra perfis, reutiliza google_id e remove hashes locais após a retirada dos consumidores. Acrescenta ativação, Master, tabela de convites e restrições de integridade. V1–V4 não foram alteradas.
- [AUTENTICACAO.md](AUTENTICACAO.md) descreve o diagnóstico anterior, decisões da arquitetura, migração de cadastros legados, provisionamento do Master, fluxo completo de convites, configuração do Google Cloud, variáveis, execução local e cuidados de implantação.
- [API-USUARIOS.md](API-USUARIOS.md) documenta métodos, URLs, permissões, requests, responses e erros. O contrato de criação/atualização não contém senha; o perfil ADMIN passa a ADMINISTRADOR. Login por POST /api/v1/auth/login foi removido.
- [.env.example](.env.example) fornece os nomes e exemplos de configuração sem segredos reais. GOOGLE_CLIENT_ID, GOOGLE_CLIENT_SECRET, MASTER_EMAIL e DB_PASSWORD devem ser preenchidos no ambiente.
- Não foram implementadas funcionalidades Google Calendar, Gmail ou novas regras de agendamentos. A alteração do repeatable dev apenas retira credenciais e atualiza o perfil, preservando os dados de demonstração.

## Validação

Foram aprovados **36 testes**, em duas execuções finais por grupo, com zero falhas, zero erros e zero testes ignorados:

| Grupo | Testes | Resultado |
| --- | ---: | --- |
| Identidade Google e ativação | 15 | Aprovados |
| Segurança HTTP / MockMvc | 13 | Aprovados |
| Convites | 2 | Aprovados |
| Proteção do cadastro | 2 | Aprovados |
| PostgreSQL / contexto real | 4 | Aprovados |

As execuções utilizaram JDK 21.0.12.1, Spring Boot 4.1.2 e PostgreSQL temporário 14.15. O teste de banco aplicou V1–V5 em banco vazio e V4–V5 sobre usuários e agendamentos preservados da V3, validou Master idempotente, unicidade do Google sub e uma única ativação vencedora entre duas threads. O timeout padrão de 10 segundos para iniciar PostgreSQL era insuficiente neste Windows; foi ampliado para 3 minutos somente no suporte dos testes. As mensagens SQL de erro provocadas pelos testes de restrição são esperadas e usam dados fictícios.

Comandos finais (via Maven Wrapper, com cache local temporário):

```powershell
./mvnw.cmd -o -B -ntp "-Dmaven.repo.local=.maven-local/repository" "-Dtest=IdentidadeGoogleServiceTest,SecurityTest,ConviteServiceTest,UsuarioServiceTest" test
./mvnw.cmd -o -B -ntp "-Dmaven.repo.local=.maven-local/repository" "-Dtest=ApplicationTests" test
```

Para uso normal, basta `./mvnw.cmd test`, com rede disponível no primeiro download. `git diff --check` não identificou problemas de whitespace. O teste de contexto anterior inicialmente falhou por depender da senha do banco local. Ele foi substituído por testes com PostgreSQL temporário isolado. Testes unitários e MockMvc não fazem chamadas reais ao Google.

A suíte cobre logins por sub, desconhecidos/bloqueados, vínculo Master, convite válido, expirado, revogado, usado, inexistente, conta divergente, identidade vinculada, reemissão, permissões administrativas, CSRF, logout, rejeição Basic/Bearer, provisionamento repetido, migração de relacionamentos e ativação simultânea.

## Limitações e implantação

- Credenciais Google e domínios reais precisam ser configurados pelo responsável pelo ambiente; o login externo real não foi executado com contas de produção.
- O frontend não faz parte deste checkout. Deve adotar navegação para Google, cookie de sessão, credentials: include e CSRF conforme o contrato.
- Sessões ficam na instância. Escala horizontal precisa de afinidade ou armazenamento compartilhado.
- O rollout de V5 deve ter backup e validação em cópia do banco. Usuários antigos sem vínculo Google precisam de convites; não há manutenção da autenticação antiga.
- A inicialização recusa MASTER_EMAIL divergente do Master já provisionado ou cadastro existente incompatível. Mudança de Master precisa de procedimento controlado.

## Inventário de arquivos
### Criados

- [.env.example](.env.example)
- [ENTREGA-SSO.md](ENTREGA-SSO.md)
- [src/main/java/com/agendaSa/auth/config/UsuarioSessionFilter.java](src/main/java/com/agendaSa/auth/config/UsuarioSessionFilter.java)
- [src/main/java/com/agendaSa/auth/service/IdentidadeGoogleService.java](src/main/java/com/agendaSa/auth/service/IdentidadeGoogleService.java)
- [src/main/java/com/agendaSa/auth/service/MasterProvisioner.java](src/main/java/com/agendaSa/auth/service/MasterProvisioner.java)
- [src/main/java/com/agendaSa/convites/controller/ConviteController.java](src/main/java/com/agendaSa/convites/controller/ConviteController.java)
- [src/main/java/com/agendaSa/convites/dto/ConviteResponse.java](src/main/java/com/agendaSa/convites/dto/ConviteResponse.java)
- [src/main/java/com/agendaSa/convites/model/ConviteUsuario.java](src/main/java/com/agendaSa/convites/model/ConviteUsuario.java)
- [src/main/java/com/agendaSa/convites/repository/ConviteRepository.java](src/main/java/com/agendaSa/convites/repository/ConviteRepository.java)
- [src/main/java/com/agendaSa/convites/service/ConviteService.java](src/main/java/com/agendaSa/convites/service/ConviteService.java)
- [src/main/resources/db/migration/V5__google_sso_convites.sql](src/main/resources/db/migration/V5__google_sso_convites.sql)
- [src/test/java/com/agendaSa/auth/IdentidadeGoogleServiceTest.java](src/test/java/com/agendaSa/auth/IdentidadeGoogleServiceTest.java)
- [src/test/java/com/agendaSa/auth/SecurityTest.java](src/test/java/com/agendaSa/auth/SecurityTest.java)
- [src/test/java/com/agendaSa/convites/ConviteServiceTest.java](src/test/java/com/agendaSa/convites/ConviteServiceTest.java)
- [src/test/java/com/agendaSa/usuarios/UsuarioServiceTest.java](src/test/java/com/agendaSa/usuarios/UsuarioServiceTest.java)

### Modificados

- [.gitignore](.gitignore)
- [API-USUARIOS.md](API-USUARIOS.md)
- [AUTENTICACAO.md](AUTENTICACAO.md)
- [pom.xml](pom.xml)
- [scripts/criar-admin.sql](scripts/criar-admin.sql)
- [scripts/demo-local.ps1](scripts/demo-local.ps1)
- [src/main/java/com/agendaSa/auth/config/SecurityConfig.java](src/main/java/com/agendaSa/auth/config/SecurityConfig.java)
- [src/main/java/com/agendaSa/auth/controller/AuthController.java](src/main/java/com/agendaSa/auth/controller/AuthController.java)
- [src/main/java/com/agendaSa/shared/enums/Perfil.java](src/main/java/com/agendaSa/shared/enums/Perfil.java)
- [src/main/java/com/agendaSa/usuarios/dto/AtualizarUsuarioRequest.java](src/main/java/com/agendaSa/usuarios/dto/AtualizarUsuarioRequest.java)
- [src/main/java/com/agendaSa/usuarios/dto/CriarUsuarioRequest.java](src/main/java/com/agendaSa/usuarios/dto/CriarUsuarioRequest.java)
- [src/main/java/com/agendaSa/usuarios/dto/UsuarioResponse.java](src/main/java/com/agendaSa/usuarios/dto/UsuarioResponse.java)
- [src/main/java/com/agendaSa/usuarios/model/Usuario.java](src/main/java/com/agendaSa/usuarios/model/Usuario.java)
- [src/main/java/com/agendaSa/usuarios/repository/UsuarioRepository.java](src/main/java/com/agendaSa/usuarios/repository/UsuarioRepository.java)
- [src/main/java/com/agendaSa/usuarios/service/UsuarioService.java](src/main/java/com/agendaSa/usuarios/service/UsuarioService.java)
- [src/main/resources/application.yaml](src/main/resources/application.yaml)
- [src/main/resources/db/dev/R__dados_demonstracao.sql](src/main/resources/db/dev/R__dados_demonstracao.sql)
- [src/test/java/com/agendaSa/ApplicationTests.java](src/test/java/com/agendaSa/ApplicationTests.java)

### Removidos

- `src/main/java/com/agendaSa/auth/config/DatabaseJwtAuthenticationConverter.java`
- `src/main/java/com/agendaSa/auth/config/JwtConfig.java`
- `src/main/java/com/agendaSa/auth/dto/LoginRequest.java`
- `src/main/java/com/agendaSa/auth/dto/LoginResponse.java`
- `src/main/java/com/agendaSa/auth/service/AuthService.java`
- `src/main/java/com/agendaSa/usuarios/config/UsuarioPasswordConfig.java`
- `src/main/java/com/agendaSa/usuarios/validation/SenhaValida.java`
- `src/main/java/com/agendaSa/usuarios/validation/SenhaValidator.java`
