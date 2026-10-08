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

Pré-requisitos: **JDK 21** e **Docker** ligado. Para rodar não é preciso ter Node.js instalado (o Maven baixa o que usa); Node.js 24 só é necessário para desenvolver o front.

### Tudo de uma vez

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

Abre em `http://localhost:8080`. O comando gera o front, sobe o PostgreSQL do `compose.yaml`, cria as tabelas e carrega os dados de exemplo (15 veículos, 5 clientes, 5 funcionários, 4 vendas, lançamentos, financiamentos e consórcios). A primeira execução demora mais, porque baixa o Node e as dependências.

No Windows, use `mvnw.cmd` no lugar de `./mvnw`. Se a porta 8080 estiver ocupada, acrescente `-Dspring-boot.run.arguments=--server.port=8081`.

### Desenvolvendo o front

Em dois terminais: a API num, o servidor de desenvolvimento do Vite no outro.

```bash
./mvnw -Pskip-frontend spring-boot:run -Dspring-boot.run.profiles=dev
```

```bash
cd frontend
npm install
npm run dev
```

A tela abre em `http://localhost:5174` e recarrega a cada alteração. O Vite encaminha `/api` para a API em `http://localhost:8080` (para outro endereço, defina `VITE_API_URL`). O perfil `skip-frontend` evita que o Maven gere o front a cada subida do back.

### Usuários de exemplo

Existem só no perfil `dev`. A senha de todos é `123456`.

| Perfil | E-mail |
|---|---|
| Administrador | `admin@autosystem.com.br` |
| Gerente | `gerente@autosystem.com.br` |
| Vendedor | `patricia@autosystem.com.br`, `alan@autosystem.com.br`, `beatriz@autosystem.com.br`, `caio@autosystem.com.br` |

### Testes

```bash
./mvnw verify
```

Roda os testes do back (com PostgreSQL de verdade, via Testcontainers, por isso exige Docker ligado) e o build do front. É o mesmo comando do CI. Para rodar só o back, `./mvnw -Pskip-frontend verify`.

### Produção

Numa máquina que só tem o Docker, a aplicação e o banco sobem com:

```bash
cp .env.example .env        # preencher DB_PASS, ADMIN_EMAIL e ADMIN_SENHA
docker compose -f compose.prod.yaml up -d --build
```

Atualização, volta para a versão anterior, perfil `prod`, variáveis de ambiente, administrador inicial e política de backup estão em [`docs/15-operacao-em-producao.md`](docs/15-operacao-em-producao.md). Em produção não há dados de exemplo nem senha padrão.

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
├── compose.yaml      PostgreSQL de desenvolvimento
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
