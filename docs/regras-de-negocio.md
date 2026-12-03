# Regras de negócio

As regras que o AutoSystem aplica, com o lugar onde cada uma está implementada. O servidor é a
autoridade: o front repete as validações de formato para dar retorno imediato, mas o back-end valida
tudo de novo, inclusive unicidade, permissões e regras comerciais. Os limites ajustáveis vêm das
**Configurações** (tabela `configuracoes`, ver [Modelo de dados](modelo-de-dados.md#configuracoes)).

"Hoje" é sempre a data em `America/Sao_Paulo`, vinda do `Clock` do servidor. Datas trafegam como
texto `yyyy-mm-dd`, sem conversão de fuso no navegador.

## Estoque

| Regra | Onde |
|---|---|
| Veículo vendido não pode ser vendido de novo; a lista de vendáveis exclui os vendidos | `VendaService.veiculoVendavel`, `VeiculoService.listarVendaveis` e a constraint `venda_unica_por_veiculo` |
| Veículo com venda registrada não pode ser excluído (`409` com os dados da venda) | `VeiculoService.excluir` |
| O status `reservado` só vem de uma reserva; o cadastro do veículo não oferece esse status | `VeiculoService` |
| Veículo vendido não conta no estoque nem no valor em estoque | `VeiculoService.resumo` |
| Placa opcional, única quando preenchida, nos padrões antigo (`ABC1234`) e Mercosul (`ABC1D23`) | `VeiculoRequest`, índice `idx_veiculos_placa` |

Avisos da tela de estoque (só apresentação, em `frontend/src/features/estoque`):

```
dias em estoque     = hoje − criado_em, mínimo 0
veículo parado      = disponível há 60 dias ou mais
recém-chegado       = disponível há 3 dias ou menos
reserva perto de vencer = falta 1 dia ou menos para valida_ate
```

## Reservas

Implementação: `reserva/ReservaService.java` e `reserva/ReservaExpiracao.java`.

- Só veículo **disponível** pode ser reservado. A reserva grava cliente, vendedor, sinal e validade, e
  o veículo passa a `reservado` na mesma transação.
- **Sinal** maior que zero e no máximo o preço do veículo.
- **Validade** opcional: sem data, vale hoje + `prazo_reserva_dias` (padrão 7, de 1 a 30); informada,
  vai de hoje até esse mesmo limite.
- Só uma reserva **ativa** por veículo.
- **Cancelar** só a reserva ativa, com motivo opcional; o veículo volta a `disponivel`. Cancelar uma
  reserva já vencida responde `409` e grava a expiração.
- **Expiração:** uma rotina diária (00:05, horário de Brasília) marca como `expirada` as reservas
  vencidas e devolve os veículos ao estoque. Toda leitura de reservas faz a mesma conferência antes.
- **Venda de veículo reservado:** só para o cliente da reserva. A venda marca a reserva como `convertida`.
- O vendedor reserva em nome próprio e só vê e cancela as próprias reservas; admin e gerente fazem tudo.
- Reserva, cancelamento e venda do mesmo veículo travam a linha do veículo antes de agir, sempre na
  mesma ordem, para que duas operações simultâneas não se atropelem.

## Vendas

Implementação: `venda/VendaService.java`.

| Regra | Detalhe |
|---|---|
| Veículo | Obrigatório e ainda não vendido; se reservado, só para o cliente da reserva |
| Cliente | Existente ou cadastrado na própria venda, com as mesmas validações do cadastro |
| Vendedor | Funcionário ativo. O vendedor logado vende sempre em nome próprio; admin e gerente escolhem |
| Data | Não pode ser futura nem anterior a hoje − `venda_dias_retroativos` (padrão 30 dias) |
| Desconto | Só à vista e até `limite_desconto` (padrão 10%, teto de 10% nas Configurações) |
| Acréscimo | Valor até preço × (1 + `venda_acrescimo_maximo` / 100), arredondado em centavos (padrão 20%) |
| Forma de pagamento | `avista`, `financiamento` (contrato existente ou criado na venda) ou `consorcio` (cota do mesmo cliente, com crédito líquido suficiente) |

**Registrar a venda é uma transação só.** Numa única operação o servidor grava a venda, marca o
veículo como `vendido`, converte a reserva (se houver), ativa o vínculo com o financiamento ou encerra
a cota de consórcio e lança no caixa:

1. uma **entrada paga** com o valor da venda, na data da venda. A forma no caixa é `pix` na venda à
   vista, `financiamento` ou `consorcio` nas demais;
2. uma **saída pendente de comissão**, se o valor for maior que zero (ver Comissões).

O front não executa essas etapas separadamente: tudo passa por `POST /api/vendas` ou
`POST /api/vendas/com-financiamento` ([Contrato da API](contrato-de-api.md#vendas)).

## Caixa (lançamentos)

Implementação: `financeiro/LancamentoService.java` e `financeiro/FinanceiroService.java`.

- Lançamento tem tipo (`entrada` ou `saida`), categoria, descrição (até 200 caracteres, com pelo
  menos uma letra), valor maior que zero, vencimento e situação (`pago` ou `pendente`).
- **Forma de pagamento é obrigatória** quando o lançamento está pago, e a data de pagamento não pode ser futura.
- Categorias por tipo: entrada aceita `venda`, `oficina`, `financiamento` e `outros`; saída aceita
  `compra_veiculo`, `comissao`, `despesa_fixa`, `oficina`, `marketing`, `impostos` e `outros`.
  `subsidio` só é criado pelo sistema.
- **Lançamento gerado por venda** não pode ser excluído; só situação, forma e data mudam.
- **Quitar** um lançamento grava o pagamento com a data de hoje.
- **Atrasado** é derivado: pendente com data anterior a hoje.

Resumo financeiro do período:

```
entradas e saídas = soma dos lançamentos PAGOS do período, por tipo
saldo             = entradas − saídas
a receber / pagar = soma de TODOS os pendentes, por tipo (ignora o período)
atrasados         = quantidade de pendentes com data < hoje (ignora o período)
previsto          = soma do período por tipo, pago ou não
```

A assimetria é proposital: o realizado respeita o período, e as pendências mostram tudo o que está
em aberto, de qualquer data. As séries mensais (fluxo de caixa e faturamento) incluem meses sem
movimento.

## Comissões

Implementação: `LancamentoService.registrarVenda` e `financeiro/ComissaoService.java`.

```
comissão  = valor da venda × percentual do vendedor ÷ 100   (2 casas, HALF_UP)
vencimento = dia_pagamento_comissao do mês da venda (31 = último dia do mês);
             se esse dia já passou em relação à data da venda, o mesmo dia no mês seguinte
```

- O percentual é o do cadastro do funcionário, de 0% até `comissao_maxima` (padrão 10%).
  Comissão já gravada acima do teto continua aceita enquanto não for alterada.
- Comissão que arredonda para zero (vendedor com 0%) não vira lançamento.
- As comissões são agrupadas pelo **id do vendedor**, nunca pelo nome: homônimos são pessoas diferentes.
- **Pagar comissões** quita de uma vez todas as pendentes do vendedor, com a forma informada e a data
  de hoje. As linhas ficam travadas durante a operação, então duas chamadas simultâneas não pagam a
  mesma comissão duas vezes.

## Financiamento

Implementação: `financiamento/FinanciamentoService.java` e `financiamento/TabelaPrice.java`.

### Tabela Price

```
parcela        = principal × i / (1 − (1 + i)^−n)      i = taxa mensal (fração), n = parcelas
               = principal / n quando i = 0
juros da parcela k    = saldo devedor × i
amortização           = parcela − juros
total                 = parcela (arredondada em 2 casas) × n
juros totais          = total − principal, nunca negativo
CET anual aproximado  = (1 + i)^12 − 1
```

Simulação e contrato usam o mesmo total (parcela arredondada vezes `n`). Prazos aceitos: 12, 24, 36,
48, 60 ou 72 meses. Entrada maior ou igual a zero e menor que o valor do veículo.

### 1ª parcela

A **1ª parcela** vence depois de hoje e até hoje + `prazo_primeira_parcela` dias (padrão 30, de 1 a 365).
A mesma regra vale no contrato avulso, no simulador e na venda com financiamento novo.

## Financiamento e consórcio até a 1ª parcela

Implementação: `parceiro/ParceiroService.java`, `FinanciamentoService`, `ConsorcioService`,
`commons/DescontoPrimeiraParcela.java` e `commons/AtrasoPrimeiraParcela.java`.

O banco paga o veículo à loja e recebe as parcelas do cliente; no consórcio, as parcelas vão para a
administradora. A loja intermedia e acompanha o contrato ou a cota **só até a 1ª parcela**
([ADR 0003](adr/0003-financiamento-e-consorcio-ate-a-primeira-parcela.md)).

```
Financiamento: em_analise → aprovado → aguardando_primeira_parcela → primeira_parcela_paga (final)
               qualquer status antes da 1ª parcela → cancelado (final)
Consórcio:     em_analise ⇄ aguardando_primeira_parcela ⇄ cancelado
               aguardando_primeira_parcela → ativo (1ª paga) → contemplado → encerrado (venda)

desconto da 1ª parcela (R$) = parcela × percentual gravado ÷ 100   (2 casas, HALF_UP)
1ª parcela com desconto     = parcela − desconto
desconto na confirmação     = o desconto, se pago até o vencimento; senão 0
dias em atraso              = hoje − vencimento, se ainda aguarda a 1ª parcela e venceu; senão 0
```

- **Parceiro do tipo certo e ativo** em contrato ou cota novos: banco no financiamento, a
  administradora do grupo na cota. Contratos antigos mantêm o parceiro mesmo que ele seja inativado.
- **O percentual de desconto é gravado na criação** (Configurações, 0 a 10%, padrão 5%). Mudar as
  Configurações depois não altera contratos e cotas existentes.
- **Vencimento da 1ª parcela:** no financiamento, a data `inicio`; na cota,
  `vencimento_primeira_parcela`, que por padrão é a data de adesão e vai até
  `prazo_primeira_parcela` dias depois dela.
- **Subsídio:** desconto maior que zero na confirmação gera uma saída **pendente** `subsidio`
  ("Subsídio da 1ª parcela"), com vencimento no dia do pagamento. O gerente a quita quando acertar com
  o banco ou a administradora.
- **Depois da 1ª parcela** o contrato não muda mais de status e a cota só pode passar a contemplada
  (`409` nos demais casos); a cota com a 1ª parcela confirmada não pode ser excluída.
- Só admin e gerente confirmam o pagamento da 1ª parcela.

Exemplo: parcela de R$ 2.693,56 com 5% → desconto de R$ 134,68 e 1ª parcela de R$ 2.558,88 se paga até
o vencimento; paga um dia depois, R$ 2.693,56 e nenhum subsídio.

## Consórcio

Implementação: `consorcio/ConsorcioService.java`, `consorcio/LanceConsorcio.java` e
`consorcio/PlanoConsorcio.java`.

- Carta de pelo menos R$ 10.000,00 e no máximo o limite do grupo. Em edição, o mínimo só se aplica se
  o valor da carta mudar.
- Prazos aceitos: 36, 48, 60, 72, 80, 100 ou 120 meses. Taxas do grupo são copiadas na adesão.
- Data de adesão: hoje ou futura na criação; datas passadas continuam válidas na edição.
- Mudar carta, grupo ou parcelas recalcula o plano pelas taxas do grupo. Operações de status,
  cancelamento ou edição cadastral **preservam** taxas, total do plano e parcela já registrados.

| Lance | Regra |
|---|---|
| Livre | Valor em R$ maior que zero e até o valor da carta |
| Fixo | Percentual da carta, com até 2 casas, dentro da faixa das Configurações (padrão 20% a 30%). O servidor calcula o valor em R$ e grava o percentual escolhido. Sem percentual na criação, vale o do grupo, preso à faixa |
| Embutido | Valor em R$ até o menor teto entre o do grupo e o das Configurações (padrão 30%). Sai da própria carta e reduz o crédito líquido; as parcelas continuam calculadas sobre a carta inteira |

Cotas com lance fixo anteriores à V15 não têm percentual gravado: a API devolve `null` e preserva o
valor do lance enquanto carta, grupo e modalidade não mudarem. Para recalcular, o percentual precisa
ser informado. A venda por consórcio é limitada ao crédito líquido da cota.

## Funcionários e acesso

Decisão de origem: [ADR 0002](adr/0002-usuarios-funcionarios-e-perfis.md).

| Regra | Efeito |
|---|---|
| Inativar o funcionário | Desativa a conta de acesso dele; a sessão aberta cai na próxima requisição |
| Reativar o funcionário | **Não** reativa o acesso: quem gerencia o acesso decide |
| Ativar o acesso de funcionário inativo | Recusado (`409`) |
| E-mail de acesso e e-mail cadastral | Não se cruzam entre pessoas diferentes (`409` em `campos.email`) |
| Conta de administrador | Só administrador atribui o perfil `admin`, altera uma conta `admin` ou redefine a senha dela (`403` para gerente) |
| Própria conta | Ninguém inativa o próprio funcionário, desativa o próprio acesso ou muda o próprio perfil (`409`) |

## Validações de cadastro

| Campo | Regra |
|---|---|
| Nome de pessoa (cliente, funcionário) | Até 100 caracteres. Começa por letra e aceita letras com acento, espaço, ponto, hífen e apóstrofo |
| CPF | 11 dígitos com dígitos verificadores válidos; sequências repetidas (`111.111.111-11`) são recusadas; único por cadastro |
| Telefone | Pelo menos 10 dígitos (com DDD) |
| E-mail | Opcional no cliente; quando preenchido, formato válido |
| Marca e modelo | Obrigatórios, até 50 caracteres, com pelo menos uma letra (`320i` e `Onix 1.0` são válidos) |
| Cor | Obrigatória, até 30 caracteres; letras, espaço e hífen (`Azul-marinho`) |
| Ano | De 1950 até o ano atual + 1 |
| Quilometragem | Inteiro maior ou igual a zero |
| Preço | Maior que zero |
| Comissão | De 0% a 100%, até 2 casas, limitada por `comissao_maxima` |

Os formulários mostram o erro no campo devolvido pela API (`campos`) e o mantêm até a pessoa editar
aquele campo. As mensagens estão no [Contrato da API](contrato-de-api.md#padrão-de-erro).

## Indicadores e relatórios

Implementação: `indicador/IndicadorService.java` e `relatorio/RelatorioService.java`.

```
veículos em estoque = veículos com status ≠ vendido   (disponíveis e reservados separados)
valor em estoque    = soma do preço desses veículos
vendas do mês       = vendas com data no mês corrente; faturamento = soma de valor_venda
mês anterior        = as mesmas contas no mês anterior, para a variação
ticket médio        = faturamento ÷ número de vendas do período
```

Vendas e faturamento respeitam o escopo de quem consulta: o vendedor vê só as próprias vendas;
admin e gerente, a loja inteira. O estoque é sempre o da loja toda.
