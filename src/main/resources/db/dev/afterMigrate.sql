-- Seed de demonstracao (perfil dev). Callback afterMigrate: roda apos as migrations.
-- Idempotente: so popula quando a base esta vazia. Os dados base reproduzem o seedBase do front:
-- 15 veiculos, 5 clientes, 5 funcionarios e 4 vendas.
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM veiculos) THEN

        INSERT INTO veiculos
            (marca, modelo, ano, cor, quilometragem, preco, placa, status, criado_em)
        VALUES
            ('Honda',      'Civic EXL',       2021, 'Prata',    42300, 129900.00, 'RKA2B31', 'disponivel', CURRENT_DATE - 18),
            ('Toyota',     'Corolla XEi',     2020, 'Preto',    58910, 118500.00, 'PQT7C09', 'reservado',  CURRENT_DATE - 41),
            ('Volkswagen', 'Nivus Highline',  2022, 'Branco',   21040, 112000.00, 'SDF4J77', 'vendido',    CURRENT_DATE - 66),
            ('Fiat',       'Argo Drive',      2019, 'Vermelho', 76500,  62400.00, 'MNB1A22', 'disponivel', CURRENT_DATE - 97),
            ('Chevrolet',  'Onix LTZ',        2021, 'Cinza',    38200,  74900.00, 'LKJ9F55', 'disponivel', CURRENT_DATE - 9),
            ('Hyundai',    'HB20 Comfort',    2018, 'Branco',   91300,  52800.00, 'GTR3E18', 'vendido',    CURRENT_DATE - 120),
            ('Jeep',       'Renegade Sport',  2022, 'Verde',    18700, 128700.00, 'BVC6H44', 'disponivel', CURRENT_DATE - 27),
            ('Renault',    'Kwid Zen',        2023, 'Laranja',   9800,  59900.00, 'ZXC8K90', 'disponivel', CURRENT_DATE - 4),
            ('Ford',       'Ka SE',           2019, 'Prata',    68400,  48900.00, 'QWE5L31', 'reservado',  CURRENT_DATE - 73),
            ('Volkswagen', 'T-Cross 200TSI',  2021, 'Azul',     44900, 118900.00, 'TYU2M67', 'vendido',    CURRENT_DATE - 55),
            ('Toyota',     'Yaris XL Plus',   2020, 'Prata',    52100,  79900.00, 'IOP4N12', 'disponivel', CURRENT_DATE - 34),
            ('Honda',      'HR-V EX',         2022, 'Preto',    27600, 149900.00, 'ASD7P83', 'disponivel', CURRENT_DATE - 12),
            ('Chevrolet',  'Tracker Premier', 2023, 'Branco',   15200, 139900.00, NULL,      'disponivel', CURRENT_DATE - 2),
            ('Nissan',     'Kicks Advance',   2021, 'Cinza',    36800, 104900.00, 'HJK2Q45', 'vendido',    CURRENT_DATE - 140),
            ('Fiat',       'Pulse Audace',    2022, 'Vermelho', 24100,  98900.00, 'UIO6R21', 'disponivel', CURRENT_DATE - 88);

        INSERT INTO clientes (nome, cpf, telefone, email, criado_em) VALUES
            ('Marina Alves Ribeiro',  '52998224725', '(11) 98812-4471', 'marina.alves@email.com',  CURRENT_DATE - 70),
            ('Rodrigo Pacheco Lima',  '16899535009', '(11) 99143-2280', 'rodrigo.lima@email.com',  CURRENT_DATE - 50),
            ('Camila Duarte Nogueira','11144477735', '(19) 98220-7719', NULL,                       CURRENT_DATE - 20),
            ('Eduardo Tavares Melo',  '12345678909', '(11) 97455-1102', 'eduardo.melo@email.com',  CURRENT_DATE - 130),
            ('Letícia Barbosa Faria', '98765432100', '(21) 98771-0034', 'leticia.faria@email.com', CURRENT_DATE - 8);

        -- As quatro vendas e os veiculos vendidos sao os mesmos do front.

        INSERT INTO vendas (veiculo_id, cliente_id, vendedor, valor_venda, data_venda)
        SELECT v.id, c.id, d.vendedor, d.valor, d.data
        FROM (VALUES
            ('SDF4J77', '52998224725', 'Patrícia Gomes', 109500.00, CURRENT_DATE - 6),
            ('GTR3E18', '16899535009', 'Alan Ferreira',    51000.00, CURRENT_DATE - 38),
            ('TYU2M67', '11144477735', 'Patrícia Gomes', 117000.00, CURRENT_DATE - 2),
            ('HJK2Q45', '12345678909', 'Beatriz Ramos',  101900.00, CURRENT_DATE - 95)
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
