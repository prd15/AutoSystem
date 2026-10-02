-- V11: POST /api/vendas completo (card D1).
-- 1) Vendedor guardado so por id (item BANCO): o vinculo vendas.vendedor_id passa a ser a unica
--    fonte e a coluna de texto livre sai. A API continua devolvendo o nome, lido de funcionarios.
-- 2) A venda passa a guardar a forma de pagamento e o financiamento/consorcio usado.

-- Migracao do dado existente: venda ainda sem vinculo ganha o funcionario cujo nome casa com o
-- texto (sem diferenciar maiusculas nem espacos nas pontas), desde que o nome seja unico.
UPDATE vendas v
SET vendedor_id = f.id
FROM funcionarios f
WHERE v.vendedor_id IS NULL
  AND lower(trim(f.nome)) = lower(trim(v.vendedor))
  AND (SELECT count(*) FROM funcionarios f2 WHERE lower(trim(f2.nome)) = lower(trim(v.vendedor))) = 1;

-- Venda que nao casou com exatamente um funcionario nao pode ser migrada sem perder o vendedor:
-- a migration para com a lista, em vez de apagar o nome em silencio.
DO $$
DECLARE
    pendentes TEXT;
BEGIN
    SELECT string_agg(format('venda %s (vendedor "%s")', id, vendedor), ', ' ORDER BY id)
    INTO pendentes
    FROM vendas
    WHERE vendedor_id IS NULL;

    IF pendentes IS NOT NULL THEN
        RAISE EXCEPTION 'V11: vendas sem funcionario correspondente ao nome do vendedor: %. '
            'Cadastre o funcionario (ou corrija o nome) e rode a migration de novo.', pendentes;
    END IF;
END $$;

ALTER TABLE vendas ALTER COLUMN vendedor_id SET NOT NULL;
ALTER TABLE vendas DROP COLUMN vendedor;

-- Vendas anteriores a esta entrega nao guardavam a forma: entram como a vista (sem vinculo), que e
-- o unico valor coerente com financiamento_id e consorcio_id nulos.
ALTER TABLE vendas
    ADD COLUMN forma_pagamento  VARCHAR(13) NOT NULL DEFAULT 'avista'
        CHECK (forma_pagamento IN ('avista', 'financiamento', 'consorcio')),
    ADD COLUMN financiamento_id BIGINT REFERENCES financiamentos(id) ON DELETE RESTRICT,
    ADD COLUMN consorcio_id     BIGINT REFERENCES consorcios(id)     ON DELETE RESTRICT;

ALTER TABLE vendas ALTER COLUMN forma_pagamento DROP DEFAULT;

-- A forma manda no vinculo: a vista sem nenhum, financiamento so com contrato, consorcio so com cota.
ALTER TABLE vendas ADD CONSTRAINT venda_forma_coerente CHECK (
       (forma_pagamento = 'avista'        AND financiamento_id IS NULL     AND consorcio_id IS NULL)
    OR (forma_pagamento = 'financiamento' AND financiamento_id IS NOT NULL AND consorcio_id IS NULL)
    OR (forma_pagamento = 'consorcio'     AND consorcio_id IS NOT NULL     AND financiamento_id IS NULL)
);

-- Um contrato e uma cota pagam no maximo uma venda (o service checa antes; aqui segura a corrida).
ALTER TABLE vendas ADD CONSTRAINT venda_unica_por_financiamento UNIQUE (financiamento_id);
ALTER TABLE vendas ADD CONSTRAINT venda_unica_por_consorcio     UNIQUE (consorcio_id);
