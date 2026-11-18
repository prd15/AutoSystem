# AutoSystem — front-end

Front-end para o sistema de gestão da concessionária, cobrindo o escopo da
primeira entrega (estoque com CRUD e filtros; gerencial com indicadores, registro de venda
e histórico) e já mostrando o caminho dos módulos seguintes.

Referência visual: macOS (Sonoma/Sequoia). Barra lateral translúcida, tipografia SF Pro com
Inter como substituto, azul de sistema como única cor de ação, controles segmentados, painéis
com hairline em vez de sombra pesada. A aplicação ocupa a tela inteira e não imita a janela
do macOS: vai rodar em qualquer navegador e sistema, servida pelo back-end Spring Boot.

## Integração com o back-end

As funções HTTP tipadas estão em `src/api` (ver `src/api/README.md`). Autenticação,
conta, senha, Configurações e todos os dados de negócio usam a API/PostgreSQL.
O store de exemplo foi removido; rótulos e opções estáticas ficam em `src/lib/opcoes.ts`.
A sessão é validada em `GET /api/auth/eu` após recarregar. Senhas são enviadas somente
nos formulários e não são persistidas no navegador. As chaves antigas de usuários,
sessão e Configurações são descartadas; o tema (`autosystem.tema`) permanece local.
Se o logout não puder ser confirmado no servidor, a tela informa que apenas a saída
local foi concluída e que recarregar pode restaurar a sessão.

Em desenvolvimento o Vite já faz proxy de `/api` para `http://localhost:8080` (troque com a
variável `VITE_API_URL`), então não há CORS. Em produção, o build do Maven (`./mvnw package`, na
raiz) roda o `npm run build` e empacota o `dist/` dentro do JAR, que o próprio Spring Boot serve.
Como a navegação é por hash (`#/estoque`), não precisa de fallback de rota.

## Rodar

```bash
cd frontend && npm install && npm run dev
```

Abre em http://localhost:5174. O login e as telas já ligadas à API precisam do back-end no ar em
`http://localhost:8080`; na raiz do projeto:
`./mvnw -Pskip-frontend spring-boot:run -Dspring-boot.run.profiles=dev` (ver o `README.md` da raiz).
Todas as telas de negócio precisam da API. Os dados de exemplo de desenvolvimento são
persistidos pelo backend no PostgreSQL. Build de produção: `npm run build`.

Validações: `npm run typecheck`, `npm run lint`, `npm test` e `npm run build`.
No PowerShell com scripts bloqueados, use `npm.cmd`.

## Stack

| | |
|---|---|
| React 19 + TypeScript | Vite 8 |
| Tailwind CSS v4 | plugin oficial do Vite, tokens no `src/index.css` |
| shadcn/ui | componentes em `src/components/ui`, estilo new-york, `radix-ui` unificado |
| cmdk | paleta ⌘K |
| lucide-react | ícones (substituem SF Symbols) |
| recharts | gráfico de faturamento |
| sonner | toasts |

`components.json` está configurado: `npx shadcn@latest add <componente>` traz novos componentes
no mesmo estilo. Observação: no Windows a CLI pode gravar em uma pasta literal `@/`; basta
mover para `src/components/ui` e trocar `from "cn"` por `from "@/lib/utils"`.

## Telas

| Rota | O que tem |
|---|---|
| `#/visao-geral` | Os quatro indicadores do escopo com variação vs. mês anterior, faturamento de 6 meses, estoque por status e marca, últimas vendas, lista de atenção (reservas antigas, veículos parados, sem placa) |
| `#/estoque` | Busca por marca/modelo/placa, status em controle segmentado, marca, faixa de preço, ordenação por coluna, alternância **Tabela / Quadro**. Quadro é uma coluna por status, com nota de atenção por cartão |
| `#/vendas` | Período (este mês, 30 d, 90 d, tudo, personalizado), indicadores do período, histórico com diferença entre tabela e valor negociado |
| `#/clientes` | Listagem com compras, total gasto e última compra; cadastro com CPF validado e máscaras |
| `#/financeiro` | Três áreas em controle segmentado. **Fluxo de caixa**: entradas, saídas, saldo e pendências do período, gráfico entradas × saídas × saldo mensal, saídas por categoria, lançamentos com busca/tipo/situação/categoria, quitação rápida por forma de pagamento. **Comissões**: 1,5% sobre a venda, geradas automaticamente ao vender, por vendedor com pagamento em lote ou individual. **Financiamentos**: contratos acompanhados até a 1ª parcela, confirmação do pagamento, destaque e filtro de atraso; simulador Tabela Price com registro de contrato. **Consórcios**: cotas com a mesma confirmação e o mesmo filtro |
| `#/funcionarios`, `#/consorcios`, `#/financiamentos`, `#/relatorios` | Cadastros e consultas pela API, com permissões por perfil. Banco e administradora vêm das instituições parceiras ativas |
| `#/configuracoes` | Instituições parceiras (admin cadastra, edita, inativa e vincula grupos de consórcio) e desconto da 1ª parcela de financiamento e consórcio (admin edita) |
| `#/configuracoes` | Dados da loja consultáveis por todos e editáveis somente por Admin; conta/senha pelo servidor e tema local |

Ações globais: `Ctrl+K` (`⌘K` no Mac) abre a paleta (navegar, cadastrar veículo, registrar venda,
novo cliente, trocar tema, pular para um veículo pelo nome ou placa).

## Formulários

- **Veículo** (`veiculo-sheet.tsx`): painel lateral, mesmo formulário para cadastro e edição.
  Valida obrigatórios, ano entre 1950 e ano atual + 1, km inteiro ≥ 0, preço > 0, placa no
  padrão Mercosul/antigo e única quando preenchida. Erro por campo com `role="alert"`.
- **Venda** (`venda-dialog.tsx`): veículo (só não vendidos, com busca), cliente existente
  ou cadastro rápido, vendedor com sugestões, valor pré-preenchido pela tabela e editável
  (mostra desconto ou acréscimo), data não futura. Ao salvar, o veículo vira vendido.
- **Exclusão** (`excluir-dialog.tsx`): confirmação com marca e modelo. Se houver venda,
  a ação some e o diálogo mostra data, valor e cliente da venda.
- **Lançamento** (`financeiro/lancamento-dialog.tsx`): entrada ou saída, categoria por tipo,
  valor, vencimento ou data de pagamento, situação, forma (obrigatória quando pago) e veículo
  vinculado. Lançamentos gerados por venda e o subsídio da 1ª parcela só permitem mudar situação,
  forma e data.
- **Simulador** (`financeiro/simulador-dialog.tsx`): valor (pode vir do estoque), entrada,
  prazo 12–60×, taxa mensal e banco parceiro ativo. Mostra a 1ª parcela com desconto, as demais
  parcelas, total, juros, CET anual aproximado e as primeiras linhas da Tabela Price. Com cliente,
  registra o contrato.

## Financeiro — modelo

Dados persistidos pelo backend:

| Tabela | Campos |
|---|---|
| `lancamentos` | tipo (entrada/saída), categoria, descrição, valor, data, status (pago/pendente), forma, `venda_id`, `veiculo_id`, vendedor |
| `financiamentos` | cliente, veículo, banco parceiro, valor financiado, entrada, parcelas, taxa mensal, valor da parcela, vencimento da 1ª parcela, desconto, pagamento da 1ª parcela |

Regras:

1. Registrar venda cria uma entrada paga (a venda) e uma saída pendente (comissão de 1,5%
   com vencimento no fim do mês).
2. Lançamento com `venda_id` não pode ser excluído; só situação, forma e data mudam.
3. "Atrasado" é derivado: pendente com data anterior a hoje.
4. Saldo do período considera só o que foi pago; pendências aparecem à parte.
5. Custo de aquisição do veículo é um lançamento de saída vinculado (`compra_veiculo`),
   disponível para calcular margem por venda no futuro.
6. A loja acompanha financiamento e consórcio só até a 1ª parcela. Admin e gerente confirmam o
   pagamento; as demais parcelas são pagas direto ao banco ou à administradora.
7. Paga até o vencimento, a 1ª parcela tem desconto e o servidor lança uma saída pendente
   "Subsídio da 1ª parcela" (`subsidio`). A tela trata esse lançamento como automático: não o
   oferece em novo lançamento nem permite excluí-lo.

Simulações e parcelas contratuais vêm da API de financiamentos; o servidor calcula a Tabela Price.
Helpers em `lib/financeiro.ts` formatam os valores e derivam informações de apresentação.

## Design system

Tokens em `src/index.css` no contrato do shadcn (oklch, par claro/escuro, `@theme inline`).
Além do padrão:

| Token | Uso |
|---|---|
| `--success` / `--success-solid` | disponível (fundo suave / ponto) |
| `--warning` / `--warning-solid` | reservado, alertas de tempo em estoque |
| `--neutral` / `--neutral-solid` | vendido |
| `--info` | destaques neutros |
| `--wallpaper` | gradiente suave visível através da barra lateral translúcida |
| `--shadow-card / raised / pop / window` | quatro níveis de elevação |
| `--font-sans` | `-apple-system, "SF Pro Text", Inter, …` — SF onde existir, Inter como substituto |

Utilitários próprios: `vibrancy` (blur + saturação da barra lateral), `glass` (popovers,
diálogos), `hairline`, `scroll-mac`, `tabular`.

Componentes de produto em `src/components`: `Segmented` (controle segmentado),
`KpiCard`, `StatusBadge` / `StatusDot`, `VeiculoTile` (iniciais da marca + faixa na cor do
carro, já que upload de foto está fora do escopo), `Field` (rótulo + erro), `EmptyState`.

## Estrutura

```
src/
  app-context.tsx       rota (hash), estado global de diálogos, mapa de rotas
  index.css             tokens e utilitários
  components/
    ui/                 shadcn
    app-shell.tsx       janela, barra lateral, toolbar
    command-palette.tsx ⌘K
  lib/opcoes.ts        rótulos e opções estáticas independentes da API
  lib/format.ts         moeda, data, número em pt-BR; máscaras
  api/                cliente HTTP e funções por endpoint (docs/04)
  lib/financeiro.ts     taxa contratual e percentual
  lib/primeira-parcela.ts            rótulos e avisos da 1ª parcela
  lib/confirmacao-primeira-parcela.ts  confirmação sem envio duplicado
  features/
    visao-geral/  estoque/  vendas/  clientes/  em-breve-page.tsx
    financeiro/         financeiro-page (abas + período), fluxo-caixa, comissoes,
                        financiamentos, lancamento-dialog, simulador-dialog
```

## Regras de negócio implementadas

1. Registrar venda muda o veículo para `vendido`
2. Veículo vendido não aparece na seleção de venda
3. Veículo com venda registrada não pode ser excluído
4. Valor da venda pode diferir do preço de tabela
5. Vendido não conta no estoque nem no valor imobilizado

## Próximos passos

- Paginação da tabela quando o estoque passar de algumas dezenas
- Arrastar cartões entre colunas do quadro para mudar status
- Módulos "em breve" conforme priorização do time
