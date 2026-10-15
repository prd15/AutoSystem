-- Não reconstruir percentuais históricos a partir de valores monetários arredondados.
-- NULL significa percentual original desconhecido. Nenhum valor financeiro é atualizado.
ALTER TABLE consorcios ADD COLUMN percentual_lance NUMERIC(5,2);
ALTER TABLE consorcios ADD CONSTRAINT consorcios_percentual_lance_coerente
    CHECK (percentual_lance IS NULL OR
           (tipo_lance = 'fixo' AND percentual_lance > 0 AND percentual_lance <= 100));
-- O mínimo de R$ 10.000 é validado no serviço na criação/alteração efetiva da carta,
-- sem CHECK retroativo que inviabilize a manutenção de cotas históricas.
