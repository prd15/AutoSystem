# 04 — Contrato de API

Derivado método a método de `frontend/src/data/store.ts`. O protótipo já foi escrito
com esse formato em mente: o comentário do arquivo diz que cada método vira um `fetch`.

Convenções: JSON em todas as respostas, datas em ISO `yyyy-mm-dd`, dinheiro como número
no JSON (`129900.00`) — `BigDecimal` no Java, `NUMERIC(12,2)` no Postgres, serializado como número.
A precisão é garantida no back: todo cálculo monetário usa `BigDecimal`, nunca `double`.

## Autenticação e controle de acesso

Login por **sessão** (cookie `JSESSIONID` `HttpOnly`), não JWT. **CSRF ligado**: o servidor
manda o cookie `XSRF-TOKEN` (não-`HttpOnly`) e o front reenvia o valor no header `X-XSRF-TOKEN`
em toda escrita (`POST`/`PUT`/`PATCH`/`DELETE`). O `POST /api/auth/login` é isento de CSRF
(é a primeira chamada, ainda sem cookie).

| Rota | Acesso | Notas |
|---|---|---|
| `POST` `/api/auth/login` | público | Corpo `{email, senha}` (e-mail sem diferenciar maiúsculas). `401` "E-mail ou senha incorretos." (inexistente ou senha errada) · `403` "Este usuário está inativo.". `200` cria a sessão e devolve o usuário logado |
| `POST` `/api/auth/logout` | público | Encerra a sessão. `204` |
| `GET` `/api/auth/eu` | logado | Usuário da sessão; `401` sem sessão |
| `PUT` `/api/auth/conta` | logado | Corpo `{nome, email}`. `422` `campos.nome`/`campos.email` · `409` `campos.email` "Este e-mail já está sendo utilizado." · `200` |
| `PUT` `/api/auth/senha` | logado | Corpo `{senha_atual, nova_senha}`. `422` `campos.senha_atual` "A senha atual está incorreta." · `422` `campos.nova_senha` (mín. 6 / diferente da atual) · `204` |

Usuário logado (retorno de `login` e `eu`):

```json
{ "id": 1, "nome": "Administrador", "email": "admin@autosystem.com.br", "perfil": "admin",
  "ativo": true, "funcionario_id": null, "funcionario": null }
```

`funcionario` (quando a conta é de um funcionário) traz `{id, nome, cargo, comissao}`. `perfil`
em minúsculo (`admin` \| `gerente` \| `vendedor`).

**Matriz de acesso** — todas as rotas `/api/**` exigem login, exceto `/api/auth/login` e
`/actuator/health`. Restrições por perfil:

| Recurso | admin | gerente | vendedor |
|---|:---:|:---:|:---:|
| `GET /api/funcionarios/vendedores-ativos` | ✔ | ✔ | ✔ |
| `/api/funcionarios/**` (resto, incl. `/{id}/acesso`) | ✔ | ✔ | 403 |
| `/api/usuarios/**` | ✔ | 403 | 403 |
| `/api/lancamentos`, `/api/financeiro/**`, `/api/comissoes/**`, `/api/relatorios` | ✔ | ✔ | 403 |
| `POST`/`PUT`/`DELETE` `/api/veiculos` | ✔ | ✔ | 403 (só lê) |
| `PUT /api/configuracoes` | ✔ | 403 | 403 |
| demais rotas de `/api/**` | ✔ | ✔ | ✔ |

Sem sessão em rota protegida → `401 { "erro": "Autenticação necessária." }`. Logado sem
permissão → `403 { "erro": "Você não tem permissão para acessar este recurso." }`. Swagger
(`/swagger-ui`, `/v3/api-docs`) e `/actuator/**` (menos `health`) exigem login.

> O cadastro público de usuários (`POST /api/usuarios`) foi **removido**: contas nascem por
> `POST /api/funcionarios/{id}/acesso` (card B2). `GET /api/usuarios` é só admin.
>
**Filtra-vendedor:** quando o logado é `vendedor`, `GET /api/vendas` traz só as vendas dele e os
indicadores (`vendas_no_mes`, `faturamento_mes`, mês anterior e a série mensal) contam só as
dele — o **estoque continua da loja inteira**. Admin e gerente veem tudo. O escopo é pelo nome
do vendedor (coluna `vendas.vendedor`); o `vendedor_id` será consolidado no card D1.

**Auditoria:** as tabelas mutáveis (veículos, clientes, funcionários, usuários, configurações)
gravam `criado_por`/`atualizado_por` (id do usuário logado, via `@CreatedBy`/`@LastModifiedBy`);
nulos quando a operação não tem sessão (seed).

**Valores de enum** (`status`, `combustivel`, `cambio`, `forma_pagamento`): valor fora da lista
devolve `422` com `campos.<campo>` = "Valor inválido. Valores aceitos: a, b, c." — igual a
qualquer outra validação de campo. JSON realmente malformado continua `400`.

## Veículos

### `GET /api/veiculos`

Query params — todos opcionais e combináveis (`store.ts:334`):

| Param | Tipo | Efeito |
|---|---|---|
| `busca` | string | Casa com marca, modelo **ou placa**, sem distinção de caixa |
| `status` | `disponivel` \| `reservado` \| `vendido` | Filtra por status |
| `marca` | string | Igualdade exata |
| `preco_min` | decimal | `preco >= valor` |
| `preco_max` | decimal | `preco <= valor` |
| `ordem` | `veiculo` \| `ano` \| `quilometragem` \| `preco` \| `status` \| `dias` | Padrão: `dias`. `veiculo` = marca+modelo; `dias` = `criado_em` (asc = mais dias em estoque primeiro). Valor inválido → `400` |
| `dir` | `asc` \| `desc` | Padrão: `asc`. Valor inválido → `400` |
| `vendavel` | bool | `true` traz só o que **não** está `vendido` (status ≠ vendido) |
| `pagina`, `tamanho` | int | **Ignorados** (decisão do P.O.: sem paginação nesta entrega) |

Resposta:

```json
{
  "itens": [
    {
      "id": 1, "marca": "Honda", "modelo": "Civic EXL", "ano": 2021,
      "cor": "Prata", "quilometragem": 42300, "preco": 129900.00,
      "placa": "RKA2B31", "status": "disponivel",
      "criado_em": "2026-08-22", "dias_em_estoque": 18
    }
  ],
  "total": 15,
  "resumo": { "valor_em_estoque": 1136700.00, "por_status": { "disponivel": 9, "reservado": 2, "vendido": 4 } }
}
```

`dias_em_estoque` pode vir calculado do servidor ou do cliente. Vindo do servidor, o valor
não muda se a máquina do usuário estiver com a data errada — preferível.

O bloco `resumo` evita uma segunda chamada: a tela precisa da contagem por status **antes**
de aplicar o filtro de status (`estoque-page.tsx:266`).

### `GET /api/veiculos/{id}`

Devolve o veículo ou 404.

### `POST /api/veiculos`

Corpo: marca, modelo, ano, cor, quilometragem, preco, placa, status e (opcionais)
`versao` (até 50 caracteres), `combustivel` (`gasolina` \| `etanol` \| `flex` \| `diesel` \| `hibrido` \| `eletrico`)
e `cambio` (`manual` \| `automatico` \| `automatizado` \| `cvt`).
`preco` aceita no máximo 2 casas decimais (o servidor arredonda o que grava para 2 casas; formato inválido → `422`).
Respostas: `201` com o veículo criado (inclui os três campos, também no envelope de `GET /api/veiculos`) ·
`422` com erros por campo · `409` se a placa já existe.

```json
{ "erros": { "placa": "Já existe um veículo cadastrado com esta placa." } }
```

### `PUT /api/veiculos/{id}`

Mesmos campos. `200` · `404` · `422` · `409`.

### `DELETE /api/veiculos/{id}`

`204` em sucesso. **`409` quando existe venda registrada** (`store.ts:384`), com o motivo:

```json
{ "erro": "Este veículo possui uma venda registrada em 03/09/2026.",
  "venda": { "id": 1, "data_venda": "2026-09-03", "valor_venda": 109500.00, "cliente": "Marina Alves Ribeiro" } }
```

A tela usa esses dados para montar o diálogo de bloqueio, então vale devolvê-los.

### `GET /api/veiculos/marcas`

Lista de marcas distintas em ordem alfabética (`store.ts:352`), para o filtro.

### `GET /api/veiculos/vendaveis`

Veículos com status ≠ `vendido` (`store.ts:393`), para a seleção no registro de venda.
Pode ser `GET /api/veiculos?vendavel=true` — decisão de estilo.

## Clientes

| Método | Rota | Notas |
|---|---|---|
| `GET` | `/api/clientes?busca=` | Busca por nome, e-mail ou CPF; o termo do CPF é normalizado (só dígitos), então acha mesmo digitado com máscara (`482.113.900-27`) |
| `GET` | `/api/clientes/{id}` | |
| `POST` | `/api/clientes` | Aceita CPF com ou sem máscara (`@CPF` valida o dígito; guarda só dígitos). `telefone` exige DDD e 10 ou 11 dígitos (máscara é aceita). `409` com `campos.cpf` "Já existe um cliente com este CPF." quando o CPF já existe; `422` com erros por campo |

Toda resposta de cliente (listagem, `GET /{id}`, `POST`, `PUT`) traz os campos derivados
(`clientes-page.tsx:29`):

```json
{ "id": 1, "nome": "...", "cpf": "48211390027", "telefone": "...", "email": "...",
  "criado_em": "2026-07-01", "compras": 2, "total_gasto": 226500.00, "ultima_compra": "2026-09-03" }
```

Calculados com **`LEFT JOIN` em vendas** (`count`/`sum`/`max`) numa única consulta — sem N+1.
Cliente sem compra vem com `compras: 0`, `total_gasto: 0.00` e `ultima_compra: null` (campos presentes).

## Funcionários

Origem: `store.ts` (`Funcionario`) e `funcionarios-page.tsx`. **Não há DELETE** — desligar é
mudar o `status` para `inativo`.

| Método | Rota | Quem | Notas |
|---|---|---|---|
| `GET` | `/api/funcionarios` | admin, gerente | Todos, ordenados por nome |
| `GET` | `/api/funcionarios/vendedores-ativos` | todos | Cargo `vendedor` e status `ativo`; item `{id, nome, comissao}` |
| `POST` | `/api/funcionarios` | admin, gerente | `201` com o funcionário; `409` `campos.cpf`; `422` por campo |
| `PUT` | `/api/funcionarios/{id}` | admin, gerente | `200` · `404` · `409` `campos.cpf` · `422` |
| `POST` | `/api/funcionarios/{id}/acesso` | admin, gerente | Cria a conta de login do funcionário (ver abaixo) |

Corpo de `POST`/`PUT`: `{nome, cpf, telefone, email, cargo, comissao, status, data_admissao}`.
`cargo` ∈ (`gerente` \| `vendedor` \| `financeiro` \| `administrativo` \| `mecanico`);
`status` ∈ (`ativo` \| `inativo`), padrão `ativo`. `nome`, `cpf`, `telefone`, `cargo` e
`data_admissao` são obrigatórios; `cpf` aceita máscara e é guardado só com os 11 dígitos
(unicidade comparada pelos dígitos); `comissao ≥ 0` e, se `cargo ≠ vendedor`, é gravada como `0`.
`409` com `campos.cpf` "Já existe um funcionário cadastrado com este CPF." (no `PUT`, "…outro
funcionário…"). Valor de `cargo`/`status` fora da lista → `422` (ver "Valores de enum" acima).

```json
{ "id": 1, "nome": "Patrícia Gomes", "cpf": "12345678910", "telefone": "(34) 99999-1001",
  "email": "patricia@autosystem.com.br", "cargo": "vendedor", "comissao": 1.50,
  "status": "ativo", "data_admissao": "2025-02-10",
  "acesso": { "email": "patricia@autosystem.com.br", "perfil": "vendedor", "ativo": true } }
```

`acesso` descreve a conta de login do funcionário (`{email, perfil, ativo}`) ou `null` quando
ele ainda não tem acesso. `perfil` sai em minúsculo (`admin` \| `gerente` \| `vendedor`).

### `POST /api/funcionarios/{id}/acesso`

Cria a conta de login do funcionário (card B2). O nome da conta é o nome do funcionário e a
senha é guardada como **hash BCrypt** (nunca texto puro). Corpo `{email, senha, perfil, ativo}`
— `perfil` (padrão `vendedor`) e `ativo` (padrão `true`) são opcionais. `201` com
`{email, perfil, ativo}`. Gerentes podem atribuir os perfis `gerente` e `vendedor`; o perfil
`admin` só pode ser atribuído por um usuário autenticado como administrador.

Erros: `404` "Funcionário não encontrado." · `409` "Este funcionário já possui acesso ao
sistema." · `409` `campos.email` "Este e-mail já está sendo utilizado por outro usuário." ·
`422` `campos.email` "Informe o e-mail de acesso." · `422` `campos.senha` "A senha inicial deve
ter pelo menos 6 caracteres." · `403` "Somente administradores podem criar contas com perfil de
Administrador." quando um gerente tenta atribuir o perfil `admin`.

## Vendas

### `GET /api/vendas`

| Param | Efeito |
|---|---|
| `de`, `ate` | Intervalo de `data_venda`, inclusivo |

Ordem: mais recente primeiro, desempate por id decrescente (`store.ts:444`).

**Escopo por perfil:** vendedor logado recebe só as próprias vendas; admin e gerente recebem todas.
O vínculo usado é `vendas.vendedor_id` (FK para `funcionarios`), nunca o nome: homônimos são pessoas
diferentes e renomear um funcionário não muda o que ele enxerga. Venda sem `vendedor_id` não pertence
a ninguém — invisível para vendedor, visível para admin e gerente. Conta de vendedor sem funcionário
vinculado recebe `403` no detalhe **antes de qualquer consulta**, para que id existente e id
inexistente respondam igual e não dê para descobrir quais vendas existem.

Cada item precisa trazer veículo e cliente embutidos — a tela mostra marca, modelo, ano,
placa, preço de tabela e nome do cliente (`vendas-page.tsx:181`):

```json
{ "id": 3, "data_venda": "2026-09-07", "vendedor": "Alan Ferreira", "valor_venda": 129900.00,
  "veiculo": { "id": 1, "marca": "Honda", "modelo": "Civic EXL", "ano": 2021, "placa": "RKA2B31", "preco": 129900.00 },
  "cliente": { "id": 2, "nome": "Rodrigo Pacheco Lima" },
  "diferenca": 0.00 }
```

`diferenca` = `valor_venda` − `preco` de tabela: **negativo é desconto**, positivo é ágio e zero é
venda no preço de tabela. A tela de Vendas usa o sinal para rotular "Desconto" ou "Acima da tabela".

### `GET /api/vendas/{id}`

Devolve a venda ou `404`. **O mesmo escopo da listagem vale aqui:** vendedor pedindo a venda de
outro recebe `403` (e não `404`, que mentiria sobre a venda não existir):

```json
{ "erro": "Você não tem permissão para acessar uma venda de outro vendedor." }
```

Admin e gerente leem qualquer venda.

### `POST /api/vendas` — endpoint transacional

Corpo: `veiculo_id`, `cliente_id`, `vendedor`, `valor_venda`, `data_venda`, `forma_pagamento`
(`avista` | `financiamento` | `consorcio`).

Executa **em uma transação** (`store.ts:398`):

1. Valida que o veículo existe e não está vendido → `409` se estiver
2. Insere a venda
3. Atualiza o veículo para `vendido`
4. Insere lançamento de entrada (categoria `venda`, status `pago`)
5. Insere lançamento de comissão (categoria `comissao`, 1,5 %, pendente, vence no fim do mês)

Resposta `201` com a venda e, idealmente, os indicadores recalculados — a tela atualiza os
quatro KPIs logo depois.

Erros: `409` "Este veículo já foi vendido." · `422` validações · `404` veículo ou cliente
inexistente.

**Quem fica como vendedor da venda:** se o usuário logado for **vendedor**, a venda sai sempre no
nome dele e o `vendedor` do corpo é ignorado — senão daria para registrar no nome de outra pessoa e
transferir a comissão; grava-se o `vendedor_id` dele e o nome na coluna de texto. Admin e gerente
continuam escolhendo o vendedor pelo corpo, e aí o `vendedor_id` é resolvido pelo nome. **Nenhuma
venda nasce órfã:** nome que não casa com exatamente um vendedor ativo é recusado com `422` em
`campos.vendedor`, porque sem vínculo a venda sumiria da lista do vendedor legítimo e faltaria para
comissão e lançamento:

```json
{ "campos": { "vendedor": "Nenhum vendedor ativo com este nome." } }
{ "campos": { "vendedor": "Há mais de um vendedor ativo com este nome. Selecione pelo identificador." } }
```

> Receber `vendedor_id` no corpo, em vez do nome, resolve isso de vez e está no card D1 — hoje o
> front (`venda-dialog.tsx`) manda o nome. Vendas antigas com `vendedor_id` nulo continuam existindo
> e seguem invisíveis para vendedor. Conta de vendedor
sem funcionário vinculado não tem nome para atribuir e recebe `403`:

```json
{ "erro": "Sua conta não está vinculada a um funcionário, então não é possível registrar vendas." }
```

**Regras de desconto** (`desconto = (preço de tabela − valor_venda) / preço`; venda acima da
tabela — ágio — é sempre livre):

- desconto só é permitido em venda **à vista** → senão `422` `campos.valor_venda`
  "Desconto é permitido somente em vendas à vista.";
- desconto limitado ao teto de `configuracoes.comercial.limite_desconto` → acima disso `422`
  `campos.valor_venda` "O desconto de {X}% ultrapassa o limite permitido de {teto}%." (percentual
  com 2 casas e vírgula). O teto é lido a cada venda; só o admin altera, e o `PUT /api/configuracoes`
  recusa valor acima de **10 %**, que é o máximo da regra de negócio.

`valor_venda` aceita no máximo 2 casas decimais (o servidor arredonda para 2 casas antes de validar o desconto e gravar; formato inválido → `422`).

> Mensagens idênticas às do front (`store.validarDescontoVenda`), que é a fonte da verdade.

**Este é o endpoint que define a exigência de banco transacional.**

### `POST /api/clientes` embutido

O diálogo de venda pode criar o cliente junto (`venda-dialog.tsx:105`). Duas opções:

- front chama `POST /api/clientes` e depois `POST /api/vendas` — mais simples, mas cria
  cliente órfão se a venda falhar;
- `POST /api/vendas` aceita `cliente: { nome, cpf, ... }` no lugar de `cliente_id` e cria os
  dois na mesma transação — mais correto.

Recomendado o segundo.

## Indicadores e séries

| Rota | Devolve | Origem |
|---|---|---|
| `GET /api/indicadores` | Os 8 números da visão geral, incluindo mês anterior | `store.ts:475` |
| `GET /api/indicadores/faturamento-mensal?meses=6` | Série com mês, rótulo, faturamento e nº de vendas. `meses` entre 1 e 36 (padrão 6); fora da faixa → `400` | `store.ts:496` |
| `GET /api/indicadores/estoque-por-marca` | Marca, quantidade e valor, ordenado por valor | `store.ts:515` |

```json
// GET /api/indicadores
{ "veiculos_em_estoque": 11, "disponiveis": 9, "reservados": 2,
  "valor_estoque": 1136700.00,
  "vendas_no_mes": 2, "vendas_mes_anterior": 1,
  "faturamento_mes": 226500.00, "faturamento_mes_anterior": 101900.00 }
```

Meses sem movimento precisam aparecer na série com zero, não sumir.

## Configurações

Registro **único** da concessionária (dados cadastrais + parâmetros comerciais/financeiros),
agrupado como a tela consome (`configuracoes-page.tsx`):

| Método | Rota | Notas |
|---|---|---|
| `GET` | `/api/configuracoes` | Todos os perfis logados |
| `PUT` | `/api/configuracoes` | **Só admin** (403 p/ gerente e vendedor); corpo completo; `200` com o salvo; `422` por campo. `comercial.limite_desconto` aceita no máximo **10,00** — acima disso `422` "O limite de desconto não pode passar de 10%" |

```json
{
  "concessionaria": { "nome": "Concessionária Central", "cnpj": null, "telefone": null, "email": null, "cidade": null, "uf": null },
  "comercial": { "comissao_padrao": 1.50, "limite_desconto": 10.00 },
  "financeiro": { "dia_pagamento_comissao": 30, "prazo_primeira_parcela": 30 }
}
```

`comissao_padrao`/`limite_desconto` em % (número, 2 casas). `limite_desconto` é o teto usado pelo
`POST /api/vendas` (card D1). Semente inicial com esses valores.

## Financeiro (Gestão Financeira)

Card C1 (implementado). Todas as rotas exigem **admin ou gerente** (matriz do B3). `data` é
derivada: **`pago_em` quando pago, senão `vencimento`** (o back guarda os dois separados). Ao
criar/editar, `data` vira `vencimento` (pendente) ou `pago_em` (pago).

### Lançamentos

| Método | Rota | Notas |
|---|---|---|
| `GET` | `/api/lancamentos` | Params: `de`, `ate` (sobre `data`), `tipo`, `categoria`, `status` (`pago`\|`pendente`\|`atrasado`), `busca` (descrição + rótulo da categoria + vendedor, sem diferenciar maiúsculas). Ordem: `data` desc, id desc |
| `POST` | `/api/lancamentos` | Lançamento manual. Corpo `{tipo, categoria, descricao, valor, data, status, forma, veiculo_id}`. `venda_id`/`vendedor` sempre nulos |
| `PUT` | `/api/lancamentos/{id}` | Mesmo corpo. Se `venda_id` != null, aplica **só** `status`, `forma` e `data`. `404` · `422` |
| `PATCH` | `/api/lancamentos/{id}/quitar` | Corpo `{ "forma": "pix" }`; `status`=pago e, se estava vencido, `pago_em`=hoje (senão o vencimento). `404` · `422` `campos.forma` |
| `DELETE` | `/api/lancamentos/{id}` | `204`; `404` "Lançamento não encontrado."; `409` "Este lançamento foi gerado por uma venda. Para removê-lo, a venda precisaria ser cancelada." quando `venda_id` != null |

Item: `{id, tipo, categoria, descricao, valor, data, status, forma, venda_id, veiculo_id, vendedor}`.
`tipo` ∈ (`entrada`\|`saida`); `categoria` compatível com o tipo (entrada: `venda`, `oficina`,
`financiamento`, `outros`; saída: `compra_veiculo`, `comissao`, `despesa_fixa`, `oficina`,
`marketing`, `impostos`, `outros`) — senão `422` `campos.categoria`. `forma` obrigatória quando
pago (`422` `campos.forma` "Informe como foi pago.") e gravada nula quando pendente.
`422`: `campos.descricao` "Descreva o lançamento." · `campos.valor` "Informe o valor." /
"O valor deve ser maior que zero." · `campos.data` "Informe a data.". `status=atrasado` é
derivado: pendente com `data` (= vencimento) anterior a hoje.

### Resumo e séries

| Rota | Devolve |
|---|---|
| `GET /api/financeiro/resumo?de=&ate=` | `{entradas, saidas, saldo, a_receber, a_pagar, atrasados, pendentes, previsto_entradas, previsto_saidas}`. **Assimetria proposital:** `entradas`/`saidas`/`saldo` e `previsto_*` olham os **pagos do período** (previsto = pagos + pendentes do período); `a_receber`/`a_pagar`/`atrasados`/`pendentes` olham **todos os pendentes** (ignoram o período) |
| `GET /api/financeiro/fluxo-mensal?meses=6` | Últimos N meses até o atual (mês sem movimento incluído), só **pagos**. Item `{mes, rotulo, entradas, saidas, saldo, acumulado}`; `acumulado` = soma corrida desde o 1º mês |
| `GET /api/financeiro/saidas-por-categoria?de=&ate=` | Só saídas **pagas** do período, somadas por categoria, `{categoria, valor}`, valor desc |

### Comissões

Card C2 (implementado). **Admin e gerente** (matriz do B3). Lê os lançamentos de categoria
`comissao` — gerados por venda, com `vendedor_id`/`venda_id` — sem tabela própria.

| Método | Rota | Notas |
|---|---|---|
| `GET` | `/api/comissoes?de=&ate=` | Comissões do período (sobre `data`) agrupadas pelo nome do vendedor (`"—"` quando não há vendedor), ordem `gerada` desc. Item `{vendedor, vendas, faturamento, gerada, paga, pendente, itens}` |
| `POST` | `/api/comissoes/pagar` | Corpo `{ "vendedor": "Alan Ferreira", "forma": "pix" }`. Numa transação, **todas** as comissões pendentes do vendedor (qualquer período) viram pagas com a forma e `pago_em` = hoje. `200 { "total_pago": 1800.00 }` — `0.00` se não havia pendente. `422` `campos.vendedor` "Informe o vendedor." · `campos.forma` "Informe como foi pago." (ou forma fora da lista) |

`vendas` = quantidade de lançamentos de comissão; `faturamento` = soma do `valor_venda` das vendas
ligadas; `gerada` = soma de todos; `paga`/`pendente` por status; `itens` no formato do
`GET /api/lancamentos` (ordem `data` desc). O pagamento trava as linhas (`FOR UPDATE`): duas
chamadas simultâneas não pagam nem somam a mesma comissão duas vezes.

### Financiamentos

Card C3 (implementado). Contrato de financiamento pela **Tabela Price**: `valor_parcela` e
`valor_total_financiamento` são **sempre calculados no servidor** (nunca aceitos do cliente) —
parcela = P·i / (1 − (1+i)^−n) (taxa 0 → P/n) com 2 casas; total = parcela × n.

| Método | Rota | Quem | Notas |
|---|---|---|---|
| `GET` | `/api/financiamentos` | todos, *filtra vendedor* | `inicio` desc, id desc. Vendedor vê só os contratos dele (por `vendedor_id`) |
| `POST` | `/api/financiamentos` | todos, *força vendedor* | Cadastra o contrato (`201`). Vendedor logado registra sempre em nome próprio |
| `PATCH` | `/api/financiamentos/{id}/parcela` | admin, gerente | +1 em `parcelas_pagas`; na última, `quitado`, senão `ativo`. Cancelado/quitado/completo → `409` |
| `PATCH` | `/api/financiamentos/{id}/status` | admin, gerente | Corpo `{status}` (`em_analise`\|`aprovado`\|`ativo`\|`cancelado`). `quitado` → `422` (só pela última parcela); contrato quitado/cancelado → `409` "Este contrato não pode mais mudar de status." |
| `POST` | `/api/financiamentos/simular` | todos | Não grava. Mesmas contas de `lib/financeiro.ts#simular` |

Corpo do `POST`: `{cliente_id, veiculo_id, vendedor, banco, valor_veiculo, entrada, valor_financiado,
parcelas, taxa_mensal, inicio, status}`. `taxa_mensal` é **fração mensal** (`0.0189` = 1,89% a.m.).
`vendedor` é o nome (admin/gerente; precisa ser um vendedor ativo — `422` `campos.vendedor`) ou nulo.
`status` inicial ∈ (`em_analise`\|`aprovado`\|`ativo`), padrão `em_analise`. Regras (`422` no campo,
mensagens do front): "Informe um valor de veículo válido." · "A entrada deve ser menor que o valor
do veículo." · "O valor financiado deve ser maior que zero." · "O valor financiado deve corresponder
ao valor do veículo menos a entrada." (tolerância 0,01) · "Selecione uma quantidade de parcelas
válida." (12, 24, 36, 48, 60, 72) · "A taxa mensal não pode ser negativa.". `404` cliente/veículo ·
`409` "Este veículo já possui um financiamento ativo." (existe contrato não cancelado do veículo).

```json
{ "id": 1, "cliente_id": 1, "veiculo_id": 3, "vendedor": "Patrícia Gomes", "banco": "Itaú",
  "valor_veiculo": 109500.00, "entrada": 25000.00, "valor_financiado": 84500.00, "parcelas": 48,
  "taxa_mensal": 0.018900, "valor_parcela": 2693.56, "valor_total_financiamento": 129290.88,
  "inicio": "2026-09-05", "parcelas_pagas": 1, "status": "ativo",
  "veiculo": { "id": 3, "marca": "Volkswagen", "modelo": "Nivus Highline", "ano": 2022, "cor": "Branco", "placa": "SDF4J77" },
  "cliente": { "id": 1, "nome": "Marina Alves Ribeiro" } }
```

A resposta traz os campos do contrato como o `store.ts` usa **e** `veiculo`/`cliente` embutidos
(formato do `FinanciamentoDTO` de `frontend/src/api/tipos.ts`) — as duas formas do front atendidas.

Simulação — corpo `{valor_veiculo, entrada, parcelas, taxa_mensal}`, mesmas validações (menos a do
financiado, que é derivado). Resposta no formato do `SimulacaoDTO` do front:
`{financiado, parcela, total, juros, cet_anual, tabela: [{n, parcela, juros, amortizacao, saldo}]}`
com **todas** as parcelas (a tela mostra as 5 primeiras); `cet_anual` ≈ (1+i)^12 − 1, em fração.

### Consórcios

Card C4 (implementado). Cotas de consórcio em **grupos** (dado de referência). Taxas, total e
parcela **não vêm do cliente**: as taxas são as do grupo (copiadas para a cota na adesão) e
`valor_total_plano` = carta + carta×adm% + carta×fundo% + carta×seguro%; `valor_parcela` =
total / parcelas (2 casas) — `calcularPlanoConsorcio` do front.

| Método | Rota | Quem | Notas |
|---|---|---|---|
| `GET` | `/api/consorcios/grupos` | todos | `{codigo, descricao, limite_carta, taxa_administracao, fundo_reserva, seguro}` (taxas em %), do menor limite ao maior |
| `GET` | `/api/consorcios` | todos, *filtra vendedor* | `data_adesao` desc, id desc. Vendedor vê só as cotas dele |
| `POST` | `/api/consorcios` | todos, *força vendedor* | `201`. `numero_cota` sorteado (5 dígitos, único); `valor_lance` nulo quando `sem_lance`; `veiculo_id` nulo |
| `PUT` | `/api/consorcios/{id}` | todos, *força vendedor* | Mesmo corpo e regras; recalcula taxas/total/parcela; `numero_cota` e `veiculo_id` não mudam. Vendedor alterando cota de outro → `403`. Encerrada → `409` "Consórcios encerrados não podem ser alterados." |
| `DELETE` | `/api/consorcios/{id}` | admin, gerente | `204` · `404` "Consórcio não encontrado." · `409` "Consórcios contemplados ou encerrados não podem ser excluídos." |

Corpo: `{cliente_id, vendedor, administradora, grupo, valor_carta, parcelas, data_adesao, status,
tipo_lance, valor_lance}`. `status` inicial ∈ (`em_analise`\|`ativo`\|`contemplado`), padrão
`em_analise`; no `PUT` aceita também `cancelado` (`encerrado` não se escolhe). `tipo_lance` ∈
(`sem_lance`\|`livre`\|`fixo`), padrão `sem_lance`. `parcelas` ∈ 36, 48, 60, 72, 80, 100, 120.
`vendedor`: nome de um vendedor ativo (admin/gerente; obrigatório) — o vendedor logado é sempre ele
mesmo. Regras (`422` no campo, mensagens da tela): "Selecione um cliente." · "Selecione um
vendedor." · "Informe a administradora." · "Selecione um grupo de consórcio." · "Informe o valor da
carta." · "O valor da carta ultrapassa o limite deste grupo." · "Informe a quantidade de parcelas." ·
"Informe a data de adesão." · "Informe o valor do lance.". `404` cliente.

```json
{ "id": 1, "numero_cota": 18427, "cliente_id": 5, "vendedor": "Beatriz Ramos",
  "administradora": "AutoSystem Consórcios", "grupo": "GRP-2026-02", "valor_carta": 120000.00,
  "taxa_administracao": 17.00, "fundo_reserva": 2.00, "seguro": 0.00, "valor_total_plano": 142800.00,
  "parcelas": 80, "valor_parcela": 1785.00, "data_adesao": "2026-09-04", "status": "ativo",
  "tipo_lance": "sem_lance", "valor_lance": null, "veiculo_id": null,
  "cliente": { "id": 5, "nome": "Letícia Barbosa Faria" } }
```

## Paginação — decisão pendente

O protótipo renderiza a lista inteira, sem paginação. Com 15 veículos funciona; com 300 a
tabela fica pesada e a resposta grande.

Três opções:

| Opção | Quando faz sentido |
|---|---|
| Sem paginação | Estoque real da loja fica abaixo de ~200 veículos e o time aceita a listagem completa |
| Paginação clássica (`pagina`, `tamanho`, `total`) | Escolha segura, casa com tabela e com o rodapé de contagem que já existe |
| Rolagem infinita (cursor) | Melhor no quadro/kanban, mais trabalho no front |

Recomendado: paginação clássica com `tamanho` padrão de 50, e o front pedindo tudo enquanto
o volume for pequeno. Definir isso **antes** de escrever os endpoints evita retrabalho.

## Padrão de erro

Um formato só, para o front tratar de forma uniforme:

```json
{
  "erro": "Mensagem em linguagem natural, pronta para exibir",
  "campos": { "placa": "Já existe um veículo cadastrado com esta placa." }
}
```

Requisito do escopo: "mensagens de erro claras e em linguagem natural, nunca códigos
técnicos expostos ao usuário". O `erro` vai para o toast; `campos` vai para os campos do
formulário, que já sabem exibir mensagem com `role="alert"`.

| Código | Uso |
|---|---|
| `200` / `201` / `204` | Sucesso |
| `400` | Requisição inválida: parâmetro de query/path fora da faixa (`meses`), tipo errado, ausente, enum inválido ou JSON malformado |
| `404` | Registro inexistente |
| `409` | Conflito de regra: placa duplicada, CPF duplicado, veículo já vendido, exclusão bloqueada |
| `422` | Validação de campo |
| `500` | Erro inesperado — mensagem genérica para o usuário, detalhe no log |
