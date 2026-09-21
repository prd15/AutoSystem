-- V6: vinculo usuario <-> funcionario (card B2). Um funcionario tem no maximo UMA conta de
-- login (UNIQUE); a conta pode existir sem funcionario (ex.: admin do sistema).
ALTER TABLE usuarios
    ADD COLUMN funcionario_id BIGINT UNIQUE REFERENCES funcionarios(id) ON DELETE RESTRICT;
