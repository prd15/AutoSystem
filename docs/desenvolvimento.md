# Desenvolvimento

Como preparar a máquina, rodar o AutoSystem pelo código-fonte e onde mexer em cada tipo de mudança.
As regras de branch, commit e PR estão em [Contribuição](CONTRIBUTING.md).

## Pré-requisitos

| Ferramenta | Versão | Para quê |
|---|---|---|
| Git | qualquer recente | código |
| JDK | 21 | back-end (`java -version` precisa mostrar 21) |
| Docker com Compose v2 | qualquer recente | PostgreSQL de desenvolvimento e testes de integração |
| Node.js | 24 (`frontend/.node-version`) | só para desenvolver a interface com recarga automática |

A porta `5432` precisa estar livre para o banco de desenvolvimento, e a `8080` para a aplicação.

## Rodar a aplicação

Na raiz do repositório:

```sh
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

No PowerShell:

```powershell
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=dev'
```

O perfil `dev` sobe o PostgreSQL do [`compose.yaml`](../compose.yaml), aplica as migrations, carrega
os dados de exemplo e gera a interface. Abra [localhost:8080](http://localhost:8080). Para outra porta,
acrescente `-Dspring-boot.run.arguments=--server.port=8081`.

### Contas de exemplo

Criadas pelo perfil `dev`, todas com a senha `123456`:

| Perfil | E-mail |
|---|---|
| Administrador | `admin@autosystem.com.br` |
| Gerente | `gerente@autosystem.com.br` |
| Vendedor | `patricia@autosystem.com.br`, `alan@autosystem.com.br`, `beatriz@autosystem.com.br`, `caio@autosystem.com.br` |

### Desenvolver a interface

Para ver as mudanças do front sem reconstruir o JAR, rode a API sem gerar o front e o Vite em outro
terminal:

```sh
./mvnw -Pskip-frontend spring-boot:run -Dspring-boot.run.profiles=dev
```

```sh
cd frontend
npm ci
npm run dev
```

Abra [localhost:5174](http://localhost:5174). O Vite encaminha `/api` para `http://localhost:8080`;
se a API estiver em outra porta, defina `VITE_API_URL`. No PowerShell com scripts bloqueados, use
`npm.cmd`.

### Ferramentas de apoio

- **Swagger UI:** [localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html), depois do
  login. Útil para chamar a API à mão.
- **Saúde:** [localhost:8080/actuator/health](http://localhost:8080/actuator/health).
- **SQL no log:** `SHOW_SQL=true` antes de subir a aplicação.

## Estrutura do repositório

| Caminho | Conteúdo |
|---|---|
| `src/main/java/br/com/autosystem` | Back-end, um pacote por funcionalidade ([Arquitetura](arquitetura.md#back-end)) |
| `src/main/resources/db/migration` | Migrations do Flyway |
| `src/main/resources/db/dev` | Dados de exemplo do perfil `dev` |
| `src/main/resources/application*.yml` | Configuração comum e dos perfis `dev` e `prod` |
| `src/test/java` | Testes do back-end ([Testes](testes.md)) |
| `frontend/` | Interface React ([Front-end](frontend.md)) |
| `docs/` | Esta documentação |
| `compose.yaml` | PostgreSQL de desenvolvimento |
| `Dockerfile`, `compose.prod.yaml`, `Caddyfile`, `.env.example` | Produção ([Operação](operacao.md)) |
| `.github/` | CI e modelo de PR |

## Onde mexer

| Mudança | Arquivos | Também atualize |
|---|---|---|
| Rota nova ou alterada | `Controller`, `Service` e `dto/` do pacote; `frontend/src/api` | [Contrato da API](contrato-de-api.md), matriz em `AcessoPorRotaContratoTest`, `*ContratoTest` do recurso |
| Tabela ou coluna | Migration nova `V<n>__descricao.sql` e a entidade JPA | [Modelo de dados](modelo-de-dados.md) e [Diagramas](diagramas.md) |
| Regra de negócio | `Service` do pacote; validação espelhada no front, se for de formulário | [Regras de negócio](regras-de-negocio.md) |
| Permissão | `SegurancaConfig` ou a checagem no `Service` | Matriz no contrato e `AcessoPorRotaContratoTest` |
| Tela | `frontend/src/features/<modulo>` | [Front-end](frontend.md) |
| Configuração da loja | `configuracao/` e migration | Tabela de `configuracoes` no [Modelo de dados](modelo-de-dados.md#configuracoes) |
| Variável de ambiente | `application-prod.yml` e `.env.example` | [Operação](operacao.md#variáveis-de-ambiente) |
| Decisão de arquitetura | — | ADR novo em [`adr/`](adr/README.md) |

## Banco de desenvolvimento

- O banco do perfil `dev` fica num contêiner que o Spring Boot sobe e para junto com a aplicação.
- Os dados de exemplo entram pelo `afterMigrate.sql`, que roda depois das migrations e só popula o banco vazio.
- Migration nova roda sozinha na próxima subida. Migration já mesclada nunca é editada: o checksum do
  Flyway quebra para todo mundo.
- Para começar do zero, pare a aplicação e remova o contêiner e o volume do `compose.yaml`
  (`docker compose down -v`).

## Problemas comuns

| Sintoma | Causa provável |
|---|---|
| A aplicação não sobe e cita a porta 5432 | Outro PostgreSQL ou o banco de demonstração do JAR está usando a porta |
| Testes de integração falham ao iniciar | Docker desligado |
| `npm` bloqueado no PowerShell | Política de execução de scripts; use `npm.cmd` |
| Avisos `[ERROR] npm warn` no build do Maven | São avisos do npm; falha de verdade termina em `BUILD FAILURE` |
