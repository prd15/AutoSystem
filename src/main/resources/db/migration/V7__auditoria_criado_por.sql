-- V7: auditoria de autoria (card B3). Alem de quando (criado_em/atualizado_em) passamos a
-- registrar QUEM criou/alterou (@CreatedBy/@LastModifiedBy). Anulavel: registros do seed e
-- operacoes sem usuario logado ficam com autor nulo.
-- Colunas simples (guardam o id do usuario), SEM FK para usuarios: uma FK aqui faria o
-- TRUNCATE ... CASCADE de usuarios (usado nos testes) apagar tambem estas tabelas.
ALTER TABLE veiculos      ADD COLUMN criado_por BIGINT, ADD COLUMN atualizado_por BIGINT;
ALTER TABLE clientes      ADD COLUMN criado_por BIGINT, ADD COLUMN atualizado_por BIGINT;
ALTER TABLE funcionarios  ADD COLUMN criado_por BIGINT, ADD COLUMN atualizado_por BIGINT;
ALTER TABLE usuarios      ADD COLUMN criado_por BIGINT, ADD COLUMN atualizado_por BIGINT;
ALTER TABLE configuracoes ADD COLUMN criado_por BIGINT, ADD COLUMN atualizado_por BIGINT;
