-- Seed de demonstracao (perfil dev). Callback afterMigrate: roda apos as migrations.
-- Idempotente: so popula quando a base esta vazia. Os dados base reproduzem o seedBase do front:
-- 15 veiculos, 5 clientes, 5 funcionarios e 4 vendas. Os dois reservados do front nascem disponiveis e
-- ficam reservados pelo bloco de reservas (V17: reservado so existe com reserva ativa).
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM veiculos) THEN

        -- versao/combustivel/cambio (V3): o seedBase do front declara os campos mas nao os preenche,
        -- entao os valores abaixo vem da ficha real de cada modelo. Servem para a tela de Estoque
        -- ter o que exibir e para o QA testar filtro e detalhe sem cadastrar veiculo na mao.
        INSERT INTO veiculos
            (marca, modelo, versao, ano, cor, quilometragem, combustivel, cambio,
             preco, placa, status, criado_em)
        VALUES
            ('Honda',      'Civic EXL',       'EXL',            2021, 'Prata',    42300, 'flex',     'automatico',   129900.00, 'RKA2B31', 'disponivel', CURRENT_DATE - 18),
            ('Toyota',     'Corolla XEi',     'XEi',            2020, 'Preto',    58910, 'flex',     'cvt',          118500.00, 'PQT7C09', 'disponivel', CURRENT_DATE - 41),
            ('Volkswagen', 'Nivus Highline',  'Highline 200TSI',2022, 'Branco',   21040, 'flex',     'automatico',   112000.00, 'SDF4J77', 'vendido',    CURRENT_DATE - 66),
            ('Fiat',       'Argo Drive',      'Drive 1.0',      2019, 'Vermelho', 76500, 'flex',     'manual',        62400.00, 'MNB1A22', 'disponivel', CURRENT_DATE - 97),
            ('Chevrolet',  'Onix LTZ',        'LTZ 1.0 Turbo',  2021, 'Cinza',    38200, 'flex',     'automatico',    74900.00, 'LKJ9F55', 'disponivel', CURRENT_DATE - 9),
            ('Hyundai',    'HB20 Comfort',    'Comfort Plus',   2018, 'Branco',   91300, 'flex',     'manual',        52800.00, 'GTR3E18', 'vendido',    CURRENT_DATE - 120),
            ('Jeep',       'Renegade Sport',  'Sport T270',     2022, 'Verde',    18700, 'flex',     'automatico',   128700.00, 'BVC6H44', 'disponivel', CURRENT_DATE - 27),
            ('Renault',    'Kwid Zen',        'Zen 1.0',        2023, 'Laranja',   9800, 'flex',     'manual',        59900.00, 'ZXC8K90', 'disponivel', CURRENT_DATE - 4),
            ('Ford',       'Ka SE',           'SE 1.0',         2019, 'Prata',    68400, 'flex',     'manual',        48900.00, 'QWE5L31', 'disponivel', CURRENT_DATE - 73),
            ('Volkswagen', 'T-Cross 200TSI',  'Comfortline',    2021, 'Azul',     44900, 'flex',     'automatico',   118900.00, 'TYU2M67', 'vendido',    CURRENT_DATE - 55),
            ('Toyota',     'Yaris XL Plus',   'XL Plus Connect',2020, 'Prata',    52100, 'flex',     'automatico',    79900.00, 'IOP4N12', 'disponivel', CURRENT_DATE - 34),
            ('Honda',      'HR-V EX',         'EX 1.5',         2022, 'Preto',    27600, 'flex',     'cvt',          149900.00, 'ASD7P83', 'disponivel', CURRENT_DATE - 12),
            ('Chevrolet',  'Tracker Premier', 'Premier 1.2',    2023, 'Branco',   15200, 'flex',     'automatico',   139900.00, NULL,      'disponivel', CURRENT_DATE - 2),
            ('Nissan',     'Kicks Advance',   'Advance 1.6',    2021, 'Cinza',    36800, 'flex',     'cvt',          104900.00, 'HJK2Q45', 'vendido',    CURRENT_DATE - 140),
            ('Fiat',       'Pulse Audace',    'Audace T200',    2022, 'Vermelho', 24100, 'flex',     'cvt',           98900.00, 'UIO6R21', 'disponivel', CURRENT_DATE - 88);

        INSERT INTO clientes (nome, cpf, telefone, email, criado_em) VALUES
            ('Marina Alves Ribeiro',  '52998224725', '(11) 98812-4471', 'marina.alves@email.com',  CURRENT_DATE - 70),
            ('Rodrigo Pacheco Lima',  '16899535009', '(11) 99143-2280', 'rodrigo.lima@email.com',  CURRENT_DATE - 50),
            ('Camila Duarte Nogueira','11144477735', '(19) 98220-7719', NULL,                       CURRENT_DATE - 20),
            ('Eduardo Tavares Melo',  '12345678909', '(11) 97455-1102', 'eduardo.melo@email.com',  CURRENT_DATE - 130),
            ('Letícia Barbosa Faria', '98765432100', '(21) 98771-0034', 'leticia.faria@email.com', CURRENT_DATE - 8);

    END IF;

    -- Funcionarios (card B1): 4 vendedores + 1 gerente, iguais ao seed do front (store.ts), mas com
    -- CPFs de digito verificador valido (o cadastro passou a conferir o digito).
    IF NOT EXISTS (SELECT 1 FROM funcionarios) THEN

        INSERT INTO funcionarios (nome, cpf, telefone, email, cargo, comissao, status, data_admissao) VALUES
            ('Patrícia Gomes',    '24681357928', '(34) 99999-1001', 'patricia@autosystem.com.br', 'vendedor', 1.50, 'ativo', DATE '2025-02-10'),
            ('Alan Ferreira',     '23456789092', '(34) 99999-1002', 'alan@autosystem.com.br',     'vendedor', 1.80, 'ativo', DATE '2025-05-15'),
            ('Beatriz Ramos',     '34567890175', '(34) 99999-1003', 'beatriz@autosystem.com.br',  'vendedor', 2.00, 'ativo', DATE '2026-01-08'),
            ('Caio Monteiro',     '45678901249', '(34) 99999-1004', 'caio@autosystem.com.br',     'vendedor', 1.50, 'ativo', DATE '2026-03-20'),
            ('Gerente AutoSystem','56789012303', '(34) 99999-1005', 'gerente@autosystem.com.br',  'gerente',  0.00, 'ativo', DATE '2025-01-06');

    END IF;

    -- As quatro vendas e os veiculos vendidos sao os mesmos do front. Vem depois dos funcionarios
    -- porque a venda guarda o vendedor por id (V11). Entram a vista; as tres financiadas ganham o
    -- contrato no bloco de financiamentos, que e semeado depois.
    IF NOT EXISTS (SELECT 1 FROM vendas) THEN

        INSERT INTO vendas (veiculo_id, cliente_id, vendedor_id, valor_venda, data_venda, forma_pagamento)
        SELECT v.id, c.id, f.id, d.valor, d.data, 'avista'
        FROM (VALUES
            ('SDF4J77', '52998224725', 'Patrícia Gomes', 109500.00, CURRENT_DATE - 6),
            ('GTR3E18', '16899535009', 'Alan Ferreira',    51000.00, CURRENT_DATE - 38),
            ('TYU2M67', '11144477735', 'Patrícia Gomes', 117000.00, CURRENT_DATE - 2),
            ('HJK2Q45', '12345678909', 'Beatriz Ramos',  101900.00, CURRENT_DATE - 95)
        ) AS d(placa, cpf, vendedor, valor, data)
        JOIN veiculos v ON v.placa = d.placa
        JOIN clientes c ON c.cpf = d.cpf
        JOIN funcionarios f ON f.nome = d.vendedor;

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

    -- Financeiro (card C1): reproducao do seedFinanceiro do front.
    IF NOT EXISTS (SELECT 1 FROM lancamentos) THEN

        -- Entrada e comissao de cada venda do seed.
        INSERT INTO lancamentos
            (tipo, categoria, descricao, valor, vencimento, pago_em, status, forma,
             venda_id, veiculo_id)
        SELECT 'entrada', 'venda', 'Venda ' || ve.marca || ' ' || ve.modelo,
               v.valor_venda, v.data_venda, v.data_venda, 'pago',
               CASE WHEN ve.placa IN ('SDF4J77', 'HJK2Q45', 'GTR3E18') THEN 'financiamento' ELSE 'pix' END,
               v.id, v.veiculo_id
        FROM vendas v
        JOIN veiculos ve ON ve.id = v.veiculo_id;

        INSERT INTO lancamentos
            (tipo, categoria, descricao, valor, vencimento, pago_em, status, forma,
             venda_id, veiculo_id, vendedor_id)
        SELECT 'saida', 'comissao',
               'Comissão ' || f.nome || ' · ' || ve.marca || ' ' || ve.modelo,
               ROUND(v.valor_venda * f.comissao / 100, 2),
               (date_trunc('month', v.data_venda) + interval '1 month - 1 day')::date,
               CASE WHEN ve.placa IN ('GTR3E18', 'HJK2Q45')
                    THEN (date_trunc('month', v.data_venda) + interval '1 month - 1 day')::date
                    ELSE NULL END,
               CASE WHEN ve.placa IN ('GTR3E18', 'HJK2Q45') THEN 'pago' ELSE 'pendente' END,
               CASE WHEN ve.placa IN ('GTR3E18', 'HJK2Q45') THEN 'pix' ELSE NULL END,
               v.id, v.veiculo_id, v.vendedor_id
        FROM vendas v
        JOIN veiculos ve ON ve.id = v.veiculo_id
        JOIN funcionarios f ON f.id = v.vendedor_id;

        -- Compra dos mesmos 12 veiculos usados pelo seedFinanceiro do front.
        WITH custos(placa, fator) AS (VALUES
            ('RKA2B31', 0.80::numeric), ('PQT7C09', 0.83::numeric),
            ('SDF4J77', 0.81::numeric), ('LKJ9F55', 0.84::numeric),
            ('GTR3E18', 0.85::numeric), ('BVC6H44', 0.80::numeric),
            ('ZXC8K90', 0.86::numeric), ('TYU2M67', 0.82::numeric),
            ('ASD7P83', 0.79::numeric), ('HJK2Q45', 0.82::numeric),
            ('UIO6R21', 0.81::numeric)
        ), veiculos_com_placa_vazia(fator) AS (VALUES (0.83::numeric))
        INSERT INTO lancamentos
            (tipo, categoria, descricao, valor, vencimento, pago_em, status, forma, veiculo_id)
        SELECT 'saida', 'compra_veiculo', 'Compra ' || v.marca || ' ' || v.modelo,
               ROUND(v.preco * c.fator / 100, 0) * 100,
               v.criado_em::date, v.criado_em::date, 'pago', 'transferencia', v.id
        FROM veiculos v
        JOIN custos c ON c.placa = v.placa
        UNION ALL
        SELECT 'saida', 'compra_veiculo', 'Compra ' || v.marca || ' ' || v.modelo,
               ROUND(v.preco * c.fator / 100, 0) * 100,
               v.criado_em::date, v.criado_em::date, 'pago', 'transferencia', v.id
        FROM veiculos v
        CROSS JOIN veiculos_com_placa_vazia c
        WHERE v.placa IS NULL AND v.marca = 'Chevrolet' AND v.modelo = 'Tracker Premier';

        -- Despesas fixas, marketing e variaveis dos ultimos seis meses.
        WITH meses AS (
            SELECT m, (date_trunc('month', CURRENT_DATE) - make_interval(months => m))::date AS inicio
            FROM generate_series(5, 0, -1) AS m
        ), recorrentes AS (
            SELECT m, inicio, d.*
            FROM meses
            CROSS JOIN LATERAL (VALUES
                ('saida', 'despesa_fixa', 'Aluguel do pátio e loja',       8500.00 + m * 0, 10, 'boleto'),
                ('saida', 'despesa_fixa', 'Folha de pagamento',           21400.00 + m * 0, 5, 'transferencia'),
                ('saida', 'despesa_fixa', 'Energia, água e internet',      1250.00 + m * 40, 15, 'boleto'),
                ('saida', 'marketing',    'Anúncios em portais de veículos',1800.00 + m * 0, 3, 'cartao')
            ) AS d(tipo, categoria, descricao, valor, dia, forma)
        )
        INSERT INTO lancamentos
            (tipo, categoria, descricao, valor, vencimento, pago_em, status, forma)
        SELECT tipo, categoria, descricao, valor, inicio + (dia - 1),
               CASE WHEN m = 0 AND categoria = 'despesa_fixa' THEN NULL ELSE inicio + (dia - 1) END,
               CASE WHEN m = 0 AND categoria = 'despesa_fixa' THEN 'pendente' ELSE 'pago' END,
               CASE WHEN m = 0 AND categoria = 'despesa_fixa' THEN NULL ELSE forma END
        FROM recorrentes;

        WITH meses AS (
            SELECT m, (date_trunc('month', CURRENT_DATE) - make_interval(months => m))::date AS inicio
            FROM generate_series(4, 0, -2) AS m
        )
        INSERT INTO lancamentos
            (tipo, categoria, descricao, valor, vencimento, pago_em, status, forma)
        SELECT 'saida', 'oficina', 'Peças e preparação de veículos', 2350.00 + m * 120,
               inicio + 17, inicio + 17, 'pago', 'pix'
        FROM meses;

        WITH meses AS (
            SELECT m, (date_trunc('month', CURRENT_DATE) - make_interval(months => m))::date AS inicio
            FROM generate_series(5, 1, -1) AS m
        )
        INSERT INTO lancamentos
            (tipo, categoria, descricao, valor, vencimento, pago_em, status, forma)
        SELECT 'saida', 'impostos', 'Simples Nacional', 3900.00 + m * 150,
               inicio + 19, inicio + 19, 'pago', 'boleto'
        FROM meses;

        WITH meses AS (
            SELECT m, (date_trunc('month', CURRENT_DATE) - make_interval(months => m))::date AS inicio
            FROM generate_series(4, 1, -1) AS m
        )
        INSERT INTO lancamentos
            (tipo, categoria, descricao, valor, vencimento, pago_em, status, forma)
        SELECT 'entrada', 'oficina', 'Serviços de oficina a terceiros', 3200.00 + m * 300,
               inicio + 24, inicio + 24, 'pago', 'pix'
        FROM meses;

        -- Pendencias do mes atual e uma oficina pendente do mes anterior.
        INSERT INTO lancamentos
            (tipo, categoria, descricao, valor, vencimento, pago_em, status, forma, veiculo_id)
        SELECT 'saida', 'impostos', 'IPVA de veículos em estoque', 4620.00,
               date_trunc('month', CURRENT_DATE)::date + 21,
               NULL::date, 'pendente', NULL::varchar, NULL::bigint
        UNION ALL
        SELECT 'entrada', 'outros', 'Repasse de seguro (sinistro pátio)', 6800.00,
               date_trunc('month', CURRENT_DATE)::date + 11,
               NULL::date, 'pendente', NULL::varchar, NULL::bigint
        UNION ALL
        SELECT 'saida', 'oficina', 'Retífica de motor · Fiat Argo', 2900.00,
               (date_trunc('month', CURRENT_DATE) - interval '1 month')::date + 26,
               NULL::date, 'pendente', NULL::varchar, v.id
        FROM veiculos v
        WHERE v.placa = 'MNB1A22';

    END IF;

    -- Bancos parceiros (V18), com os nomes reais dos bancos com que a loja trabalha (ajuste combinado com a
    -- equipe), sem CNPJ: quem financia e o banco, e o contrato aponta para ele. O Banco Antigo segue inativo.
    -- Roda a cada subida: so insere o banco que ainda nao existe; nao altera nem inativa o que ja existe.
    INSERT INTO parceiros (nome, tipo, cnpj, ativo)
    SELECT d.nome, 'banco', NULL, d.ativo
      FROM (VALUES ('BV Financeira',   TRUE),
                   ('Banco do Brasil', TRUE),
                   ('Itaú',            TRUE),
                   ('Banco Antigo',    FALSE)) AS d(nome, ativo)
     WHERE NOT EXISTS (SELECT 1 FROM parceiros p
                        WHERE p.tipo = 'banco' AND lower(p.nome) = lower(d.nome));

    -- Financiamentos (card C3): os 3 contratos do seed do front (store.ts), com parcela e total
    -- calculados pela Tabela Price como o servidor faz (parcela com 2 casas; total = parcela × n).
    -- Acompanhados ate a 1a parcela (V18): um aguardando, um com a 1a parcela vencida (em atraso) e um com
    -- a 1a parcela ja paga.
    IF NOT EXISTS (SELECT 1 FROM financiamentos) THEN

        INSERT INTO financiamentos
            (cliente_id, veiculo_id, vendedor_id, banco_id, valor_veiculo, entrada, valor_financiado,
             parcelas, taxa_mensal, valor_parcela, valor_total_financiamento, inicio, status, primeira_parcela_paga_em,
             desconto_primeira_parcela, primeira_parcela_desconto)
        SELECT c.id, v.id, f.id, b.id, d.valor, d.entrada, d.valor - d.entrada,
               d.parcelas, d.taxa, p.parcela, ROUND(p.parcela * d.parcelas, 2),
               d.inicio, d.status, d.paga_em,
               -- Os que aguardam a 1a parcela nascem com o desconto das Configuracoes; o ja pago e historico (0%).
               CASE WHEN d.paga_em IS NULL THEN cfg.desconto_primeira_parcela_financiamento ELSE 0 END,
               CASE WHEN d.paga_em IS NULL THEN NULL ELSE 0 END
        FROM (VALUES
            ('52998224725', 'SDF4J77', 'Patrícia Gomes', 'BV Financeira',    109500.00, 25000.00, 48, 0.0189,
             CURRENT_DATE + 20, 'aguardando_primeira_parcela', NULL::date),
            ('12345678909', 'HJK2Q45', 'Beatriz Ramos',  'Banco do Brasil',  101900.00, 30000.00, 36, 0.0175,
             (date_trunc('month', CURRENT_DATE) - interval '3 months')::date + 9, 'primeira_parcela_paga',
             (date_trunc('month', CURRENT_DATE) - interval '3 months')::date + 7),
            ('16899535009', 'GTR3E18', 'Alan Ferreira',  'Itaú',              51000.00, 11000.00, 24, 0.0210,
             CURRENT_DATE - 5, 'aguardando_primeira_parcela', NULL::date)
        ) AS d(cpf, placa, vendedor, banco, valor, entrada, parcelas, taxa, inicio, status, paga_em)
        CROSS JOIN LATERAL (
            SELECT ROUND((d.valor - d.entrada) * d.taxa / (1 - POWER(1 + d.taxa, -d.parcelas)), 2) AS parcela
        ) p
        JOIN clientes c ON c.cpf = d.cpf
        JOIN veiculos v ON v.placa = d.placa
        JOIN parceiros b ON b.tipo = 'banco' AND b.nome = d.banco
        CROSS JOIN (SELECT desconto_primeira_parcela_financiamento FROM configuracoes ORDER BY id LIMIT 1) cfg
        LEFT JOIN funcionarios f ON f.nome = d.vendedor;

        -- As tres vendas do seed pagas por financiamento (as mesmas cuja entrada no caixa tem forma
        -- financiamento) passam a apontar para o contrato do proprio veiculo. Sem isso o HB20 ficava
        -- vendido a vista com um contrato ativo que nenhuma venda usava.
        UPDATE vendas SET forma_pagamento = 'financiamento', financiamento_id = fi.id
        FROM financiamentos fi
        JOIN veiculos v ON v.id = fi.veiculo_id
        WHERE fi.veiculo_id = vendas.veiculo_id AND v.placa IN ('SDF4J77', 'HJK2Q45', 'GTR3E18');

    END IF;

    -- Administradoras parceiras (V18): os proprios bancos parceiros ativos tambem administram o consorcio
    -- (ajuste combinado com a equipe em 19/11/2026), cadastrados de novo como administradora, com o mesmo
    -- nome e sem CNPJ. Grupos 01 e 02 com o Banco do Brasil, 03 com o Itau, 04 e 05 com a BV Financeira.
    -- Roda a cada subida: so insere a
    -- administradora que ainda nao existe e so vincula grupo sem administradora; nao altera, inativa nem
    -- revincula parceiro ou grupo que ja existe.
    INSERT INTO parceiros (nome, tipo, cnpj, ativo)
    SELECT d.nome, 'administradora', NULL, TRUE
      FROM (VALUES ('Banco do Brasil'), ('BV Financeira'), ('Itaú')) AS d(nome)
     WHERE NOT EXISTS (SELECT 1 FROM parceiros p
                        WHERE p.tipo = 'administradora' AND lower(p.nome) = lower(d.nome));

    UPDATE consorcio_grupos g
       SET administradora_id = p.id
      FROM parceiros p
     WHERE g.administradora_id IS NULL
       AND p.tipo = 'administradora'
       AND p.nome = CASE WHEN g.codigo IN ('GRP-2026-01', 'GRP-2026-02') THEN 'Banco do Brasil'
                         WHEN g.codigo = 'GRP-2026-03'                   THEN 'Itaú'
                         WHEN g.codigo IN ('GRP-2026-04', 'GRP-2026-05') THEN 'BV Financeira' END;

    -- Consorcios (card C4): as 2 cotas do seed do front (store.ts) e uma aguardando a 1a parcela (V18). No
    -- front o codigo do grupo esta deslocado (carta de 120 mil no GRP-2026-01, cujo limite e 80 mil, com a
    -- taxa do GRP-2026-02); aqui cada cota fica no grupo cujo limite e taxas batem com os valores, que sao
    -- mantidos. Taxas copiadas do grupo e total/parcela como calcularPlanoConsorcio; a administradora e a do
    -- grupo.
    IF NOT EXISTS (SELECT 1 FROM consorcios) THEN

        INSERT INTO consorcios
            (numero_cota, cliente_id, vendedor_id, administradora_id, grupo, valor_carta,
             taxa_administracao, fundo_reserva, seguro, valor_total_plano, parcelas, valor_parcela,
             data_adesao, vencimento_primeira_parcela, primeira_parcela_paga_em, status, tipo_lance, valor_lance,
             veiculo_id, desconto_primeira_parcela, primeira_parcela_desconto)
        SELECT d.cota, c.id, f.id, g.administradora_id, g.codigo, d.carta,
               g.taxa_administracao, g.fundo_reserva, g.seguro, t.total, d.parcelas,
               ROUND(t.total / d.parcelas, 2),
               d.adesao, d.adesao + 5, d.paga_em, d.status, d.tipo_lance, d.lance, v.id,
               CASE WHEN d.paga_em IS NULL THEN cfg.desconto_primeira_parcela_consorcio ELSE 0 END,
               CASE WHEN d.paga_em IS NULL THEN NULL ELSE 0 END
        FROM (VALUES
            (18427, '98765432100', 'Beatriz Ramos',  'GRP-2026-02', 120000.00,  80, CURRENT_DATE - 24,
             CURRENT_DATE - 21, 'ativo',                       'sem_lance', NULL::numeric, NULL::varchar),
            (57361, '11144477735', 'Patrícia Gomes', 'GRP-2026-03', 150000.00, 100, CURRENT_DATE - 47,
             CURRENT_DATE - 44, 'contemplado',                 'livre',     30000.00,      'ASD7P83'),
            (30518, '52998224725', 'Caio Monteiro',  'GRP-2026-01',  70000.00,  60, CURRENT_DATE - 2,
             NULL::date,        'aguardando_primeira_parcela', 'sem_lance', NULL::numeric, NULL::varchar)
        ) AS d(cota, cpf, vendedor, grupo, carta, parcelas, adesao, paga_em, status, tipo_lance, lance, placa)
        JOIN consorcio_grupos g ON g.codigo = d.grupo
        CROSS JOIN (SELECT desconto_primeira_parcela_consorcio FROM configuracoes ORDER BY id LIMIT 1) cfg
        CROSS JOIN LATERAL (
            SELECT ROUND(d.carta * (1 + (g.taxa_administracao + g.fundo_reserva + g.seguro) / 100), 2) AS total
        ) t
        JOIN clientes c ON c.cpf = d.cpf
        LEFT JOIN funcionarios f ON f.nome = d.vendedor
        LEFT JOIN veiculos v ON v.placa = d.placa;

    END IF;

    -- Reservas (V17): os dois carros que o front mostra como reservados, cada um com cliente, vendedor,
    -- sinal e validade dentro do prazo padrao (7 dias). So reserva carro disponivel e ainda sem venda,
    -- entao numa base antiga (em que a V17 devolveu esses carros ao estoque) eles voltam a ficar reservados.
    IF NOT EXISTS (SELECT 1 FROM reservas) THEN

        INSERT INTO reservas (veiculo_id, cliente_id, vendedor_id, valor_sinal, valida_ate, status, criado_em)
        SELECT v.id, c.id, f.id, d.sinal, CURRENT_DATE + d.dias, 'ativa', CURRENT_DATE - (7 - d.dias)
        FROM (VALUES
            ('PQT7C09', '98765432100', 'Patrícia Gomes', 5000.00, 5),
            ('QWE5L31', '11144477735', 'Alan Ferreira',  2000.00, 2)
        ) AS d(placa, cpf, vendedor, sinal, dias)
        JOIN veiculos v ON v.placa = d.placa AND v.status = 'disponivel'
        JOIN clientes c ON c.cpf = d.cpf
        JOIN funcionarios f ON f.nome = d.vendedor
        WHERE NOT EXISTS (SELECT 1 FROM vendas vd WHERE vd.veiculo_id = v.id);

        UPDATE veiculos v SET status = 'reservado'
         WHERE EXISTS (SELECT 1 FROM reservas r WHERE r.veiculo_id = v.id AND r.status = 'ativa');

    END IF;
END $$;
