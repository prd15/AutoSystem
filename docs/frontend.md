# Front-end

A interface do AutoSystem fica em [`frontend/`](../frontend): React 19, TypeScript, Vite, Tailwind CSS 4
e shadcn/ui. Em produção ela vai dentro do JAR e é servida pelo Spring Boot; em desenvolvimento roda
no Vite ([Desenvolvimento](desenvolvimento.md#desenvolver-a-interface)).

## Stack

| Biblioteca | Uso |
|---|---|
| React 19 + TypeScript | telas e componentes |
| Vite | servidor de desenvolvimento e build |
| Tailwind CSS 4 | estilos; tokens em `src/index.css` |
| shadcn/ui (Radix) | componentes base em `src/components/ui` |
| cmdk | paleta de comandos (`Ctrl+K` / `⌘K`) |
| lucide-react | ícones |
| recharts | gráficos |
| sonner | avisos (toasts) |
| oxlint | lint |

Novos componentes shadcn entram com `npx shadcn@latest add <componente>` (o `components.json` já está
configurado). No Windows a CLI pode gravar numa pasta literal `@/`: mova para `src/components/ui`.

## Estrutura

```
frontend/src/
  main.tsx, App.tsx      entrada, tema e telas carregadas sob demanda por rota
  app-context.tsx        rota atual (hash), rotas por perfil e diálogos globais
  auth-context.tsx       sessão: login, logout e usuário logado
  api/                   cliente HTTP e uma função por rota da API; tipos em api/tipos.ts
  components/            componentes de produto (app-shell, paleta, KpiCard, StatusBadge, Field...)
  components/ui/         componentes shadcn
  features/<modulo>/     uma pasta por tela: página, diálogos, painéis e hooks do módulo
  lib/                   formatação pt-BR, máscaras, validações, opções estáticas e cálculos de apresentação
  index.css              tokens de tema e utilitários
frontend/tests/          testes (node --test)
```

## Telas e perfis

| Rota | Tela | Perfis |
|---|---|---|
| `#/visao-geral` | Indicadores, faturamento de 6 meses, últimas vendas e atenção | todos |
| `#/estoque` | Veículos em tabela ou quadro, filtros, cadastro, detalhes e reservas | todos (vendedor só consulta veículos e cuida das próprias reservas) |
| `#/vendas` | Histórico por período e registro de venda | todos (vendedor vê as próprias) |
| `#/clientes` | Cadastro e histórico de compras | todos |
| `#/funcionarios` | Equipe, comissão e gerenciamento de acesso | admin e gerente |
| `#/financiamentos` | Contratos, simulador e 1ª parcela | todos (vendedor vê os próprios; confirmar a 1ª parcela é de admin e gerente) |
| `#/consorcios` | Cotas, lances e 1ª parcela | todos (vendedor vê as próprias) |
| `#/financeiro` | Fluxo de caixa, comissões, financiamentos e consórcios | admin e gerente |
| `#/relatorios` | Relatórios por período | admin e gerente |
| `#/configuracoes` | Dados da loja, limites, instituições parceiras, conta e tema | todos (só admin altera os dados da loja e os parceiros) |

As rotas por perfil ficam em `app-context.tsx`. Esconder uma tela é só conforto: a permissão de
verdade é checada pela API ([Segurança](seguranca.md#autorização)).

## Integração com a API

- Toda chamada passa por `src/api/client.ts`, que manda o cookie de sessão, devolve o token CSRF no
  cabeçalho `X-XSRF-TOKEN` e transforma a resposta de erro em `ApiError` com `erro` e `campos`.
- Cada recurso tem um arquivo em `src/api` com uma função por rota, seguindo o
  [Contrato da API](contrato-de-api.md). Os tipos ficam em `src/api/tipos.ts`, em `snake_case`, como
  a API.
- A sessão é conferida em `GET /api/auth/eu` ao recarregar a página. Senha só trafega nos formulários
  e nunca é guardada no navegador; o único dado local é o tema (`autosystem.tema`).
- Respostas que chegam depois de um logout ou de uma troca de sessão são descartadas (`api/sessao.ts`),
  e os formulários travam o envio duplicado.
- Não existe dado de negócio no navegador: listas, limites e configurações vêm sempre da API.

## Formulários

- A validação no front repete as regras de formato da API (`lib/validacoes-cadastro.ts`) para responder
  na hora; a API valida de novo e é quem decide.
- Limites comerciais (desconto, comissão máxima, prazos) vêm das Configurações pela API, nunca fixos
  no código.
- O erro de cada campo aparece junto dele, com `role="alert"`, e some quando a pessoa edita o campo.
- Datas "hoje" usam `America/Sao_Paulo`, sem depender do fuso do computador.

## Tema e design

Tokens no padrão do shadcn (oklch, claro e escuro) em `src/index.css`, com cores próprias para os
status do veículo:

| Token | Uso |
|---|---|
| `--success` | disponível |
| `--warning` | reservado e alertas de tempo em estoque |
| `--neutral` | vendido |
| `--info` | destaques neutros |

Componentes de produto em `src/components`: `Segmented` (controle segmentado), `KpiCard`,
`StatusBadge`, `VeiculoTile` (iniciais da marca na cor do carro), `Field` (rótulo e erro) e
`EmptyState`.

## Verificar antes do PR

```sh
cd frontend
npm run typecheck
npm run lint
npm test
npm run build
```

O `./mvnw verify` na raiz também gera o front: erro de tipo quebra o build inteiro.
