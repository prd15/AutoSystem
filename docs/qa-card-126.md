# Card #126 — Identidade visual Fluxo

Implementação e QA realizados em 12/10/2026 na branch
`feature/126-identidade-visual-fluxo`, baseada em
`7d03905afe41859607e842554d74b9c9c6881b92` (`origin/main`, squash do PR #70).
A árvore dessa base coincide com a entrega do Card #124
`7f7cd0096093329178b71ac7c25d79becd03d7d4`.

## Escopo e origem

Foram usados os requisitos explicitamente autorizados para implementação do #126
na conversa. Não foi encontrado no repositório um checklist completo exportado do
Trello para este card; não se declara conferência de itens externos indisponíveis.
O #127 não foi implementado. O login mantém seu formulário e comportamento anteriores;
o quadrado “AS” foi substituído pela marca oficial e o título textual redundante
foi ocultado visualmente, preservando sua semântica (ajuste descrito abaixo).

Fonte: `AutoSystem_Fluxo_Identidade.svg`, fornecido pelo usuário, SHA-256
`DAFDED0380572BBFDAEA8458CCD0B9B7CD560009E6E9D3778A10E081A3DF686C`.
O SVG `AutoSystem_Login_Referencia.svg` (SHA-256
`7D5419F70816DA4D33DAD66D0DFABBB8A98D9199750C588EA005501518F0D139`)
permanece referência futura: nenhum elemento dele foi usado como asset do #126.
Os originais não foram copiados para o repositório.

| Asset em `frontend/public` | Elemento da prancha | Uso |
| --- | --- | --- |
| `brand/logo-light.svg` | Grupo `clip1_2024_4`, incluindo `clip2_2024_4` | Marca completa sobre fundo claro |
| `brand/logo-dark.svg` | Grupo `clip4_2024_4`, incluindo `clip5_2024_4` | Marca completa sobre fundo escuro |
| `brand/wordmark-dark.svg` | Grupo `clip9_2024_4` | Wordmark oficial sobre fundo escuro, disponível para reutilização |
| `brand/symbol.svg` | Três primeiros paths do grupo `clip1_2024_4`, mantendo seu recorte | Sidebar recolhida |
| `favicon.svg` | Três últimos paths do grupo `clip11_2024_4`, versão pequena oficial | Favicon com viewport quadrado centralizado |

Geometria, preenchimentos, contornos e recortes foram preservados. Apenas os
viewports isolam cada elemento; o favicon tem margem para o contorno de 1 unidade.
Não houve rasterização dos assets de produção, redesenho, fontes incorporadas,
dependências externas ou novas bibliotecas. As diferenças entre os desenhos claro
e escuro foram mantidas, sem recoloração artificial.

`AutoSystemLogo` recebe `background` explicitamente: o consumidor escolhe conforme
o fundo efetivo, inclusive em futuros painéis fixos do #127. Os consumidores atuais
usam `temaResolvido` porque seus fundos semânticos acompanham esse tema. O símbolo
é comum aos dois fundos; wordmark separado está disponível apenas na versão escura
oficial extraída. ThemeProvider, tokens globais e cores dos módulos não mudaram.

## Verificações automatizadas

Executados em `frontend/`, sem argumentos adicionais:

| Comando | Resultado observado |
| --- | --- |
| `npm.cmd run lint` | Exit 0; avisos existentes em outros componentes permanecem, sem desativar regras |
| `npm.cmd run typecheck` | Exit 0 |
| `npm.cmd test` | 220 testes aprovados, zero falhas/cancelados/ignorados |
| `npm.cmd run build` | Exit 0; Vite compilou 2616 módulos |
| `git diff --check` (raiz) | Exit 0 |

Nove testes novos em `frontend/tests/autosystem-logo.test.mjs`:

- Cinco verificações de integridade dos paths/cores/contornos, com hashes calculados
  diretamente na fonte oficial antes da extração; referências internas resolvidas
  e ausência de imagens raster, scripts, texto e referências HTTP nos assets.
- Renderização do componente real: quatro variantes, dimensões proporcionais,
  arquivos existentes, nome acessível e modo decorativo.
- Referência do favicon no HTML e viewport quadrado.
- Sidebar de produção: troca claro/escuro, recolhimento e expansão via handlers reais.
- Login de produção: marca decorativa com `alt=""` e `aria-hidden`, um único h1
  visualmente oculto com `sr-only` (sem `hidden`/`aria-hidden`), subtítulo,
  título “Acessar sistema” e formulário preservados nos dois temas.

O teste de autenticação existente recebeu somente o mock de `useTheme` necessário
para renderizar o login. A suíte de regressão existente foi preservada.
O harness executa os componentes TSX de produção, mas simula hooks React, contextos
e primitivas UI; não equivale ao DOM real, layout CSS ou leitor de tela. Por isso
foi complementado pela inspeção no navegador abaixo. Maven/Back-End não foram
reexecutados: não há alterações de Java, API, configuração ou persistência.

## Fidelidade e QA visual

Comparação adicional independente dos hashes: Sharp renderizou os grupos originais
e os grupos extraídos em canvases iguais de 1120 × 1175, com fundo `#FDFDFD`.
Logo clara, logo escura e wordmark tiveram **zero amostras de canal diferentes**.
As renderizações de inspeção são evidências de QA, não assets de produção.
Os paths do símbolo e favicon foram conferidos pelos hashes dos originais e por
inspeção visual; não se declara comparação pixel a pixel desses dois recortes.

QA realizado no navegador em `http://127.0.0.1:5175`, usando o Vite já em execução,
o Back-End existente em `127.0.0.1:18080` e o ambiente isolado anterior do #124
(`autosystem-card124-pg`, porta 15432). Nenhum serviço foi reiniciado e não foram
feitas gravações de negócio, migrations, seeds ou alterações de credenciais.
Foi utilizada a conta sintética de administrador já preenchida na aba de QA.

| Cenário | Evidência observada |
| --- | --- |
| Sidebar expandida, ambos os temas, 1280 × 800 | Logos corretas, carregadas, largura 160 px; alturas 32/31 px, sem distorção/corte visível |
| Sidebar recolhida, ambos os temas | Símbolo oficial isolado; expansão/recolhimento mantidos |
| Overflow desktop | `document.documentElement.scrollWidth === innerWidth === 1280` |
| Login atual, ambos os temas, 370 × 667 | Logo carregada em 208 px; formulário, títulos e botões preservados |
| Overflow mobile | `document.documentElement.scrollWidth === innerWidth === 370` |
| Acesso/saída | Login e logout reais com conta sintética; dashboard carregado pela API; retorno a `#/login` |
| Teclado | Enter nos botões de recolher e expandir acionou as transições |
| Acessibilidade básica | Sidebar expõe uma imagem “AutoSystem”; login mantém um h1 “AutoSystem” com `sr-only` e oculta a imagem decorativa da árvore acessível |
| Favicon | SVG inspecionado em 16, 32 e 48 px, sobre fundos claro/escuro, centralizado e proporcional |
| Console | Nenhum erro retornado pela inspeção do console da aba ao final |

Preferência de tema restaurada para “sistema”, viewport temporário removido e aba
devolvida ao login. A inspeção de acessibilidade não é uma auditoria WCAG completa:
não foram usados leitores de tela nem percorridos todos os controles por Tab.
Perfis gerente/vendedor não foram retestados visualmente nesta rodada; a troca da
marca é comum aos perfis e a suíte existente de permissões passou.
Não foi feita uma matriz completa de navegadores nem validação manual do build
de produção servido; o QA visual usou Vite com os arquivos atuais.

Capturas locais, fora do repositório, na pasta de visualizações da conversa:
`card126-sidebar-clara.png`, `card126-sidebar-escura.png`,
`card126-login-claro-mobile.png` e `card126-favicon.png`.

## Correção pontual após auditoria — redundância no login

A auditoria identificou um ajuste visual conhecido obrigatório antes da publicação:
a assinatura oficial já inclui o nome AutoSystem, mas o h1 herdado também exibia
esse nome logo abaixo. O teste anterior contava apenas os h1 e não detectava essa
redundância visual. A captura inicial `card126-login-claro-mobile.png` registra
o estado anterior e não deve ser tomada como evidência da composição final.

Correção autorizada: trocar apenas as classes do h1 de
`mt-4 text-2xl font-semibold tracking-[-0.03em]` para `sr-only`. O h1 continua
na árvore acessível, enquanto a marca permanece decorativa; não há anúncio
duplicado entre imagem e título na árvore inspecionada. Subtítulo “Gestão de
concessionárias”, h2 “Acessar sistema”, formulário e handlers não foram alterados.
Não foi necessário ajustar outros espaçamentos: a margem `mt-1` existente do
subtítulo e a margem inferior do cabeçalho foram suficientes na inspeção visual.

O teste de integração do login foi reforçado para verificar exatamente um h1,
conteúdo “AutoSystem”, classe `sr-only`, ausência de `hidden`/`aria-hidden` no
título, imagem decorativa e preservação de subtítulo, h2 e formulário nos dois temas.

Gates repetidos após o ajuste: `npm.cmd run lint`, `npm.cmd run typecheck`,
`npm.cmd test` e `npm.cmd run build`, todos com exit 0; 220 testes aprovados,
zero falhas/cancelados/ignorados. Lint mantém 38 avisos em arquivos fora desta
alteração; build emite aviso de chunk maior que 500 kB. Nenhuma regra ou limite
foi alterado para ocultar avisos. `git diff --check` também passou.

QA real repetido em `http://127.0.0.1:5175/#/login`, viewport normal de 370 × 667:

- Temas claro e escuro: assinatura e subtítulo visíveis, sem título textual duplicado.
- DOM: um h1, `className="sr-only"`, sem `hidden` nem `aria-hidden`.
- CSS computado: posição absoluta, largura/altura de 1 px, overflow oculto e
  recorte `inset(50%)`, confirmando ocultação visual sem remover semântica.
- Imagem: `alt=""`, `aria-hidden="true"`, asset correspondente a cada fundo.
- Árvore acessível: um heading AutoSystem de nível 1; nenhuma imagem AutoSystem
  no login; “Gestão de concessionárias” e heading “Acessar sistema” presentes.
- Sem overflow horizontal observado. Login e logout reais com a conta sintética
  existente concluíram; a suíte de regressão do #124 foi preservada e passou.
- Nenhum erro retornado na consulta final ao console. Tema restaurado para sistema,
  viewport temporário removido e aba devolvida ao login. Serviços preservados.

Novas evidências locais: `card126-login-sem-duplicacao-claro.png` e
`card126-login-sem-duplicacao-escuro.png`, na mesma pasta de visualizações.
Não foi executado leitor de tela; a confirmação de ausência de anúncio redundante
limita-se aos atributos e à árvore acessível, sem alegar teste auditivo completo.
A correção pontual ficou restrita ao login, seu teste pertinente e este relatório.

## Situação da entrega

| Requisito autorizado | Situação |
| --- | --- |
| Extração fiel dos vetores oficiais | Atendido; hashes e comparação de renderização |
| Componente reutilizável e variantes | Atendido; variantes explícitas, sem inferência global de tema dentro do componente |
| Sidebar expandida/recolhida | Atendido; testes de integração de componentes e QA visual |
| Favicon oficial | Atendido; referência HTML preservada e inspeção 16/32/48 px |
| Substituição pontual da marca no login | Atendido; sem implementar layout do #127 |
| Preservação dos temas e tokens | Atendido; nenhum token/ThemeProvider alterado |
| Acessibilidade básica e responsividade | Atendido nas verificações acima, com limitações registradas |
| Gates e ausência de alterações funcionais fora do escopo | Gates aprovados; diff restrito a marca, seus consumidores, testes e este relatório |

Sem bloqueante identificado no escopo autorizado. A legibilidade do símbolo de
16 px é naturalmente limitada pelo tamanho e pelos contornos oficiais; estes foram
preservados. A futura tela #127 deverá escolher sua variante conforme o fundo de
cada painel e comparar seu próprio layout com a referência, em auditoria separada.
Não foi realizado commit, push, PR ou merge. A entrega aguarda auditoria e autorização.
