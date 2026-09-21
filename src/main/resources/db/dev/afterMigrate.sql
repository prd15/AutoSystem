-- Seed de demonstracao (perfil dev). Callback afterMigrate: roda apos as migrations.
-- Idempotente: so popula quando a base esta vazia. Atende o escopo (>=10 veiculos, >=3 vendas):
-- 15 veiculos, 5 clientes, 4 vendas.
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM veiculos) THEN

        INSERT INTO veiculos (marca, modelo, ano, cor, quilometragem, preco, placa, status) VALUES
            ('Honda',      'Civic EXL',        2021, 'Prata',    42300, 129900.00, 'RKA2B31', 'disponivel'),
            ('Toyota',     'Corolla XEI',      2022, 'Branco',   31000, 142500.00, 'BRA1C23', 'disponivel'),
            ('Volkswagen', 'Nivus Highline',   2023, 'Cinza',    18500, 138000.00, 'GHI4D56', 'disponivel'),
            ('Chevrolet',  'Onix Premier',     2022, 'Preto',    27400,  98500.00, 'JKL5E78', 'disponivel'),
            ('Hyundai',    'HB20 Diamond',     2021, 'Vermelho', 39900,  84900.00, 'MNO6F90', 'disponivel'),
            ('Jeep',       'Renegade Longitude',2020,'Branco',   61200, 112000.00, 'PQR7G12', 'reservado'),
            ('Fiat',       'Pulse Impetus',    2023, 'Cinza',    15200, 116900.00, 'STU8H34', 'reservado'),
            ('Renault',    'Kwid Zen',         2022, 'Laranja',  22100,  62900.00, NULL,      'disponivel'),
            ('Nissan',     'Kicks SV',         2021, 'Prata',    48700, 105000.00, 'VWX9J56', 'disponivel'),
            ('Ford',       'Ranger XLT',       2019, 'Preto',    88000, 189900.00, NULL,      'disponivel'),
            ('Toyota',     'Hilux SRV',        2020, 'Prata',    72000, 245000.00, 'YZA0K78', 'disponivel'),
            ('Volkswagen', 'T-Cross Comfort',  2022, 'Azul',     25600, 124900.00, NULL,      'disponivel'),
            ('Chevrolet',  'Tracker LTZ',      2023, 'Branco',   12300, 139900.00, 'BCD1L90', 'disponivel'),
            ('Honda',      'City Touring',     2022, 'Cinza',    33400, 109900.00, NULL,      'disponivel'),
            ('Fiat',       'Argo Trekking',    2021, 'Vermelho', 41500,  76900.00, 'EFG2M13', 'disponivel');

        INSERT INTO clientes (nome, cpf, telefone, email) VALUES
            ('Marina Alves Ribeiro',  '48211390027', '(34) 99999-0001', 'marina@exemplo.com'),
            ('Rodrigo Pacheco Lima',  '31584200960', '(34) 99999-0002', 'rodrigo@exemplo.com'),
            ('Camila Souza Andrade',  '10520070028', '(34) 99999-0003', NULL),
            ('Felipe Nunes Carvalho', '15350946056', '(34) 99999-0004', 'felipe@exemplo.com'),
            ('Aline Barbosa Rocha',   '04998529017', '(34) 99999-0005', NULL);

        -- 4 vendas: marca os veiculos como vendido e registra a venda
        UPDATE veiculos SET status = 'vendido'
            WHERE placa IN ('RKA2B31', 'GHI4D56', 'JKL5E78', 'MNO6F90');

        INSERT INTO vendas (veiculo_id, cliente_id, vendedor, valor_venda, data_venda)
        SELECT v.id, c.id, d.vendedor, d.valor, d.data
        FROM (VALUES
            ('RKA2B31', '48211390027', 'Alan Ferreira',  125000.00, DATE '2026-09-03'),
            ('GHI4D56', '31584200960', 'Beatriz Ramos',  135000.00, DATE '2026-09-07'),
            ('JKL5E78', '10520070028', 'Caio Monteiro',   95000.00, DATE '2026-08-22'),
            ('MNO6F90', '15350946056', 'Alan Ferreira',   83000.00, DATE '2026-09-10')
        ) AS d(placa, cpf, vendedor, valor, data)
        JOIN veiculos v ON v.placa = d.placa
        JOIN clientes c ON c.cpf = d.cpf;

    END IF;

    -- Funcionarios (card B1): 4 vendedores + 1 gerente, iguais ao seed do front (store.ts).
    IF NOT EXISTS (SELECT 1 FROM funcionarios) THEN

        INSERT INTO funcionarios (nome, cpf, telefone, email, cargo, comissao, status, data_admissao) VALUES
            ('Patrícia Gomes',    '12345678910', '(34) 99999-1001', 'patricia@autosystem.com.br', 'vendedor', 1.50, 'ativo', DATE '2025-02-10'),
            ('Alan Ferreira',     '23456789021', '(34) 99999-1002', 'alan@autosystem.com.br',     'vendedor', 1.80, 'ativo', DATE '2025-05-15'),
            ('Beatriz Ramos',     '34567890132', '(34) 99999-1003', 'beatriz@autosystem.com.br',  'vendedor', 2.00, 'ativo', DATE '2026-01-08'),
            ('Caio Monteiro',     '45678901243', '(34) 99999-1004', 'caio@autosystem.com.br',     'vendedor', 1.50, 'ativo', DATE '2026-03-20'),
            ('Gerente AutoSystem','56789012354', '(34) 99999-1005', 'gerente@autosystem.com.br',  'gerente',  0.00, 'ativo', DATE '2025-01-06');

        -- Vincula as vendas ja semeadas ao funcionario vendedor, casando pelo nome.
        UPDATE vendas SET vendedor_id = f.id
        FROM funcionarios f
        WHERE f.nome = vendas.vendedor AND vendas.vendedor_id IS NULL;

    END IF;

    -- Contas de login (card B2): admin do sistema + uma conta por funcionario do seed.
    -- Senha de todas: "123456" (hash BCrypt). Perfil em MAIUSCULO no banco (CHECK).
    IF NOT EXISTS (SELECT 1 FROM usuarios) THEN

        -- Admin do sistema (sem funcionario vinculado).
        INSERT INTO usuarios (nome, email, senha, perfil, ativo, funcionario_id) VALUES
            ('Administrador', 'admin@autosystem.com.br',
             '$2a$10$29nfO.cJ3WO8.NK8wjOKsOy7v1fj0mzH.qfAfrJzSrrxUwZANVxR2', 'ADMIN', TRUE, NULL);

        -- Uma conta por funcionario do seed (gerente + 4 vendedores), vinculada ao funcionario.
        INSERT INTO usuarios (nome, email, senha, perfil, ativo, funcionario_id)
        SELECT f.nome, f.email,
               '$2a$10$29nfO.cJ3WO8.NK8wjOKsOy7v1fj0mzH.qfAfrJzSrrxUwZANVxR2',
               CASE WHEN f.cargo = 'gerente' THEN 'GERENTE' ELSE 'VENDEDOR' END,
               TRUE, f.id
        FROM funcionarios f
        WHERE f.email IN ('gerente@autosystem.com.br', 'patricia@autosystem.com.br',
                          'alan@autosystem.com.br', 'beatriz@autosystem.com.br', 'caio@autosystem.com.br');

    END IF;

    -- Financeiro (card C1): amostra do fluxo de caixa (entradas/saidas, pagos/pendentes/atrasado)
    -- relativa a "hoje", para o painel ter dados. Nao e o gerador exato do front (seedFinanceiro),
    -- e sim uma amostra representativa que exercita resumo, fluxo mensal e saidas por categoria.
    IF NOT EXISTS (SELECT 1 FROM lancamentos) THEN

        INSERT INTO lancamentos (tipo, categoria, descricao, valor, vencimento, pago_em, status, forma, veiculo_id) VALUES
            ('saida',   'despesa_fixa', 'Aluguel da loja',        8500.00, date_trunc('month', CURRENT_DATE)::date + 4, date_trunc('month', CURRENT_DATE)::date + 4, 'pago',     'boleto', NULL),
            ('saida',   'marketing',    'Anúncios online',        1200.00, CURRENT_DATE - 10,                           CURRENT_DATE - 10,                           'pago',     'cartao', NULL),
            ('saida',   'oficina',      'Peças e revisão',         900.00, CURRENT_DATE - 40,                           CURRENT_DATE - 40,                           'pago',     'pix',    NULL),
            ('entrada', 'venda',        'Sinal de venda à vista', 5000.00, CURRENT_DATE - 5,                            CURRENT_DATE - 5,                            'pago',     'pix',    NULL),
            ('entrada', 'outros',       'Reembolso de seguro',     400.00, CURRENT_DATE + 15,                           NULL,                                        'pendente', NULL,     NULL),
            ('saida',   'impostos',     'Impostos do mês',        3200.00, CURRENT_DATE + 8,                            NULL,                                        'pendente', NULL,     NULL),
            ('saida',   'oficina',      'Funilaria (vencida)',     750.00, CURRENT_DATE - 3,                            NULL,                                        'pendente', NULL,     NULL);

        -- Comissao pendente por venda semeada (vinculada a venda_id + vendedor_id): alimenta o
        -- card de Comissoes (C2) e cobre a regra "lancamento de venda nao pode ser excluido".
        INSERT INTO lancamentos (tipo, categoria, descricao, valor, vencimento, pago_em, status, forma, venda_id, vendedor_id)
        SELECT 'saida', 'comissao', 'Comissão ' || v.vendedor, ROUND(v.valor_venda * 0.015, 2),
               (date_trunc('month', v.data_venda) + interval '1 month - 1 day')::date,
               NULL, 'pendente', NULL, v.id, v.vendedor_id
        FROM vendas v
        WHERE v.vendedor_id IS NOT NULL;

    END IF;
END $$;
