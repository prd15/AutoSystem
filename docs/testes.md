# Testes

Como o AutoSystem é testado, o que cada tipo de teste cobre e como rodar. Antes de abrir um PR, o
back-end e o front-end precisam passar ([Contribuição](CONTRIBUTING.md#antes-de-abrir-o-pull-request)).

## Comandos

| O quê | Comando | Precisa de |
|---|---|---|
| Tudo (back, front e JAR) | `./mvnw verify` | JDK 21 e Docker ligado |
| Só o back-end | `./mvnw -Pskip-frontend verify` | JDK 21 e Docker |
| Uma classe de teste | `./mvnw -Pskip-frontend -Dtest=VendaContratoTest test` | JDK 21 e Docker, se for de integração |
| Front-end | `cd frontend && npm test` | Node 24 |
| Tipos e lint do front | `npm run typecheck` e `npm run lint` | Node 24 |

No PowerShell, use `.\mvnw.cmd`. O Docker é necessário porque os testes de integração sobem um
PostgreSQL real com Testcontainers.

## Back-end

JUnit 5, AssertJ, Mockito, MockMvc e Testcontainers, em `src/test/java`, no mesmo pacote do código testado.

| Tipo | Nome da classe | O que prova |
|---|---|---|
| Contrato HTTP | `*ContratoTest` | A rota responde o que o [Contrato da API](contrato-de-api.md) promete: status, corpo, mensagens e efeitos no banco. Usa MockMvc contra o PostgreSQL real |
| Matriz de acesso | `AcessoPorRotaContratoTest`, `AcessoMatrizContratoTest` | Cada rota com cada perfil devolve o status esperado. O teste de completude falha se uma rota nova não estiver na matriz |
| Integração | `*IntegrationTest` | Repositórios, consultas SQL e serviços contra o PostgreSQL real |
| Unidade | `*ServiceTest`, `*Test` de regras | Regras puras (Tabela Price, lances, vencimento da comissão, CPF, períodos) e serviços com dependências simuladas |
| Validação | `*RequestValidationTest` | Bean Validation dos DTOs: limites, formatos e mensagens |
| Migrations | `MigrationTest`, `Migracao*Test` | As migrations aplicam do zero e as que convertem dados (V12, V13, V15) produzem o resultado esperado |
| Dados de exemplo | `Seed*DevTest` | O seed do perfil `dev` carrega e respeita as regras |
| Perfil de produção | `PerfilProdIntegrationTest`, `VariaveisDeProducaoTest` | Configuração do perfil `prod`: cookies, erros sem detalhe, variáveis obrigatórias |
| Front no monólito | `FrontNoMonolitoHttpTest` | O JAR serve a tela e a API na mesma origem |

**Base de integração.** Os testes que precisam de banco estendem `IntegracaoTest`, que sobe um
PostgreSQL (`postgres:16`) uma vez, reaproveita o contexto do Spring entre as classes e limpa as
tabelas antes de cada teste. O perfil `test` desliga o seed e a rotina de expiração de reservas.

**Datas.** Regras que dependem de "hoje" recebem um `Clock` fixo. Cenários com datas futuras
(1ª parcela de financiamento, validade de reserva) calculam a data a partir de hoje, nunca uma data
escrita à mão que vence com o tempo.

## Front-end

Node Test Runner (`node --test`), em `frontend/tests`. Os testes carregam o código TypeScript
transpilado e simulam o React com um ambiente próprio (`tests/helpers/harness.mjs`), sem navegador.

| O que cobrem | Exemplos |
|---|---|
| Regras e validações de formulário | `validacoes-cadastro.test.mjs`, `limites-cadastro.test.mjs`, `consorcio-lances.test.mjs` |
| Telas e fluxos por perfil | `funcionarios-page.test.mjs`, `consorcios-perfis.test.mjs`, `vendas.test.mjs` |
| Sessão, login e cliente HTTP | `auth.test.mjs`, `login-fluxo.test.mjs`, `sincronizacao-acesso.test.mjs` |
| Regras de arquitetura | `store-removido.test.mjs` (nada de dados locais de negócio), `lint-config.test.mjs` |

## Integração contínua

O [workflow de CI](../.github/workflows/ci.yml) roda em cada PR e em cada push na `main`, com três jobs:

1. **Build e testes (Java 21):** `./mvnw -B verify`, que inclui o build do front e todos os testes do back-end.
2. **Testes do front-end:** `npm ci`, `npm test` e `npm run lint`.
3. **Imagem Docker e compose de produção:** constrói a imagem, sobe o `compose.prod.yaml` do zero e
   confere pelo HTTPS a tela, a API, o login com cookies `Secure` e que a aplicação não roda como root.

PR com CI vermelho não é mesclado.

## Regras do time

- Teste que falha não é desligado, apagado ou afrouxado para o build passar: corrige-se o código ou,
  se o teste estiver errado, explica-se no PR por que ele mudou.
- Bug corrigido ganha um teste que falhava antes da correção.
- Rota nova entra na matriz de acesso no mesmo PR.
- Mudança de contrato ganha ou atualiza o `*ContratoTest` do recurso.
