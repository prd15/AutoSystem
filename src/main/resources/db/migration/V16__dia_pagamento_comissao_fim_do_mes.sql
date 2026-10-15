-- V16: o dia de pagamento das comissoes (Configuracoes) passa a valer de verdade: a comissao gerada
-- pela venda vence nesse dia do mes da venda (31 = ultimo dia do mes). A decisao do P.O. de
-- 18/09/2026 e "vencimento no ultimo dia do mes da venda", e o valor de fabrica era 30, que nao
-- aparecia em lugar nenhum. Para o comportamento continuar o mesmo, o padrao passa a 31 e a linha
-- que ninguem editou pela tela (atualizado_por nulo) acompanha. Quem ja salvou as Configuracoes fica
-- com o dia que estava na tela.
ALTER TABLE configuracoes ALTER COLUMN dia_pagamento_comissao SET DEFAULT 31;

UPDATE configuracoes
   SET dia_pagamento_comissao = 31
 WHERE dia_pagamento_comissao = 30
   AND atualizado_por IS NULL;
