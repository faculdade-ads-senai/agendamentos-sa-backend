# Agenda SA — backend REST

Java 21, Maven, Spring Boot, PostgreSQL e Flyway. Frontend e aplicativo mobile não são alterados por este módulo.

## Execução local

1. Criar um PostgreSQL dedicado à aplicação (16+ recomendado) e preencher DB_HOST, DB_PORT, DB_NAME, DB_USERNAME e DB_PASSWORD no `.env` local, a partir de `.env.example`. Não apontar testes para esse banco.
2. Configurar o cliente Google de login, MASTER_EMAIL, FRONTEND_URL/BACKEND_URL e CORS_ALLOWED_ORIGINS. Gerar e conservar as chaves cadastrais AES/HMAC independentes. O administrador inicial é provisionado sem dados pessoais fictícios.
3. Executar, no diretório deste backend:

```powershell
.\mvnw.cmd spring-boot:run
```

Se o wrapper não estiver disponível, usar `mvn spring-boot:run`. No IntelliJ, executar a configuração Maven existente com working directory deste backend para que a importação opcional de `.env` seja resolvida. Nunca versionar o `.env` ou colocar credenciais na configuração compartilhada da IDE.

O backend usa `ddl-auto=validate`; Flyway aplica V1–V11. Não editar migrações históricas. V8–V11 são aditivas e preservam IDs e registros. Antes de publicar, realizar backup e validar a atualização numa cópia isolada, com as mesmas extensões/permissões do PostgreSQL de destino. `SESSION_COOKIE_SECURE=false` somente em HTTP local; produção requer HTTPS e cookie Secure. Configure SameSite/origens conforme a topologia real, sem wildcard com credenciais.

## Testes e build

```powershell
.\mvnw.cmd test
.\mvnw.cmd package
```

Os testes de aplicação/negócio iniciam PostgreSQL temporário próprio via embedded-postgres. Não usam o banco de desenvolvimento. É necessário permitir processos locais PostgreSQL; restrições de sandbox no Windows podem impedir inicialização. Não contornar isso usando o banco real. Alguns testes antigos de persistência são opt-in com `usuario.postgres.tests=true` e `test.postgres.url/username/password`; apontar somente para instância descartável.

As credenciais Google são simuladas nos testes. O teste OpenAPI lê o repositório irmão `../agendamentos-sa-docs`; manter ambos lado a lado. Não há dependência de uma conta Google real para testes automatizados. A validação ponta a ponta requer configuração do Google Cloud e consentimento manual.

## Contratos e operação

- [OpenAPI](../agendamentos-sa-docs/api/openapi.yaml), versão 1.6.1.
- [Guia de consumo frontend/mobile](../agendamentos-sa-docs/api/GUIA-CONSUMO-1.6.md).
- [Configuração Google Agenda](../agendamentos-sa-docs/api/GOOGLE-AGENDA.md).
- [Transactional Outbox, retentativas e reprocessamento](../agendamentos-sa-docs/arquitetura/OUTBOX.md).
- [Dados pessoais e rotação cadastral](../agendamentos-sa-docs/api/DADOS-PESSOAIS.md).

O calendário é opcional e desabilitado por padrão. Reutiliza GOOGLE_CLIENT_ID e GOOGLE_CLIENT_SECRET do SSO, com consentimento e callback separados. As demais configurações GOOGLE_AGENDA_* continuam específicas da integração, incluindo a chave criptográfica independente. Um paciente utiliza todas as operações de negócio sem conectar o calendário. Falhas externas não desfazem consultas confirmadas.
