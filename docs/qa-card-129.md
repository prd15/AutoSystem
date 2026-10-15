# QA — Card #129: validações de cadastro sugeridas pelo QA

Data: 14/10/2026. Implementação local para auditoria independente.

**Situação mais recente:** a retomada com abas e correção do contrato está documentada na seção “Retomada e refinamento de Configurações” abaixo; as rodadas anteriores permanecem como histórico verificável.

## Preparação e autorização

- PR [#81](https://github.com/prd15/AutoSystem/pull/81) confirmado no GitHub como
  `MERGED` para `main`, em 14/10/2026 às 03:26:11 de São Paulo.
- `git fetch origin` executado; `origin/main` e base da implementação:
  `44f3355379ad0a88028a5c3ee63d788b017d2363`.
- Working tree inicialmente limpa. Criada diretamente da base remota a branch
  `feature/129-validacoes-cadastro-qa`. Nenhum commit, push, PR, merge ou rebase.
- Branch anterior `feature/130-lance-fixo-embutido-consorcio` preservada no commit
  `b6ee5e9`. Card #130 presente na base: lances, percentual original, crédito líquido,
  plano histórico, integração com vendas e erros independentes.
- Contratos conferidos nos DTOs, `commons/Formatos.java`, serviços, testes e
  `docs/04-contrato-de-api.md`; relatório do Card #130 usado como referência.
- Contradição demonstrada: configuração aceitava prazo zero, mas contratação exigia
  data depois de hoje e até hoje + prazo. O usuário autorizou explicitamente
  **prazo mínimo de 1 dia**, incluindo a alteração necessária no Back-End.
  Mudança de produção no servidor restrita ao `@Min` e sua mensagem no DTO;
  sem migration, backfill, alteração de cálculo ou de serviço financeiro.

## Entrega funcional

| Critério | Implementação |
| --- | --- |
| Configurações | Três limites comerciais tipados e carregados da API; campos para admin, consulta para gerente, comportamento anterior de vendedor preservado; PUT mantém concessionária/comercial/financeiro/consórcio |
| Nomes | Sem sanitização destrutiva; até 100 no nome completo; letras Unicode, espaço, ponto, hífen e apóstrofos admitidos pelo servidor; sobrenome opcional e nome único compatível sem reformular a tela |
| Funcionários | Teto administrativo antes do envio; até duas casas decimais; comissão histórica inalterada preservada; CPF histórico inalterado segue a exceção já existente no servidor |
| Veículos | Marca/modelo exigem letra; cor segue o padrão real com hífen; mensagens específicas; IDs de rótulo, controle e descrição acessível coerentes |
| Consórcios | Data passada bloqueada apenas na criação, como no servidor; edição de adesões antigas permitida; lances e plano do Card #130 preservados |
| Financiamentos | Mesma validação de prazo no cadastro independente, simulador que registra contrato e novo financiamento da venda; data inicial sugerida amanhã |
| Vendas | Dias retroativos e acréscimo da API, limites inclusivos e mensagens antes de enviar; integração financeira preservada |
| Financeiro | Descrição obrigatória, até 200 caracteres e pelo menos uma letra |
| Datas | Hoje em America/Sao_Paulo; deslocamento de dias sobre calendário ISO em UTC, sem converter a data civil pelo fuso do navegador |
| Erros/concorrência | Reutilização do cliente HTTP e de useErrosFormulario; dependência nome/sobrenome considerada; travas síncronas, descarte por tentativa/sessão e consulta cancelável dos limites |

As regras vigentes estão em `03-regras-e-calculos.md`; o contrato de configuração
foi atualizado em `04-contrato-de-api.md`. Nenhuma dependência foi adicionada.

## Gates efetivamente executados

| Gate | Resultado |
| --- | --- |
| Front-End: npm.cmd test | 330 testes aprovados, zero falhas/ignorados/cancelados |
| Front-End: npm.cmd run typecheck | Exit 0 |
| Front-End: npm.cmd run lint | Exit 0; 38 avisos, sem desativar regras |
| Front-End: npm.cmd run build | Exit 0; aviso de bundle acima de 500 kB |
| Back-End: .\\mvnw.cmd -Pskip-frontend test | BUILD SUCCESS; 657 testes, zero falhas/erros/ignorados; PostgreSQL real descartável do Testcontainers |
| Whitespace | git diff --check e conferência equivalente dos arquivos novos |

Os testes de regressão cobrem nomes e comprimento combinado, caracteres sem perda,
texto com letra, cores, comissão dinâmica e histórica, virada UTC/São Paulo,
calendário bissexto, adesão em criação/edição, primeira parcela e limites inclusivos,
venda com financiamento, configuração mínima e PUT completo, conflitos independentes,
duplo envio, cancelamento de leitura e reabertura de formulário. Os testes de
componentes usam o harness controlado existente, sem substituir a suíte completa.

Registro das rodadas intermediárias: a primeira suíte Back-End reportou 657 testes,
0 falhas e 106 erros de carregamento. A subida Maven da API recompilou simultaneamente
o mesmo `target/classes`, ocasionando `NoClassDefFoundError` em
`ConfiguracaoService$Limites`. A repetição sem compilação Maven concorrente passou
integralmente. Expectativas antigas de sobrenome obrigatório, prazo zero e reenvio
durante requisição foram atualizadas; os novos testes foram corrigidos para refletir
o DOM virtual do harness e as requisições atuais após reabertura. Esses resultados
intermediários não são contabilizados como aprovação.

## QA HTTP real

Stack exclusiva: PostgreSQL 16 no container `autosystem-qa129-db`, banco
`autosystem_qa129`, porta 15439; API perfil prod em 18089, Vite em 5190.
Somente migrations normais e dados sintéticos. Nenhum banco existente foi utilizado.
A stack foi encerrada; container e seu volume anônimo foram removidos após o QA.

`qa-card-129-http.json` registra **40 verificações aprovadas / 35 cenários distintos**.
Repetições decorrem da retomada de cenários após corrigir dados do próprio teste
(grupo com limite de carta insuficiente, formato da resposta da venda e rota de
lançamentos); não representam cobertura adicional.

| Cenário | Resultado real |
| --- | --- |
| Sem sessão / ID malformado | 401 / 400 |
| Admin consulta e altera limites com PUT completo | 200; prazo zero 422 e prazo 1 aceito |
| Gerente/vendedor: consulta / alteração de configuração | 200 / 403 para ambos |
| Cliente D’Ávila, nome único | 201; CPF repetido 409; nome numérico 422 |
| BMW 320i, Azul-marinho; Chevrolet Onix 1.0 | 201; modelo numérico e enum inválido 422 |
| Prazo de 1 dia: hoje / depois de amanhã / amanhã | 422 / 422 / 201 |
| Venda: acréscimo acima de 5% / retroatividade acima de 2 dias | 422 / 422 |
| Venda nos limites inclusivos / veículo já vendido | 201 / 409 |
| Consórcio: ontem na criação / hoje / passado na edição | 422 / 201 / 200 |
| Descrição sem letra / Despesa #123 | 422 / 201 |
| Vendedor: venda com novo financiamento, prazo +1 / limite | 422 / 201, financiamento confirmado na resposta da venda |
| Comissão histórica sintética 15%, teto 3%: manter / mudar para 14% | 200 / 422 |

Os testes iniciais de enum e rota financeira foram ajustados ao contrato observado:
enum inválido retorna 422 por campo; lançamentos usam `/api/lancamentos`.
Valores históricos foram simulados exclusivamente no funcionário sintético do banco
descartável. A venda financiada e a consulta do vendedor confirmaram a integração
financeira real, além da regressão completa do Card #130 no Back-End.

## QA efetivamente executado no navegador

- Administrador: login real, limites comerciais carregados da API, prazo zero
  bloqueado com mensagem local; `aria-invalid=true` e `aria-describedby` apontando
  para `erro-financeiro.prazo_primeira_parcela` conferidos no controle.
- Cadastro de cliente real: `Ana-Maria D'Ávila`, sem sobrenome separado, com CPF e
  telefone sintéticos; digitação preservada e nome confirmado na listagem após salvar.
- Gerente: login e Configurações carregadas em modo somente leitura, inclusive os
  três limites comerciais e o prazo financeiro.
- Vendedor: login, visão geral com suas vendas/financiamentos reais de QA e
  Configurações restritas à própria conta e tema, sem blocos administrativos.
- Desktop e viewport mobile de 390×844: Configurações inspecionadas nos temas claro
  e escuro, incluindo mensagem inválida e novos campos. Controle de viewport
  restaurado e aba temporária fechada.

Ocorreram timeouts pontuais do controle de navegador; os resultados acima foram
conferidos por estado posterior. A primeira instância restrita do Vite não foi
alcançável; a instância autorizada em localhost:5190 permitiu o QA real.

## Cobertura controlada e ressalvas

- A matriz integral de cada formulário × perfil × tema × viewport não foi repetida
  manualmente. A verificação visual responsiva se concentrou em Configurações; as
  demais combinações são cobertas por componentes controlados, HTTP e suíte de
  contratos. Não apresentar essa cobertura como E2E visual completo.
- Acessibilidade básica de rótulos e associação de erros foi verificada; não houve
  auditoria com leitor de tela, ferramenta WCAG ou dispositivo móvel físico.
- Virada de data/fuso, duplo envio e respostas fora de ordem foram exercitados de
  forma controlada; não houve mudança do relógio nem do fuso do computador.
- Configurações antigas com prazo zero não são convertidas automaticamente. O admin
  precisa escolher um prazo de 1–365 dias antes de salvar; não há migration autorizada.
- A API continua sendo a autoridade se o administrador modificar limites enquanto
  outro formulário estiver aberto. Em falha da consulta, o envio dependente de
  limites fica bloqueado com retry, sem inventar defaults comerciais.
- Avisos existentes do lint e tamanho do bundle permanecem. Não houve alteração
  de autenticação, permissões do servidor, schema, dependências ou cálculos financeiros.
- Não há decisão de negócio pendente: prazo mínimo de 1 dia foi autorizado; nome
  único não exigiu mudança estrutural; as exceções históricas seguem o servidor.

## Estado final e evidências

Branch `feature/129-validacoes-cadastro-qa`, HEAD `44f3355`, alterações locais sem
commit. Working tree intencionalmente modificada apenas pelos arquivos inventariados
abaixo. Branch anterior e histórico de commits preservados.

Logs de execução e scripts temporários de QA foram retirados do repositório e
preservados em `C:/Users/alcan/.codex/visualizations/2026/10/14/01a139c8-1483-7e40-a9ea-fadf966d60bc/qa-card-129/`.
Arquivos essenciais: `qa129-front-checked.log`, `qa129-back-final.log`,
`qa129-typecheck-final.log`, `qa129-lint-final.log`, `qa129-build-final.log` e
scripts `qa129-http*.py`. O resumo HTTP sem credenciais permanece neste diretório docs.

## Retomada e refinamento de Configurações

### Estado recuperado e escopo

A retomada encontrou a branch e o HEAD originais preservados (`feature/129-validacoes-cadastro-qa`,
`44f3355`), 31 arquivos de entrega modificados/novos e nenhuma edição incompleta demonstrada.
Os relatórios e logs anteriores confirmaram 330 testes Front-End e 657 Back-End aprovados.
Não houve reinício da implementação, descarte de diff, reset, clean, rebase ou mudança de branch.
A decisão de prazo mínimo de 1 dia permanece; nenhum código Back-End, migration, autenticação
ou regra de cálculo foi alterado nesta retomada.

Foram encontrados e corrigidos ainda dois pontos do diff anterior: validações locais de CPF/
confirmação de senha de funcionário podiam substituir erros independentes; falha na consulta
administrativa podia desabilitar retry e cancelamento do financiamento. O registro continua
bloqueado sem limites reais, mas retry e saída ficam disponíveis. O simulador também sinaliza
esse bloqueio no botão de registrar. Regressões específicas foram adicionadas.

### Erro Cannot convert undefined or null to object

O ponto reproduzível era `Object.entries(dados.consorcio)` na conversão do formulário,
sem validar a resposta antes. Um GET 200 com os demais blocos válidos e `consorcio` ausente
ou nulo provoca exatamente esse TypeError na implementação anterior. Falha de comunicação
normal já passa pelo cliente HTTP como ApiError e, por si só, não explica esse TypeError.

Sem o payload ou log da ocorrência antiga, não é possível afirmar se a resposta veio de um
processo antigo, outra versão da API ou dados incompletos. O carregamento posterior correto
não foi tratado como prova de resolução. A lacuna de validação do contrato foi corrigida:
`configuracoes-contrato.ts` valida os quatro blocos e os tipos obrigatórios no GET/PUT; o
formulário também protege sua conversão. Resposta nula tem mensagem própria; incompatibilidade
informa os campos/blocos ausentes; erros HTTP continuam preservando status e mensagem.
Nenhum limite é inventado, nem um zero histórico é convertido silenciosamente.

Enquanto não há resposta válida, os cartões comerciais não são exibidos com campos vazios.
Carregamento, falha de comunicação, contrato incompatível e recuperação são estados distintos;
conta e aparência continuam acessíveis. A ausência legítima do registro no servidor continua
sendo o erro HTTP do endpoint, sem criar configuração substituta no navegador.

### Interface e semântica de salvamento

- **Comercial:** Concessionária, Preferências comerciais, Financeiro e Limites de consórcio.
  Duas colunas independentes em desktop; uma coluna em telas menores. Cartões seguem sua
  altura natural, sem `h-full` ou row-span. Espaçamentos duplicados foram removidos e títulos
  ajustados ao mesmo padrão visual.
- **Minha conta e aparência:** nome, e-mail, perfil e alteração de senha; tema claro, escuro
  ou sistema. Nenhum campo funcional foi removido.
- Abas Radix já existentes, com aparência segmentada, sem dependência adicional; semântica
  tablist/tab/tabpanel e navegação por teclado. Conteúdo inativo fica oculto, com estado mantido.
- Botão global **Salvar alterações** preserva a semântica anterior: salva contratos alterados
  em operações separadas, Configurações e Conta. Texto explícito informa isso, quais alterações
  estão pendentes e que tema é salvo automaticamente. Alteração de senha mantém sua operação própria.
- Erro em outra aba aparece no resumo com botão “Ver em Comercial/Minha conta”; alternância
  não apaga valores, erros ou rascunhos. Travas e descartes de respostas antigas permanecem.

| Perfil | Comercial | Minha conta e aparência |
| --- | --- | --- |
| Administrador | Aba disponível, edição autorizada | Própria conta, senha e tema |
| Gerente | Aba disponível, somente leitura | Própria conta, senha e tema |
| Vendedor | Aba comercial ausente; nenhum acesso de edição novo | Funcionalidades pessoais anteriores |

GET comercial continua autorizado pelo servidor para leitura de limites nos formulários;
PUT comercial continua 403 para gerente/vendedor. Existência de aba não amplia permissões.

### Ambiente e evidências desta retomada

Serviços existentes conferidos e preservados: PostgreSQL `autosystem-main-atual-postgres-1`
em 5432, API em 8080 e Vite em 5174. Saúde e Front-End responderam 200; Configurações sem
sessão respondeu 401. Nenhum dado persistente desses serviços foi alterado pelo QA.

Para os testes com gravação: banco efêmero `qa129_retomada`, container
`autosystem-qa129-retomada-db` com tmpfs e porta 15440; API perfil prod em 18090; Vite em 5191.
Um proxy local exclusivo em 18091 encaminha normalmente à API real e permite injeção
controlada apenas no GET de Configurações. Scripts e controles ficam fora do repositório.
Não houve parada nem injeção de falha na aplicação do usuário.

**Navegador real, aplicação integrada:**

- Admin: GET real, edição de Concessionária e nome da conta em abas distintas; ArrowRight
  alternou a aba e foco. Rascunhos foram preservados. Prazo zero bloqueou envio, com link
  contextual para Comercial; corrigir para 1 permitiu salvar ambos os contratos. Recarregamento
  confirmou nome comercial e da conta persistidos.
- Comunicação/contrato: proxy retornando HTTP 200/null mostrou mensagem de ausência sem
  cartões comerciais vazios. Com rascunho pessoal digitado, retry sob HTTP 503 exibiu mensagem
  distinta e manteve o rascunho; retorno do proxy a modo normal e novo retry carregaram a API
  real, preservando `Rascunho preservado` no campo pessoal.
- Gerente: campos administrativos efetivamente desabilitados (`isEnabled=false`), conta
  pessoal habilitada (`isEnabled=true`) na outra aba.
- Vendedor: somente aba Minha conta e aparência; contagem de abas Comercial igual a zero.
- Desktop 1280, tablet 768×1024 e mobile 390×844 inspecionados; temas claro/escuro observados
  nas duas áreas. Largura do documento igual à viewport (1280/768/390), sem overflow horizontal
  novo. Concessionária em desktop: altura aproximada 362 px e apenas 16,7 px entre último
  campo e borda inferior, confirmando eliminação do esticamento.
- Tema escuro persistiu após recarregar (`documentElement.classList.contains('dark')=true`).
  Não foi alterada senha real. A função de senha e respostas tardias continuam cobertas pelos
  testes controlados já existentes.

**HTTP real:** `qa-card-129-retomada-http.json`, 15 verificações aprovadas: persistência
independente de Configurações e Conta; PUT completo; prazo zero 422; GET de gerente/vendedor
200, PUT comercial 403 e própria conta 200; sem sessão 401; ID malformado 400. As três
verificações do proxy (200/null, 503 e recuperação 200) são injeção controlada na conexão HTTP,
não falha real provocada no Spring Boot. A sessão e os demais endpoints continuaram reais.

**Gates desta retomada:**

| Gate | Resultado |
| --- | --- |
| Front-End lint | Exit 0; 38 avisos mantidos, sem desativar regras |
| Front-End typecheck | Exit 0 |
| Front-End suíte completa | 338 testes aprovados; zero falhas/ignorados/cancelados |
| Front-End build | Exit 0; aviso conhecido de chunk acima de 500 kB |
| Back-End pertinente | 83 testes aprovados; zero falhas/erros/ignorados; banco Testcontainers |
| Back-End suíte completa anterior recuperada | 657 aprovados; código Back-End idêntico nesta retomada; resultado anterior mantido, não apresentado como nova execução |
| Whitespace | git diff --check e check dos arquivos novos com diff --no-index |

A primeira rodada da retomada encontrou um teste antigo de layout que exigia row-span e
Concessionária esticada; foi atualizado para verificar os novos grupos e colunas independentes.
As regressões adicionais exercitam null/bloco ausente/contrato parcial, recuperação, manutenção
de rascunhos e erros entre abas, preservação da semântica global, retry do financiamento e
validações locais independentes de funcionários.

### Limites da auditoria e estado final

A verificação de falha foi controlada pelo proxy HTTP; não houve teste destrutivo de queda do
banco nem da API do usuário. Não houve auditoria WCAG com leitor de tela ou dispositivo físico.
A matriz visual integral de todos os formulários permanece representada por testes controlados
mais os fluxos reais descritos; não é declarada E2E visual exaustiva. Não foi possível recuperar
o payload histórico que originou a primeira ocorrência do erro JavaScript.

A stack e o proxy exclusivos de QA foram encerrados e o banco efêmero removido; os serviços
originais 8080/5174/5432 foram preservados. Logs `retomada-*.log`, scripts e controle do proxy
estão no diretório de evidências externo já indicado. Não há scripts temporários na entrega.
Sem decisões de negócio pendentes, commit, push, PR, merge, rebase ou atualização do Trello.
A branch segue local no HEAD original, com alterações intencionais prontas para auditoria.

## Inventário completo

- `docs/03-regras-e-calculos.md`
- `docs/04-contrato-de-api.md`
- `docs/qa-card-129-http.json`
- `docs/qa-card-129-retomada-http.json`
- `docs/qa-card-129.md`
- `frontend/src/api/configuracoes-contrato.ts`
- `frontend/src/api/configuracoes.ts`
- `frontend/src/api/tipos.ts`
- `frontend/src/components/field.tsx`
- `frontend/src/components/use-limites-cadastro.ts`
- `frontend/src/features/clientes/cliente-dialog.tsx`
- `frontend/src/features/clientes/cliente-form.tsx`
- `frontend/src/features/configuracoes/configuracoes-page.tsx`
- `frontend/src/features/consorcios/consorcio-sheet.tsx`
- `frontend/src/features/estoque/veiculo-sheet.tsx`
- `frontend/src/features/financeiro/lancamento-dialog.tsx`
- `frontend/src/features/financeiro/simulador-dialog.tsx`
- `frontend/src/features/financiamentos/financiamento-sheet.tsx`
- `frontend/src/features/funcionarios/funcionarios-page.tsx`
- `frontend/src/features/vendas/venda-dialog.tsx`
- `frontend/src/lib/format.ts`
- `frontend/src/lib/validacoes-cadastro.ts`
- `frontend/tests/cliente-async.test.mjs`
- `frontend/tests/configuracoes.test.mjs`
- `frontend/tests/financiamento-cliente-erros.test.mjs`
- `frontend/tests/formularios-ciclo.test.mjs`
- `frontend/tests/funcionarios-page.test.mjs`
- `frontend/tests/helpers/harness.mjs`
- `frontend/tests/limites-cadastro.test.mjs`
- `frontend/tests/ux-qa.test.mjs`
- `frontend/tests/validacoes-cadastro.test.mjs`
- `frontend/tests/vendas.test.mjs`
- `src/main/java/br/com/autosystem/configuracao/dto/ConfiguracaoRequest.java`
- `src/test/java/br/com/autosystem/configuracao/ConfiguracaoContratoTest.java`

## Validação final — 15/10/2026

Após as correções e a auditoria do Card #129, foram executadas as suítes completas:

| Verificação | Resultado |
| --- | --- |
| Frontend — testes | 353 aprovados |
| Frontend — build | Aprovado |
| Frontend — lint | 0 erros e 38 avisos |
| Backend — testes | 657 aprovados |
| Total | 1.010 testes aprovados |

O backend foi validado com o perfil `skip-frontend`, evitando a reinstalação das dependências do frontend durante a execução Maven.

As correções prioritárias P1 e P2 foram revisadas. A entrega permanece sujeita à revisão oficial de QA e ao processo de aprovação do PR.