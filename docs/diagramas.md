# Diagramas: casos de uso, classes e banco

Três visões do AutoSystem como ele está na `main` (migrations até a V16): quem usa o sistema e para
quê, como o domínio está modelado em Java e como os dados ficam no PostgreSQL.

Os diagramas são escritos em Mermaid: o GitHub os desenha direto nesta página, e as mesmas figuras
estão em `docs/assets/` (`diagrama-casos-de-uso-*.png`, `diagrama-classes.png`, `diagrama-banco.png`)
para usar na apresentação. Cada um saiu do próprio código:

| Diagrama | Fonte |
|---|---|
| Casos de uso | Regras de acesso do `SegurancaConfig` e controllers da API (perfis do [ADR 0002](adr/0002-usuarios-funcionarios-e-perfis.md)) |
| Classes | Entidades JPA de `src/main/java` (atributos, relações e enumerações) |
| Banco | Catálogo do PostgreSQL com as 16 migrations aplicadas: tabelas, colunas, chaves e índices únicos |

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

## 2. Classes

### 2.1 Entidades e relações

As entidades persistidas e como se ligam. As associações são navegáveis do lado "muitos" para o lado
"um", que é quem carrega a chave estrangeira (`@ManyToOne` e `@OneToOne`, sempre `LAZY`); o domínio não
tem coleções `@OneToMany`. A multiplicidade se lê ao lado de cada classe: uma venda tem exatamente um
cliente, e um cliente tem de zero a muitas vendas. A herança da `BaseEntity` está no quadro seguinte,
para não cruzar o desenho.

```mermaid
classDiagram
    direction LR

    class Veiculo {
        Long id
        String marca
        String modelo
        Integer ano
        String cor
        Integer quilometragem
        BigDecimal preco
        String placa
        StatusVeiculo status
        String versao
        Combustivel combustivel
        Cambio cambio
    }
    class Cliente {
        Long id
        String nome
        String cpf
        String telefone
        String email
    }
    class Funcionario {
        Long id
        String nome
        String cpf
        String telefone
        String email
        Cargo cargo
        BigDecimal comissao
        StatusFuncionario status
        LocalDate dataAdmissao
    }
    class Usuario {
        Long id
        String nome
        String email
        String senha
        Perfil perfil
        Boolean ativo
        Long funcionarioId
    }
    class Venda {
        Long id
        BigDecimal valorVenda
        LocalDate dataVenda
        FormaPagamentoVenda formaPagamento
        Instant criadoEm
    }
    class Financiamento {
        Long id
        String banco
        BigDecimal valorVeiculo
        BigDecimal entrada
        BigDecimal valorFinanciado
        int parcelas
        BigDecimal taxaMensal
        BigDecimal valorParcela
        BigDecimal valorTotalFinanciamento
        LocalDate inicio
        int parcelasPagas
        StatusFinanciamento status
    }
    class Consorcio {
        Long id
        int numeroCota
        String administradora
        BigDecimal valorCarta
        BigDecimal taxaAdministracao
        BigDecimal fundoReserva
        BigDecimal seguro
        BigDecimal valorTotalPlano
        int parcelas
        BigDecimal valorParcela
        LocalDate dataAdesao
        StatusConsorcio status
        TipoLance tipoLance
        BigDecimal valorLance
        BigDecimal percentualLance
    }
    class GrupoConsorcio {
        String codigo
        String descricao
        BigDecimal limiteCarta
        BigDecimal taxaAdministracao
        BigDecimal fundoReserva
        BigDecimal seguro
        BigDecimal lanceFixoPercentual
        BigDecimal lanceEmbutidoMaximo
    }
    class Lancamento {
        Long id
        TipoLancamento tipo
        CategoriaLancamento categoria
        String descricao
        BigDecimal valor
        LocalDate vencimento
        LocalDate pagoEm
        StatusLancamento status
        FormaPagamento forma
        Long vendaId
        Long veiculoId
        Long vendedorId
    }
    class Configuracao {
        Long id
        String nome
        String cnpj
        BigDecimal comissaoPadrao
        BigDecimal limiteDesconto
        Integer diaPagamentoComissao
        Integer prazoPrimeiraParcela
        BigDecimal comissaoMaxima
        Integer vendaDiasRetroativos
        BigDecimal vendaAcrescimoMaximo
        BigDecimal lanceFixoMinimo
        BigDecimal lanceFixoMaximo
        BigDecimal lanceEmbutidoMaximo
    }

    Venda "0..*" --> "1" Cliente : cliente
    Venda "0..1" --> "1" Veiculo : veiculo
    Venda "0..*" --> "1" Funcionario : vendedor
    Venda "0..1" --> "0..1" Financiamento : financiamento
    Venda "0..1" --> "0..1" Consorcio : consorcio
    Financiamento "0..*" --> "1" Cliente : cliente
    Financiamento "0..*" --> "1" Veiculo : veiculo
    Financiamento "0..*" --> "0..1" Funcionario : vendedor
    Consorcio "0..*" --> "1" Cliente : cliente
    Consorcio "0..*" --> "1" GrupoConsorcio : grupo
    Consorcio "0..*" --> "0..1" Funcionario : vendedor
    Consorcio "0..*" --> "0..1" Veiculo : veiculo
    Lancamento ..> Venda : vendaId
    Lancamento ..> Veiculo : veiculoId
    Lancamento ..> Funcionario : vendedorId
    Usuario ..> Funcionario : funcionarioId
```

Observações:

- **`BaseEntity`** (`@MappedSuperclass`) dá a auditoria: quando (`criadoEm`, `atualizadoEm`) e quem
  (`criadoPor`, `atualizadoPor`, o id do usuário logado). `Venda` não herda dela porque é só de
  inclusão (tem apenas `criadoEm`), e `GrupoConsorcio` é dado de referência semeado pela migration,
  com chave natural (`codigo`).
- **Referência por id (linhas tracejadas).** `Lancamento` e `Usuario` guardam o id da venda, do veículo
  e do funcionário em vez de uma associação JPA: o lançamento é lido sozinho, sem carregar a venda, e
  o usuário (a credencial) fica separado da pessoa funcionária ([ADR 0002](adr/0002-usuarios-funcionarios-e-perfis.md)).
  No banco, essas colunas têm chave estrangeira do mesmo jeito.
- **Uma venda por veículo, por financiamento e por consórcio**: daí o `0..1` do lado da venda nessas
  três associações.
- **`Configuracao`** tem uma linha só: os limites e padrões da loja.
- Atributos, não métodos: as entidades só têm getters e setters; as regras ficam nos services.

### 2.2 Herança: a auditoria da `BaseEntity`

```mermaid
classDiagram
    direction TB
    class BaseEntity {
        <<abstract>>
        Instant criadoEm
        Instant atualizadoEm
        Long criadoPor
        Long atualizadoPor
    }
    BaseEntity <|-- Veiculo
    BaseEntity <|-- Cliente
    BaseEntity <|-- Funcionario
    BaseEntity <|-- Usuario
    BaseEntity <|-- Financiamento
    BaseEntity <|-- Consorcio
    BaseEntity <|-- Lancamento
    BaseEntity <|-- Configuracao
```

### 2.3 Enumerações

Valores gravados em minúsculas no banco (`VARCHAR` com `CHECK`) e no JSON, iguais aos do front.

```mermaid
classDiagram
    direction LR
    class StatusVeiculo { <<enumeration>> disponivel reservado vendido }
    class Combustivel { <<enumeration>> gasolina etanol flex diesel hibrido eletrico }
    class Cambio { <<enumeration>> manual automatico automatizado cvt }
    class Cargo { <<enumeration>> gerente vendedor financeiro administrativo mecanico }
    class StatusFuncionario { <<enumeration>> ativo inativo }
    class Perfil { <<enumeration>> admin gerente vendedor }
    class FormaPagamentoVenda { <<enumeration>> avista financiamento consorcio }
    class StatusFinanciamento { <<enumeration>> em_analise aprovado ativo quitado cancelado }
    class StatusConsorcio { <<enumeration>> em_analise ativo contemplado cancelado encerrado }
    class TipoLance { <<enumeration>> sem_lance livre fixo embutido }
    class TipoLancamento { <<enumeration>> entrada saida }
    class StatusLancamento { <<enumeration>> pago pendente }
    class CategoriaLancamento { <<enumeration>> venda compra_veiculo comissao despesa_fixa oficina marketing impostos financiamento outros }
    class FormaPagamento { <<enumeration>> pix transferencia boleto cartao dinheiro financiamento consorcio }
```

### 2.4 Camadas: o exemplo de vendas

Todo módulo segue as mesmas camadas: o controller recebe e devolve DTOs (records), o service aplica as
regras dentro da transação e o repository conversa com o banco. Vendas é o módulo que mais colabora
com os outros, porque uma venda grava a venda, muda o veículo, lança o caixa e a comissão e pode criar
cliente e financiamento na mesma transação.

```mermaid
classDiagram
    direction LR
    class VendaController {
        <<RestController /api/vendas>>
        listar(de, ate) List~VendaResponse~
        buscarPorId(id) VendaDetalheResponse
        registrar(VendaRequest) VendaRegistradaResponse
        registrarComFinanciamento(VendaComFinanciamentoRequest) VendaRegistradaResponse
    }
    class VendaService {
        <<Service, Transactional>>
        listar(de, ate) List~VendaResponse~
        buscarPorId(id) VendaDetalheResponse
        registrar(VendaRequest) VendaRegistradaResponse
        registrarComFinanciamento(VendaComFinanciamentoRequest) VendaRegistradaResponse
    }
    class VendaRepository {
        <<interface JpaRepository~Venda, Long~>>
        findByDataVendaBetweenOrderByDataVendaDescIdDesc(de, ate)
        findByVendedorIdOrderByDataVendaDescIdDesc(vendedorId)
        findByVeiculoId(veiculoId)
    }
    class ClienteService
    class FinanciamentoService
    class LancamentoService
    class IndicadorService
    class ConfiguracaoService

    VendaController --> VendaService
    VendaService --> VendaRepository
    VendaService --> ClienteService : cliente novo na venda
    VendaService --> FinanciamentoService : financiamento novo na venda
    VendaService --> LancamentoService : entrada no caixa e comissão
    VendaService --> IndicadorService : indicadores na resposta
    VendaService --> ConfiguracaoService : limites de desconto e data
    VendaRepository ..> Venda
```

## 3. Modelagem do banco

Gerado do catálogo do PostgreSQL depois das 16 migrations. Notação pé de galinha: `||` exatamente
um, `|o` zero ou um, `o{` zero ou muitos. O lado "um" é obrigatório quando a chave estrangeira é
`NOT NULL`, e o lado "zero ou um" do filho vem de um índice único na coluna.

```mermaid
erDiagram
    clientes ||--o{ consorcios : "adere"
    clientes ||--o{ financiamentos : "contrata"
    clientes ||--o{ vendas : "realiza"
    consorcio_grupos ||--o{ consorcios : "agrupa"
    consorcios |o--o| vendas : "paga"
    financiamentos |o--o| vendas : "paga"
    funcionarios |o--o{ consorcios : "vende"
    funcionarios |o--o{ financiamentos : "intermedeia"
    funcionarios |o--o{ lancamentos : "comissiona"
    funcionarios |o--o| usuarios : "acessa como"
    funcionarios ||--o{ vendas : "vende"
    veiculos |o--o{ consorcios : "contempla"
    veiculos ||--o{ financiamentos : "financia"
    veiculos |o--o{ lancamentos : "refere-se a"
    veiculos ||--o| vendas : "vendido em"
    vendas |o--o{ lancamentos : "gera"
    clientes {
        bigint id PK
        varchar_100 nome
        varchar_11 cpf UK
        varchar_20 telefone
        varchar_100 email "nulo"
        timestamptz criado_em
        timestamptz atualizado_em
        bigint criado_por "nulo"
        bigint atualizado_por "nulo"
    }
    configuracoes {
        bigint id PK
        varchar_120 nome
        varchar_18 cnpj "nulo"
        varchar_20 telefone "nulo"
        varchar_100 email "nulo"
        varchar_80 cidade "nulo"
        varchar_2 uf "nulo"
        numeric_5_2 comissao_padrao
        numeric_5_2 limite_desconto
        int dia_pagamento_comissao
        int prazo_primeira_parcela
        timestamptz criado_em
        timestamptz atualizado_em
        bigint criado_por "nulo"
        bigint atualizado_por "nulo"
        numeric_5_2 comissao_maxima
        int venda_dias_retroativos
        numeric_5_2 venda_acrescimo_maximo
        numeric_5_2 lance_fixo_minimo
        numeric_5_2 lance_fixo_maximo
        numeric_5_2 lance_embutido_maximo
    }
    consorcio_grupos {
        varchar_20 codigo PK
        varchar_100 descricao
        numeric_12_2 limite_carta
        numeric_5_2 taxa_administracao
        numeric_5_2 fundo_reserva
        numeric_5_2 seguro
        numeric_5_2 lance_fixo_percentual
        numeric_5_2 lance_embutido_maximo
    }
    consorcios {
        bigint id PK
        int numero_cota UK
        bigint cliente_id FK
        bigint vendedor_id FK "nulo"
        varchar_80 administradora
        varchar_20 grupo FK
        numeric_12_2 valor_carta
        numeric_5_2 taxa_administracao
        numeric_5_2 fundo_reserva
        numeric_5_2 seguro
        numeric_12_2 valor_total_plano
        int parcelas
        numeric_12_2 valor_parcela
        date data_adesao
        varchar_12 status
        varchar_10 tipo_lance
        numeric_12_2 valor_lance "nulo"
        bigint veiculo_id FK "nulo"
        timestamptz criado_em
        timestamptz atualizado_em
        bigint criado_por "nulo"
        bigint atualizado_por "nulo"
        numeric_5_2 percentual_lance "nulo"
    }
    financiamentos {
        bigint id PK
        bigint cliente_id FK
        bigint veiculo_id FK "um contrato nao cancelado por veiculo"
        bigint vendedor_id FK "nulo"
        varchar_60 banco
        numeric_12_2 valor_veiculo
        numeric_12_2 entrada
        numeric_12_2 valor_financiado
        int parcelas
        numeric_7_6 taxa_mensal
        numeric_12_2 valor_parcela
        numeric_14_2 valor_total_financiamento
        date inicio
        int parcelas_pagas
        varchar_12 status
        timestamptz criado_em
        timestamptz atualizado_em
        bigint criado_por "nulo"
        bigint atualizado_por "nulo"
    }
    funcionarios {
        bigint id PK
        varchar_100 nome
        varchar_11 cpf UK
        varchar_20 telefone
        varchar_150 email "nulo"
        varchar_20 cargo
        numeric_5_2 comissao
        varchar_10 status
        date data_admissao
        timestamptz criado_em
        timestamptz atualizado_em
        bigint criado_por "nulo"
        bigint atualizado_por "nulo"
    }
    lancamentos {
        bigint id PK
        varchar_10 tipo
        varchar_20 categoria
        varchar_200 descricao
        numeric_12_2 valor
        date vencimento
        date pago_em "nulo"
        varchar_10 status
        varchar_20 forma "nulo"
        bigint venda_id FK "nulo"
        bigint veiculo_id FK "nulo"
        bigint vendedor_id FK "nulo"
        timestamptz criado_em
        timestamptz atualizado_em
        bigint criado_por "nulo"
        bigint atualizado_por "nulo"
    }
    usuarios {
        bigint id PK
        varchar_100 nome
        varchar_150 email UK
        varchar_100 senha
        varchar_20 perfil
        boolean ativo
        timestamptz criado_em
        timestamptz atualizado_em
        bigint funcionario_id FK, UK "nulo"
        bigint criado_por "nulo"
        bigint atualizado_por "nulo"
    }
    veiculos {
        bigint id PK
        varchar_50 marca
        varchar_50 modelo
        int ano
        varchar_30 cor
        int quilometragem
        numeric_12_2 preco
        varchar_7 placa "nulo; unica quando informada"
        varchar_20 status
        timestamptz criado_em
        timestamptz atualizado_em
        varchar_50 versao "nulo"
        varchar_10 combustivel "nulo"
        varchar_12 cambio "nulo"
        bigint criado_por "nulo"
        bigint atualizado_por "nulo"
    }
    vendas {
        bigint id PK
        bigint veiculo_id FK, UK
        bigint cliente_id FK
        numeric_12_2 valor_venda
        date data_venda
        timestamptz criado_em
        bigint vendedor_id FK
        varchar_13 forma_pagamento
        bigint financiamento_id FK, UK "nulo"
        bigint consorcio_id FK, UK "nulo"
    }
```

Restrições que sustentam as regras de negócio:

- **Unicidade**: uma venda por veículo, por financiamento e por consórcio (`venda_unica_por_*`); CPF
  único em clientes e em funcionários; e-mail único em usuários; um usuário por funcionário; número de
  cota único; placa única quando informada; um contrato de financiamento não cancelado por veículo
  (índice parcial).
- **Exclusão**: `RESTRICT` onde apagar perderia histórico (cliente, veículo, vendedor, financiamento e
  consórcio de uma venda; cliente e veículo de um financiamento; cliente de um consórcio; funcionário de
  um usuário). `SET NULL` nas referências opcionais (veículo e vendedor de lançamentos e consórcios,
  venda de um lançamento).
- **Enumerações** são `VARCHAR` com `CHECK` nos mesmos valores da seção 2.2; dinheiro é
  `NUMERIC(12,2)`, percentuais `NUMERIC(5,2)` e a taxa mensal `NUMERIC(7,6)`.
- **Auditoria**: `criado_em`/`atualizado_em` (`TIMESTAMPTZ`) em todas as tabelas com `BaseEntity`, e
  `criado_por`/`atualizado_por` sem chave estrangeira, de propósito (V7): os testes limpam `usuarios`
  com `TRUNCATE ... CASCADE`, e uma chave ali apagaria junto os registros de negócio.
- **Tabelas de referência**: `configuracoes` (uma linha, criada pela migration) e `consorcio_grupos`
  (os cinco grupos, semeados pela migration).

## 4. Complemento V17: reservas de veículo

As figuras acima e os PNGs registram a V16. A V17 acrescenta as relações abaixo,
conforme `V17__reservas_de_veiculo.sql` e a entidade `Reserva`.

Vendedor, gerente e administrador podem criar, consultar e cancelar reservas pelas rotas
`GET /api/reservas`, `POST /api/reservas`, `POST /api/reservas/{id}/cancelar` e
`GET /api/veiculos/{id}/reserva`. O vendedor acessa somente as próprias reservas.
A tela de estoque cria e cancela reservas, e a venda de um veículo reservado só aceita o cliente da reserva.

```mermaid
classDiagram
    BaseEntity <|-- Reserva
    Veiculo "1" <-- "0..*" Reserva : veiculo
    Cliente "1" <-- "0..*" Reserva : cliente
    Funcionario "1" <-- "0..*" Reserva : vendedor
    class Reserva {
        Long id
        BigDecimal valorSinal
        LocalDate validaAte
        StatusReserva status
        String motivoCancelamento
    }
    class StatusReserva {
        <<enumeration>>
        ATIVA
        CONVERTIDA
        CANCELADA
        EXPIRADA
    }
    Reserva --> StatusReserva
```

```mermaid
erDiagram
    veiculos ||--o{ reservas : veiculo_id
    clientes ||--o{ reservas : cliente_id
    funcionarios ||--o{ reservas : vendedor_id
    reservas {
        BIGINT id PK
        BIGINT veiculo_id FK
        BIGINT cliente_id FK
        BIGINT vendedor_id FK
        NUMERIC valor_sinal
        DATE valida_ate
        VARCHAR status
        VARCHAR motivo_cancelamento "opcional"
        TIMESTAMPTZ criado_em
        TIMESTAMPTZ atualizado_em
        BIGINT criado_por "opcional, sem FK"
        BIGINT atualizado_por "opcional, sem FK"
    }
```

Os três vínculos são obrigatórios. Excluir um veículo remove seu histórico de reservas
(`CASCADE`); cliente e vendedor usam `RESTRICT`. O índice único parcial permite apenas uma
reserva `ativa` por veículo, sem limitar o histórico. `valor_sinal` é positivo e
`status` aceita `ativa`, `convertida`, `cancelada` e `expirada`.
`configuracoes.prazo_reserva_dias` é obrigatório, tem padrão 7 e aceita de 1 a 30 dias.

## 5. Complemento V18: instituições parceiras e 1ª parcela

A V18 (`V18__parceiros_e_primeira_parcela.sql`) troca o texto livre de banco e administradora por
um cadastro de instituições parceiras e passa a acompanhar financiamento e consórcio só até a 1ª
parcela (regras em [Regras de negócio](regras-de-negocio.md#financiamento-e-consórcio-até-a-1ª-parcela)).

```mermaid
classDiagram
    BaseEntity <|-- Parceiro
    Parceiro "1" <-- "0..*" Financiamento : banco
    Parceiro "1" <-- "0..*" Consorcio : administradora
    Parceiro "0..1" <-- "0..*" GrupoConsorcio : administradora
    class Parceiro {
        Long id
        String nome
        TipoParceiro tipo
        String cnpj
        boolean ativo
    }
    class TipoParceiro {
        <<enumeration>>
        BANCO
        ADMINISTRADORA
    }
    Parceiro --> TipoParceiro
```

```mermaid
erDiagram
    parceiros ||--o{ financiamentos : banco_id
    parceiros ||--o{ consorcios : administradora_id
    parceiros |o--o{ consorcio_grupos : administradora_id
    parceiros {
        BIGINT id PK
        VARCHAR nome
        VARCHAR tipo "banco ou administradora"
        VARCHAR cnpj "opcional, unico"
        BOOLEAN ativo
        TIMESTAMPTZ criado_em
        TIMESTAMPTZ atualizado_em
        BIGINT criado_por "opcional, sem FK"
        BIGINT atualizado_por "opcional, sem FK"
    }
```

O nome é único por tipo, sem diferenciar maiúsculas. Contratos e cotas guardam também a data em
que a 1ª parcela foi paga (`primeira_parcela_paga_em`), o percentual de desconto gravado na criação
(`desconto_primeira_parcela`) e o desconto concedido (`primeira_parcela_desconto`); a cota guarda o
vencimento da 1ª parcela (`vencimento_primeira_parcela`). Os status passam a ser:

| Tabela | Status |
|---|---|
| `financiamentos` | `em_analise`, `aprovado`, `aguardando_primeira_parcela`, `primeira_parcela_paga`, `cancelado` |
| `consorcios` | `em_analise`, `aguardando_primeira_parcela`, `ativo`, `contemplado`, `cancelado`, `encerrado` |

`lancamentos.categoria` ganha `subsidio`, e `configuracoes` ganha
`desconto_primeira_parcela_financiamento` e `desconto_primeira_parcela_consorcio` (0 a 10%, padrão 5%).

## 6. Como manter

Mudou uma entidade, uma rota ou uma migration? Atualize o diagrama correspondente no mesmo PR. O do
banco foi tirado do catálogo, não escrito à mão: aplicar as migrations num PostgreSQL descartável e
consultar `information_schema.columns`, as chaves estrangeiras (`referential_constraints`) e os índices
únicos (`pg_index`) dá as colunas, as relações e a multiplicidade sem depender de memória. As figuras
de `docs/assets/` saem do mesmo texto Mermaid (por exemplo, com o `mermaid-cli`).
