-- Novos atributos descritivos do veiculo (todos opcionais).
ALTER TABLE veiculos ADD COLUMN versao VARCHAR(50);

ALTER TABLE veiculos ADD COLUMN combustivel VARCHAR(10)
    CHECK (combustivel IN ('gasolina', 'etanol', 'flex', 'diesel', 'hibrido', 'eletrico'));

ALTER TABLE veiculos ADD COLUMN cambio VARCHAR(12)
    CHECK (cambio IN ('manual', 'automatico', 'automatizado', 'cvt'));
