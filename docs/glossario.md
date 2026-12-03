# Glossário

Termos do negócio como o AutoSystem os usa, com o nome correspondente no código quando ele difere.
Use estes nomes em código, telas, cards e documentos.

## Pessoas e acesso

| Termo | Significado | No código |
|---|---|---|
| **Funcionário** | Pessoa que trabalha na loja, com cargo, comissão e situação. Pode existir sem acesso ao sistema | `Funcionario`, `funcionarios` |
| **Vendedor** | Funcionário que vende. Em vendas, reservas e comissões é sempre identificado pelo id do funcionário, nunca pelo nome | `vendedor_id` |
| **Conta de acesso** | Credencial de login (e-mail, senha e perfil). Opcional para o funcionário; a do administrador pode não ter funcionário | `Usuario`, `usuarios` |
| **Perfil** | Nível de permissão da conta: administrador, gerente ou vendedor | `Perfil` (`ADMIN`, `GERENTE`, `VENDEDOR`) |
| **Escopo** | O que a pessoa logada enxerga: a loja inteira (admin e gerente) ou só o que é dela (vendedor) | `EscopoVendas` |
| **Cliente** | Pessoa que compra, reserva, financia ou entra em consórcio. Identificada pelo CPF | `Cliente`, `clientes` |

## Estoque e vendas

| Termo | Significado | No código |
|---|---|---|
| **Veículo** | Carro do estoque, com preço de tabela e status | `Veiculo`, `veiculos` |
| **Status do veículo** | `disponivel` (à venda), `reservado` (com reserva ativa) ou `vendido` | `StatusVeiculo` |
| **Preço** | Preço de tabela do veículo | `preco` |
| **Dias em estoque** | Dias desde o cadastro do veículo | `dias_em_estoque` |
| **Veículo parado** | Disponível há 60 dias ou mais | — |
| **Reserva** | Compromisso de segurar um veículo para um cliente até uma data, com sinal | `Reserva`, `reservas` |
| **Sinal** | Valor pago pelo cliente para reservar | `valor_sinal` |
| **Validade da reserva** | Último dia em que a reserva vale; depois disso ela expira | `valida_ate` |
| **Status da reserva** | `ativa`, `convertida` (virou venda), `cancelada` ou `expirada` | `StatusReserva` |
| **Venda** | Registro da compra de um veículo por um cliente, feita por um vendedor | `Venda`, `vendas` |
| **Valor da venda** | Valor negociado, que pode ficar abaixo (desconto) ou acima (acréscimo) do preço | `valor_venda` |
| **Desconto** | Diferença para baixo entre preço e valor da venda; só à vista | — |
| **Acréscimo** | Diferença para cima entre valor da venda e preço | — |
| **Forma de pagamento da venda** | `avista`, `financiamento` ou `consorcio` | `FormaPagamentoVenda` |
| **Ticket médio** | Faturamento dividido pelo número de vendas do período | — |

## Financeiro

| Termo | Significado | No código |
|---|---|---|
| **Lançamento** | Movimento do caixa: uma entrada ou uma saída | `Lancamento`, `lancamentos` |
| **Entrada / saída** | Tipo do lançamento: dinheiro que entra ou que sai | `TipoLancamento` |
| **Categoria** | Classificação do lançamento (venda, comissão, despesa fixa, subsídio...) | `CategoriaLancamento` |
| **Pendente / pago** | Situação do lançamento | `StatusLancamento` |
| **Atrasado** | Pendente com data anterior a hoje; não é gravado, é calculado | — |
| **Quitar** | Marcar um lançamento como pago, com a forma e a data de hoje | `quitar` |
| **Forma de pagamento do lançamento** | Pix, transferência, boleto, cartão, dinheiro, financiamento ou consórcio | `FormaPagamento` |
| **Comissão** | Saída pendente gerada pela venda: valor da venda × percentual do vendedor | categoria `comissao` |
| **Fluxo de caixa** | Entradas, saídas e saldo por mês, só com o que foi pago | — |

## Financiamento e consórcio

| Termo | Significado | No código |
|---|---|---|
| **Instituição parceira** | Banco ou administradora de consórcio cadastrado pela loja | `Parceiro`, `parceiros` |
| **Banco** | Parceiro que financia o veículo e recebe as parcelas do cliente | `TipoParceiro.BANCO` |
| **Administradora** | Parceiro que administra os grupos de consórcio e recebe as parcelas | `TipoParceiro.ADMINISTRADORA` |
| **Financiamento** | Contrato com um banco para pagar o veículo em parcelas | `Financiamento`, `financiamentos` |
| **Entrada (do financiamento)** | Parte do valor do veículo paga à vista; não confundir com a entrada do caixa | `entrada` |
| **Valor financiado** | Valor do veículo menos a entrada | `valor_financiado` |
| **Tabela Price** | Sistema de parcelas fixas usado no cálculo do financiamento | `TabelaPrice` |
| **Taxa mensal** | Juros ao mês, guardados como fração (`0.0189` = 1,89%) | `taxa_mensal` |
| **CET** | Custo efetivo total; o sistema mostra a aproximação anual da taxa | — |
| **Consórcio** | Compra em grupo: o cliente paga parcelas e recebe uma carta de crédito quando contemplado | `Consorcio`, `consorcios` |
| **Grupo** | Grupo de consórcio com limite de carta, taxas e regras de lance | `GrupoConsorcio`, `consorcio_grupos` |
| **Cota** | A participação de um cliente num grupo; cada cota tem um número | `numero_cota` |
| **Carta de crédito** | Valor que a cota dá direito a usar na compra | `valor_carta` |
| **Lance** | Oferta para antecipar a contemplação: livre (valor), fixo (percentual da carta) ou embutido (sai da própria carta) | `TipoLance`, `LanceConsorcio` |
| **Crédito líquido** | Carta menos o lance embutido; é o máximo que a cota paga numa venda | — |
| **Contemplação** | Momento em que a cota ganha o direito de usar a carta | status `contemplado` |
| **1ª parcela** | Primeira parcela do financiamento ou da cota. A loja acompanha o contrato só até ela ser paga | `primeira_parcela_paga_em` |
| **Desconto da 1ª parcela** | Percentual de desconto dado na 1ª parcela paga até o vencimento, gravado na criação do contrato | `desconto_primeira_parcela` |
| **Subsídio da 1ª parcela** | Saída pendente criada quando o desconto é concedido; a loja acerta com o parceiro | categoria `subsidio` |

## Sistema

| Termo | Significado | No código |
|---|---|---|
| **Configurações** | Dados e limites da loja, ajustáveis pelo administrador | `Configuracao`, `configuracoes` |
| **Limites comerciais** | Teto de desconto, comissão máxima, dias retroativos e acréscimo da venda, faixas de lance, prazos | — |
| **Administrador inicial** | Primeira conta, criada pelas variáveis `ADMIN_EMAIL` e `ADMIN_SENHA` num banco vazio | `AdminInicial` |
