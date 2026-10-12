# QA — Sincronização de acesso e permissões

Data: 12/10/2026. Branch local `fix/sincronizacao-acesso-permissoes`, base
`9bc0a6dd6ea348520e8dfd6e1adb7769e15f2f0e` (`origin/main` consultada nesta etapa).
PRs #74 e #76 confirmados como integrados. Sem commit, push ou PR desta correção.

## Diagnóstico e escopo

O usuário possui credenciais, perfil e flag de acesso ativo; o vínculo opcional
`funcionario_id` aponta para o cadastro do funcionário. O administrador inicial
pode não ter funcionário. Cadastro, e-mail cadastral e credenciais não são a mesma
entidade. A sessão guarda um retrato do usuário, revalidado pelo servidor.

A pendência de funcionário inativo **já foi corrigida na main** pelo commit
`476905d09c61951486cee03844803f746ee0ef2e`, integrado pelo PR #77:

- `FuncionarioService` bloqueia a conta vinculada na transação de inativação.
- A revalidação existente invalida sessões dessa conta; o login bloqueia inativos.
- `AcessoService` não permite ativar acesso de funcionário inativo.
- Reativar o cadastro não reativa a conta; exige gestão explícita de acesso.
- Migration V14 trata registros anteriores; não foi modificada ou reaplicada em
  bancos existentes nesta etapa.

Esta branch não duplica a correção de Back-End, nem altera migrations, seeds,
contratos ou regras de gestão do próprio acesso/contas administrativas. Valida a
implementação já integrada, inclusive seus 13 testes de contrato existentes em
`FuncionarioInativoAcessoContratoTest`.

A pendência de interface permanecia: `/eu` era consultado na restauração, mas o
retrato em `AuthProvider` não acompanhava alterações externas de perfil. O servidor
já devolvia 403, enquanto menus e guards continuavam usando o perfil antigo.

## Correção local implementada

- `api/client.ts` emite `autosystem:permissao-negada` após 403 de uma requisição
  da sessão vigente e não abortada. Login, logout e `/eu` são excluídos para
  evitar revalidação recursiva. O erro original continua sendo devolvido ao chamador.
- `api/index.ts` exporta o evento; não há endpoint, contrato ou dependência nova.
- `AuthProvider` reconsulta `/eu` após esse evento, ao ganhar foco/voltar à aba e
  em intervalo nominal de 60 segundos enquanto autenticado e visível.
- Há uma consulta em andamento por vez e intervalo mínimo de 5 segundos entre
  consultas. Eventos próximos são agrupados em uma tentativa posterior.
- Não há consulta adicional imediata ao restaurar/login nem polling em aba oculta,
  sem usuário ou durante transições. Abortar, desmontar ou mudar de sessão descarta
  respostas antigas. A versão de edição da conta impede sobrescrever atualização
  mais recente da própria conta. Respostas idênticas preservam o objeto anterior.
- Falha de conexão preserva a sessão; 401 segue o fluxo de saída existente,
  incluindo bloqueio durante transição e tratamento de saída incerta.

O `AppProvider` já reage ao perfil e troca rotas proibidas pela Visão geral.
`AppShell` já filtra menus por essas rotas. Ambos foram exercitados sem mudanças
de código. Layout do login, marca, temas e assets dos Cards #126/#127 permaneceram
intactos; as validações de formulários do #124 não foram alteradas.

## Testes automatizados

Sete testes em `frontend/tests/sincronizacao-acesso.test.mjs`:

1. Cliente HTTP de produção emite evento em 403 válido, exclui rotas de autenticação
   e ignora respostas de sessão antiga/requisição abortada.
2. AuthProvider de produção atualiza perfil; AppProvider e conteúdo real do AppShell
   removem menus restritos e normalizam rota/URL.
3. Agrupamento de eventos, limite de consultas e ausência de chamadas paralelas.
4. Polling visível e retorno à aba detectam alteração sem depender de 403.
5. Consulta efetivamente iniciada antes de logout não sobrescreve novo login.
6. Falha de rede mantém sessão; 401 encerra pelo fluxo existente.
7. Desmontagem aborta a consulta, limpa timers/listeners e descarta resposta tardia.

Antes da implementação, seis testes falharam reproduzindo ausência da sincronização.
A primeira execução após a correção teve um erro no fixture do AppShell (import
auxiliar sem mock); o fixture foi ajustado para executar seu conteúdo real. Não
foi alterada a implementação para contornar esse erro. Os sete testes passaram.

O harness simula hooks, contextos, serviços e primitivas de UI. Ele não comprova
React DOM/CSS ou comunicação real; o QA abaixo complementa essa cobertura.

## Gates e incidentes de infraestrutura

| Execução | Resultado observado |
| --- | --- |
| `npm.cmd run lint` | Exit 0; 38 avisos conhecidos, incluindo o aviso existente de exportação do AuthProvider |
| `npm.cmd run typecheck` | Exit 0 |
| `npm.cmd test` | 231 aprovados: 224 anteriores e sete novos |
| `npm.cmd run build` | Exit 0; permanece aviso de chunk acima de 500 kB |
| `mvnw.cmd -Pskip-frontend verify` | 650 testes, zero falhas/erros/ignorados; falha posterior ao renomear JAR aberto pela API descartável do QA anterior |
| `mvnw.cmd -Pskip-frontend -DskipTests verify` | BUILD SUCCESS após liberar o arquivo; apenas empacotamento, testes não repetidos |
| `mvnw.cmd -DskipTests verify` no checkout | Falhou no `npm ci` por EPERM ao remover biblioteca nativa carregada pelos Vites |
| `mvnw.cmd -DskipTests verify` no snapshot temporário | BUILD SUCCESS, npm ci/build, cópia de recursos, enforcer e JAR completo aprovados; não conta como nova execução dos 650 testes |
| Gates Front-End após restaurar dependências | Lint exit 0 (38 avisos), typecheck exit 0, 231 testes aprovados, build exit 0; teste de resposta antiga reforçado para confirmar consulta efetivamente iniciada |
| `git diff --check` | Aprovado após finalizar este documento |

A API antiga de QA na porta 18027 (processo identificado no runtime do QA anterior)
foi encerrada para liberar o JAR. O banco anterior não foi alterado nem removido.
Os outros servidores Vite foram preservados. O `npm ci` interrompido removeu
arquivos de dependências e provocou overlay ENOENT no Vite; não é falha funcional
da correção. Para resolver sem encerrar esses servidores:

1. Snapshot temporário criado com `git archive HEAD` e cópia dos arquivos locais.
   Fontes funcionais conferidas por SHA-256; mesmo pom e package-lock.
2. Instalação limpa e empacotamento completo executados nesse snapshot, fora do Git.
3. Somente arquivos ausentes de node_modules restaurados dessa instalação, sem
   sobrescrever binários carregados. Lockfile e versões preservados.
4. Apenas o novo Vite de QA reiniciado; gates Front-End e navegador conferidos novamente.

O `npm audit` da instalação limpa identificou aviso alto preexistente em
`source-map-js` transitivo, GHSA-68fv-2mgg-jv7q. Nenhuma dependência/lockfile foi
alterado e não foi executado audit fix. Tratar em atividade própria.

## Ambiente isolado e QA real

- PostgreSQL 16 novo: `autosystem-acesso-qa-pg`, banco `qa_acesso`, porta
  127.0.0.1:55428, tmpfs em `/var/lib/postgresql/data`, sem volumes existentes.
- Zero tabelas confirmado antes da subida; V1–V14 aplicadas somente nesse banco
  novo. Perfil prod sem seed de desenvolvimento, administrador inicial sintético.
- API em 127.0.0.1:18028 com classes atuais compiladas pelo Maven e dependências
  locais do JAR (pom inalterado). Front-End da branch via Vite 5178, proxy para essa API.
- Navegador em `http://acesso-qa.localhost:5178`, separando cookies de outras origens
  locais. Apenas funcionários e contas sintéticos foram escritos.
- Runtime/segredos temporários fora do repositório; nenhum valor de senha ou cookie
  é incluído neste relatório. Não houve acesso de escrita ao banco de desenvolvimento.

| Cenário | Evidência real |
| --- | --- |
| Funcionário ativo/acesso ativo | Login e `/eu` 200 |
| Inativar cadastro com sessão aberta | PUT 200 com `acesso.ativo=false`; `/eu` antigo 401; navegador voltou a `#/login` |
| Login após inativar funcionário | HTTP 403 e mensagem de usuário inativo confirmada na tela real, inclusive após recuperar dependências |
| Ativar acesso com cadastro inativo | HTTP 409 no campo ativo |
| Reativar apenas cadastro | PUT 200, acesso continuou false, login continuou 403 |
| Reativar explicitamente acesso | PUT 200 e novo login/eu 200 |
| Gerente → vendedor, seguido de 403 | Interface assumiu Vendedor, removeu Funcionários/Financeiro/Relatórios e voltou à Visão geral sem refresh |
| Vendedor → gerente, sem 403 | Menus e perfil reapareceram automaticamente, sem refresh |
| Gerente rebaixado com Funcionários aberto, sem interação posterior | Perfil/menu atualizados e URL mudou para `#/visao-geral` por revalidação periódica |
| Login inválido / permissão insuficiente | 401 para credenciais inválidas; 403 para vendedor em Funcionários |
| Logout/restauração/UI após recuperar dependências | Novo login válido abriu Visão geral; refresh preservou sessão e `#/clientes`; logout voltou a `#/login`, formulário liberado, sem overlay |

As observações de promoção/rebaixamento foram feitas em momentos separados, não
medem a latência exata. O intervalo nominal é 60 s; timers do navegador e rede
podem atrasar a detecção. O servidor aplica a permissão em cada requisição, mesmo
antes de a interface atualizar. Não há promessa de atualização por push em tempo real.

Capturas na pasta de visualizações desta conversa, fora do projeto:
`acesso-permissoes-redirecionamento.png` (Vendedor e rota segura após rebaixamento) e
`acesso-permissoes-funcionario-inativo.png` (login recusado com mensagem visível).

Não foram repetidas todas as combinações visuais/responsivas ou um leitor de tela.
Não foram excluídos funcionários/contas: não existe endpoint de exclusão nesse fluxo.
Permissões de administrador foram exercitadas nas chamadas de gestão HTTP; gerente
e vendedor foram exercitados no navegador. Falhas de rede e respostas tardias novas
foram controladas nos testes automatizados, não repetidas como corte de rede manual.

## Entrega local

### Refinamento posterior à auditoria independente — timeout de revalidação

A auditoria aprovou a entrega com ressalvas e identificou que um `/eu` pendente
indefinidamente mantinha `emAndamento`, impedindo consultas futuras. O refinamento
autorizado limita somente a revalidação periódica/por eventos a 10 segundos, em
linha com o limite já utilizado no logout. Restauração, login, contratos HTTP,
Back-End e intervalos de 60 s/5 s não foram alterados.

Cada tentativa agora possui seu próprio AbortController, repassado ao cliente HTTP
existente. Uma Promise de cancelamento encerra a espera mesmo quando a operação
controlada não reage ao sinal. O finally libera a deduplicação e remove timer e
listener. Fechamento/desmontagem também cancela e limpa imediatamente o timer.
Timeout e falha transitória preservam a sessão; uma tentativa posterior pode
recuperar o perfil. Respostas expiradas, inclusive 401 tardio, não publicam usuário
nem encerram uma sessão nova. A geração da sessão e a versão da conta continuam
sendo verificadas; 401 vigente mantém o fluxo existente e 403 mantém seu gatilho.

Cinco testes novos, somados aos sete existentes, exercitam o AuthProvider de
produção com API e relógio controlados: chamada que nunca resolve (limite 9999/10000
ms), nova consulta após timeout, sucesso tardio enquanto outra consulta está
pendente, 401 tardio após novo login, logout pendente, recuperação de rede e rajadas
de 100 eventos sem paralelismo. O relógio do fixture passou a usar vencimentos
absolutos para permitir avanços fracionados. Na primeira execução direcionada,
10/12 passaram: faltava limpar sincronamente o timer na desmontagem e o relógio
anterior não acumulava avanços. Ambos foram corrigidos; a repetição passou 12/12.

Validação desta rodada: `npm.cmd test` passou com **236 testes**, zero falhas,
cancelamentos ou ignorados (231 anteriores + cinco novos).

| Gate do refinamento | Resultado |
| --- | --- |
| `npm.cmd run lint` | Exit 0, mesmos 38 avisos conhecidos |
| `npm.cmd run typecheck` | Exit 0 |
| `npm.cmd test` | Exit 0, 236/236 aprovados |
| `npm.cmd run build` | Exit 0; chunk JS 1.170,99 kB, gzip 325,67 kB; permanece aviso acima de 500 kB |
| `git diff --check` | Exit 0 após atualização do relatório |

Os resultados Maven e o QA
integrado das seções anteriores são históricos: não foram repetidos neste
refinamento exclusivamente Front-End. Não houve corte real de rede no navegador;
timeout e respostas tardias foram reproduzidos no harness, não em HTTP real.
Nenhum serviço foi encerrado. O limite depende da execução de timers pelo navegador
e não constitui garantia de latência em abas suspensas.

Modificados: `frontend/src/auth-context.tsx`, `frontend/src/api/client.ts`,
`frontend/src/api/index.ts`. Novos: teste de sincronização e este relatório.
Sem mudanças de Back-End, migrations, seeds, identidade ou layout. Branches
#126/#127 preservadas. Publicação depende de auditoria independente e autorização.

Pronto para auditoria independente local. Não há falha funcional conhecida nas
correções testadas. Ressalvas: detecção periódica não é push instantâneo, cobertura
de componentes usa harness, alerta transitivo preexistente e empacotamento completo
validado em snapshot. Não se declara que o comando completo no checkout com Vites
ativos passou: a falha EPERM e sua alternativa estão registradas acima. Para repetir
esse comando diretamente, deve-se programar a parada dos Vites que carregam addons
nativos. A nova pilha QA permanece disponível; sessão do navegador encerrada.
