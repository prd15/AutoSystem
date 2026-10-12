-- V12: lance fixo e lance embutido no consorcio.
-- As duas regras sao do GRUPO (como as taxas): o lance fixo e um percentual da carta definido pela
-- administradora para o grupo, e o lance embutido usa parte da propria carta, ate um teto.
-- Percentuais em % (25.00 = 25%). Os valores iniciais sao os mais comuns do mercado e valem para os
-- cinco grupos semeados na V10; depois disso cada grupo pode ter os seus.

ALTER TABLE consorcio_grupos
    ADD COLUMN lance_fixo_percentual NUMERIC(5,2) NOT NULL DEFAULT 25.00
        CHECK (lance_fixo_percentual > 0 AND lance_fixo_percentual <= 100),
    ADD COLUMN lance_embutido_maximo NUMERIC(5,2) NOT NULL DEFAULT 30.00
        CHECK (lance_embutido_maximo > 0 AND lance_embutido_maximo <= 100);

-- Grupo novo precisa dizer os proprios percentuais.
ALTER TABLE consorcio_grupos
    ALTER COLUMN lance_fixo_percentual DROP DEFAULT,
    ALTER COLUMN lance_embutido_maximo DROP DEFAULT;

-- Novo tipo de lance: embutido. A regra "sem lance <=> sem valor" (consorcio_lance_coerente) continua.
ALTER TABLE consorcios DROP CONSTRAINT consorcios_tipo_lance_check;
ALTER TABLE consorcios ADD CONSTRAINT consorcios_tipo_lance_check
    CHECK (tipo_lance IN ('sem_lance', 'livre', 'fixo', 'embutido'));
