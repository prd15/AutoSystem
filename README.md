# AutoSystem

O AutoSystem é um sistema web para concessionárias. A equipe pode cadastrar veículos e clientes, reservar veículos, registrar vendas e acompanhar financiamentos, consórcios, caixa e comissões.

[Baixar uma versão](https://github.com/prd15/AutoSystem/releases) · [Rodar pelo código-fonte](#rodar-pelo-código-fonte) · [Publicar em produção](#produção) · [Documentação do projeto](#documentação-do-projeto)

## Experimentar com o JAR

Você precisa de **Java 21** e de um **PostgreSQL 16**. O exemplo abaixo usa Docker para subir um banco local de demonstração. O JAR já inclui a interface React e a API, então basta baixar o arquivo para rodar a aplicação.

1. Baixe o arquivo `autosystem-0.1.0.jar` na [release v0.1.0](https://github.com/prd15/AutoSystem/releases/tag/v0.1.0).
2. Com o Docker ligado e a porta `5432` livre, crie o banco de demonstração.

   ```sh
   docker run -d --rm --name autosystem-demo-db -p 127.0.0.1:5432:5432 -e POSTGRES_DB=autosystem -e POSTGRES_USER=autosystem -e POSTGRES_PASSWORD=autosystem postgres:16
   docker exec autosystem-demo-db pg_isready -h 127.0.0.1 -U autosystem -d autosystem
   ```

   Se o banco ainda estiver iniciando, repita o segundo comando até aparecer `accepting connections`.

3. Na pasta em que baixou o arquivo, inicie a aplicação.

   ```sh
   java -jar autosystem-0.1.0.jar --spring.profiles.active=dev --spring.docker.compose.enabled=false --server.address=127.0.0.1
   ```

4. Abra [localhost:8080](http://localhost:8080) e entre com uma das [contas de demonstração](#contas-de-demonstração).

Para encerrar a demonstração, pressione **Ctrl+C** no terminal do Java e execute `docker stop autosystem-demo-db`. Esse banco é temporário e os dados da demonstração são descartados ao parar o contêiner. O ambiente persistente está descrito em [Produção](#produção).

## Rodar pelo código-fonte

Instale **Git**, **JDK 21** e **Docker com Compose v2**. Confira se `java -version` mostra a versão 21, se `docker info` consegue acessar o Docker e se a porta `5432` está livre. Se usou o banco de demonstração do JAR, pare-o antes de continuar.

```sh
git clone https://github.com/prd15/AutoSystem.git
cd AutoSystem
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

No PowerShell, o último comando fica assim:

```powershell
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=dev'
```

Rode os comandos na raiz do repositório. O Maven baixa o Node usado no build e gera a interface. O Spring Boot sobe o PostgreSQL do [compose de desenvolvimento](compose.yaml), aplica as migrações do Flyway e carrega os dados de exemplo. Na primeira execução, aguarde o download das dependências e da imagem do banco.

A aplicação abre em [localhost:8080](http://localhost:8080). Para usar a porta 8081, acrescente `-Dspring-boot.run.arguments=--server.port=8081` ao comando do Maven. No PowerShell, coloque esse argumento entre aspas simples. Com o JAR, acrescente `--server.port=8081` ao comando do Java.

### Contas de demonstração

As contas abaixo são criadas pelo perfil `dev` e usam a senha `123456`.

| Perfil | E-mail |
| --- | --- |
| Administrador | `admin@autosystem.com.br` |
| Gerente | `gerente@autosystem.com.br` |
| Vendedor | `patricia@autosystem.com.br`, `alan@autosystem.com.br`, `beatriz@autosystem.com.br`, `caio@autosystem.com.br` |

Para explorar o sistema, entre como administrador e abra **Estoque** para consultar os veículos de exemplo. Em **Vendas**, consulte o histórico. Entre com uma conta de vendedor para ver os indicadores e as operações daquele vendedor.

### Desenvolver a interface

Use **Node.js 24** para rodar o Vite com recarga automática. No primeiro terminal, inicie a API na raiz do projeto:

```sh
./mvnw -Pskip-frontend spring-boot:run -Dspring-boot.run.profiles=dev
```

No segundo terminal:

```sh
cd frontend
npm ci
npm run dev
```

Abra [localhost:5174](http://localhost:5174). O Vite encaminha as chamadas de `/api` para `http://localhost:8080`. Se a API estiver em outra porta, defina `VITE_API_URL` com o endereço dela antes de iniciar o Vite. No PowerShell, use `.\mvnw.cmd` com o argumento `'-Dspring-boot.run.profiles=dev'`. Se a política de execução bloquear o npm, use `npm.cmd`.

## Testar e empacotar

Com o Docker ligado, execute na raiz:

```sh
./mvnw verify
```

No PowerShell, use `.\mvnw.cmd verify`. O comando executa os testes do back-end, incluindo os de integração com PostgreSQL via Testcontainers, compila o front e gera o JAR executável em `target/`. Na configuração atual do Maven, o arquivo local se chama `autosystem-0.0.1-SNAPSHOT.jar`. Na [release v0.1.0](https://github.com/prd15/AutoSystem/releases/tag/v0.1.0), o nome do download identifica a tag.

Para testar só o back-end, use `./mvnw -Pskip-frontend verify`. Esse perfil gera um JAR somente com a API. Para validar o front separadamente, execute em `frontend/`:

```sh
npm ci
npm run typecheck
npm run lint
npm test
npm run build
```

O [CI](.github/workflows/ci.yml) roda o build e os testes do back-end, os testes e o lint do front e uma verificação do ambiente Docker de produção por HTTPS.

## Produção

O [compose de produção](compose.prod.yaml) sobe a aplicação, o PostgreSQL e o Caddy, que recebe o tráfego HTTPS. O banco grava os dados em um volume persistente.

1. Na raiz do código da versão que quer implantar, copie `.env.example` para `.env`. Use `cp .env.example .env` no Linux ou macOS, ou `Copy-Item .env.example .env` no PowerShell.
2. Preencha `DB_PASS`, `ADMIN_EMAIL` e `ADMIN_SENHA`. Para acesso por um domínio público, configure também `DOMINIO` com o endereço que aponta para a máquina.
3. Suba os serviços e confira o estado deles.

   ```sh
   docker compose -f compose.prod.yaml up -d --build
   docker compose -f compose.prod.yaml ps
   ```

4. Abra `https://localhost` ou o domínio configurado e entre com a conta administrativa criada na primeira inicialização.

O perfil `prod` começa com um banco sem dados de demonstração. Em `localhost`, o Caddy usa um certificado da sua autoridade interna. O [guia de produção](docs/operacao.md) explica como confiar nesse certificado e como configurar as variáveis, consultar logs, fazer backup, atualizar e voltar para uma versão anterior.

## Funcionalidades

| Área | O que dá para fazer |
| --- | --- |
| Visão geral | Acompanhar estoque disponível e reservado, últimas vendas, faturamento e ticket médio. |
| Estoque e reservas | Cadastrar veículos, pesquisar, filtrar, alternar entre tabela e quadro e gerenciar reservas com sinal e validade. |
| Vendas e clientes | Cadastrar clientes, registrar vendas à vista, financiadas ou por consórcio, aplicar descontos e consultar o histórico. A venda atualiza estoque e financeiro. |
| Funcionários | Cadastrar a equipe, definir comissão por vendedor e gerenciar o acesso ao sistema conforme o perfil. |
| Financiamentos | Simular pela Tabela Price, registrar contratos com bancos parceiros e acompanhar a primeira parcela e o saldo. |
| Consórcios | Acompanhar propostas, grupos, cartas de crédito, lances, contemplações e confirmação da primeira parcela. |
| Gestão financeira e comissões | Registrar entradas e saídas, acompanhar contas pagas e pendentes e consultar comissões por vendedor. |
| Relatórios | Consultar faturamento, ticket médio, formas de pagamento e ranking de vendedores por período. |
| Configurações | Administrar dados da concessionária e parâmetros comerciais. Cada usuário pode trocar a própria senha e escolher o tema. |

### Perfis de acesso

| Perfil | Acesso |
| --- | --- |
| Administrador | Acesso global à operação, ao gerenciamento de usuários e às configurações da concessionária. |
| Gerente | Visão global da operação, com acesso a estoque, financeiro, relatórios e funções permitidas de gestão de funcionários. |
| Vendedor | Consulta ao estoque e acesso às próprias vendas, operações e indicadores. |

O back-end aplica as permissões por perfil e por operação. Consulte a [matriz de acesso](docs/contrato-de-api.md#autenticação-e-controle-de-acesso) para ver os detalhes por rota.

## Arquitetura e API

O AutoSystem é um monólito web. O Spring Boot serve a interface React e a API sob `/api` no mesmo processo. O PostgreSQL guarda os dados e o Flyway aplica as migrações na inicialização.

### Fluxo em produção

```mermaid
flowchart TD
    accTitle: Arquitetura do AutoSystem em produção
    accDescr: O navegador acessa o Caddy por HTTPS. O Caddy encaminha as requisições ao monólito Spring Boot, que serve o React e a API e se conecta ao PostgreSQL.
    navegador["Navegador"] -->|HTTPS| caddy["Caddy · proxy reverso"]
    caddy -->|HTTP na rede interna| app["AutoSystem · Spring Boot<br/>Interface React e API REST (/api)"]
    app -->|JPA e migrações Flyway| banco[("PostgreSQL")]
```

### Tecnologias e contrato

| Parte | Tecnologias e código |
| --- | --- |
| Interface | React 19, TypeScript, Vite, Tailwind CSS 4 e shadcn/ui em [frontend/](docs/frontend.md). |
| Back-end | Java 21, Spring Boot 3.5, Spring Security e Spring Data JPA em [src/main/java/](src/main/java/). |
| Banco | PostgreSQL 16 e [migrações Flyway](src/main/resources/db/migration/). |
| Testes | JUnit, MockMvc e Testcontainers no [back-end](src/test/), Node Test Runner no [front-end](frontend/tests/). |
| Build e distribuição | [Maven Wrapper e empacotamento do front](pom.xml), [Docker](Dockerfile) e [GitHub Actions](.github/workflows/ci.yml). |

A API usa JSON com chaves em `snake_case`, datas no formato `yyyy-mm-dd` e valores monetários como números. A autenticação usa sessão com cookie `HttpOnly` e proteção CSRF. Em desenvolvimento, [Swagger UI](http://localhost:8080/swagger-ui.html) e [OpenAPI](http://localhost:8080/v3/api-docs) exigem uma sessão autenticada na aplicação. O caminho [`/actuator/health`](http://localhost:8080/actuator/health) verifica a saúde da aplicação.

## Documentação do projeto

A documentação completa está em [`docs/`](docs/README.md).

| Para consultar | Documento |
| --- | --- |
| O que o sistema faz, perfis e módulos | [Visão geral](docs/visao-geral.md) |
| Regras, validações e cálculos | [Regras de negócio](docs/regras-de-negocio.md) |
| Rotas, permissões e formatos da API | [Contrato da API](docs/contrato-de-api.md) |
| Arquitetura, banco e diagramas | [Arquitetura](docs/arquitetura.md) · [Modelo de dados](docs/modelo-de-dados.md) · [Diagramas](docs/diagramas.md) · [ADRs](docs/adr/README.md) |
| Ambiente local, testes e front-end | [Desenvolvimento](docs/desenvolvimento.md) · [Testes](docs/testes.md) · [Front-end](docs/frontend.md) |
| Segurança | [Segurança](docs/seguranca.md) |
| Implantação, atualização e backup | [Operação em produção](docs/operacao.md) |
| Branches, commits e pull requests | [Contribuição](docs/CONTRIBUTING.md) |
| Termos do negócio | [Glossário](docs/glossario.md) |
| O que mudou em cada versão | [Histórico de versões](docs/changelog.md) |

## Equipe

```mermaid
flowchart LR
    accTitle: Equipe AutoSystem
    accDescr: Pedro é Product Owner, Newton é Scrum Master, Fernando atua em UX, Gustavo em QA, Lucas no back-end e Thai no front-end.
    subgraph coluna1[" "]
        direction TB
        pedro["Pedro<br/>Product Owner (PO)"] ~~~ fernando["Fernando<br/>UX"] ~~~ lucas["Lucas<br/>Back-end"]
    end
    subgraph coluna2[" "]
        direction TB
        newton["Newton<br/>Scrum Master"] ~~~ gustavo["Gustavo<br/>Quality Assurance (QA)"] ~~~ thai["Thai<br/>Front-end"]
    end
    coluna1 ~~~ coluna2
    style coluna1 fill:transparent,stroke:transparent
    style coluna2 fill:transparent,stroke:transparent
```
