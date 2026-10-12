# Card #124 — implementação e QA

Data: 12/10/2026. Repositório: `prd15/AutoSystem`.
Checklist oficial: [Card #124](https://trello.com/c/8FesRZAt/124-front-ajustes-de-ux-vistos-no-qa-formularios-busca-e-url-do-login), oito itens fornecidos pelo responsável a partir do export do Trello. Não foram fornecidas evidências históricas detalhadas do QA; os resultados abaixo são desta execução.

## Ambiente e escopo

- Origem confirmada: `https://github.com/prd15/AutoSystem.git`.
- Partida: `main`, working tree limpa, HEAD e `origin/main` em `0f1532a2d6bc4096b7ff494a7c4e7751e6bb7ca6`. Após `git fetch origin`, nenhuma diferença entre as duas referências.
- Branch criada conforme autorização: `feature/124-ajustes-ux-qa`. HEAD permanece no SHA acima; não houve commit, staging, push, PR ou merge.
- CONTRIBUTING.md e procedimento de produção em `docs/15-operacao-em-producao.md` observados. Nenhum AGENTS.md aplicável foi localizado.
- Alterações apenas no frontend, seus testes e neste registro. Sem alterações no backend, dependências, contratos, migrations, seeds, credenciais existentes, outros worktrees/stashes/branches ou WordPress.

## Matriz dos oito critérios oficiais — rodada anterior à correção residual

A matriz registra a rodada anterior. Sua aprovação dos critérios 3 e 4 foi revogada pela auditoria definitiva; a matriz atualizada aparece ao final deste documento. Os testes integrados iniciais e as repetições são identificados separadamente abaixo.

| # | Critério oficial | Arquivos alterados | Testes associados | Evidência desta execução | Status |
|---|---|---|---|---|---|
| 1 | Valor do lançamento financeiro com máscara centavo a centavo (`mascaraMoeda` de `lib/format.ts`), igual a Venda, Consórcio e Financiamento: digitar 23456 deve mostrar 234,56 (FIN-01). | `frontend/src/features/financeiro/lancamento-dialog.tsx` | `frontend/tests/ux-qa.test.mjs`: digitação progressiva, substituição/colagem, exclusão, blur e payload numérico. | Navegador: `23456` → `234,56`; substituir por `1.234,56`, apagar e redigitar preservou a máscara. Blur não alterou o valor. Proxy capturou `POST /api/lancamentos`, `valor: 234.56`, HTTP 201. | Aprovado |
| 2 | Editar um lançamento existente deve mostrar o valor salvo corretamente na máscara. | Mesmo diálogo; inicialização por `moedaCampo` preservada. | Mesmo arquivo de testes: edição, salvar sem multiplicar por cem, centavo mínimo, fechar/reabrir e novo formulário vazio. | Lançamento criado com 234.56 abriu em edição como `234,56`; edição para 0.01 foi salva e reabriu como `0,01`. | Aprovado |
| 3 | Ao alterar um campo com erro, a mensagem desse campo deve desaparecer ou ser revalidada; os erros dos outros campos devem permanecer (FIN-02). | `frontend/src/components/use-erros-formulario.ts`; diálogos de Clientes, Lançamento e Simulador; sheets de Consórcios e Financiamentos. | Testes dos componentes reais de Lançamento, ClienteDialog/ClienteForm e formulário interno de Consórcio em `ux-qa.test.mjs`; regressões existentes. | Clientes: após envio vazio, corrigir Nome removeu apenas seu erro (`aria-invalid=false`); CPF e Sobrenome permaneceram inválidos. Consórcio: corrigir Valor da carta preservou Cliente/Grupo/Parcelas. Financiamento: selecionar Cliente removeu sua mensagem. | Aprovado |
| 4 | Erro vindo do servidor deve desaparecer somente quando o usuário modificar aquele campo. | Mesmos arquivos do item 3; validações locais e novas respostas de API mesclam erros em vez de apagar os demais. | `ux-qa.test.mjs`: API 422 com erros em Valor e Descrição; `cliente-async.test.mjs`: revisões por campo, 409/422, tentativas fora de ordem, fechamento e desmontagem. | Backend real: valor acima do limite retornou 422. Alterar Descrição e dar blur manteve o erro de Valor (`aria-invalid=true`); corrigir Valor removeu-o. Clientes: CPF duplicado retornou 409; alterar E-mail manteve o erro de CPF, alterar CPF removeu-o. Após auditoria, um 409 real atrasado em 2500 ms não invalidou o CPF modificado durante o envio; 422 real de E-mail permaneceu ao alterar Sobrenome e desapareceu ao corrigir E-mail. | Aprovado |
| 5 | Busca de clientes com debounce (por exemplo, 300 ms): digitar um nome deve gerar uma requisição após a pausa, e não uma requisição por tecla. O AbortController deve continuar funcionando (CLI-05). | `frontend/src/features/clientes/clientes-page.tsx` | `ux-qa.test.mjs`: relógio controlado 299/300 ms, abort anterior, respostas fora de ordem, limpeza imediata, desmontagem antes do timer e com pedido em voo, falha de consulta e erro tardio. | Navegador: digitar `Sintetico` rapidamente produziu uma única `GET /api/clientes?busca=Sintetico` (200). Limpar restaurou a listagem. Digitar `cancelamento124` e sair imediatamente da página produziu zero requisições dessa busca. API global `clientesApi.listar` inalterada. | Aprovado |
| 6 | Ao sair ou abrir uma rota protegida sem sessão, a URL não deve continuar mostrando a rota anterior (por exemplo, #/financeiro) enquanto o login estiver na tela (AUTH-01). | `frontend/src/auth-context.tsx` | `ux-qa.test.mjs`: restauração pendente, /eu 401, logout, hashchange/popstate; `auth.test.mjs`; listener real HTTP/App em `vendas.test.mjs`. | Navegador: acesso direto sem sessão a Financeiro e Funcionários → `#/login`; logout → `#/login`; voltar/avançar e refresh sem sessão mantiveram login canônico. Logout em outra aba revogou a sessão; uma consulta na primeira recebeu 401 e normalizou a URL. | Aprovado |
| 7 | Depois do login, o usuário deve ir para a Visão geral ou para a rota originalmente solicitada, se tiver permissão, sem cair em uma tela proibida. | Mesmo AuthProvider; fluxo de login novo e guardas existentes preservados. | `auth.test.mjs`, `ux-qa.test.mjs`, matrizes de perfil existentes e contratos Java. | Login novo de administrador, gerente e vendedor → `#/visao-geral`. Refresh autenticado em Financeiro preservou a rota. Vendedor acessando Financeiro ou Funcionários diretamente foi encaminhado à Visão geral; menus restritos ausentes. | Aprovado |
| 8 | npm test, npm run lint, npm run typecheck e npm run build devem passar; as telas devem ser testadas com a pilha completa. | Arquivos anteriores; `frontend/tests/ux-qa.test.mjs`; ajustes dos harnesses de auth, vendas, visão geral e helper compartilhado; este registro. | Gates abaixo; testes Java com PostgreSQL real via Testcontainers; navegador com frontend final do JAR, backend e PostgreSQL 16. | 193 testes frontend aprovados após auditoria; typecheck/lint/build passaram. Ambos os verifies têm execução final aprovada com 437 testes cada; QA integrado repetido conforme seção de correções. | Aprovado |

## Implementação mínima

- Lançamento usa a máscara existente diretamente no onChange; removida a reformatação concorrente no onBlur. Conversão para o DTO e inicialização de edição preservadas.
- Hook compartilhado compara valores de cada campo e remove somente a chave cujo valor mudou. Preserva os componentes Field/ClienteForm, mensagens e contratos. Resets de abertura continuam existindo para um novo formulário.
- Clientes mantém AbortController e guardas de resposta, adicionando apenas timer local de 300 ms para texto não vazio. Limpeza da busca consulta sem esse atraso; cleanup cancela timer e requisição.
- AuthProvider normaliza para `#/login` somente após concluir a restauração e confirmar ausência de usuário, usando replaceState e listeners de histórico. Não redireciona durante /eu pendente, falha de conexão ou transição de login. Login novo continua na Visão geral.
- Harnesses passaram a oferecer useLayoutEffect; o setter do helper compartilhado mantém identidade estável como React. Não foram substituídos os componentes corrigidos por componentes fictícios: os testes executam seus handlers/hooks reais, com primitivas visuais e HTTP controlados. O harness também simula React: useLayoutEffect é um alias de useEffect. Ele não comprova DOM, agendamento real dos efeitos, Radix ou foco. A integração e os comportamentos de DOM indicados neste documento foram verificados adicionalmente no navegador; teclado e viewport têm cobertura pontual descrita abaixo.

## Testes anteriores à auditoria (histórico)

| Comando | Resultado |
|---|---|
| `cd frontend; npm.cmd run typecheck` | Exit 0. |
| `cd frontend; npm.cmd run lint` | Exit 0, com warnings. |
| `cd frontend; npm.cmd test` | Execução final: 185 testes, 185 passaram, zero falhas/skips. Dez testes específicos do card. |
| `cd frontend; npm.cmd run build` | Exit 0; bundle final `index-D_jpYrmA.js`; aviso de chunk acima de 500 kB. |
| `.\mvnw.cmd -Pskip-frontend verify` | BUILD SUCCESS; 437 testes, zero falhas/erros/skips. |
| `.\mvnw.cmd verify` | BUILD SUCCESS; 437 testes, zero falhas/erros/skips; enforcer confirmou frontend empacotado. |
| `.\mvnw.cmd -DskipTests package` | BUILD SUCCESS; reempacotamento do último ajuste frontend para o navegador, após os dois verify. Não é contabilizado como nova execução de testes. |
| `git diff --check` | Sem problemas. |

Antes das correções de produção, a primeira execução dos sete testes iniciais do card teve seis falhas reproduzindo os defeitos e um teste aprovado de edição existente. Depois das correções, todos passaram. Dois harnesses antigos precisaram oferecer useLayoutEffect para o AuthProvider; um teste novo de falha de busca precisou inspecionar a descrição passada ao EmptyState. A execução final acima já inclui essas correções dos testes.

## QA integrado inicial isolado (histórico)

Procedimento baseado na execução direta do JAR em prod documentada em `docs/15-operacao-em-producao.md`.

- Docker PostgreSQL `postgres:16` exclusivo, nome `autosystem-card124-pg`, label `autosystem.qa=card124`; nome estava livre antes da criação.
- `HostConfig.Tmpfs`: `/var/lib/postgresql/data`; nenhum volume persistente. Bind `127.0.0.1:15432` → 5432. Banco exclusivo `autosystem_card124`.
- JAR final em `prod`, `127.0.0.1:18080`, sem compose automático nem seed dev. As 11 migrations existentes foram aplicadas somente nesse banco novo. Nenhum arquivo .env existente foi utilizado ou alterado.
- Proxy de observação em `127.0.0.1:18081`, encaminhando à instância acima. Registra método, URL, status, duração e corpo de mutações de lançamentos; não registra cookies, cabeçalhos de autenticação nem corpo de login. Instrumentação temporária em `target/card124/`, fora do diff versionável.
- Contas e cadastros exclusivamente sintéticos: administrador inicial, gerente e vendedor vinculados a funcionários de QA; cliente de exemplo e veículo de QA. Nenhum dado de desenvolvimento foi reutilizado.

Fluxos concluídos no navegador:

1. Financeiro: criação, edição, centavo mínimo, reabertura, máscara, substituição, exclusão, blur, validação local e 422 real. Valor persistido e exibido sem multiplicação por cem.
2. Clientes: busca rápida, limpeza, saída antes do timer, validação de múltiplos campos, correção individual e conflito 409 real de CPF.
3. Consórcios: catálogos, validação individual, máscara e cadastro de cota sintética com carta 234.56, 36 parcelas, grupo GRP-2026-01.
4. Financiamentos: seleção de veículo inicializou 23.456,78; entrada 23456 → 234,56; simulação real de 12 parcelas e taxa 1,89%; cliente obrigatório corrigido; cadastro concluído. Vendedor tem responsável automático bloqueado para edição.
5. Vendas: máscara preservada; cadastro à vista com cliente/veículo/vendedor reais do banco isolado, valor de tabela 23456.78; estoque passou a vendido, indicadores e lançamentos gerados foram atualizados.
6. Sessão: login novo dos três perfis, refresh com sessão, acesso direto sem sessão, logout, histórico, revogação por outra aba com 401 real, proteção por perfil.
7. Administrador e gerente acessaram os cinco módulos; vendedor leu Vendas, Clientes, Consórcios e Financiamentos e teve Financeiro/Funcionários bloqueados. Dados sintéticos cadastrados apareceram nas tabelas permitidas. Console da aba ao final: sem warnings/errors capturados.

Exemplo capturado do navegador no proxy:

```json
{"metodo":"POST","url":"/api/lancamentos","status":201,"corpo":{"tipo":"saida","categoria":"despesa_fixa","descricao":"Payload QA Card124","valor":234.56,"data":"2026-10-12","status":"pendente","forma":null,"veiculo_id":null}}
```

Evidências locais temporárias: `target/card124/requests.jsonl`, `financeiro-edicao.jpg`, `financeiro-integrado.jpg`, `vendedor-permissoes.jpg`, `logout-login.jpg`, logs de subida e scripts de preparação/observação. O JAR e as evidências não foram adicionados ao Git.

## Limites da validação e pendências

- Respostas artificialmente fora de ordem, limiar exato 299/300 ms e abort em voo foram exercitados nos testes controlados da página real. No navegador, foram observadas busca normal, digitação rápida, limpeza e cancelamento antes do timer; não foi introduzida latência artificial na rede.
- A sessão inválida foi exercitada por revogação real em outra aba; não se aguardou o timeout de inatividade. Ambas chegam ao fluxo de 401, também coberto pelo listener HTTP/App existente.
- O QA é de regressão direcionada ao Card #124, não homologação exaustiva de todas as regras comerciais ou de todos os navegadores. A auditoria posterior encontrou um gate de lint reprovado e uma lacuna assíncrona não coberta nesta primeira rodada. A conclusão inicial de aprovação integral foi, portanto, revogada; a repetição está registrada abaixo.
- npm ci reportou uma vulnerabilidade alta na árvore já existente. Não foi executado npm audit fix nem alterado o lockfile/dependências neste card. Lint mantém avisos, e o build mantém aviso de tamanho do bundle. Nenhum desses avisos fez os comandos falharem.
- Instância isolada mantida disponível para revisão em `http://127.0.0.1:18081/`; sessões de teste encerradas pelo logout. Processos e identificação do contêiner constam em `target/card124/`. O banco é volátil: parar o contêiner descarta o conteúdo em tmpfs.
- Aguardar revisão e autorização de entrega. Não há commit, push, PR ou merge.


## Correções da auditoria pré-commit — 12/10/2026

### Problemas e solução

1. A execução independente de `npm.cmd run lint` retornou exit 1 ao analisar dependências e caches, inclusive `node_modules/.vite/deps`. O projeto usa Oxlint, com regras no formato ESLint; não há ESLint separado. O script continua `oxlint`. A configuração `.oxlintrc.json` agora exclui explicitamente apenas `node_modules/`, `dist/`, `dist-ssr/`, `coverage/` e `.vite/`. A descoberta continua abrangendo fontes, testes e arquivos de configuração; nenhuma regra foi desligada e não foi usado `--quiet`.
2. ClienteDialog aplicava erros da API mesmo quando o usuário já havia modificado o valor enviado. Agora cada tentativa captura revisões dos campos, atualizadas no onChange. A resposta aplica somente erros dos campos não modificados desde aquele envio; erros válidos dos outros campos permanecem. A API recebe nome completo, então a filtragem da resposta de `nome` considera também a revisão de Sobrenome. Uma mudança seguida de retorno ao valor anterior também invalida o erro antigo.
3. Um identificador de tentativa e o ciclo de abertura/cliente/desmontagem descartam callbacks de tentativas anteriores, incluindo toasts, fechamento e finally. Os campos permanecem editáveis; não foi necessário bloquear sua edição nem alterar contratos da API. Ignorar uma resposta não cancela uma gravação já processada pelo servidor.
4. Revisão dos demais formulários: Lançamento desabilita os controles durante salvar; Simulador, Consórcios, Financiamentos e Vendas usam fieldset desabilitado durante suas mutações. Não se generalizou a solução de revisões para fluxos que já impedem a edição nesse intervalo.

### Testes novos

- `frontend/tests/cliente-async.test.mjs`: sete testes sobre ClienteDialog/ClienteForm reais com React, primitivas e API controlados. Cobrem CPF modificado durante requisição, CPF intacto, dois erros independentes, resposta de tentativa anterior depois da atual, sucesso/erro após fechamento e reabertura ou desmontagem, alteração seguida de restauração do CPF e alteração do Sobrenome durante o envio e tentativa nova inválida sem travar o formulário.
- `frontend/tests/lint-config.test.mjs`: executa o CLI real de Oxlint em diretório temporário. Imports proibidos em fontes, testes e `vite.config.ts` devem falhar; os mesmos imports em dependências/caches/builds ficam excluídos. Corrigidos os sentinelas mantidos, o CLI deve passar apesar dos sentinelas gerados inválidos. Não altera arquivos do projeto nem enfraquece regras.
- Os dez testes do card em `ux-qa.test.mjs` e as demais regressões continuam na suíte. Total atual: 193 testes aprovados. Os testes de componentes não substituem o navegador com React real.

### Repetição dos comandos oficiais

| Comando | Resultado após auditoria | Evidência local ignorada |
|---|---|---|
| `cd frontend; npm.cmd run typecheck` | Exit 0 | `target/card124/correcoes-typecheck.log` |
| `cd frontend; npm.cmd run lint` | Exit 0, com avisos no código mantido; sem argumentos extras | `target/card124/correcoes-lint.log` |
| `cd frontend; npm.cmd test` | 193 passaram; zero falhas, cancelamentos e skips | `target/card124/correcoes-test.log` |
| `cd frontend; npm.cmd run build` | Exit 0; avisos de tamanho/tempo de plugins | `target/card124/correcoes-build.log` |
| `.\mvnw.cmd -Pskip-frontend verify` — primeira tentativa | Exit 1 no repackage: JAR ocupado pelo backend local no Windows. Os 437 testes passaram, mas essa execução não é um gate aprovado. | `target/card124/correcoes-maven-skip.log` |
| `.\mvnw.cmd -Pskip-frontend verify` — repetição | Exit 0, BUILD SUCCESS; 437 testes, zero falhas/erros/skips | `target/card124/correcoes-maven-skip-retry.log` |
| `.\mvnw.cmd verify` — primeira tentativa | Exit 1 no npm ci: EPERM ao substituir lightningcss usado pelo Vite em execução. Não é gate aprovado. | `target/card124/correcoes-maven-full.log` |
| `.\mvnw.cmd verify` — segunda tentativa | Exit 1; 437 testes executados, zero falhas de asserção, 67 erros após timeout na inicialização de PostgreSQL do Testcontainers. Não é gate aprovado. | `target/card124/correcoes-maven-full-retry.log` |
| `.\mvnw.cmd verify` — terceira tentativa, aplicações QA paradas | Exit 0, BUILD SUCCESS; 437 testes, zero falhas/erros/skips; enforcer confirmou frontend empacotado. Sem alteração de testes/timeouts Java | `target/card124/correcoes-maven-full-final.log` |

O backend de QA foi interrompido para liberar o JAR de saída e reiniciado a partir de uma cópia separada (`target/card124/autosystem-runtime.jar`), preservando o banco. A primeira tentativa de verify completo encontrou também um módulo nativo bloqueado pelo Vite. Somente o Vite deste repositório foi interrompido para liberar o npm ci e foi reiniciado após o build. O PostgreSQL com tmpfs e o Vite do outro projeto não foram interrompidos. O backend recebeu uma cópia do JAR final após o verify completo; o JAR de execução fica separado da saída Maven. Durante o npm ci no Windows, parar o Vite deste repositório para liberar os módulos nativos. Não houve modificação de código backend, migrations ou credenciais.

### QA integrado repetido — evidências já obtidas

Isolamento reconfirmado por docker inspect: contêiner `autosystem-card124-pg`, label `autosystem.qa=card124`, tmpfs `/var/lib/postgresql/data`, bind exclusivo `127.0.0.1:15432`. O frontend atual é servido pelo Vite da branch em `127.0.0.1:5175`, conectado ao backend isolado em `127.0.0.1:18080`.

Proxy temporário adicional em `127.0.0.1:18082` encaminha ao Vite e atrasa em 2500 ms as respostas reais de POST /api/clientes. Não fabrica status ou corpo de resposta, não registra credenciais/cookies/corpos de login, e registra apenas método, URL, status, duração e payloads de lançamentos. Logs e código ficam exclusivamente em `target/card124/`.

- Administrador sintético entrou e foi para `#/visao-geral`.
- CPF duplicado enviado, CPF modificado durante a espera: backend retornou 409, mensagem de campo não foi aplicada ao CPF novo, `aria-invalid=false`. Evidência: `correcoes-cpf-tardio.png` e `correcoes-browser.jsonl`.
- Sem modificar o CPF: 409 permaneceu, `aria-invalid=true`. Alterar apenas E-mail preservou o erro; modificar CPF o removeu.
- E-mail sintético com mais de 100 caracteres: backend retornou 422 real. Alterar Sobrenome manteve o erro de E-mail e `aria-invalid=true`; corrigir E-mail removeu erro e retornou `aria-invalid=false`.
- Foco inicial do diálogo em Nome, Tab de Nome para Sobrenome, Escape fechou o diálogo após concluir a requisição. Não foi testada uma volta completa de Tab/Shift+Tab, leitor de tela, contraste ou toda a navegação por teclado.
- Viewport 390×844: diálogo de cliente medido entre x=16 e x=374,4, largura 358,4; documento com scrollWidth=390, sem overflow horizontal da página. Captura inspecionada: campos e botões visíveis. Viewport restaurado ao normal. Evidência: `correcoes-cliente-mobile.png`. Isso não equivale a homologação responsiva dos demais módulos ou dispositivos.
- Duas tentativas com respostas invertidas e callbacks após desmontagem foram exercitados nos testes controlados, não por injeção de respostas fictícias no navegador. O navegador repetiu a corrida entre edição e 409 real atrasado.

### Regressão integrada adicional após restauração dos serviços

- Frontend reinstalado pelo npm ci do Maven; Vite reiniciado com o proxy para 18080. `npm.cmd run lint` repetido com o cache Vite ativo: exit 0. `npm.cmd test` repetido após ci: 193 aprovados. Logs `correcoes-lint-apos-vite.log` e `correcoes-test-apos-ci.log`.
- Financeiro: envio vazio, corrigir Descrição preservou erro de Valor; `23456` exibiu `234,56` e manteve após Tab/blur. POST real 201 com `valor:234.56`; edição abriu `234,56`, PUT 200 com `valor:0.01`, reabertura exibiu `0,01`. Somente o novo lançamento sintético desta rodada foi alterado. Captura `correcoes-financeiro-centavo.png`.
- Simulador: API real calculou 48 parcelas de 286,89 para valor 10000, entrada 1000 e taxa mensal 1,89%. Tentativa de registrar sem Cliente/Veículo mostrou ambos os erros; selecionar Cliente removeu seu erro e preservou Veículo (`aria-invalid` false/true). Nenhum contrato adicional foi gravado.
- Clientes: digitação rápida de Sintetico gerou uma única GET /api/clientes?busca=Sintetico (200). Limpeza restaurou a listagem; digitar cancelamentoCorrecao124 e sair antes do timer gerou zero requisições desse termo. Ordem artificial de respostas e abort em voo permanecem cobertos nos testes controlados.
- Administrador e gerente abriram Vendas, Clientes, Consórcios, Financiamentos e Financeiro e viram as linhas existentes do banco isolado. Vendedor abriu os quatro módulos permitidos; Financeiro/Funcionários ausentes do menu. Acesso direto às duas rotas proibidas encaminhou à Visão geral. Login novo dos três perfis foi para Visão geral; refresh autenticado em Financeiro preservou a rota; logout de administrador/gerente/vendedor mostrou #/login.
- Acesso direto sem sessão a Financeiro mostrou #/login. Durante o refresh seguinte, a interface mostrou falha de comunicação. A inspeção confirmou o processo do Vite encerrado e backend com health UP; causa do encerramento do Vite não foi determinada. A máquina tinha 501 MB livres de 7893 MB no momento da inspeção. Esse refresh não foi aprovado nessa tentativa. A repetição após a última execução Maven está registrada a seguir e passou.
- Para a terceira tentativa de verify, backend e Vite de QA ficaram parados, mantendo o PostgreSQL e os demais projetos. Nenhum timeout/teste backend foi alterado. A falha anterior de Testcontainers não é tratada como aprovação nem como falha de asserção do Card #124.

### Verificação final e situação de entrega

- Ambos os verifies têm execução final aprovada, com 437 testes por execução e zero falhas/erros/skips. As tentativas anteriores reprovadas permanecem na tabela e nos logs; não foram omitidas nem contabilizadas como aprovação.
- JAR final e cópia em execução com SHA-256 idêntico: `A299310A22EE46E3BCEDCC8DE28F8AD9F58BEF1371EFFE4443A0F23F3131AF35`. Bundle final do verify: `index-5TNsQATm.js`.
- Backend reiniciado do JAR aprovado, profile prod, em 127.0.0.1:18080; health UP. Flyway validou as 11 migrations e confirmou schema atualizado, sem aplicar migrations novas. Vite final em 127.0.0.1:5175 respondeu HTTP 200; o módulo servido de ClienteDialog contém `revisoesEnviadas`. GET /api/auth/eu através do Vite respondeu 401 sem sessão. Evidência: `correcoes-saude-final.json`.
- Para reduzir a carga observada, somente os processos de QA usam limites temporários de heap: Java `-Xms64m -Xmx384m`, Node do Vite `--max-old-space-size=512`. Isso não altera configuração versionada, testes Java, banco ou credenciais.
- Navegador diretamente em 5175, após o último restart: acesso direto sem sessão a Financeiro normalizou para #/login; refresh sem sessão permaneceu #/login. Login de administrador foi para Visão geral; Financeiro autenticado preservou a rota no refresh. Após navegar Financeiro → Clientes e sair, logout, voltar, avançar e refresh ficaram em #/login. Console da aba final sem warnings/errors capturados. Captura: `correcoes-login-final.png`.
- A revogação em outra aba foi comprovada no QA integrado inicial; não foi repetida após o último restart. Não se aguardou timeout de inatividade. Nenhum teste de leitor de tela, contraste, matriz de navegadores ou responsividade de todos os módulos foi executado nesta rodada.
- `git diff --check` aprovado. Os cinco arquivos novos também foram inspecionados quanto a espaços finais: zero ocorrências. Diff completo e arquivos novos revisados; sem mudanças no backend/pom/dependências/lockfile, sem artefatos gerados versionáveis e sem segredos reais identificados na inspeção e busca de assinaturas. Essa busca não equivale a um scanner exaustivo de segredos.
- Nesta rodada mudaram `.oxlintrc.json`, `cliente-dialog.tsx`, este relatório e os novos `cliente-async.test.mjs`/`lint-config.test.mjs`. Diff total do card: 12 arquivos modificados e cinco novos; nenhuma alteração staged. Branch `feature/124-ajustes-ux-qa`, HEAD `0f1532a2d6bc4096b7ff494a7c4e7751e6bb7ca6`.
- Aplicação mantida para revisão: frontend atual `http://127.0.0.1:5175/#/login`, API/health `http://127.0.0.1:18080/actuator/health`, PostgreSQL isolado em 15432. O proxy original 18081 serve agora o JAR final; o proxy temporário de atraso 18082 foi encerrado após registrar as evidências.
- Limites restantes: warnings existentes de lint/build, vulnerabilidade alta já reportada na árvore de dependências, cobertura pontual de teclado/mobile e instabilidade operacional observada sob pouca memória. Nenhum gate obrigatório permanece reprovado ou pendente após as repetições finais.
- Implementação pronta para nova auditoria. Aguardar autorização de publicação; nenhum commit, staging, push, PR ou merge foi autorizado ou executado.

## Correção residual FIN-02 — auditoria definitiva

A auditoria definitiva revogou a aprovação anterior: o cadastro rápido em Financiamentos ainda executava `setErrosCliente({})` no onChange do ClienteForm. Após 422 com erros de CPF e E-mail, alterar somente Nome apagava ambos. As evidências anteriores eram válidas para os caminhos executados, mas insuficientes para aprovar integralmente os critérios 3 e 4.

### Correção e inspeção dos fluxos semelhantes

- Removida somente a limpeza integral durante edição em `financiamento-sheet.tsx`. O hook `use-erros-formulario.ts` continua sendo a única estratégia de limpeza por campo; não foi alterado nem duplicado seu estado de erros. As limpezas de abertura e fechamento do cadastro rápido foram preservadas.
- A tentativa de cadastro rápido agora é invalidada ao fechar/reabrir o sheet/cadastro ou desmontar. Respostas antigas não aplicam erros, seleção, toast ou finally sobre uma tentativa nova. Erros de API são filtrados pelos valores enviados e atuais; erro de nome completo depende de Nome e Sobrenome. O fieldset continua bloqueando edição enquanto salva. Ignorar callbacks não cancela gravações já processadas pelo servidor.
- Inspecionados todos os usos de ClienteForm (Clientes, Consórcios, Financiamentos), todos os usos do hook (incluindo Lançamento e Simulador) e os resets de erros encontrados em Vendas, Estoque e Configurações. Consórcios usa onChange direto, fieldset bloqueado e desmontagem ao fechar com guarda de atividade. Vendas tem formulário próprio e limpeza por campo no onChange. Resets no início de uma submissão não foram tratados como prova do mesmo defeito.
- Na inspeção adicional, VeiculoSheet reproduziu a mesma violação: um erro de placa duplicada desaparecia ao modificar Marca porque a validação local substituía o mapa completo. A revalidação agora altera somente a chave editada, preservando a estratégia já existente nesse formulário. Também foi reproduzido um 422 tardio aplicado após fechar/reabrir o sheet. A geração de tentativa invalida erros, sucesso e finally antigos ao fechar, trocar veículo ou desmontar. Essas correções se limitam aos critérios 3 e 4, conforme autorização para casos iguais; nenhum contrato ou regra comercial de Estoque foi modificado.

### Regressões automatizadas e navegador

- Novo `frontend/tests/financiamento-cliente-erros.test.mjs`: sete testes executam os componentes de produção com React/UI/API controlados. Cinco cobrem FinanciamentoSheet/ClienteForm e o hook: os dois erros 422, editar Nome sem apagar CPF/E-mail, corrigir CPF preservando E-mail, corrigir E-mail, fechamento/reabertura, sucesso/erro antigos após reabertura e desmontagem, tentativa nova e alteração controlada durante pedido pendente. Este último cenário chama o handler diretamente: a UI real bloqueia edição durante salvar. Dois cobrem VeiculoSheet: preservação do erro de Placa ao editar Marca e descarte de 422 após fechar/reabrir.
- Antes da correção de Financiamentos: um teste passou e quatro falharam, incluindo a reprodução da limpeza global, bloqueio da nova tentativa por trava antiga e associação de erro a valor modificado. Após a correção: cinco passaram. Os dois testes adicionais de Estoque também falharam individualmente antes de suas correções. A execução final da suíte registrou 200 testes aprovados, incluindo os sete novos; os testes existentes foram preservados.
- QA real antes da pausa Maven, Vite 5175 → API 18080 → PostgreSQL isolado: envio vazio e depois E-mail inválido geraram mensagens reais de validação. Alterar Nome deixou `aria-invalid` false/true/true para Nome/CPF/E-mail; corrigir CPF deixou false/true para CPF/E-mail; corrigir E-mail retornou false. Evidência visual `target/card124/fin02-final-preservacao.png`. Fechar e reabrir o cadastro rápido limpou erros e dados. Nenhum cliente/contrato foi criado por esses envios inválidos.
- Respostas invertidas e callbacks após desmontagem foram verificados de modo controlado, não por injeção de respostas no navegador. Não foi repetida nesta rodada a matriz completa de perfis, acessibilidade, responsividade ou todos os módulos; permanecem as evidências anteriores e suas limitações.

### Gates desta correção

| Comando | Resultado efetivamente obtido | Evidência |
|---|---|---|
| `npm.cmd run typecheck` | Exit 0 | `target/card124/fin02-entrega-typecheck.log` |
| `npm.cmd run lint` | Exit 0, com avisos; nenhuma regra desabilitada | `target/card124/fin02-entrega-lint.log` |
| `npm.cmd test` | 200 testes passaram; zero falhas/cancelamentos/skips | `target/card124/fin02-entrega-test.log` |
| `npm.cmd run build` | Exit 0; bundle `index-Cg64msiv.js`, aviso de tamanho | `target/card124/fin02-entrega-build.log` |
| `.\mvnw.cmd -Pskip-frontend verify` | Exit 0, BUILD SUCCESS; 437 testes, zero falhas/erros/skips | `target/card124/fin02-final-maven-skip.log` |
| `.\mvnw.cmd verify` | Exit 0, BUILD SUCCESS; 437 testes, zero falhas/erros/skips; frontend empacotado confirmado pelo enforcer | `target/card124/fin02-entrega-maven-full.log` |

As execuções intermediárias de frontend, antes de terminar a inspeção de Estoque, tiveram 198 e 199 testes aprovados (`fin02-final-*` e `fin02-final-completa-*`). A cadeia final acima foi executada após as duas correções de Estoque. O verify skip-frontend foi concluído antes desses ajustes exclusivamente frontend; o verify completo recompila e empacota o estado final. A interrupção por limite de uso ocorreu depois da cadeia frontend final e antes de iniciar o verify completo; na retomada foram conferidos Git, diff e logs, preservando o trabalho existente.

O acesso inicial ao Docker foi negado pelo sandbox; a leitura autorizada de docker inspect confirmou novamente `autosystem-card124-pg`, label card124, tmpfs e contêiner em execução. Não houve mudança no banco. Para evitar o bloqueio de módulos nativos pelo Vite e a pressão de memória já observados, somente backend e Vite de QA deste repositório foram identificados pelo command line e pausados antes dos verifies. PostgreSQL e outros projetos preservados. A pausa atravessou a interrupção por limite de uso; os serviços foram restaurados após a cadeia na retomada. Nenhum dos dois verifies desta rodada falhou. As falhas das rodadas anteriores permanecem no histórico.

### QA final após a retomada e restauração

- Backend 18080 com health UP; Vite 5175 e proxy 18081 responderam HTTP 200. JAR final e cópia de execução com SHA-256 `719D016542CF93F3F41DC92705148BD3969CADE202B16EB9FB0B1BC51770EFC0`; bundle do verify `index-Dg8h8pIn.js`. Flyway validou as 11 migrations e confirmou schema 11 atualizado, sem aplicar migrations novas. Evidências: `fin02-entrega-saude.json`, `fin02-entrega-app.log`, `fin02-entrega-vite.log`.
- O navegador bloqueou a primeira tentativa de abrir o proxy 18081. O QA foi realizado diretamente no Vite 5175 com API 18080; não se atribuem às requisições do navegador capturas inexistentes do proxy. Uma leitura HTTP independente confirmou o proxy disponível. As primeiras leituras HTTP por shell também exigiram permissão de rede local do sandbox; foram repetidas com sucesso.
- Login com conta sintética de administrador levou à Visão geral. Após a restauração, foram repetidos os erros de validação reais do cadastro rápido: editar Nome preservou CPF/E-mail; corrigir CPF preservou E-mail; corrigir E-mail removeu sua mensagem. Fechar/reabrir tanto o cadastro rápido quanto o sheet deixou `aria-invalid=false` em CPF/E-mail. Uma tentativa automatizada de abrir o cadastro rápido ultrapassou os 3 s enquanto o catálogo ainda carregava; após confirmar o carregamento concluído, a ação e a validação passaram.
- Estoque: tentativa de criar veículo sintético com a placa já existente QAA1D24 retornou mensagem real de duplicidade. Editar Marca manteve `aria-invalid=true` de Placa; corrigir somente Placa retornou false. O formulário foi cancelado sem enviar a placa corrigida. A tabela permaneceu com o único veículo sintético anterior; nenhum veículo novo foi criado.
- Provas da UI: `fin02-entrega-browser.json`, `fin02-entrega-preservacao.png` e `fin02-entrega-estoque.png`. A captura de preservação foi inspecionada e mostra os erros de CPF e E-mail após editar Nome. Console final: nenhum warning/error capturado. Não houve nova auditoria completa de teclado, foco, leitor de tela, contraste ou responsividade nesta retomada.
- Probes HTTP separados, no mesmo backend isolado e com sessão sintética própria, confirmaram cliente inválido HTTP 422 com erros simultâneos de CPF/E-mail e veículo com placa duplicada HTTP 409. Respostas sanitizadas registradas em `fin02-entrega-api.json`; sessão do probe encerrada. Esses probes não são apresentados como rastreamento das requisições específicas do navegador. Ambos foram recusados, sem criar registros.
- Respostas fora de ordem, desmontagem e erro após reabertura permanecem comprovados pelos testes controlados dos componentes, sem alegação de reprodução artificial desses cenários no navegador. A matriz anterior de perfis e regressões dos demais módulos não foi repetida integralmente nesta rodada.

### Matriz dos oito critérios — rodada anterior à estabilização

| # | Critério oficial | Evidência atual e origem | Status |
|---|---|---|---|
| 1 | Lançamento com `mascaraMoeda`: 23456 → 234,56 | Código preservado, regressões em ux-qa e QA monetário das rodadas anteriores; suíte final de 200 testes aprovada | Aprovado |
| 2 | Edição inicializa o valor salvo corretamente | Testes de edição/reabertura e QA anterior em 234,56/0,01; código de inicialização preservado | Aprovado |
| 3 | Editar campo remove/revalida só seu erro e preserva os demais | Sete novas regressões, hook existente e UI final de Financiamentos/Estoque; removidas as limpezas residuais reproduzidas | Aprovado |
| 4 | Erro de servidor permanece até modificar o campo correspondente | UI real, probes 422/409, associação dos erros aos valores enviados, guardas de tentativa e testes de respostas atrasadas | Aprovado |
| 5 | Busca local com debounce e AbortController preservado | Testes controlados e QA de busca anteriores; código inalterado nesta rodada; suíte final aprovada | Aprovado |
| 6 | Login sem sessão/logout corrige URL | Testes e QA de histórico anteriores; reload sem sessão na retomada mostrou #/login; código inalterado | Aprovado |
| 7 | Login leva à Visão geral ou destino permitido | QA anterior dos três perfis, guardas preservadas e login de administrador repetido na retomada | Aprovado |
| 8 | Testes/lint/typecheck/build passam e telas são testadas com pilha completa | 200 testes frontend e ambos os verifies com 437 testes aprovados; QA final com Vite, backend e PostgreSQL isolado | Aprovado |

### Situação final

- Nesta correção residual mudaram `financiamento-sheet.tsx`, `veiculo-sheet.tsx`, o novo `financiamento-cliente-erros.test.mjs` e este documento. Total do card: 13 arquivos modificados e seis novos, todos no frontend/testes/QA. Sem mudanças no backend, contratos, dependências, lockfile, WordPress ou credenciais.
- Branch `feature/124-ajustes-ux-qa`, HEAD `0f1532a2d6bc4096b7ff494a7c4e7751e6bb7ca6`. Nada staged. `git diff --check` passou; arquivos novos sem espaços finais, sem artefatos gerados no diff e sem assinaturas de segredos identificadas na inspeção. A busca de assinaturas não é exaustiva.
- Backend PID 31644 e Vite PID 1288 mantidos em execução, com limites temporários de heap anteriores. PostgreSQL isolado preservado em 15432. Frontend disponível em `http://127.0.0.1:5175/#/financiamentos`; health em `http://127.0.0.1:18080/actuator/health`. Processos registrados em `target/card124/processos.json`.
- Riscos residuais: harness React/UI/API controlado, cobertura integrada direcionada, avisos de lint/build e vulnerabilidade alta já reportada na árvore de dependências. Os avisos incluem heurística sobre `.current` no cleanup das gerações de tentativa; essas refs são contadores e não referências a elementos DOM. Não foram desativadas regras para ocultá-los. Permanecem as limitações de acessibilidade e responsividade explicitadas no histórico.
- Todos os gates obrigatórios estão aprovados. Pronto tecnicamente para revisão pré-commit. Nenhum commit, staging, push, PR ou merge executado; aguardar autorização explícita.

## Estabilização do ciclo dos formulários — critérios 3 e 4

A revisão seguinte reproduziu uma lacuna não coberta anteriormente: após 409 de Placa, deixar Marca vazia e submeter novamente substituía o mapa pelos erros locais, apagando Placa sem nova consulta à API. A aprovação anterior do critério 4 foi revogada. Nesta rodada, a inspeção percorreu inicialização, edição, validação, envio, resposta, correção parcial, reenvio inválido/válido, resposta tardia e fechamento/reabertura, em vez de se limitar ao onChange.

### Matriz apresentada antes de alterar outros componentes

| Formulário | Inicialização/edição | Validação e reenvio inválido/válido | API 409/422 e ciclo tardio | Diagnóstico reproduzido e decisão |
|---|---|---|---|---|
| Estoque | Abertura reinicializa; edição revalida apenas a chave alterada | Submit substituía todo o mapa; nova tentativa válida continua permitida | Geração já descarta respostas após fechar/trocar veículo | Confirmado: 409 de Placa → Marca vazia → submit local inválido apagava Placa. Corrigir mesclagem |
| ClienteDialog | Abertura limpa; hook remove apenas erro alterado | Validação mescla; reenvio preserva erros independentes | Revisões por campo, geração e guarda de atividade | Ciclo controlado passou; sem alteração nesta rodada |
| Cliente rápido em Financiamentos | Abertura/fechamento limpa; hook por campo | Sem validação local nova; API faz validação e mescla respostas | Filtra valores enviados e invalida geração ao fechar | Ciclo controlado passou; sem alteração neste subfluxo |
| Financiamento principal | Abertura reinicia campos; hook por campo | Validação local/API já mesclam | Faltava invalidar a mutação do contrato ao fechar/desmontar | Confirmado por props controladas: resposta antiga aplicava erro/fechamento na reabertura. Corrigir geração |
| Lançamento | Inicializa valores existentes; hook por campo | Validação/API já mesclam | Faltava invalidar a mutação ao fechar/trocar lançamento/desmontar | Mesmo defeito tardio confirmado; corrigir geração |
| Simulador | Abertura limpa erros; hook por campo | Seleções locais/API já mesclam | Faltava invalidar a mutação ao fechar/desmontar | Mesmo defeito tardio confirmado; corrigir geração |
| Consórcio | Montagem inicializa; hook por campo | Validações e API mesclam | Fechar desmonta; guarda de atividade descarta erro tardio | Ciclo controlado passou; sem alteração |
| Cliente rápido em Consórcio | Hook por campo; recolher mantém rascunho do mesmo formulário | Validação local/API mesclam; correção parcial preserva demais | Mutação bloqueia edição; fechamento do sheet desmonta | Ciclo controlado passou; sem alteração |
| Venda e cliente da venda | Montagem nova ao abrir; edição já limpa por campo | Novo submit limpava erros independentes; resposta substituía mapas | Guarda de montagem/sessão preservada | Confirmado: 422 de CPF/E-mail → Valor vazio → submit inválido apagava ambos. Corrigir mesclagem |

Os defeitos tardios de Lançamento/Financiamento/Simulador foram reproduzidos com mudanças de props controladas. A UI normal bloqueia fechamento durante salvar; não se alega reprodução desses cenários por cliques no navegador. O ciclo de desmontagem e reabertura ainda precisa descartar a tentativa antiga quando o pai encerra o formulário.

### Causa raiz e correções mínimas

- Um mesmo mapa armazena erros locais e do servidor. Substituí-lo com uma validação parcial/local apaga mensagens que essa validação não pode confirmar. Estoque agora mescla erros locais; Vendas mescla validação local e respostas da API, preservando seus dois mapas e o tratamento aprovado de duplicidade de CPF. Os onChanges existentes continuam removendo/revalidando somente o campo alterado, sem preservar erro de valor efetivamente modificado.
- Uma resposta pertence à tentativa e à abertura que a originou. Lançamento, contrato de Financiamento e Simulador agora usam o mesmo padrão de geração já existente no card: cleanup invalida tentativas; callbacks e finally só atuam se ainda vigentes; nova abertura libera o estado de envio. Não foram criados contratos, bibliotecas ou um sistema paralelo de validação.
- Os demais componentes foram inspecionados e exercitados sem alterações de produção nesta rodada. Não houve refatoração geral, alterações de regra comercial, backend ou dados originais.

### Regressões e auditorias controladas

- `formularios-ciclo.test.mjs`: dez testes. Estoque cobre a sequência exata 409 → Marca vazia → submit inválido, correção de Marca preservando Placa, alteração de Placa, nova tentativa válida e reabertura. Lançamento, Financiamento e Simulador cobrem 422, reenvio inválido, correção parcial, correção do próprio campo, nova tentativa válida, reabertura e sucesso/erro antigos após fechar.
- `vendas.test.mjs`: uma regressão adicional sobre o componente real cobre 422 de CPF/E-mail, Valor vazio, bloqueio local sem nova requisição, correção parcial, outra resposta parcial preservando o erro independente, correção de CPF/E-mail e nova tentativa válida. A fixture permite promises distintas por tentativa, preservando os testes anteriores.
- Antes das correções, o arquivo de dez testes teve três aprovados e sete falhas de comportamento; o teste de Vendas também falhou. Os primeiros ensaios do Simulador tinham mocks incompletos (`utils`, funções financeiras e tabela); esses erros de fixture foram corrigidos antes de contabilizar as falhas reais. Evidência: `estabilizacao-ciclo-antes.log`. Após corrigir produção, os dez testes e a regressão de Vendas passaram nas execuções direcionadas.
- Os testes executam handlers/hooks de produção com React/UI/API controlados, não um navegador completo. Não são prova de transporte HTTP real nem da semântica completa de React. As mudanças de props forçadas são identificadas explicitamente.
- Auditorias em memória, sem adicionar testes equivalentes a componentes sem defeito: ClienteDialog, Consórcio principal/cadastro rápido e cadastro rápido de Financiamentos. Exercitaram erros, correção parcial, reenvio inválido/válido e nova montagem; callbacks tardios já têm cobertura nos testes anteriores. Evidências `estabilizacao-auditoria-clientes.log`, `estabilizacao-auditoria-consorcios.log`, `estabilizacao-auditoria-cliente-rapido.log`.

### Gates e QA desta rodada

- Primeira cadeia frontend após as correções: typecheck/lint/build exit 0 e 211 testes aprovados (`estabilizacao-*.log`). Depois, a regressão de Vendas foi aprofundada para verificar respostas distintas e sucesso final com dados de cliente preenchidos.
- Uma repetição de typecheck coincidiu indevidamente com o npm ci do verify completo: `tsc` estava temporariamente ausente e o comando falhou. Registro `estabilizacao-final-typecheck.log`. Isso não é aprovação. Os quatro gates foram repetidos depois do Maven, sem concorrência com instalação de dependências, e passaram conforme tabela final abaixo.
- Verify skip-frontend e verify completo concluídos com sucesso, cada um com 437 testes e zero falhas/erros/skips (`estabilizacao-maven-skip.log`, `estabilizacao-maven-full.log`). O completo levou 11min40s; houve inicialização de contêiner de mais de dois minutos e observação de 341 MB livres de 7893 MB. Nenhum teste ou timeout foi alterado. Backend/Vite de QA foram pausados para liberar módulos nativos e memória; PostgreSQL e serviços de outros projetos preservados. Serviços de QA restaurados ao concluir os gates.
- QA real antes da pausa: 409 de Placa seguido de Marca vazia e novo submit preservou ambos os erros (`aria-invalid=true/true`); corrigir Marca deixou false/true; corrigir Placa retornou false. Formulário cancelado sem criar veículo nessa primeira tentativa. Evidências `estabilizacao-browser.json` e `estabilizacao-estoque.png`. A repetição após restauração, incluindo nova gravação válida, está registrada a seguir.

### Execuções finais dos gates oficiais

| Comando | Resultado final | Evidência ignorada pelo Git |
|---|---|---|
| `npm.cmd run typecheck` | Exit 0 | `estabilizacao-gate-typecheck.log` |
| `npm.cmd run lint` | Exit 0, com avisos; sem regras desligadas | `estabilizacao-gate-lint.log` |
| `npm.cmd test` | 211 aprovados; zero falhas/cancelamentos/skips | `estabilizacao-gate-test.log` |
| `npm.cmd run build` | Exit 0; avisos de tamanho/tempo preservados | `estabilizacao-gate-build.log` |
| `.\mvnw.cmd -Pskip-frontend verify` | Exit 0; 437 testes, zero falhas/erros/skips | `estabilizacao-maven-skip.log` |
| `.\mvnw.cmd verify` | Exit 0; 437 testes, zero falhas/erros/skips; frontend empacotado | `estabilizacao-maven-full.log` |
| `git diff --check` | Sem problemas; arquivos novos também inspecionados | Saída da verificação final |

Todos os logs acima ficam em `target/card124/`. A falha transitória de typecheck permanece registrada separadamente, sem ser contabilizada como aprovação.

### QA integrado final e gravações sintéticas

- Backend restaurado do JAR final aprovado, SHA-256 igual ao da cópia em execução: `047E79BDCDF80A2A104857E8B1DEE300E5349B570B246CA79430F94A1D66B603`. Health UP e Vite 5175 HTTP 200 (`estabilizacao-saude.json`). A primeira leitura de health ocorreu antes de terminar a subida e recebeu conexão recusada; a leitura após iniciar o Tomcat passou. Schema de QA existente preservado, sem migrations novas.
- Estoque: repetido 409 de QAA1D24 → Marca vazia → submit inválido com Placa ainda inválida. Depois de corrigir Marca e trocar para CIC1D24, o cadastro do novo veículo `Ciclo QA124` foi concluído; tabela mostrou dois veículos e o anterior permaneceu. Reabertura sem erro de Placa. Captura `estabilizacao-veiculo-criado.png`.
- Vendas: selecionado exclusivamente o veículo criado nesta rodada e vendedor sintético existente. Nome/telefone sintéticos preenchidos, CPF e E-mail inválidos retornaram mensagens reais da API. Apagar Valor e submeter manteve CPF/E-mail/Valor inválidos; corrigir Valor preservou CPF/E-mail; corrigir CPF preservou E-mail; corrigir E-mail removeu sua mensagem. Novo envio válido registrou a venda por 10000.00 com o novo cliente `Cliente Ciclo QA`. Histórico passou a duas vendas; reabrir cadastro novo apresentou CPF/E-mail sem erros. Evidências `estabilizacao-vendas-browser.json`, `estabilizacao-vendas-erros.png`, `estabilizacao-venda-concluida.png`.
- Lançamento: envio vazio, correção de Descrição preservou erro de Valor; 23456 exibiu 234,56. Criado somente o novo lançamento `Estabilizacao QA124`, confirmado na API com valor 234.56. Edição pelo menu acessível abriu em 234,56 e foi cancelada sem alterar o registro. O duplo clique automatizado não abriu a edição nessa tentativa; não é apresentado como aprovado. Evidências `estabilizacao-lancamento-browser.json`, `estabilizacao-financeiro-edicao.png`.
- Simulador: API real calculou 48 parcelas de 286,89 para 10000, entrada 1000 e taxa 1,89%. Tentar registrar sem Cliente/Veículo mostrou ambos os erros; selecionar Cliente removeu seu erro e preservou Veículo. Fechar/reabrir limpou ambos. Financiamento principal: simulação real, tentativa sem Cliente/Veículo, seleção de Cliente preservou Veículo; reabertura limpa. Nenhum contrato adicional foi gravado nessas duas telas. Evidências `estabilizacao-simulador-browser.json` e `estabilizacao-financiamento-browser.json`.
- Leitura separada da API confirmou veículo id 2 CIC1D24 vendido, novo cliente id 2, venda id 2 com valor 10000.00 e lançamento id 8 com valor 234.56 (`estabilizacao-api-persistencia.json`). Essas gravações ocorreram somente no banco isolado de QA; a venda gerou seus lançamentos/comissão normais. Nenhum registro anterior foi editado ou excluído nesta rodada. Sessões auxiliares de leitura foram encerradas.
- Login de administrador após restauração levou à Visão geral; ausência de sessão antes do login mostrou a tela canônica. Console final sem warnings/errors capturados. Uma espera automatizada curta após o login expirou antes de aparecer o botão; a inspeção seguinte confirmou sucesso e a interação prosseguiu. Não se repetiu nesta rodada toda a matriz de perfis, históricos, acessibilidade ou responsividade já limitada nas rodadas anteriores.

### Matriz consolidada após estabilização

| Formulário | Ciclo completo verificado | Complemento integrado nesta rodada | Resultado |
|---|---|---|---|
| Estoque | Regressão 409, submit inválido, correções, novo envio válido, reabertura; teste anterior de resposta tardia | Mesmo ciclo com API real e veículo próprio novo | Aprovado |
| ClienteDialog | Auditoria controlada completa; testes existentes de revisões/tentativas/desmontagem | Evidências integradas anteriores preservadas | Aprovado |
| Cliente rápido de Financiamentos | Auditoria controlada com reenvio 422, correção e sucesso; testes existentes de ciclo tardio | Evidências integradas anteriores preservadas | Aprovado |
| Financiamento principal | Três novas regressões de ciclo, resposta tardia e reabertura | Simulação, erros independentes, correção e reabertura; sem contrato novo | Aprovado |
| Lançamento | Três novas regressões de ciclo, resposta tardia e reabertura | Criação e edição inicializada em 234,56, erros independentes | Aprovado |
| Simulador | Três novas regressões de ciclo, resposta tardia e reabertura | Cálculo real, erros independentes e reabertura; sem contrato novo | Aprovado |
| Consórcio e seu cadastro rápido | Auditoria em memória com 422, correção parcial, reenvio inválido/válido e nova montagem; guarda ao desmontar | Evidências integradas anteriores preservadas | Aprovado |
| Venda e cliente da venda | Nova regressão com três tentativas distintas e sucesso; testes anteriores de edição/sessão | Ciclo completo com API real, venda própria nova e reabertura limpa | Aprovado |

O ciclo completo foi auditado por código e execuções controladas; o QA no navegador foi direcionado conforme a coluna acima. Não se afirma que todas as combinações de campos, perfis, dispositivos ou respostas tardias foram reproduzidas no navegador.

### Situação atual dos oito critérios e entrega

| Critério | Evidência consolidada | Status |
|---|---|---|
| 1 — Máscara centavo a centavo | Testes anteriores e novo lançamento real: 23456 → 234,56 → API 234.56 | Aprovado |
| 2 — Edição do valor existente | Regressões anteriores e edição do novo lançamento em 234,56 | Aprovado |
| 3 — Erros independentes após edição | Ciclos controlados e UI real de Estoque/Vendas/Lançamento/Financiamento/Simulador | Aprovado |
| 4 — Erros de servidor preservados | Submits locais/API mesclam; edição remove só o campo próprio; tentativas antigas invalidadas; regressões e QA descritos acima | Aprovado |
| 5 — Debounce e cancelamento | Código inalterado nesta rodada; testes existentes incluídos nos 211 e evidências anteriores | Aprovado |
| 6 — URL sem sessão | Código inalterado; suíte existente e login canônico observado após restauração; QA anterior de histórico | Aprovado |
| 7 — Destino e perfil | Guardas inalteradas; suíte existente, QA anterior dos três perfis e login de administrador repetido | Aprovado |
| 8 — Gates e pilha completa | Quatro gates frontend, dois verifies e QA isolado final documentados | Aprovado |

- Alterações desta etapa: Estoque, Vendas, Lançamento, Financiamento principal e Simulador; regressão em `vendas.test.mjs`, novo `formularios-ciclo.test.mjs` e este relatório. Total do card: 14 arquivos modificados e sete novos. Nada staged; branch `feature/124-ajustes-ux-qa`, HEAD `0f1532a2d6bc4096b7ff494a7c4e7751e6bb7ca6`.
- Sem alterações no backend, contratos, dependências, lockfile, credenciais ou WordPress. Scripts, logs e capturas permanecem ignorados em `target/card124/`.
- Backend PID 2956 e Vite PID 28756 mantidos em execução; PostgreSQL isolado permanece em 15432. Frontend `http://127.0.0.1:5175/`, backend/health `http://127.0.0.1:18080/actuator/health`.
- Limites não bloqueantes: harness controlado, cobertura integrada direcionada, acessibilidade/responsividade parciais, avisos de lint/build e vulnerabilidade preexistente. Pressão de memória observada e falha transitória de typecheck estão registradas; os gates finais passaram sem alterar testes/timeouts ou desativar regras.
- Nenhum bloqueante conhecido permanece após as verificações descritas. Pronto para revisão pré-commit dentro desse escopo. Nenhum commit, staging, push, PR ou merge; aguardar autorização.
