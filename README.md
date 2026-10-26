# AutoSystem

Sistema web de gestão para concessionárias de veículos, desenvolvido para centralizar operações comerciais, estoque, clientes, equipe, consórcios, financiamentos, gestão financeira e relatórios em uma única aplicação.

É um **monólito**: o front-end (React) é servido pelo próprio back-end (Java + Spring Boot), que expõe a API em `/api` e grava em PostgreSQL. Um único JAR sobe a tela e a API.

## Equipe

| Integrante | Papel |
|---|---|
| Pedro | Product Owner (P.O.) |
| Newton | Scrum Master |
| Fernando | UX |
| Gustavo | Quality Assurance (QA) |
| Lucas | Back-end |
| Thai | Front-end |

## Como rodar

Funciona em **Windows, macOS e Linux**. Há dois caminhos. Os dois sobem o sistema completo (tela, API e banco PostgreSQL já com dados de exemplo) em `http://localhost:8080`:

| Caminho | Precisa ter instalado | Quando usar |
|---|---|---|
| **A. Só com Docker** (modo demonstração) | Git e Docker | Para avaliar ou apresentar o sistema. É o mais simples: não precisa instalar Java. |
| **B. Com JDK 21** (modo desenvolvimento) | Git, Docker e JDK 21 | Para desenvolver: o código alterado roda direto, sem gerar imagem. |

Não é preciso instalar Node.js nem PostgreSQL em nenhum dos dois.

### 1. Pré-requisitos

| Item | Como conferir | Resultado esperado | Como instalar |
|---|---|---|---|
| Git | `git --version` | qualquer versão | Windows: `winget install Git.Git`. macOS: `xcode-select --install`. Linux (Debian/Ubuntu): `sudo apt install git` |
| Docker ligado | `docker info` | mostra os dados do servidor, sem erro de conexão | Windows e macOS: [Docker Desktop](https://www.docker.com/products/docker-desktop/), e depois abrir o Docker Desktop e esperar ele ficar pronto. Linux: [Docker Engine](https://docs.docker.com/engine/install/) com o plugin `docker-compose-plugin` |
| Docker Compose v2 | `docker compose version` | `v2.x` ou maior | Já vem no Docker Desktop. No Linux, pacote `docker-compose-plugin` |
| JDK 21 (só caminho B) | `java -version` | uma linha com `21` (precisa ser JDK, não só JRE) | Windows: `winget install EclipseAdoptium.Temurin.21.JDK`. macOS: `brew install --cask temurin@21`. Linux (Debian/Ubuntu): `sudo apt install openjdk-21-jdk` |

No Linux, o seu usuário precisa rodar `docker` sem `sudo` (grupo `docker`, ver [pós-instalação do Docker](https://docs.docker.com/engine/install/linux-postinstall/)). Se `java -version` mostrar outra versão, aponte a variável `JAVA_HOME` para a pasta do JDK 21 e abra um terminal novo.

Na primeira vez é preciso internet: são baixadas as imagens Docker, o Maven, o Node e as dependências.

### 2. Baixar o projeto

O repositório é privado: é preciso ter acesso a ele no GitHub.

```bash
git clone https://github.com/prd15/AutoSystem.git
cd AutoSystem
```

Todos os comandos a seguir rodam nessa pasta (a que tem o `pom.xml`). Quem baixar o ZIP pelo GitHub em vez de clonar e usar o caminho B no macOS ou Linux precisa rodar `chmod +x mvnw` uma vez.

### 3A. Caminho A: só com Docker (recomendado para avaliação)

O comando é o mesmo no Windows (PowerShell ou cmd), no macOS e no Linux:

```bash
docker compose -f compose.demo.yaml up -d --build --wait
```

- A primeira vez constrói a imagem e leva alguns minutos (cerca de 4 minutos, ou mais numa máquina sem nada em cache). As seguintes levam segundos.
- Com `--wait`, o comando só termina quando a aplicação estiver pronta; depois disso o terminal fica livre e o sistema continua rodando em segundo plano.
- Conferir que subiu: `docker compose -f compose.demo.yaml ps` lista o container `autosystem-demo-app-1` com o status `Up ... (healthy)`.
- Abra `http://localhost:8080` e entre com `admin@autosystem.com.br` e a senha `123456` (outras contas em [Usuários de exemplo](#usuários-de-exemplo)).

| Ação | Comando |
|---|---|
| Parar (os dados ficam guardados) | `docker compose -f compose.demo.yaml down` |
| Parar e zerar (volta aos dados de exemplo) | `docker compose -f compose.demo.yaml down -v` |
| Ver o log da aplicação | `docker compose -f compose.demo.yaml logs app` |

O modo demonstração é só para avaliação: as senhas de exemplo são públicas, por isso a aplicação só aceita acesso da própria máquina e o banco não fica exposto em porta nenhuma. Produção é outro arquivo (ver [Produção](#produção)).

### 3B. Caminho B: com JDK 21 (desenvolvimento)

Escolha a linha do seu sistema e terminal:

| Sistema e terminal | Comando |
|---|---|
| macOS ou Linux (terminal) | `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev` |
| Windows, PowerShell | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"` |
| Windows, Prompt de Comando (cmd) | `mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=dev` |
| Windows, Git Bash | `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev` |

> No PowerShell, as aspas em volta do `-D...` são obrigatórias. Sem elas o comando falha com `Unknown lifecycle phase ".run.profiles=dev"`.

O que acontece:

- O Maven gera o front, o Spring Boot sobe sozinho o PostgreSQL do `compose.yaml` (no Docker, porta `5433`), cria as tabelas e carrega os dados de exemplo (15 veículos, 5 clientes, 5 funcionários, 4 vendas, lançamentos, financiamentos e consórcios).
- **O comando não termina**: a aplicação fica rodando nesse terminal. Use outro terminal para o resto. Um agente de IA deve rodá-lo em segundo plano e esperar a linha de pronto.
- **A primeira vez demora** uns 3 a 5 minutos (baixa o Maven, o Node, as dependências do front e a imagem do PostgreSQL) e pode parecer parada na etapa do `npm`. Não interrompa. As vezes seguintes sobem em cerca de 30 segundos.
- **Está pronto** quando o log mostrar `Started AutoSystemApplication in ... seconds`. O navegador não abre sozinho: abra `http://localhost:8080` e entre com `admin@autosystem.com.br` e a senha `123456`.

Parar: `Ctrl+C` no terminal da aplicação. O PostgreSQL pode continuar rodando no Docker; para pará-lo, `docker compose stop`. Para zerar o banco (apaga tudo e volta aos dados de exemplo), com a aplicação parada: `docker compose down -v`, e suba de novo.

### Conferir pela linha de comando

Útil para scripts e agentes de IA. Os dois caminhos respondem no mesmo endereço:

| Sistema e terminal | Saúde da aplicação |
|---|---|
| macOS, Linux, Git Bash, cmd | `curl http://localhost:8080/actuator/health` |
| Windows, PowerShell | `curl.exe http://localhost:8080/actuator/health` |

A resposta esperada é `{"status":"UP"}`. No PowerShell use `curl.exe`: `curl` sozinho é outro comando (`Invoke-WebRequest`) e não aceita as mesmas opções.

### Usuários de exemplo

Existem nos modos demonstração e desenvolvimento (nunca em produção). A senha de todos é `123456`.

| Perfil | E-mail |
|---|---|
| Administrador | `admin@autosystem.com.br` |
| Gerente | `gerente@autosystem.com.br` |
| Vendedor | `patricia@autosystem.com.br`, `alan@autosystem.com.br`, `beatriz@autosystem.com.br`, `caio@autosystem.com.br` |

### Portas usadas

| Porta | O quê | Usada por |
|---|---|---|
| `8080` | Aplicação (tela e API) | caminhos A e B (por isso os dois não rodam ao mesmo tempo) |
| `5433` | PostgreSQL de desenvolvimento | caminho B |
| `5174` | Servidor do Vite | só ao [desenvolver o front](#desenvolvendo-o-front) |

O banco do caminho A não usa porta da máquina, então não conflita com um PostgreSQL instalado.

### Solução de problemas

| Sintoma | Causa | O que fazer |
|---|---|---|
| `Unknown lifecycle phase ".run.profiles=dev"` | PowerShell sem aspas no `-D` | Use o comando do PowerShell da tabela acima, com aspas |
| `failed to connect to the docker API` ou `Cannot connect to the Docker daemon` | Docker desligado | Abra o Docker Desktop (no Linux, `sudo systemctl start docker`), confira com `docker info` e rode de novo |
| `permission denied` ao usar o Docker no Linux | Usuário fora do grupo `docker` | Siga a [pós-instalação do Docker](https://docs.docker.com/engine/install/linux-postinstall/) |
| A aplicação não sobe porque a porta 8080 está em uso | Outro programa (ou o outro caminho) usa a 8080 | Pare o outro programa. No caminho A, `docker compose -f compose.demo.yaml down`. No caminho B dá para usar outra porta: macOS/Linux `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev -Dspring-boot.run.arguments=--server.port=8081`; PowerShell `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev" "-Dspring-boot.run.arguments=--server.port=8081"`; depois abra `http://localhost:8081` |
| Porta `5433` em uso (caminho B) | Outro programa usa a 5433 | Pare esse programa, ou troque `"5433:5432"` no `compose.yaml` por outra porta livre (o Spring Boot descobre a porta sozinho) |
| `java -version` mostra outra versão, ou erro de versão do Java ao compilar | JDK diferente do 21, ou só JRE | Instale o JDK 21, ajuste o `JAVA_HOME` e abra um terminal novo |
| `./mvnw: Permission denied` (macOS, Linux) | Projeto baixado como ZIP | `chmod +x mvnw` |
| Sobe, mas não há dados de exemplo ou dá erro de conexão com o banco | Comando do caminho B sem o perfil `dev` | Rode o comando completo, com `-Dspring-boot.run.profiles=dev` |
| Erro do Flyway ao subir (`Validate failed` ou checksum) | Banco criado por uma versão antiga do projeto | Zere o banco: caminho A `docker compose -f compose.demo.yaml down -v`; caminho B `docker compose down -v`. Depois suba de novo |
| A primeira execução parece parada | Downloads e build do front | Espere alguns minutos. Se houver proxy ou firewall, libere o acesso à internet e rode de novo |

### Desenvolvendo o front

Exige Node.js 24 instalado (`node -v`). Em dois terminais: a API num, o servidor de desenvolvimento do Vite no outro.

```bash
./mvnw -Pskip-frontend spring-boot:run -Dspring-boot.run.profiles=dev
```

No PowerShell: `.\mvnw.cmd -Pskip-frontend spring-boot:run "-Dspring-boot.run.profiles=dev"`.

```bash
cd frontend
npm install
npm run dev
```

A tela abre em `http://localhost:5174` e recarrega a cada alteração. Se a 5174 estiver ocupada, o Vite usa a próxima porta livre: veja a URL que ele mostra no terminal. O Vite encaminha `/api` para a API em `http://localhost:8080` (para outro endereço, defina `VITE_API_URL`). O perfil `skip-frontend` evita que o Maven gere o front a cada subida do back; com ele, `http://localhost:8080` serve só a API. No PowerShell com a execução de scripts bloqueada, use `npm.cmd` no lugar de `npm`.

### Testes

```bash
./mvnw verify
```

No Windows: `.\mvnw.cmd verify` (PowerShell) ou `mvnw.cmd verify` (cmd). Roda os testes do back (com PostgreSQL de verdade, via Testcontainers, por isso exige o Docker ligado) e o build do front. É o mesmo comando do CI e leva alguns minutos. Para rodar só o back, `./mvnw -Pskip-frontend verify`.

### Produção

Numa máquina que só tem o Docker, a aplicação e o banco de produção sobem com:

```bash
cp .env.example .env        # no cmd: copy .env.example .env
# edite o .env e preencha DB_PASS, ADMIN_EMAIL e ADMIN_SENHA (senha de 6 a 72 caracteres)
docker compose -f compose.prod.yaml up -d --build --wait
```

Em produção não há dados de exemplo nem senha padrão: o banco começa vazio, só com o administrador definido no `.env`. Parar: `docker compose -f compose.prod.yaml down`. Atualização, volta para a versão anterior, perfil `prod`, variáveis de ambiente, administrador inicial e política de backup estão em [`docs/15-operacao-em-producao.md`](docs/15-operacao-em-producao.md).

## Funcionalidades

### Visão Geral

Dashboard gerencial com indicadores da concessionária:

- veículos disponíveis e reservados;
- valor do estoque;
- vendas e faturamento;
- ticket médio;
- evolução do faturamento;
- distribuição do estoque;
- últimas vendas;
- indicadores adaptados ao perfil do usuário.

Vendedores visualizam seus próprios resultados comerciais, enquanto gerentes e administradores possuem visão global da operação.

### Estoque

Gerenciamento dos veículos da concessionária:

- cadastro, edição e exclusão de veículos;
- visualização de detalhes;
- pesquisa, filtros e ordenação;
- visualização em tabela e quadro;
- controle de status;
- integração com vendas.

Vendedores possuem acesso somente para consulta e registro de vendas; alterações no estoque são restritas aos perfis autorizados.

### Vendas

Registro e acompanhamento das vendas realizadas:

- venda à vista, por financiamento e por consórcio;
- seleção de cliente, veículo e vendedor;
- cálculo de comissão;
- controle de descontos;
- histórico de vendas, com filtros por período;
- visualização detalhada da venda;
- integração automática com estoque e gestão financeira.

O sistema impede que vendedores registrem operações em nome de outro vendedor.

### Clientes

Cadastro e consulta de clientes utilizados nas operações comerciais:

- cadastro e pesquisa de clientes;
- CPF e telefone formatados;
- cadastro rápido durante vendas, consórcios e financiamentos.

### Funcionários

Gerenciamento da equipe da concessionária:

- cadastro de funcionários, com cargo, status e data de admissão;
- percentual individual de comissão;
- criação opcional de acesso ao AutoSystem;
- definição do perfil de acesso.

O sistema diferencia o cargo do funcionário do perfil de autorização utilizado na aplicação.

### Consórcios

Gerenciamento de propostas e cotas de consórcio:

- cliente e vendedor responsável;
- administradora e grupo;
- carta de crédito, taxas administrativas e fundo de reserva;
- quantidade e valor das parcelas;
- lance, contemplação e status da cota;
- vínculo com veículo;
- visualização detalhada.

Os custos do plano são calculados a partir da carta de crédito, das taxas e do prazo configurados.

### Financiamentos

Gerenciamento e simulação de financiamentos:

- cliente, veículo e vendedor responsável;
- banco, valor do veículo, entrada e valor financiado;
- taxa mensal e quantidade de parcelas;
- cálculo de prestação e custo total;
- parcelas pagas e saldo restante;
- status do contrato.

As simulações utilizam o sistema de amortização da **Tabela Price**.

### Gestão Financeira

Área financeira integrada às operações do sistema, com quatro áreas: fluxo de caixa, comissões, financiamentos e consórcios.

O fluxo de caixa permite:

- entradas e saídas;
- lançamentos manuais;
- categorias financeiras;
- contas pagas e pendentes;
- filtros por período;
- acompanhamento do saldo;
- visualização de despesas por categoria.

As vendas geram reflexos financeiros automaticamente conforme a forma de pagamento utilizada.

### Comissões

As comissões são vinculadas ao percentual configurado individualmente no cadastro de cada vendedor. A área financeira permite acompanhar:

- comissão gerada;
- comissão paga;
- valores pendentes;
- desempenho por vendedor.

### Relatórios

Área consolidada para análise da operação:

- faturamento e ticket médio;
- estoque disponível;
- forma de pagamento mais utilizada;
- ranking de vendedores;
- distribuição das formas de pagamento;
- filtros por período.

### Configurações

Configurações do AutoSystem divididas conforme o nível de acesso. O administrador altera os dados da concessionária, as preferências comerciais e os parâmetros financeiros. Todos os perfis têm a própria conta, a troca de senha e o tema da interface.

## Perfis de acesso

O AutoSystem possui três perfis: **Administrador**, **Gerente** e **Vendedor**. Cada um tem permissões específicas de telas, dados e ações.

| Recurso | Administrador | Gerente | Vendedor |
|---|:---:|:---:|:---:|
| Visão Geral | ✓ | ✓ | ✓ |
| Estoque | Completo | Completo | Consulta |
| Vendas | Todas | Todas | Próprias |
| Clientes | ✓ | ✓ | ✓ |
| Funcionários | Completo | Limitado | — |
| Consórcios | Todos | Todos | Próprios |
| Financiamentos | Todos | Todos | Próprios |
| Gestão Financeira | ✓ | ✓ | — |
| Relatórios | ✓ | ✓ | — |
| Configurações administrativas | ✓ | — | — |
| Minha conta | ✓ | ✓ | ✓ |

As permissões valem no back-end: a API recusa a operação mesmo que a tela seja contornada. O login é por sessão (cookie `HttpOnly`), com proteção CSRF, e as senhas são gravadas com BCrypt. A matriz completa por rota está em [`docs/04-contrato-de-api.md`](docs/04-contrato-de-api.md).

## Tecnologias

| Camada | Tecnologias |
|---|---|
| Front-end | React 19, TypeScript, Vite, Tailwind CSS v4, shadcn/ui, Radix UI, Lucide React, Recharts, Sonner |
| Back-end | Java 21, Spring Boot 3.5 (Web, Security, Data JPA, Validation, Actuator), Flyway, springdoc |
| Banco de dados | PostgreSQL 16 |
| Testes | JUnit 5, Mockito, MockMvc e Testcontainers (PostgreSQL de verdade) |
| Build e CI | Maven (wrapper), `frontend-maven-plugin` e GitHub Actions |

## Estrutura

```text
AutoSystem/
├── pom.xml, mvnw     build do monólito (Maven)
├── src/              back-end: API, regras de negócio e migrations do banco
├── frontend/         front-end: React + TypeScript + Vite
├── docs/             documentação técnica e decisões do projeto
├── compose.yaml      PostgreSQL de desenvolvimento (porta 5433)
├── compose.demo.yaml aplicação e PostgreSQL só com Docker, com dados de exemplo (avaliação)
├── compose.prod.yaml aplicação e PostgreSQL em produção (com o Dockerfile)
├── README.md
└── CONTRIBUTING.md   como trabalhar no repositório
```

## Convenções da API

- JSON em `snake_case`;
- valores monetários como número com duas casas (`129900.00`), calculados no back com precisão decimal;
- datas no formato `yyyy-mm-dd`;
- erros no formato `{ "erro": "...", "campos": { ... } }`, com mensagens em linguagem natural;
- validações críticas sempre no back-end; o front valida de novo só para dar resposta rápida na tela.

O contrato completo está em [`docs/04-contrato-de-api.md`](docs/04-contrato-de-api.md).

## Estado atual do projeto

- **Back-end:** a API do plano [`docs/12`](docs/12-plano-implementacao-backend.md) está implementada e coberta por mais de 400 testes automatizados, que rodam no CI a cada Pull Request.
- **Front-end:** a migração do plano [`docs/13`](docs/13-plano-implementacao-frontend.md) está concluída: autenticação e dados de negócio usam a API, sem o store de exemplo em memória. Tema/aparência continua como preferência local.

## Documentação

| Documento | Conteúdo |
|---|---|
| [`docs/01-inventario-funcional.md`](docs/01-inventario-funcional.md) | Inventário funcional do sistema |
| [`docs/02-modelo-de-dados.md`](docs/02-modelo-de-dados.md) | Modelo de dados |
| [`docs/03-regras-e-calculos.md`](docs/03-regras-e-calculos.md) | Regras de negócio e cálculos |
| [`docs/04-contrato-de-api.md`](docs/04-contrato-de-api.md) | Contrato entre front-end e back-end |
| [`docs/05-requisitos-nao-funcionais.md`](docs/05-requisitos-nao-funcionais.md) | Requisitos não funcionais do projeto |
| [`docs/06-stack-e-arquitetura.md`](docs/06-stack-e-arquitetura.md) | Stack tecnológica e arquitetura |
| [`docs/07-decisoes-arquiteturais.md`](docs/07-decisoes-arquiteturais.md) | Decisões arquiteturais |
| [`docs/08-decisao-stack-back-end.md`](docs/08-decisao-stack-back-end.md) | Decisão da stack utilizada no back-end |
| [`docs/09-modelo-conceitual-mer.md`](docs/09-modelo-conceitual-mer.md) | Modelo conceitual e MER |
| [`docs/10-evolucao-funcional-frontend.md`](docs/10-evolucao-funcional-frontend.md) | Evolução funcional implementada no front-end |
| [`docs/11-auditoria-2026-09-17.md`](docs/11-auditoria-2026-09-17.md) | Auditoria de 17/09/2026: achados, evidências e como reproduzir |
| [`docs/12-plano-implementacao-backend.md`](docs/12-plano-implementacao-backend.md) | Plano de implementação do back-end |
| [`docs/13-plano-implementacao-frontend.md`](docs/13-plano-implementacao-frontend.md) | Plano de implementação do front-end |
| [`docs/14-adr-usuarios-funcionarios-perfis.md`](docs/14-adr-usuarios-funcionarios-perfis.md) | Usuários, funcionários e perfis de acesso |
| [`docs/15-operacao-em-producao.md`](docs/15-operacao-em-producao.md) | Operação em produção: Docker, perfil `prod`, variáveis, backup |
| [`docs/autosystem-escopo-primeira-entrega.md`](docs/autosystem-escopo-primeira-entrega.md) | Escopo original da primeira entrega |
| [`frontend/README.md`](frontend/README.md) | Informações específicas do front-end |
| [`CONTRIBUTING.md`](CONTRIBUTING.md) | Fluxo de contribuição e padrões do repositório |
