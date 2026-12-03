# Visão geral do produto

## O que é

O AutoSystem é um sistema web de gestão para concessionárias de veículos. Ele reúne num lugar só o
que a loja faz no dia a dia: estoque, reservas, clientes, vendas, financiamentos, consórcios, caixa,
comissões e relatórios. É usado pela equipe interna da loja, no navegador.

## Para quem

| Perfil | Quem é | O que faz no sistema |
|---|---|---|
| **Administrador** | Dono ou responsável pelo sistema | Tudo o que o gerente faz, mais contas de acesso, contas administrativas, configurações da loja e instituições parceiras |
| **Gerente** | Gerente da loja | Opera a loja inteira: estoque, vendas de qualquer vendedor, funcionários, caixa, comissões, relatórios e confirmação da 1ª parcela |
| **Vendedor** | Equipe de vendas | Consulta o estoque e cuida das **próprias** reservas, vendas, financiamentos, consórcios e indicadores |

A separação entre pessoa funcionária e conta de acesso está no
[ADR 0002](adr/0002-usuarios-funcionarios-e-perfis.md). A permissão de cada rota está na
[matriz de acesso](contrato-de-api.md#autenticação-e-controle-de-acesso).

## Módulos

| Módulo | O que resolve |
|---|---|
| **Visão geral** | Painel com estoque disponível e reservado, vendas e faturamento do mês comparados ao mês anterior, faturamento dos últimos 6 meses, últimas vendas e veículos que pedem atenção |
| **Estoque** | Cadastro de veículos com busca, filtros e ordenação, em tabela ou em quadro por status; avisos de veículo parado e de reserva perto de vencer |
| **Reservas** | Reserva de veículo para um cliente, com sinal e validade; expiração automática e cancelamento com motivo |
| **Clientes** | Cadastro com CPF validado, histórico de compras e total gasto |
| **Vendas** | Venda à vista, financiada ou por consórcio, com desconto e acréscimo dentro dos limites; atualiza estoque, reserva, caixa e comissão numa operação só |
| **Funcionários** | Cadastro da equipe, comissão por vendedor e gerenciamento do acesso ao sistema |
| **Financiamentos** | Simulação pela Tabela Price e contratos com bancos parceiros, acompanhados até a 1ª parcela |
| **Consórcios** | Cotas por grupo, lances livre, fixo e embutido, contemplação e acompanhamento até a 1ª parcela |
| **Financeiro** | Fluxo de caixa com entradas e saídas, pendências e atrasos, saídas por categoria e pagamento de comissões |
| **Relatórios** | Faturamento, ticket médio, vendas por forma de pagamento e ranking de vendedores por período |
| **Configurações** | Dados da loja, limites comerciais, instituições parceiras, conta do usuário e tema claro ou escuro |

O comportamento detalhado de cada módulo está em [Regras de negócio](regras-de-negocio.md).

## O que o sistema não faz

- Acompanhar as parcelas do financiamento e do consórcio depois da 1ª: elas são pagas direto ao banco
  ou à administradora ([ADR 0003](adr/0003-financiamento-e-consorcio-ate-a-primeira-parcela.md)).
- Emitir nota fiscal, boleto ou cobrança, e integrar com bancos ou administradoras.
- Oficina, test drive e fotos de veículos.
- Paginação das listagens, por decisão do P.O.: o volume de uma loja não pede.
- Mais de uma loja por instalação: cada instalação atende uma concessionária.

## Requisitos não funcionais

| Requisito | Como o sistema atende |
|---|---|
| Idioma e formatos | Interface em português do Brasil; dinheiro em reais (`R$ 129.900,00`), datas em `dd/mm/aaaa` na tela e `yyyy-mm-dd` na API |
| Fuso horário | "Hoje" é sempre a data de `America/Sao_Paulo`, no servidor e nas validações do front |
| Precisão monetária | `NUMERIC(12,2)` no banco e `BigDecimal` no Java; nenhum cálculo com ponto flutuante |
| Segurança | Sessão com cookie `HttpOnly`, CSRF, senhas com BCrypt, permissões por perfil checadas no servidor e HTTPS em produção ([Segurança](seguranca.md)) |
| Integridade | Operações que mexem em mais de uma tabela (venda, reserva, pagamento de comissões) rodam numa transação e travam as linhas envolvidas |
| Implantação | Um JAR com tela e API, ou um `docker compose` com aplicação, banco e proxy HTTPS ([Operação](operacao.md)) |
| Saúde e backup | `/actuator/health` para monitoramento e rotina de backup do PostgreSQL documentada |
| Acessibilidade | Rótulos associados aos campos, erros anunciados com `role="alert"`, navegação por teclado e paleta de comandos (`Ctrl+K`) |
| Qualidade | Testes automáticos no back-end e no front-end e CI a cada PR ([Testes](testes.md)) |

## Equipe

| Papel | Pessoa |
|---|---|
| Product Owner | Pedro |
| Scrum Master | Newton |
| UX | Fernando |
| QA | Gustavo |
| Back-end | Lucas |
| Front-end | Thai |

O trabalho é organizado em cards no Trello, cada um com uma branch e um PR
([Contribuição](CONTRIBUTING.md)).
