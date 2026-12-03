# Arquitetura

O AutoSystem é um **monólito**: um processo Spring Boot serve a interface React e a API REST na mesma
origem, e um PostgreSQL guarda os dados. As escolhas de stack estão no
[ADR 0001](adr/0001-stack-do-back-end.md).

## Visão de contêineres

```mermaid
flowchart LR
    navegador["Navegador<br/>React (SPA)"] -->|HTTPS| caddy["Caddy<br/>proxy reverso"]
    caddy -->|HTTP na rede interna| app["AutoSystem<br/>Spring Boot · Java 21"]
    app -->|JDBC| banco[("PostgreSQL 16")]
    app -. arquivos estáticos .-> navegador
```

| Contêiner | Papel |
|---|---|
| Navegador | Roda o React. Navegação por hash (`#/estoque`), chamadas à API em `/api` |
| Caddy | Termina o HTTPS e repassa para a aplicação; só existe no compose de produção |
| AutoSystem | Serve os arquivos do front, a API, a autenticação e a rotina diária de expiração de reservas |
| PostgreSQL | Dados do negócio; o esquema é aplicado pelo Flyway na subida |

Em desenvolvimento não há Caddy: o navegador fala direto com a porta 8080, ou com o Vite na 5174,
que encaminha `/api` para a 8080 ([Desenvolvimento](desenvolvimento.md)).

## Back-end

Pacotes por funcionalidade em `src/main/java/br/com/autosystem`. Cada pacote de domínio segue as
mesmas camadas:

```
Controller  →  Service  →  Repository (JPA) ou JdbcClient (consultas de agregação)
   ↑ DTOs (record) em dto/      ↑ entidades JPA e enums com Converter
```

| Pacote | Responsabilidade |
|---|---|
| `auth` | Login, logout, usuário da sessão, troca da própria conta e senha |
| `usuario` | Contas de acesso, perfis e criação do administrador inicial (`AdminInicial`) |
| `funcionario` | Cadastro da equipe, comissão e gerenciamento do acesso de cada funcionário |
| `veiculo` | Estoque, filtros (`VeiculoSpecification`), resumo e lista de vendáveis |
| `cliente` | Cadastro de clientes e dados derivados (compras, total gasto) |
| `reserva` | Reservas de veículo e rotina diária de expiração (`ReservaExpiracao`) |
| `venda` | Registro transacional da venda e consultas de vendas |
| `financiamento` | Simulação e contratos pela Tabela Price, até a 1ª parcela |
| `consorcio` | Grupos, cotas, lances e plano do consórcio |
| `parceiro` | Bancos e administradoras parceiras |
| `financeiro` | Lançamentos, resumo e séries do caixa, comissões |
| `indicador` | Indicadores e séries da visão geral |
| `relatorio` | Relatórios por período |
| `configuracao` | Configurações da loja (linha única) |
| `commons` | Peças compartilhadas: entidade base com auditoria, `Dinheiro`, `Cpf`, `Periodo`, `Fuso`, exceções, tratamento de erros, segurança e configuração do Spring |

### Caminho de uma requisição

```mermaid
sequenceDiagram
    participant N as Navegador
    participant F as Filtros de segurança
    participant C as Controller
    participant S as Service
    participant B as PostgreSQL
    N->>F: POST /api/vendas (cookie de sessão + X-XSRF-TOKEN)
    F->>F: confere CSRF, sessão e perfil da rota
    F->>B: revalida a conta da sessão
    F->>C: requisição autorizada
    C->>C: Bean Validation do corpo (422 se inválido)
    C->>S: chama com o escopo do usuário
    S->>B: trava linhas, aplica regras, grava (uma transação)
    S-->>C: DTO de resposta
    C-->>N: 201 JSON em snake_case
```

Erros de qualquer camada viram `ProblemDetail` no `GlobalExceptionHandler`, com as propriedades
`erro` e `campos` que o front exibe ([Contrato da API](contrato-de-api.md#padrão-de-erro)).

### Escopo do vendedor

Vendas, reservas, financiamentos, consórcios e indicadores são filtrados pelo **escopo** de quem
consulta (`commons/security/EscopoVendedor` e `EscopoVendas`): admin e gerente veem a loja inteira;
o vendedor vê só o que é dele, identificado pelo id do funcionário, nunca pelo nome.

### Persistência

- Esquema versionado pelo Flyway; o Hibernate só valida (`ddl-auto=validate`).
- `open-in-view` desligado: nada de consulta lazy fora da transação.
- Cadastros usam Spring Data JPA; agregações e séries usam `JdbcClient` com SQL parametrizado.
- Operações concorrentes sobre o mesmo veículo ou as mesmas comissões usam `SELECT ... FOR UPDATE`,
  sempre na mesma ordem de travas.

Detalhes do esquema em [Modelo de dados](modelo-de-dados.md).

## Front-end

React 19 com TypeScript, Vite, Tailwind CSS 4 e componentes shadcn/ui, em `frontend/`. Cada tela é
carregada sob demanda quando a rota é aberta. Estrutura e convenções em [Front-end](frontend.md).

## Build e empacotamento

```mermaid
flowchart LR
    mvn["./mvnw package"] --> node["frontend-maven-plugin<br/>npm ci + npm run build"]
    node --> dist["frontend/dist"]
    dist --> jar["JAR do Spring Boot<br/>(static/)"]
    mvn --> java["compila e testa o Java"] --> jar
    jar --> imagem["Dockerfile<br/>imagem de produção"]
```

O mesmo JAR serve tela e API. O perfil Maven `skip-frontend` pula o front, para quem mexe só no
back-end; esse JAR não serve para entrega.

## Perfis de execução

| Perfil | Uso | Diferenças |
|---|---|---|
| `dev` | Desenvolvimento | Sobe o PostgreSQL do `compose.yaml` sozinho, carrega os dados de exemplo (`db/dev`), Swagger ligado |
| `prod` | Produção | Banco por variáveis de ambiente, sem dados de exemplo, cookies `Secure`, erros sem detalhes internos, Swagger desligado, Flyway sem `clean` |
| `test` | Testes automáticos | Testcontainers sobe um PostgreSQL descartável (`TestcontainersConfiguration`) |

Variáveis e procedimentos em [Operação em produção](operacao.md).
