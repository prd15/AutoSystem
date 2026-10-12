-- V13: limites das decisoes do P.O. passam a viver nas Configuracoes (registro unico), para o admin
-- mudar sem deploy. Percentuais em % (10.00 = 10%); prazos em dias. Os valores iniciais sao os da decisao.
ALTER TABLE configuracoes
    ADD COLUMN comissao_maxima          NUMERIC(5,2) NOT NULL DEFAULT 10.00
        CHECK (comissao_maxima >= 0 AND comissao_maxima <= 100),
    ADD COLUMN venda_dias_retroativos   INTEGER      NOT NULL DEFAULT 30
        CHECK (venda_dias_retroativos >= 0 AND venda_dias_retroativos <= 365),
    ADD COLUMN venda_acrescimo_maximo   NUMERIC(5,2) NOT NULL DEFAULT 20.00
        CHECK (venda_acrescimo_maximo >= 0 AND venda_acrescimo_maximo <= 100),
    ADD COLUMN lance_fixo_minimo        NUMERIC(5,2) NOT NULL DEFAULT 20.00
        CHECK (lance_fixo_minimo > 0 AND lance_fixo_minimo <= 100),
    ADD COLUMN lance_fixo_maximo        NUMERIC(5,2) NOT NULL DEFAULT 30.00
        CHECK (lance_fixo_maximo > 0 AND lance_fixo_maximo <= 100),
    ADD COLUMN lance_embutido_maximo    NUMERIC(5,2) NOT NULL DEFAULT 30.00
        CHECK (lance_embutido_maximo > 0 AND lance_embutido_maximo <= 100),
    ADD CONSTRAINT configuracoes_lance_fixo_faixa CHECK (lance_fixo_minimo <= lance_fixo_maximo);

-- Cotas com lance fixo gravado antes da V12 guardam um valor livre. O lance fixo agora e calculado
-- (percentual do grupo, dentro da faixa das Configuracoes); recalcula as existentes pela mesma conta
-- do ConsorcioService, para o dado antigo nao divergir do que a API passa a devolver.
UPDATE consorcios c
   SET valor_lance = ROUND(c.valor_carta * LEAST(GREATEST(g.lance_fixo_percentual, cfg.lance_fixo_minimo),
                                                 cfg.lance_fixo_maximo) / 100, 2)
  FROM consorcio_grupos g, (SELECT lance_fixo_minimo, lance_fixo_maximo FROM configuracoes ORDER BY id LIMIT 1) cfg
 WHERE g.codigo = c.grupo
   AND c.tipo_lance = 'fixo';
