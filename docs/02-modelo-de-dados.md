# 02 — Modelo de dados

Este documento combina o modelo do protótipo (`frontend/src/data/store.ts`) com o esquema
implementado pelas migrations `V1` a `V8`. Quando houver diferença, a coluna "Tipo no banco"
e as observações desta página descrevem o estado atual do back-end.

## Visão geral

```
clientes ──< vendas >── veiculos
                │           │
                │           └──< lancamentos
                │
funcionarios ───┴──< vendas
      │
      └──0..1 usuarios

configuracoes (registro único da concessionária)

clientes ──< financiamentos >── veiculos   (somente no protótipo)
```

Cardinalidade real hoje: uma venda por veículo (a regra impede vender duas vezes), vários
lançamentos por venda, vários financiamentos por cliente.

## `veiculos`

`store.ts:11`

| Campo | Tipo no protótipo | Tipo no banco | Regras |
|---|---|---|---|
| `id` | number | `BIGSERIAL PK` | |
| `marca` | string | `VARCHAR(50) NOT NULL` | obrigatório, até 50 |
| `modelo` | string | `VARCHAR(50) NOT NULL` | obrigatório, até 50 |
| `ano` | number | `SMALLINT NOT NULL` | inteiro entre 1950 e ano atual + 1 |
| `cor` | string | `VARCHAR(30) NOT NULL` | obrigatório, até 30 |
| `quilometragem` | number | `INTEGER NOT NULL` | inteiro ≥ 0 |
| `preco` | number | `NUMERIC(12,2) NOT NULL` | > 0 |
| `placa` | string | `VARCHAR(7)` | opcional; quando preenchida, única e no padrão Mercosul/antigo |
| `status` | enum | `veiculo_status NOT NULL` | `disponivel` \| `reservado` \| `vendido`, padrão `disponivel` |
| `versao` | string \| null | `VARCHAR(50)` | opcional |
| `combustivel` | enum \| null | `VARCHAR(10)` | gasolina, etanol, flex, diesel, híbrido ou elétrico |
| `cambio` | enum \| null | `VARCHAR(12)` | manual, automático, automatizado ou CVT |
| `criado_em` | string yyyy-mm-dd | `TIMESTAMPTZ NOT NULL` | usado para "dias em estoque" |
| `atualizado_em` | — | `TIMESTAMPTZ NOT NULL` | atualização técnica |
| `criado_por` | — | `BIGINT NULL` | usuário que criou; nulo no seed |
| `atualizado_por` | — | `BIGINT NULL` | usuário que alterou; nulo no seed |

Observações:

- A placa é guardada **sem máscara**, só letras e números maiúsculos (`veiculo-sheet.tsx:158`).
  A formatação com hífen é só de exibição.
- O escopo previa `placa VARCHAR(8)`; o protótipo normaliza para 7 caracteres.
- `criado_em` deixou de ser um carimbo técnico e virou dado de negócio: alimenta "dias em
  estoque", o alerta de veículo parado e a ordenação padrão da listagem.

## `clientes`

`store.ts:25`

| Campo | Tipo no protótipo | Tipo no banco | Regras |
|---|---|---|---|
| `id` | number | `BIGSERIAL PK` | |
| `nome` | string | `VARCHAR(100) NOT NULL` | obrigatório, até 100 |
| `cpf` | string | `VARCHAR(14) NOT NULL UNIQUE` | com máscara no protótipo; validado com dígito verificador |
| `telefone` | string | `VARCHAR(20) NOT NULL` | mínimo 10 dígitos (com DDD) |
| `email` | string | `VARCHAR(100)` | opcional; formato validado quando preenchido |
| `criado_em` | string yyyy-mm-dd | `TIMESTAMPTZ NOT NULL` | exibido como "cliente desde" |
| `atualizado_em` | — | `TIMESTAMPTZ NOT NULL` | atualização técnica |
| `criado_por` | — | `BIGINT NULL` | usuário que criou; nulo no seed |
| `atualizado_por` | — | `BIGINT NULL` | usuário que alterou; nulo no seed |

**Decisão pendente:** o protótipo guarda o CPF formatado (`482.113.900-27`) e compara
ignorando pontuação (`store.ts:459`). No banco, guardar só os 11 dígitos e formatar na
exibição evita duplicata mascarada. Recomendado: `CHAR(11)`.

## `vendas`

`store.ts:34`

| Campo | Tipo no protótipo | Tipo no banco | Regras |
|---|---|---|---|
| `id` | number | `BIGSERIAL PK` | |
| `veiculo_id` | number | `BIGINT NOT NULL REFERENCES veiculos` | obrigatório |
| `cliente_id` | number | `BIGINT NOT NULL REFERENCES clientes` | obrigatório |
| `vendedor_id` | `vendedor` (nome) | `BIGINT NOT NULL REFERENCES funcionarios` | vínculo usado para escopo, autorização e comissão; a API devolve o nome |
| `valor_venda` | number | `NUMERIC(12,2) NOT NULL` | > 0; pode diferir do preço |
| `data_venda` | string yyyy-mm-dd | `DATE NOT NULL` | não pode ser futura |
| `forma_pagamento` | `avista` \| `financiamento` \| `consorcio` | `VARCHAR(13) NOT NULL` + `CHECK` | |
| `financiamento_id` | number \| null | `BIGINT UNIQUE REFERENCES financiamentos` | só quando a forma é financiamento |
| `consorcio_id` | number \| null | `BIGINT UNIQUE REFERENCES consorcios` | só quando a forma é consórcio |
| `criado_em` | — | `TIMESTAMPTZ NOT NULL` | data técnica da inclusão |

`vendedor_id` aponta para `funcionarios`, não para `usuarios`. O funcionário é a entidade de
negócio; a conta em `usuarios` é uma credencial opcional. A antiga coluna textual `vendedor` saiu
na V11, depois de migrar o dado para `vendedor_id` pelo nome. A constraint `venda_forma_coerente`
garante que a forma e os vínculos batem (à vista sem nenhum, financiamento só com contrato,
consórcio só com cota).

## `funcionarios`

Implementada na migration `V5`.

| Campo | Tipo no banco | Regras |
|---|---|---|
| `id` | `BIGSERIAL PK` | |
| `nome` | `VARCHAR(100) NOT NULL` | obrigatório |
| `cpf` | `VARCHAR(11) NOT NULL UNIQUE` | somente dígitos |
| `telefone` | `VARCHAR(20) NOT NULL` | obrigatório |
| `email` | `VARCHAR(150)` | opcional |
| `cargo` | `VARCHAR(20) NOT NULL` | gerente, vendedor, financeiro, administrativo ou mecânico |
| `comissao` | `NUMERIC(5,2) NOT NULL` | percentual maior ou igual a zero |
| `status` | `VARCHAR(10) NOT NULL` | ativo ou inativo |
| `data_admissao` | `DATE NOT NULL` | |
| `criado_em` / `atualizado_em` | `TIMESTAMPTZ NOT NULL` | auditoria de data |
| `criado_por` / `atualizado_por` | `BIGINT NULL` | auditoria de usuário; nulo no seed |

## `usuarios`

`usuarios` guarda a credencial e o perfil de acesso. Um funcionário pode ter no máximo uma
conta; um usuário pode não estar ligado a funcionário, como o administrador do sistema.

| Campo | Tipo no banco | Regras |
|---|---|---|
| `id` | `BIGSERIAL PK` | |
| `nome` | `VARCHAR(100) NOT NULL` | nome exibido na sessão |
| `email` | `VARCHAR(150) NOT NULL UNIQUE` | login sem diferenciar maiúsculas |
| `senha` | `VARCHAR(100) NOT NULL` | hash BCrypt; nunca sai na API |
| `perfil` | `VARCHAR(20) NOT NULL` | ADMIN, GERENTE ou VENDEDOR |
| `ativo` | `BOOLEAN NOT NULL` | conta inativa não autentica |
| `funcionario_id` | `BIGINT UNIQUE REFERENCES funcionarios` | opcional; relação 0..1 ↔ 0..1 |
| `criado_em` / `atualizado_em` | `TIMESTAMPTZ NOT NULL` | auditoria de data |
| `criado_por` / `atualizado_por` | `BIGINT NULL` | auditoria de usuário; nulo no seed |

## `configuracoes`

Registro único com as configurações da concessionária, criado na migration `V4`.

| Campo | Tipo no banco | Regras |
|---|---|---|
| `id` | `BIGSERIAL PK` | existe um único registro |
| `nome` | `VARCHAR(120) NOT NULL` | nome da concessionária |
| `cnpj`, `telefone`, `email`, `cidade`, `uf` | texto | dados opcionais da loja |
| `comissao_padrao` | `NUMERIC(5,2) NOT NULL` | padrão 1,50% |
| `limite_desconto` | `NUMERIC(5,2) NOT NULL` | padrão 10% |
| `dia_pagamento_comissao` | `INTEGER NOT NULL` | dia em que vence a comissão da venda (padrão 31 = último dia do mês) |
| `prazo_primeira_parcela` | `INTEGER NOT NULL` | prazo em dias; a primeira parcela do financiamento fica depois de hoje e até este prazo |
| `comissao_maxima` | `NUMERIC(5,2) NOT NULL` | `V13`: teto da comissão do vendedor, padrão 10% |
| `venda_dias_retroativos` | `INTEGER NOT NULL` | `V13`: dias atrás que a data da venda pode estar, padrão 30 (0 a 365) |
| `venda_acrescimo_maximo` | `NUMERIC(5,2) NOT NULL` | `V13`: % que o valor da venda pode passar do preço do veículo, padrão 20% |
| `lance_fixo_minimo` / `lance_fixo_maximo` | `NUMERIC(5,2) NOT NULL` | `V13`: faixa do lance fixo sobre a carta, padrão 20% a 30%; mínimo ≤ máximo |
| `lance_embutido_maximo` | `NUMERIC(5,2) NOT NULL` | `V13`: teto do lance embutido sobre a carta, padrão 30% |
| `criado_em` / `atualizado_em` | `TIMESTAMPTZ NOT NULL` | auditoria de data |
| `criado_por` / `atualizado_por` | `BIGINT NULL` | auditoria de usuário; nulo no seed |

## `lancamentos` — fora do escopo aprovado

`store.ts:61`

| Campo | Tipo no protótipo | Tipo no banco | Regras |
|---|---|---|---|
| `id` | number | `BIGSERIAL PK` | |
| `tipo` | enum | `lancamento_tipo NOT NULL` | `entrada` \| `saida` |
| `categoria` | enum | `lancamento_categoria NOT NULL` | 9 valores (abaixo) |
| `descricao` | string | `VARCHAR(200) NOT NULL` | obrigatório |
| `valor` | number | `NUMERIC(12,2) NOT NULL` | > 0 (o sinal vem do `tipo`) |
| `data` | string yyyy-mm-dd | `DATE NOT NULL` | competência quando pendente, pagamento quando pago |
| `status` | enum | `lancamento_status NOT NULL` | `pago` \| `pendente` |
| `forma` | enum \| null | `forma_pagamento` | obrigatória quando `status = pago` |
| `venda_id` | number \| null | `BIGINT REFERENCES vendas` | quando preenchido, o lançamento é derivado e imutável |
| `veiculo_id` | number \| null | `BIGINT REFERENCES veiculos` | vincula custo de aquisição, oficina etc. |
| `vendedor` | string \| null | derivado de `vendedor_id` | nome devolvido pela API nas comissões |
| `vendedor_id` | number \| null | `BIGINT REFERENCES funcionarios` | vendedor da comissão |
| `criado_em` / `atualizado_em` | — | `TIMESTAMPTZ NOT NULL` | auditoria de data |
| `criado_por` / `atualizado_por` | — | `BIGINT NULL` | auditoria de usuário; nulo no seed |

O campo `data` acumula dois significados (vencimento e data de pagamento). Funciona no
protótipo, mas no banco convém separar: `vencimento DATE NOT NULL` + `pago_em DATE NULL`.
"Atrasado" deixa de ser derivado de um campo ambíguo.

## `financiamentos` — fora do escopo aprovado

`store.ts:77`

| Campo | Tipo no protótipo | Tipo no banco | Regras |
|---|---|---|---|
| `id` | number | `BIGSERIAL PK` | |
| `cliente_id` | number | `BIGINT NOT NULL REFERENCES clientes` | |
| `veiculo_id` | number | `BIGINT NOT NULL REFERENCES veiculos` | |
| `banco` | string | `VARCHAR(60) NOT NULL` | lista fixa de 6 no protótipo |
| `valor_financiado` | number | `NUMERIC(12,2) NOT NULL` | valor − entrada |
| `entrada` | number | `NUMERIC(12,2) NOT NULL` | ≥ 0 e menor que o valor |
| `parcelas` | number | `SMALLINT NOT NULL` | 12, 24, 36, 48 ou 60 |
| `taxa_mensal` | number | `NUMERIC(6,5) NOT NULL` | fração: 0,0189 = 1,89 % a.m. |
| `valor_parcela` | number | `NUMERIC(12,2) NOT NULL` | calculado pela Tabela Price |
| `inicio` | string yyyy-mm-dd | `DATE NOT NULL` | primeira parcela |
| `parcelas_pagas` | number | `SMALLINT NOT NULL` | contador, começa em 0 |

`parcelas_pagas` como contador é a simplificação mais frágil do modelo: não guarda quando
cada parcela foi paga, nem permite atraso parcial ou pagamento fora de ordem. Se
financiamento entrar no produto real, vira tabela `parcelas` (uma linha por parcela, com
vencimento, valor, pago_em). O contador serve só para o protótipo.

## Enumerações

| Enum | Valores | Onde |
|---|---|---|
| `veiculo_status` | `disponivel`, `reservado`, `vendido` | `store.ts:9` |
| `lancamento_tipo` | `entrada`, `saida` | `store.ts:47` |
| `lancamento_status` | `pago`, `pendente` | `store.ts:48` |
| `lancamento_categoria` | `venda`, `compra_veiculo`, `comissao`, `despesa_fixa`, `oficina`, `marketing`, `impostos`, `financiamento`, `outros` | `store.ts:49` |
| `forma_pagamento` | `pix`, `transferencia`, `boleto`, `cartao`, `dinheiro`, `financiamento` | `store.ts:59` |

Categorias válidas dependem do tipo (`lancamento-dialog.tsx:60`):

- **entrada**: venda, oficina, financiamento, outros
- **saída**: compra_veiculo, comissao, despesa_fixa, oficina, marketing, impostos, outros

Essa restrição hoje só existe na tela. No banco vira `CHECK` ou fica na camada de serviço.

## Dinheiro: o ponto que não pode passar batido

O protótipo guarda valores como `number` — ponto flutuante IEEE 754. Isso é aceitável para
uma tela, mas em banco de dados produz erro de centavo em soma e comparação.

No banco: `NUMERIC(12,2)` (ou `DECIMAL(12,2)`). Na aplicação: tipo decimal da linguagem
(`BigDecimal` em Java, `decimal` em C#, `Decimal`/`bcmath` em PHP, biblioteca decimal em
Node). Nunca `float`/`double`.

`NUMERIC(12,2)` comporta até R$ 9.999.999.999,99 — folgado para o negócio.

## Índices sugeridos

Derivados dos filtros e ordenações que as telas já usam:

```sql
-- Estoque: filtro por status e ordenação por dias em estoque
CREATE INDEX idx_veiculos_status      ON veiculos (status);
CREATE INDEX idx_veiculos_criado_em   ON veiculos (criado_em);
CREATE INDEX idx_veiculos_marca       ON veiculos (marca);
CREATE INDEX idx_veiculos_preco       ON veiculos (preco);

-- Placa única só quando preenchida
CREATE UNIQUE INDEX idx_veiculos_placa ON veiculos (placa) WHERE placa IS NOT NULL AND placa <> '';

-- Busca por marca/modelo/placa
CREATE INDEX idx_veiculos_busca ON veiculos
  USING gin (to_tsvector('portuguese', marca || ' ' || modelo || ' ' || coalesce(placa,'')));

-- Vendas: histórico por período e indicadores do mês
CREATE INDEX idx_vendas_data        ON vendas (data_venda DESC);
CREATE INDEX idx_vendas_veiculo     ON vendas (veiculo_id);
CREATE INDEX idx_vendas_cliente     ON vendas (cliente_id);
CREATE INDEX idx_vendas_vendedor    ON vendas (vendedor_id);

-- Clientes
CREATE UNIQUE INDEX idx_clientes_cpf ON clientes (cpf);

-- Financeiro
CREATE INDEX idx_lancamentos_vencimento ON lancamentos (vencimento);
CREATE INDEX idx_lancamentos_pago_em    ON lancamentos (pago_em);
CREATE INDEX idx_lancamentos_status     ON lancamentos (status);
CREATE INDEX idx_lancamentos_categoria  ON lancamentos (categoria);
```

Com o volume de uma revenda pequena (dezenas a poucas centenas de veículos), quase nada
disso é gargalo. A lista existe para não esquecer a **unicidade parcial da placa**, que é
regra de negócio e não otimização.

## DDL implementado (PostgreSQL)

As migrations são a fonte única do DDL executável. Esta divisão evita que uma cópia extensa de
SQL fique desatualizada novamente:

| Migration | Alteração principal |
|---|---|
| `V1__criar_tabelas.sql` | veículos, clientes e vendas |
| `V2__criar_usuarios.sql` | usuários e perfis |
| `V3__veiculo_versao_combustivel_cambio.sql` | versão, combustível e câmbio do veículo |
| `V4__configuracoes.sql` | configuração única da concessionária |
| `V5__funcionarios.sql` | funcionários e `vendas.vendedor_id → funcionarios.id` |
| `V6__usuarios_funcionario.sql` | `usuarios.funcionario_id`, único e opcional |
| `V7__auditoria_criado_por.sql` | `criado_por` e `atualizado_por` nas tabelas mutáveis |
| `V8__lancamentos.sql` | lançamentos financeiros e seus índices |
| `V9__financiamentos.sql` | contratos de financiamento (Tabela Price) |
| `V10__consorcios.sql` | grupos e cotas de consórcio |
| `V11__vendas_completas.sql` | vendas só com `vendedor_id` (texto migrado e removido), `forma_pagamento`, `financiamento_id` e `consorcio_id` |
| `V12__consorcio_lance_fixo_embutido.sql` | `consorcio_grupos` ganha `lance_fixo_percentual` e `lance_embutido_maximo` (em %); `consorcios.tipo_lance` passa a aceitar `embutido` |
| `V13__configuracoes_limites_po.sql` | `configuracoes` ganha os limites da decisão do P.O. (comissão máxima, dias retroativos e acréscimo máximo da venda, faixa do lance fixo, teto do lance embutido); recalcula o `valor_lance` das cotas com lance fixo anterior à V12 |
| `V14__acesso_de_funcionario_inativo.sql` | funcionário inativo fica sem acesso ativo: desativa as contas de quem já estava inativo |
| `V15__percentual_original_lance_fixo.sql` | `consorcios.percentual_lance` (percentual do lance fixo escolhido na adesão; nulo no histórico) |
| `V16__dia_pagamento_comissao_fim_do_mes.sql` | `configuracoes.dia_pagamento_comissao` passa a valer (vencimento da comissão) com padrão `31` = último dia do mês; a linha não editada pela tela vai de 30 para 31 |

Os enums são persistidos como `VARCHAR` com `CHECK`, conforme a decisão de stack do documento
[08](08-decisao-stack-back-end.md).

`venda_unica_por_veiculo` traduz em banco a regra "veículo vendido não pode ser vendido de
novo". Se a loja precisar registrar recompra e revenda do mesmo carro, essa restrição cai e
a regra volta para a aplicação — decisão de produto.

## Dados de exemplo (seed)

O protótipo carrega 15 veículos, 5 clientes, 4 vendas, 59 lançamentos e 3 financiamentos
(`seedBase` e `seedFinanceiro` em `store.ts`). O escopo pedia no mínimo 10 veículos e 3 vendas — atendido com folga.
Vale portar esse mesmo seed para o banco: os cálculos das telas já foram conferidos contra
ele.
