# 16 — Diagramas: casos de uso, classes e banco

Três visões do AutoSystem como ele está na `main` (migrations até a V16): quem usa o sistema e para
quê, como o domínio está modelado em Java e como os dados ficam no PostgreSQL.

Os diagramas são escritos em Mermaid: o GitHub os desenha direto nesta página, e as mesmas figuras
estão em `docs/assets/` (`diagrama-casos-de-uso-*.png`, `diagrama-classes.png`, `diagrama-banco.png`)
para usar na apresentação. Cada um saiu do próprio código:

| Diagrama | Fonte |
|---|---|
| Casos de uso | Regras de acesso do `SegurancaConfig` e controllers da API (perfis do [docs/14](14-adr-usuarios-funcionarios-perfis.md)) |
| Classes | Entidades JPA de `src/main/java` (atributos, relações e enumerações) |
| Banco | Catálogo do PostgreSQL com as 16 migrations aplicadas: tabelas, colunas, chaves e índices únicos |

O modelo conceitual da primeira entrega (três entidades) está em [docs/09](09-modelo-conceitual-mer.md);
este documento mostra o sistema inteiro.

## 1. Casos de uso

Três atores, um para cada perfil de acesso. O gerente faz tudo o que o vendedor faz e mais a gestão;
o administrador faz tudo o que o gerente faz e mais a administração do sistema. Por isso cada ator só
aparece ligado ao que acrescenta, um quadro por ator.

### 1.1 Atores

```mermaid
flowchart LR
    A["«ator»<br/>Administrador"] -.->|generalização| G["«ator»<br/>Gerente"] -.->|generalização| V["«ator»<br/>Vendedor"]
    classDef ator fill:#eef2ff,stroke:#4f46e5,color:#1e1b4b
    class V,G,A ator
```

### 1.2 Vendedor

```mermaid
flowchart LR
    V["«ator»<br/>Vendedor"]
    subgraph SIS["Sistema AutoSystem"]
        direction TB
        UC01(["Entrar e sair do sistema"])
        UC02(["Alterar os próprios dados e a senha"])
        UC03(["Consultar veículos"])
        UC04(["Consultar, cadastrar e editar cliente"])
        UC05(["Registrar venda"])
        UC05a(["Cadastrar o cliente na venda"])
        UC05b(["Contratar financiamento na venda"])
        UC05c(["Lançar entrada no caixa e comissão"])
        UC06(["Consultar vendas"])
        UC07(["Simular e registrar financiamento"])
        UC08(["Aderir a consórcio e atualizar a cota"])
        UC09(["Consultar a visão geral"])
        UC10(["Consultar as configurações"])
    end
    V --- UC01 & UC02 & UC03 & UC04 & UC05 & UC06 & UC07 & UC08 & UC09 & UC10
    UC05a -.->|«extend»| UC05
    UC05b -.->|«extend»| UC05
    UC05 -.->|«include»| UC05c
    classDef ator fill:#eef2ff,stroke:#4f46e5,color:#1e1b4b
    class V ator
```

Leitura: `«extend»` é um passo opcional do caso de uso base (a venda pode cadastrar um cliente novo ou
contratar o financiamento junto); `«include»` é um passo que sempre acontece (toda venda lança a
entrada no caixa e a comissão a pagar, na mesma transação).

### 1.3 Gerente (além do que o vendedor faz)

```mermaid
flowchart LR
    G["«ator»<br/>Gerente"]
    subgraph SIS["Sistema AutoSystem: gestão"]
        direction TB
        UC11(["Cadastrar, editar e excluir veículo"])
        UC12(["Registrar parcela e mudar status do financiamento"])
        UC13(["Excluir cota de consórcio"])
        UC14(["Gerenciar lançamentos financeiros"])
        UC15(["Acompanhar o caixa"])
        UC16(["Consultar e pagar comissões"])
        UC17(["Consultar relatórios"])
        UC18(["Gerenciar funcionários"])
        UC19(["Gerenciar o acesso de funcionário"])
    end
    G --- UC11 & UC12 & UC13 & UC14 & UC15 & UC16 & UC17 & UC18 & UC19
    classDef ator fill:#eef2ff,stroke:#4f46e5,color:#1e1b4b
    class G ator
```

### 1.4 Administrador (além do que o gerente faz)

```mermaid
flowchart LR
    A["«ator»<br/>Administrador"]
    subgraph SIS["Sistema AutoSystem: administração"]
        direction TB
        UC20(["Consultar usuários"])
        UC21(["Alterar as configurações da concessionária"])
    end
    A --- UC20 & UC21
    classDef ator fill:#eef2ff,stroke:#4f46e5,color:#1e1b4b
    class A ator
```

Regras por perfil que o diagrama não mostra: o vendedor registra venda, financiamento e consórcio
sempre em nome próprio, e nas consultas de vendas, financiamentos, consórcios e indicadores vê só os
próprios registros (o estoque é o da loja inteira). O gerente não cria nem altera conta de
administrador.

### 1.5 Casos de uso × perfis × rotas

| Caso de uso | Vendedor | Gerente | Admin | Rotas da API |
|---|:-:|:-:|:-:|---|
| Entrar e sair do sistema | ✓ | ✓ | ✓ | `POST /api/auth/login`, `POST /api/auth/logout`, `GET /api/auth/eu` |
| Alterar os próprios dados e a senha | ✓ | ✓ | ✓ | `PUT /api/auth/conta`, `PUT /api/auth/senha` |
| Consultar veículos | ✓ | ✓ | ✓ | `GET /api/veiculos`, `/marcas`, `/vendaveis`, `/{id}` |
| Consultar, cadastrar e editar cliente | ✓ | ✓ | ✓ | `GET`, `POST /api/clientes`, `GET`, `PUT /api/clientes/{id}` |
| Registrar venda (com cliente novo ou financiamento novo) | ✓ | ✓ | ✓ | `POST /api/vendas`, `POST /api/vendas/com-financiamento`, `GET /api/funcionarios/vendedores-ativos` |
| Consultar vendas | ✓ | ✓ | ✓ | `GET /api/vendas`, `/{id}` |
| Simular e registrar financiamento | ✓ | ✓ | ✓ | `POST /api/financiamentos/simular`, `GET`, `POST /api/financiamentos` |
| Aderir a consórcio e atualizar a cota | ✓ | ✓ | ✓ | `GET /api/consorcios/grupos`, `GET`, `POST /api/consorcios`, `PUT /api/consorcios/{id}` |
| Consultar a visão geral | ✓ | ✓ | ✓ | `GET /api/indicadores`, `/faturamento-mensal`, `/estoque-por-marca` |
| Consultar as configurações | ✓ | ✓ | ✓ | `GET /api/configuracoes` |
| Cadastrar, editar e excluir veículo | | ✓ | ✓ | `POST /api/veiculos`, `PUT`, `DELETE /api/veiculos/{id}` |
| Registrar parcela e mudar status do financiamento | | ✓ | ✓ | `PATCH /api/financiamentos/{id}/parcela`, `/status` |
| Excluir cota de consórcio | | ✓ | ✓ | `DELETE /api/consorcios/{id}` |
| Gerenciar lançamentos financeiros | | ✓ | ✓ | `GET`, `POST /api/lancamentos`, `PUT`, `DELETE /api/lancamentos/{id}`, `PATCH .../quitar` |
| Acompanhar o caixa | | ✓ | ✓ | `GET /api/financeiro/resumo`, `/fluxo-mensal`, `/saidas-por-categoria` |
| Consultar e pagar comissões | | ✓ | ✓ | `GET /api/comissoes`, `POST /api/comissoes/pagar` |
| Consultar relatórios | | ✓ | ✓ | `GET /api/relatorios` |
| Gerenciar funcionários | | ✓ | ✓ | `GET`, `POST /api/funcionarios`, `PUT /api/funcionarios/{id}` |
| Gerenciar o acesso de funcionário | | ✓ | ✓ | `POST`, `PUT /api/funcionarios/{id}/acesso`, `PUT .../acesso/senha` |
| Consultar usuários | | | ✓ | `GET /api/usuarios`, `/{id}` |
| Alterar as configurações da concessionária | | | ✓ | `PUT /api/configuracoes` |
