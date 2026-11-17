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

Este documento reúne regras atuais e registros históricos do protótipo. As regras confirmadas no back-end são identificadas por classe e método; as demais precisam ser confrontadas com a implementação antes de serem tratadas como contrato vigente. Validação de front não substitui validação no servidor.

## Regras de negócio

### Do escopo aprovado
| # | Regra | Onde | Observação |
|---|---|---|---|
| 1 | Registrar venda muda o veículo para `vendido` | `src/main/java/br/com/autosystem/venda/VendaService.java` (`gravar`) | Automático, sem escolha do usuário |
| 2 | Veículo `vendido` não pode ser vendido novamente | `src/main/java/br/com/autosystem/venda/VendaService.java` (`veiculoVendavel`) e `src/main/java/br/com/autosystem/veiculo/VeiculoService.java` (`listarVendaveis`) | A API impede a segunda venda e a listagem de vendáveis exclui veículos vendidos |
| 3 | Veículo com venda registrada não pode ser excluído | `src/main/java/br/com/autosystem/veiculo/VeiculoService.java` (`excluir`) | A API retorna conflito com dados da venda vinculada |
| 4 | `valor_venda` pode diferir do `preco` | `src/main/java/br/com/autosystem/venda/VendaService.java` (`validarDesconto`, `validarAcrescimoEData`) | Desconto somente à vista; acréscimo sujeito ao limite configurado |
| 5 | Veículo `vendido` não conta no estoque | `src/main/java/br/com/autosystem/veiculo/VeiculoService.java` (`resumo`) | O valor em estoque exclui veículos vendidos |
### Regras financeiras herdadas do protótipo — pendentes de confronto com a API
| # | Regra | Onde |
|---|---|---|
| 6 | Registrar venda cria **uma entrada paga** (o valor da venda) e **uma saída pendente** (comissão) | `financeiro/LancamentoService.java` (`registrarVenda`, a conferir) |
| 7 | Comissão é **1,5 % do valor negociado**, com vencimento no último dia do mês da venda | `financeiro/ComissaoService.java` e `financeiro/LancamentoService.java` (a conferir) |
| 8 | Lançamento com `venda_id` não pode ser excluído; só situação, forma e data mudam | `financeiro/LancamentoService.java` (a conferir) |
| 9 | "Atrasado" é derivado: pendente com data anterior a hoje | `financeiro/LancamentoService.java` (a conferir) |
| 10 | Saldo do período considera **só o que foi pago**; pendências aparecem à parte | `financeiro/FinanceiroService.java` (a conferir) |
| 11 | Ao quitar um lançamento vencido, a data passa a ser hoje | `financeiro/LancamentoService.java` (a conferir) |
| 12 | Custo de aquisição é um lançamento `compra_veiculo` vinculado ao veículo | `financeiro/LancamentoService.java` (a conferir) |
| 13 | Pagar comissões em lote quita todas as pendentes do vendedor de uma vez | `financeiro/ComissaoService.java` (a conferir) |
**Atenção — regra 6 (histórico):** a versão antiga do protótipo tratava o recebimento como entrada paga em Pix. A API atual registra diferentes formas de venda (`AVISTA`, `FINANCIAMENTO`, `CONSORCIO`) e chama `LancamentoService.registrarVenda` a partir de `VendaService.gravar`. O comportamento efetivo dos lançamentos por modalidade precisa ser confirmado em `LancamentoService.java`; não assumir recebimento integral em Pix nem um plano de parcelas sem verificar o código.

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

### Venda (formulário de vendas e `venda/VendaService.java`)
| Campo | Regra |
|---|---|
| Veículo | Obrigatório, só entre os não vendidos |
| Cliente | Obrigatório — existente ou cadastrado na hora (com as validações acima) |
| Vendedor | Obrigatório; a API valida vínculo e vendedor ativo, respeitando o escopo da sessão |
| Valor | Obrigatório, > 0; desconto apenas à vista e acréscimo sujeito ao limite configurado |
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

### Indicadores da visão geral (`indicador/IndicadorService.java`; conferir fórmulas)

```
veiculosEmEstoque  = contagem de veículos com status ≠ vendido
disponiveis        = contagem com status = disponivel
reservados         = contagem com status = reservado
valorEstoque       = soma de preco dos veículos com status ≠ vendido
vendasNoMes        = contagem de vendas com data_venda no mês corrente
faturamentoMes     = soma de valor_venda dessas vendas
vendasMesAnterior      = mesma contagem no mês anterior
faturamentoMesAnterior = mesma soma no mês anterior
variação (%)       = round(((atual − anterior) / anterior) × 100); 100 % quando anterior = 0 e atual > 0
```

### Séries de 6 meses (descrição histórica; conferir a API)

- **Faturamento** (`indicador/IndicadorService.java`; conferir): por mês, soma de `valor_venda` e contagem de vendas.

- **Fluxo de caixa** (`financeiro/FinanceiroService.java`; conferir): por mês, só lançamentos **pagos** — entradas, saídas,
  saldo do mês e saldo acumulado.

Os dois iteram os 6 meses a partir do mês corrente, inclusive meses vazios. No SQL, isso
pede `generate_series` (ou equivalente) para não sumir com mês sem movimento.

### Resumo financeiro (`financeiro/FinanceiroService.java`; conferir filtros; descrição histórica)

```

entradas         = soma de lançamentos pagos, tipo entrada, dentro do período
saidas           = soma de lançamentos pagos, tipo saída, dentro do período
saldo            = entradas − saidas
aReceber         = soma de TODOS os pendentes de entrada (ignora o período)
aPagar           = soma de TODOS os pendentes de saída (ignora o período)
atrasados        = contagem de pendentes com data < hoje (ignora o período)
previstoEntradas = soma de entradas do período, pagas ou não
previstoSaidas   = soma de saídas do período, pagas ou não

```

Note a assimetria proposital: realizado é filtrado por período, pendência é global. Faz
sentido na tela ("o que devo, independente de quando"), mas precisa estar explícito no
contrato da API para o back-end não "corrigir" isso por engano.

### Comissões (`financeiro/ComissaoService.java`; conferir cálculo e arredondamento; descrição histórica)

Agrupa lançamentos de categoria `comissao` por vendedor e devolve: número de vendas,
faturamento correspondente, comissão gerada, paga, pendente e os itens.

```

comissão de uma venda = round(valor_venda × 0,015)
vencimento            = último dia do mês da data da venda

```

O protótipo arredondava a comissão com `Math.round` (para inteiro). **O arredondamento atual ainda precisa ser confirmado** em `financeiro/ComissaoService.java` e `financeiro/LancamentoService.java`.

### Financiamento — Tabela Price (`frontend/src/lib/financeiro.ts`; `financiamento/FinanciamentoService.java`, conferir equivalência)

```

parcela = principal × i / (1 − (1 + i)^−n)          i = taxa mensal em fração, n = parcelas
juros da parcela k     = saldo devedor × i
amortização da parcela = parcela − juros
saldo                  = saldo − amortização
total pago             = parcela (arredondada, 2 casas) × n
juros totais           = total − principal (nunca negativo)
CET anual aproximado   = (1 + i)^12 − 1

```

Quando a taxa é zero, a parcela é `principal / n` (evita divisão por zero).

Simulação e contrato usam o **mesmo** total: a parcela arredondada para 2 casas vezes `n`
(QA #53; antes a simulação multiplicava a parcela sem arredondar e o total diferia do contrato em
centavos). Com taxa zero o arredondamento pode deixar o total alguns centavos abaixo do principal
(100.000 / 48 → 2.083,33 × 48 = 99.999,84); nesse caso os juros ficam em 0.

O simulador mostra as 5 primeiras linhas da tabela de amortização. Desde a `V18` a loja não
acompanha as parcelas depois da 1ª (ver abaixo), então `parcelas_pagas` e a "próxima parcela"
deixaram de valer na API; a coluna fica no banco como registro dos contratos antigos.

### Financiamento e consórcio por instituições parceiras, só até a 1ª parcela (`V18`)

Origem: revisão do sistema com o professor (nov/2026). O banco paga o veículo à loja e recebe as
parcelas do cliente; no consórcio, a parcela é paga à administradora. A loja intermedia e acompanha
o contrato ou a cota **até a 1ª parcela**. Implementação: `parceiro/ParceiroService.java`,
`financiamento/FinanciamentoService.java`, `consorcio/ConsorcioService.java`,
`commons/DescontoPrimeiraParcela.java` e `commons/AtrasoPrimeiraParcela.java`.

```

Financiamento: em_analise → aprovado → aguardando_primeira_parcela → primeira_parcela_paga (final)
               qualquer um antes da 1ª parcela → cancelado (final)
Consórcio:     em_analise ⇄ aguardando_primeira_parcela ⇄ cancelado
               aguardando_primeira_parcela → ativo (1ª paga) → contemplado → encerrado (venda)

desconto da 1ª parcela (R$) = parcela × percentual gravado no contrato/cota ÷ 100   (2 casas, HALF_UP)
1ª parcela com desconto     = parcela − desconto
desconto na confirmação     = desconto, se data do pagamento ≤ vencimento; senão 0
dias em atraso              = hoje − vencimento, se aguarda a 1ª parcela e hoje > vencimento; senão 0

```

- **Parceiro do tipo certo e ativo** em contrato ou cota novos: banco no financiamento (também o
  criado com a venda) e a administradora do grupo na cota. Contrato e cota antigos continuam com o
  parceiro com que foram feitos, mesmo que ele seja inativado depois.
- **Percentual gravado na criação:** `financeiro.desconto_primeira_parcela` (contrato) e
  `consorcio.desconto_primeira_parcela` (cota), de 0 a 10%, inicial 5% (a confirmar com o P.O.).
  Mudar as Configurações não muda contratos e cotas já feitos.
- **Vencimento:** no financiamento é o `inicio`; na cota, `vencimento_primeira_parcela` (padrão:
  a data de adesão; até `financeiro.prazo_primeira_parcela` dias depois dela).
- **Subsídio:** desconto maior que zero na confirmação vira uma saída **pendente** no caixa,
  categoria `subsidio` ("Subsídio da 1ª parcela"), com vencimento no dia do pagamento. O gerente a
  quita quando acertar com o banco ou a administradora.
- **Depois da 1ª parcela** o contrato não muda mais de status e a cota só passa a contemplada
  (`409`); a cota com a 1ª parcela confirmada também não se exclui.
- Exemplo: parcela de R$ 2.693,56 com 5% → desconto R$ 134,68, 1ª parcela R$ 2.558,88 se paga até o
  vencimento; um dia depois, R$ 2.693,56 e nenhum subsídio.

### Derivações da tela de estoque

```

dias em estoque = hoje − criado_em, em dias, mínimo 0        (lib/format.ts:42)
veículo parado  = status ≠ vendido e dias ≥ 60               (estoque-page.tsx:452)
reserva antiga  = status = reservado e dias ≥ 30             (quadro-view.tsx:25)
recém-chegado   = status = disponivel e dias ≤ 3             (quadro-view.tsx:27)
valor filtrado  = soma de preco da seleção, excluindo vendidos (estoque-page.tsx:277)

```

Os limites 60, 30 e 3 estão fixos no código. Se a loja quiser ajustar, viram configuração.

### Derivações da tela de vendas

```

ticket médio     = faturamento do período / número de vendas
desconto total   = Σ (preco do veículo − valor_venda)          negativo = vendeu acima da tabela
vendedor destaque = maior soma de valor_venda no período

```

## Transações — fluxo de registro de venda

`VendaService.gravar` grava a venda, muda o veículo para `VENDIDO` e aciona `LancamentoService.registrarVenda`. A execução precisa ser atômica para evitar uma venda registrada parcialmente. O fluxo histórico descrevia os seguintes efeitos:

1. Inserção da venda.
2. Alteração do status do veículo para `vendido`.
3. Registro da entrada financeira.
4. Registro da comissão.

**Atenção:** a natureza, o status e a data dos lançamentos financeiros variam conforme a implementação atual e devem ser conferidos em `LancamentoService.java` para cada modalidade. A API dispõe de `POST /api/vendas` e de registro com novo financiamento; não cabe ao front realizar as etapas da transação separadamente.

O pagamento de comissões em lote deve ser conferido em `financeiro/ComissaoService.java`, inclusive atomicidade e critérios de seleção.

## Duplicação de validação — diretriz de implementação

O back-end já implementa validações de negócio. A tabela registra alternativas arquiteturais; a diretriz adotada deve manter a autoridade das validações no servidor.
| Caminho | Custo | Risco |
|---|---|---|
| Escrever duas vezes (TS no front, linguagem X no back) | Médio | Divergirem com o tempo |
| Back-end como fonte única; front só exibe o erro que voltou | Baixo | Formulário fica lento, pior experiência |
| Regras no back, validação de formato repetida no front | Médio | O que o time normalmente faz — recomendado |
Diretriz: o front valida formato e obrigatoriedade para resposta imediata; o back-end valida novamente, inclusive unicidade, permissões e regras de negócio.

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
