# 03 — Regras de negócio, validações e cálculos

## Atualização aprovada — Card #130

Esta seção atualiza as regras do protótipo descritas abaixo. Novas cotas exigem carta de
pelo menos R$ 10.000,00. Em PUT, o mínimo só se aplica se o valor recebido difere monetariamente
do persistido; históricos abaixo do mínimo podem manter a carta. As demais validações continuam.

Lance fixo: percentual explícito com até duas casas, dentro dos limites administrativos,
persistido em `NUMERIC(5,2)`; cálculo monetário com BigDecimal/HALF_UP. A resposta não reconstrói
o percentual dividindo o lance arredondado pela carta. Criação sem percentual continua usando
o padrão efetivo do grupo e passa a persistir esse valor; o Front-End solicita percentual.

Histórico fixo sem percentual persistido: retornar null e preservar o lance monetário em
edição/status/cancelamento quando carta, grupo e modalidade permanecem iguais e não há novo
percentual informado. Alterações financeiras que exijam recálculo requerem percentual explícito;
nunca inferir original ou substituir pelo grupo. Novo percentual informado passa a ser validado,
calculado e persistido. Não há backfill financeiro na V15.

Taxas, total do plano e valor da parcela registrados também são preservados quando carta,
grupo e quantidade de parcelas não mudam. Uma operação de status, cancelamento ou edição
cadastral não reaplica as taxas atuais do grupo. Alteração de carta/grupo/parcelas mantém o
recálculo existente pelo grupo; lance embutido não reduz a base do plano.

Lance livre continua maior que zero e limitado à carta. Embutido continua limitado ao menor
teto entre grupo e Configurações; reduz o crédito líquido, mantendo parcelas sobre a carta integral.
Venda continua limitada ao crédito líquido pelo servidor. Autenticação/permissões não mudam.

Cada item aponta onde está implementado no protótipo. Tudo aqui precisa existir **também no
back-end** — validação de front é conveniência, não garantia.

## Regras de negócio

### Do escopo aprovado

| # | Regra | Onde | Observação |
|---|---|---|---|
| 1 | Registrar venda muda o veículo para `vendido` | `store.ts:405` | Automático, sem escolha do usuário |
| 2 | Veículo `vendido` não pode ser vendido de novo | `store.ts:401` e `store.ts:393` | O vendido nem aparece na seleção |
| 3 | Veículo com venda registrada não pode ser excluído | `store.ts:384` | Diálogo mostra data, valor e cliente |
| 4 | `valor_venda` pode diferir do `preco` | `venda-dialog.tsx:83` | Diferença exibida como desconto ou acréscimo |
| 5 | Veículo `vendido` não conta no estoque | `store.ts:476` | Vale para contagem e para valor imobilizado |

### Criadas pelo protótipo (módulo financeiro)

| # | Regra | Onde |
|---|---|---|
| 6 | Registrar venda cria **uma entrada paga** (o valor da venda) e **uma saída pendente** (comissão) | `store.ts:409-439` |
| 7 | Comissão é **1,5 % do valor negociado**, com vencimento no último dia do mês da venda | `store.ts:115`, `store.ts:135` |
| 8 | Lançamento com `venda_id` não pode ser excluído; só situação, forma e data mudam | `store.ts:588`, `lancamento-dialog.tsx:132` |
| 9 | "Atrasado" é derivado: pendente com data anterior a hoje | `store.ts:548` |
| 10 | Saldo do período considera **só o que foi pago**; pendências aparecem à parte | `store.ts:597` |
| 11 | Ao quitar um lançamento vencido, a data passa a ser hoje | `store.ts:579` |
| 12 | Custo de aquisição é um lançamento `compra_veiculo` vinculado ao veículo | `store.ts:654` |
| 13 | Pagar comissões em lote quita todas as pendentes do vendedor de uma vez | `store.ts:680` |

**Ponto de atenção na regra 6.** O protótipo assume que toda venda é recebida à vista, em
Pix (`store.ts:420`). Na vida real, venda financiada entra em parcelas ou como repasse do
banco. O seed até distingue formas de pagamento, mas o fluxo de registro não. Definir antes
de implementar: a venda gera **uma** entrada paga, ou um plano de recebimento?

## Validações de formulário

### Veículo (`veiculo-sheet.tsx:68`)

| Campo | Regra | Mensagem |
|---|---|---|
| Marca | Obrigatória, até 50 caracteres, com **ao menos uma letra** | "Informe a marca." / "A marca deve ter pelo menos uma letra" |
| Modelo | Obrigatório, até 50, com **ao menos uma letra** (pode ter números: "320i", "Onix 1.0") | "Informe o modelo." / "O modelo deve ter pelo menos uma letra" |
| Ano | Obrigatório, inteiro, entre 1950 e ano atual + 1 | "O ano deve estar entre 1950 e 2027." |
| Cor | Obrigatória, até 30, **só letras, espaço e hífen** | "Informe a cor." / "A cor deve ter apenas letras e espaços" |
| Quilometragem | Obrigatória, inteiro ≥ 0 | "A quilometragem deve ser um número inteiro igual ou maior que zero." |
| Preço | Obrigatório, > 0 | "O preço deve ser maior que zero." |
| Placa | Opcional; se preenchida, `^[A-Z]{3}\d[A-Z0-9]\d{2}$` e única | "Use o formato ABC1D23 ou ABC1234." / "Já existe um veículo cadastrado com esta placa." |
| Status | Sempre válido, padrão `disponivel` | — |

A expressão da placa cobre os dois padrões brasileiros: antigo (ABC1234) e Mercosul
(ABC1D23), porque a quarta posição aceita letra ou número.

### Cliente (`cliente-form.tsx:41`)

| Campo | Regra |
|---|---|
| Nome | Obrigatório, até 100 caracteres |
| CPF | Obrigatório, **11 dígitos com dígito verificador válido**, não repetido (`111.111.111-11` rejeitado), único no cadastro |
| Telefone | Obrigatório, ≥ 10 dígitos (com DDD) |
| E-mail | Opcional; se preenchido, `^[^\s@]+@[^\s@]+\.[^\s@]+$` |

O algoritmo de CPF está em `cliente-form.tsx:29` e é o oficial (dois dígitos verificadores
por módulo 11). Máscaras de CPF e telefone em `cliente-form.tsx:15` e `:23`.

### Venda (`venda-dialog.tsx:88`)

| Campo | Regra |
|---|---|
| Veículo | Obrigatório, só entre os não vendidos |
| Cliente | Obrigatório — existente ou cadastrado na hora (com as validações acima) |
| Vendedor | Obrigatório, texto livre |
| Valor | Obrigatório, > 0 |
| Data | Obrigatória, **não pode ser futura** |

### Lançamento (`lancamento-dialog.tsx:65`)

| Campo | Regra |
|---|---|
| Descrição | Obrigatória, até 200 caracteres, com **ao menos uma letra** (não aceita só números ou símbolos) |
| Valor | Obrigatório, > 0 |
| Data | Obrigatória |
| Forma | **Obrigatória quando a situação é "pago"** |
| Categoria | Restrita ao conjunto do tipo escolhido |

### Funcionário e acesso (back-end)

| Regra | Efeito |
|---|---|
| Inativar o funcionário | Desativa o acesso de login dele (sessão aberta cai; login `403`) |
| Reativar o funcionário | **Não** reativa o acesso: quem gerencia o acesso o reativa (ADR 14) |
| Ativar o acesso de funcionário inativo | Recusado (`409`): reative o funcionário antes |
| E-mail de acesso × e-mail cadastral | O e-mail de login não pode ser o cadastral de **outro** funcionário, e o cadastral não pode ser o login de outra conta (`409` em `campos.email`) |

### Consórcio: lance (back-end)

| Tipo | Regra |
|---|---|
| Livre | Valor em R$ maior que zero e **no máximo o valor da carta** |
| Fixo | Informado em **percentual da carta**, dentro da faixa das Configurações (inicial 20% a 30%); o servidor calcula o valor em R$. Sem percentual, vale o do grupo, preso à faixa |
| Embutido | Valor em R$ até o menor teto entre o do grupo e o das Configurações (inicial 30% da carta); sai da própria carta e reduz o crédito liquido |

### Simulador de financiamento (`simulador-dialog.tsx:82`)

Valor > 0; entrada ≥ 0 e **menor** que o valor; taxa ≥ 0. Para registrar contrato, veículo e
cliente passam a ser obrigatórios.

## Cálculos

### Indicadores da visão geral (`store.ts:475`)

```
veiculosEmEstoque  = contagem de veículos com status ≠ vendido
disponiveis        = contagem com status = disponivel
reservados         = contagem com status = reservado
valorEstoque       = soma de preco dos veículos com status ≠ vendido
vendasNoMes        = contagem de vendas com data_venda no mês corrente
faturamentoMes     = soma de valor_venda dessas vendas
vendasMesAnterior      = mesma contagem no mês anterior
faturamentoMesAnterior = mesma soma no mês anterior
variação (%)       = round(((atual − anterior) / anterior) × 100); 100 % quando anterior = 0 e atual > 0
```

### Séries de 6 meses

- **Faturamento** (`store.ts:496`): por mês, soma de `valor_venda` e contagem de vendas.
- **Fluxo de caixa** (`store.ts:619`): por mês, só lançamentos **pagos** — entradas, saídas,
  saldo do mês e saldo acumulado.

Os dois iteram os 6 meses a partir do mês corrente, inclusive meses vazios. No SQL, isso
pede `generate_series` (ou equivalente) para não sumir com mês sem movimento.

### Resumo financeiro (`store.ts:597`)

```
entradas         = soma de lançamentos pagos, tipo entrada, dentro do período
saidas           = soma de lançamentos pagos, tipo saída, dentro do período
saldo            = entradas − saidas
aReceber         = soma de TODOS os pendentes de entrada (ignora o período)
aPagar           = soma de TODOS os pendentes de saída (ignora o período)
atrasados        = contagem de pendentes com data < hoje (ignora o período)
previstoEntradas = soma de entradas do período, pagas ou não
previstoSaidas   = soma de saídas do período, pagas ou não
```

Note a assimetria proposital: realizado é filtrado por período, pendência é global. Faz
sentido na tela ("o que devo, independente de quando"), mas precisa estar explícito no
contrato da API para o back-end não "corrigir" isso por engano.

### Comissões (`store.ts:662`)

Agrupa lançamentos de categoria `comissao` por vendedor e devolve: número de vendas,
faturamento correspondente, comissão gerada, paga, pendente e os itens.

```
comissão de uma venda = round(valor_venda × 0,015)
vencimento            = último dia do mês da data da venda
```

O arredondamento é para inteiro (`Math.round`, `store.ts:186`), não para centavo. No
back-end com `NUMERIC`, decidir: arredondar para 2 casas (recomendado) ou manter inteiro.

### Financiamento — Tabela Price (`store.ts:156`, `lib/financeiro.ts:30`)

```
parcela = principal × i / (1 − (1 + i)^−n)          i = taxa mensal em fração, n = parcelas
juros da parcela k     = saldo devedor × i
amortização da parcela = parcela − juros
saldo                  = saldo − amortização
total pago             = parcela (arredondada, 2 casas) × n
juros totais           = total − principal (nunca negativo)
CET anual aproximado   = (1 + i)^12 − 1
```

Quando a taxa é zero, a parcela é `principal / n` (evita divisão por zero).

Simulação e contrato usam o **mesmo** total: a parcela arredondada para 2 casas vezes `n`
(QA #53; antes a simulação multiplicava a parcela sem arredondar e o total diferia do contrato em
centavos). Com taxa zero o arredondamento pode deixar o total alguns centavos abaixo do principal
(100.000 / 48 → 2.083,33 × 48 = 99.999,84); nesse caso os juros ficam em 0.

O simulador mostra as 5 primeiras linhas da tabela de amortização. A próxima parcela de um
contrato é `inicio + parcelas_pagas` meses, preservando o dia quando o mês seguinte tem
menos dias (`lib/financeiro.ts:4`).

### Derivações da tela de estoque

```
dias em estoque = hoje − criado_em, em dias, mínimo 0        (lib/format.ts:42)
veículo parado  = status ≠ vendido e dias ≥ 60               (estoque-page.tsx:452)
reserva antiga  = status = reservado e dias ≥ 30             (quadro-view.tsx:25)
recém-chegado   = status = disponivel e dias ≤ 3             (quadro-view.tsx:27)
valor filtrado  = soma de preco da seleção, excluindo vendidos (estoque-page.tsx:277)
```

Os limites 60, 30 e 3 estão fixos no código. Se a loja quiser ajustar, viram configuração.

### Derivações da tela de vendas

```
ticket médio     = faturamento do período / número de vendas
desconto total   = Σ (preco do veículo − valor_venda)          negativo = vendeu acima da tabela
vendedor destaque = maior soma de valor_venda no período
```

## Transações — o requisito mais duro para o back-end

`registrarVenda` (`store.ts:398`) faz **quatro escritas que precisam acontecer juntas**:

1. Insere a venda
2. Muda o status do veículo para `vendido`
3. Insere o lançamento de entrada (valor da venda, pago)
4. Insere o lançamento de comissão (1,5 %, pendente, vence no fim do mês)

Se a terceira falhar, o carro fica vendido e o caixa não registra a entrada. Uma venda
registrada pela metade é pior que uma venda não registrada.

Consequência prática: o banco precisa de **transação ACID** e o back-end precisa expor esse
fluxo em **um único endpoint** (`POST /api/vendas`), nunca em quatro chamadas do front.

`pagarComissoes` (`store.ts:680`) tem a mesma característica: quita N lançamentos de uma vez.

## Duplicação de validação — decisão a tomar

Toda validação listada aqui está no front. O back-end vai precisar das mesmas regras. Três
caminhos:

| Caminho | Custo | Risco |
|---|---|---|
| Escrever duas vezes (TS no front, linguagem X no back) | Médio | Divergirem com o tempo |
| Back-end como fonte única; front só exibe o erro que voltou | Baixo | Formulário fica lento, pior experiência |
| Regras no back, validação de formato repetida no front | Médio | O que o time normalmente faz — recomendado |

O terceiro é o equilíbrio: front valida formato e obrigatoriedade (resposta imediata), back
valida tudo de novo, inclusive unicidade e regras de negócio, e é ele quem manda.
## Validações de cadastro — Card #129 (14/10/2026)

O Front-End espelha os DTOs, `commons/Formatos.java` e os serviços. O servidor
confirma os limites e a autorização a cada envio; os valores da API substituem
limites comerciais fixos na interface.

| Campo/operação | Regra vigente |
| --- | --- |
| Nome de cliente/funcionário | Até 100 caracteres no nome completo enviado. Começa por letra, aceita letras Unicode, espaços, ponto, hífen e apóstrofos reto/curvo. Uma palavra é válida; sobrenome separado é opcional. A digitação não remove caracteres silenciosamente |
| Comissão | 0–100%, até duas casas, limitada por `comercial.comissao_maxima`; comissão registrada e inalterada acima do teto permanece aceita, conforme o servidor |
| Marca/modelo | Obrigatórios, até 50 caracteres, pelo menos uma letra; `320i` e `Onix 1.0` são válidos |
| Cor | Obrigatória, até 30 caracteres; começa por letra, aceita letras, espaços e hífen (`Azul-marinho`) |
| Adesão de consórcio | Na criação, hoje ou futuro; na edição, datas passadas continuam permitidas. A alteração de data não introduz recálculo financeiro |
| Primeira parcela | Depois de hoje e até hoje + `financeiro.prazo_primeira_parcela`, inclusive. Mesma regra no financiamento independente, simulador que registra contrato e venda com novo financiamento |
| Prazo configurável | 1–365 dias. Decisão explícita do P.O. no Card #129 corrige a contradição de aceitar zero sem nenhuma data contratável. PUT com zero retorna 422; sem migration ou conversão automática de valores antigos |
| Venda | Data até hoje e desde hoje − `comercial.venda_dias_retroativos`, inclusive; valor máximo é preço × (1 + `comercial.venda_acrescimo_maximo`/100), arredondado em centavos. Retroatividade e acréscimo zero são válidos |
| Descrição financeira | Obrigatória, até 200 caracteres, pelo menos uma letra |

“Hoje” nos cadastros usa `America/Sao_Paulo`, coerente com o Clock do servidor.
Datas civis usam strings ISO e aritmética UTC de calendário, sem deslocamento pelo
fuso do navegador. As exceções históricas do Card #130, os lances, o crédito líquido
e o plano financeiro preservado continuam com seus contratos anteriores.

Erros de campo persistem até a edição correspondente. O cliente HTTP mantém o
tratamento comum de 400/401/403/409/422; os formulários usam os campos devolvidos
pela API. Campos com erro têm associação acessível; requisições usam travas e
identidade de tentativa/sessão para evitar duplicação e efeitos de respostas antigas.
