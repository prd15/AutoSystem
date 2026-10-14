# QA — Card #130: lance fixo e lance embutido no consórcio

Data: 13/10/2026. Branch: `feature/130-lance-fixo-embutido-consorcio`.
Base: `ba690aea86aa1d8269be7fb8bc6c2e09226cb6c2` (`origin/main` com PR #79 integrado).
Entrega local, sem commit, push ou PR. Merge/rebase não executados.

**Situação mais recente:** ajuste financeiro integrado autorizado pelo P.O. concluído nesta branch.
Consulte a última seção deste relatório para resultados atuais (289 testes Front-End e 130 testes
pertinentes de Back-End após a correção final do plano histórico). A suíte completa de 654 e o
teste adicional de migration foram executados antes desse último ajuste. As seções anteriores são evidências históricas das rodadas;
a pendência financeira registrada nelas foi tratada pela decisão e implementação descritas ao final.

## Escopo implementado

- Configurações: três limites de consórcio carregados da API, editáveis somente por administrador; gerente consulta, vendedor mantém o comportamento anterior de não exibir configurações de negócio.
- Consórcios: fixo em percentual, livre em reais até a carta e embutido em reais até o menor teto entre grupo e Configurações.
- Prévia do lance fixo com HALF_UP em centavos usando inteiros/BigInt; prévias identificadas como estimativas. O servidor continua calculando os resultados definitivos.
- Crédito líquido exibido nos detalhes da cota, seleção de pagamento e detalhe da venda. Explicação de que embutido reduz crédito, mas não a base do plano.
- Percentual registrado preservado em edição, mudança de status e cancelamento. PUT de status não depende do padrão do grupo.
- Cota histórica fora da faixa: percentual/valor registrados permanecem visíveis, com aviso e validação contextual; não há ajuste automático ou contorno do servidor.
- Bloqueio de duplo envio e descarte de resultados de formulário desmontado ou sessão anterior. Catálogos continuam canceláveis por AbortController.

Não foram alterados Back-End, migrations, autenticação, autorização, polling, dependências, marca, layout de login ou WordPress. Contemplação por sorteio permanece fora do escopo.

## Contratos utilizados

Contratos conferidos em `docs/04-contrato-de-api.md`, controllers, DTOs, serviços e testes reais; PRs #73, #75 e #77 já integrados.

| Operação | Contrato |
| --- | --- |
| GET /api/configuracoes | Bloco `consorcio` com `lance_fixo_minimo`, `lance_fixo_maximo`, `lance_embutido_maximo` |
| PUT /api/configuracoes | Mantém os blocos obrigatórios concessionaria/comercial/financeiro e acrescenta consorcio; admin, 200; validações por campo 422; demais perfis 403 |
| GET /api/consorcios/grupos | Percentual fixo e teto embutido já ajustados pelas Configurações |
| POST /api/consorcios | Corpo existente mais `percentual_lance`; 201; fixo envia percentual e valor_lance null |
| PUT /api/consorcios/{id} | Corpo completo, inclusive percentual fixo preservado; 200; encerrada 409; escopo indevido 403 |
| GET /api/consorcios | Inclui percentual_lance, valor_lance e credito_liquido |
| POST /api/vendas | Mantém consorcio_id; servidor confere crédito líquido, cliente, contemplação e vínculo do veículo |

Os limites iniciais 20%, 30% e 30% não são defaults definitivos do formulário: a interface aguarda a API. Campos comerciais novos de outros cards continuam omitidos pelo formulário existente; o contrato do servidor preserva seus valores quando ausentes.

## Defeitos tratados

1. O formulário anterior solicitava reais para fixo, embora o servidor ignorasse esse valor: agora solicita e envia percentual.
2. `entradaDaCota` omitia percentual no PUT de status/cancelamento: agora o preserva. Se o percentual registrado estiver ausente, interrompe com orientação para atualizar a lista, sem cair no padrão do grupo.
3. Embutido, crédito líquido e limites existiam no servidor, mas não nos tipos/opções/apresentação do Front-End: integração adicionada.

Não houve nova correção funcional nesta retomada: o diff existente foi inspecionado e preservado; foram recuperados resultados, concluídas verificações de QA e criado este relatório.

## Gates e testes automatizados

Os processos finais foram iniciados antes da interrupção. Nesta retomada, suas conclusões foram recuperadas pelos identificadores dos processos e conferidas; nenhum arquivo funcional mudou depois desses gates.

| Gate | Resultado final verificável |
| --- | --- |
| npm.cmd run lint | Exit 0; 38 avisos preexistentes; nenhuma regra desativada |
| npm.cmd run typecheck | Exit 0 |
| npm.cmd test | Exit 0; 279 testes aprovados, zero falhas/ignorados/cancelados; 251 anteriores + 28 novos |
| npm.cmd run build | Exit 0; 2.621 módulos; JS 1.187,18 kB, gzip 329,85 kB; CSS 100,44 kB, gzip 16,79 kB; aviso conhecido de chunk acima de 500 kB |
| Maven pertinente | BUILD SUCCESS; 119 testes, zero falhas/erros/ignorados, PostgreSQL descartável do Testcontainers |
| git diff --check | Exit 0 na retomada; repetido após a documentação, incluindo conferência dos arquivos novos |

Maven executado:

```powershell
.\mvnw.cmd -Pskip-frontend '-Dtest=LanceConsorcioTest,ConsorcioContratoTest,ConsorcioEscopoContratoTest,ConsorcioRequestValidationTest,LimitesDoPoContratoTest,MigracaoV12LanceTest,MigracaoV13LimitesTest,VendaCompletaContratoTest' test
```

Relatórios Surefire conferidos: LanceConsorcioTest 7; ConsorcioContratoTest 32; ConsorcioEscopoContratoTest 5; ConsorcioRequestValidationTest 2; LimitesDoPoContratoTest 22; MigracaoV12LanceTest 5; MigracaoV13LimitesTest 3; VendaCompletaContratoTest 43.

Reexecução adicional iniciada e concluída nesta retomada: `node --test tests/consorcio-lances.test.mjs tests/consorcios-perfis.test.mjs tests/configuracoes.test.mjs`, 48 aprovados, zero falhas/ignorados/cancelados. Não se apresenta essa execução direcionada como nova repetição da suíte integral ou dos 119 testes de Back-End.

Testes novos: `consorcio-lances.test.mjs` (26 cenários) e dois testes em `configuracoes.test.mjs`. Fixtures/expectativas existentes de Configurações, perfis de Consórcios e FIN-02 foram atualizadas para os novos campos. A página real de Consórcios é exercitada para mudança de status/cancelamento nos três perfis, agora com cota fixa de 22,50%.

Cobertura nova: 20/22,50/25/30%, percentuais inválidos, POST/PUT, payload de cancelamento/status, limites diferentes dos iniciais, livre/embutido nos limites e acima, histórico fora da faixa, percentual ausente, erro contextual, 401/403/409/422 controlados, precisão HALF_UP, duplo envio, desmontagem e troca de sessão, resumo financeiro e PUT completo de Configurações.

O harness executa componentes e funções de produção, mas simula hooks, contexto, transporte e primitivas visuais; não equivale a React DOM ou rede real. O cenário de criação controlado usa resposta de API simulada; a persistência foi comprovada separadamente por HTTP real.

Falhas intermediárias registradas: primeira suíte teve 274/277 aprovados, por duas expectativas antigas de Configurações e um mock incompleto de sessão; corrigidos e substituídos pelos resultados finais 279/279. Uma tentativa inicial de typecheck na raiz falhou por ausência de package.json; a execução correta em frontend passou. Um cadastro sintético HTTP foi recusado com 422 porque o nome continha dígitos; corrigido somente o dado de teste e repetido com sucesso. Não foram ocultadas falhas do produto.

## Ambiente e QA HTTP real

Pilha existente preservada: PostgreSQL 16 `autosystem-acesso-qa-pg`, 127.0.0.1:55428, banco `qa_acesso`; `Mounts=[]` e tmpfs `/var/lib/postgresql/data` confirmados. API 127.0.0.1:18028; Front-End Vite da branch corrente em `http://acesso-qa.localhost:5178`, com cookies isolados pela origem.

Não foram executadas migrations/seeds nessa pilha existente. Somente um cliente, cotas e um veículo sintéticos novos foram criados; operações de edição/status/cancelamento restringiram-se às cotas novas deste card. Registros anteriores, credenciais e limites globais do QA não foram modificados. O banco original não foi utilizado. O Back-End é equivalente ao da base: as integrações posteriores de #78/#79 são de Front-End.

### Ciclo financeiro prioritário executado antes da interrupção

1. POST de cota de R$ 100.000, fixo 22,50%: 201, lance R$ 22.500.
2. PUT completo com percentual 22,50% e status contemplado: 200.
3. GET: percentual 22,50%, lance R$ 22.500, crédito R$ 100.000, status contemplado.
4. PUT cancelado: 200, percentual 22,50% preservado.

Outros HTTP reais: fixos 20/25/30% aceitos; 19,99/30,01% recusados com 422; livre R$ 100.000 aceito e R$ 100.000,01 recusado; embutido R$ 30.000 aceito e R$ 30.000,01 recusado. Venda de R$ 100.000 usando cota embutida com crédito R$ 70.000 recusada em `campos.consorcio_id` com 422. Não foi registrada uma venda bem-sucedida nessa rodada.

### Confirmações HTTP adicionais nesta retomada

- GET após edição e mudança de status pelo navegador: cota id 1, percentual 22,50%, lance R$ 22.500, status ativo.
- Embutido: carta R$ 100.000, lance R$ 30.000, crédito R$ 70.000, plano R$ 119.000, 80 parcelas de R$ 1.487,50. A base das parcelas não foi reduzida pelo lance.
- Gerente e vendedor tentaram PUT dos mesmos valores de Configurações: ambos receberam 403; não houve alteração dos limites.
- GET de cotas sem sessão: 401.

Sessões HTTP de teste encerradas. Senhas, cookies e arquivos de runtime/IDs temporários ficam fora do repositório e deste relatório.

## QA real no navegador

Executado com administrador sintético, API e PostgreSQL reais:

- Detalhes da cota fixa: valor/percentual persistidos visíveis.
- Edição do fixo: inicialização 22,5; entrada 22,50, prévia R$ 22.500, salvamento e retorno à lista.
- Mudança de status pelo diálogo real, seleção Ativo por teclado e salvamento; reabertura mostrou 22,50% e R$ 22.500.
- Detalhes do embutido: lance R$ 30.000, crédito líquido R$ 70.000 e explicação de parcelas sobre carta integral.
- Configurações: limites da API 20/30/30 visíveis e editáveis para admin; nenhum PUT administrativo de novos limites foi executado manualmente no navegador.
- Vendas: seleção do cliente e veículo sintéticos, modalidade consórcio e cota contemplada. Opção e resumo mostraram carta R$ 100.000, lance embutido R$ 30.000 e crédito R$ 70.000. Formulário cancelado sem registrar venda.
- Temas: Configurações no escuro e detalhes do consórcio/Vendas no claro. Não se declara uma matriz completa de todos os formulários nos dois temas.
- Responsividade: Configurações em 375 x 812, innerWidth=375 e scrollWidth=375; campo mínimo acessível por foco/rolagem. Não se declara cobertura móvel completa do formulário de venda ou da tabela de cotas.
- Acessibilidade básica: labels reais, campo de percentual acessível, seleção de status por teclado, foco nos limites, fechamento por Escape. Sem leitor de tela ou medição instrumental de contraste.

As verificações de navegador foram feitas antes da interrupção; nesta retomada o tema original Sistema foi restaurado e o logout confirmou #/login. Viewport temporário foi restaurado; serviços permaneceram ligados. Ocorreram timeouts pontuais de CDP; o estado foi conferido antes de repetir ações pelo controle de acessibilidade.

Capturas fora do repositório, na pasta de visualizações desta conversa: `card130-percentual-status.png`, `card130-embutido-claro.png`, `card130-config-escuro.png`, `card130-config-mobile.png`, `card130-venda-credito.png`.

## Limitações e riscos residuais

- Histórico fora da faixa atual pode ter edição/status/cancelamento recusados pelo servidor. A interface não corrige silenciosamente; a equipe deve decidir se deseja mudar essa regra em entrega futura. Não houve alteração de contrato para contorná-la.
- Compatibilidade histórica/migration e alteração administrativa de limites foram exercitadas por testes do Back-End em banco descartável e componentes controlados, não por uma atualização manual de limites no navegador desta pilha.
- Não foi recriado no navegador todo o ciclo como gerente/vendedor nesta rodada; permissões foram cobertas pela suíte de componentes, contratos de servidor e recusas HTTP reais na retomada.
- HTTP 409 no novo formulário foi coberto de modo controlado e pelos testes de contrato pertinentes; não foi forçado em uma cota encerrada no navegador nesta rodada.
- Criar cota pelo navegador, venda bem-sucedida e detalhe de venda persistida não foram repetidos manualmente. Há cobertura HTTP de criação, testes de contrato de venda e inspeção da integração do resumo compartilhado.
- Cancelar/fechar não desfaz requisição já processada no servidor; resultados de sessão anterior/desmontagem são descartados na interface.
- O percentual de resposta é derivado pelo servidor do valor persistido, com duas casas. A interface usa esse contrato; casos financeiros extremos exigem validação adicional antes de alterar a regra do Back-End.
- Avisos preexistentes de lint e bundle grande permanecem; nenhuma dependência foi adicionada.

## Prontidão

Prontidão da retomada inicial: os resultados acima foram submetidos à auditoria independente. A situação posterior está registrada abaixo; não representa aprovação de publicação ou merge.

## Correção controlada após auditoria — 13/10/2026

Escopo desta rodada: somente o ciclo de erros de Configurações, suas regressões e este relatório. Preservados os demais arquivos locais do Card #130. Nenhuma alteração no Back-End, contratos financeiros, dependências ou regras de cálculo.

### Achado e causa

O servidor rejeitava o nome vazio da concessionária. Um novo submit com lance mínimo 31% e máximo 30% substituía o mapa inteiro pelos erros locais, eliminando a mensagem independente do nome e seu `aria-invalid`. A limpeza global no início do envio e em falhas transitórias também encerrava erros sem evidência de correção.

### Correção

- Erros do servidor têm estado próprio; mensagens locais são derivadas dos valores atuais após a primeira validação. As regras locais existentes foram preservadas.
- A edição invalida somente a mensagem remota daquele campo. A validação local permanece enquanto o valor for inválido e reavalia dependências: corrigir o máximo pode resolver o erro do mínimo.
- Um submit localmente inválido, uma nova tentativa ou falha de rede preservam os erros remotos independentes. Novas mensagens da API são incorporadas sem apagar as demais.
- O sucesso confirmado limpa apenas os erros do contrato salvo. A seção de senha da mesma página também deixa de limpar o mapa inteiro; seu fechamento limpa somente seus próprios erros. Os handlers e contratos de autenticação não foram alterados.
- Labels, mensagens contextuais, `aria-invalid` e `aria-describedby` usam o mapa resultante.

### Regressões e gates executados nesta rodada

Três testes adicionados a `frontend/tests/configuracoes.test.mjs`, executando `ConfiguracoesPage` de produção em ambiente controlado de hooks/UI/API:

1. Erro remoto do nome seguido de erro local do lance; correções parciais; atributos acessíveis; novo submit válido sem mensagens obsoletas.
2. Correção do máximo revalida o mínimo sem apagar o erro remoto do nome.
3. Falha transitória preserva erro de campo não corrigido; sucesso confirmado encerra seu ciclo.

Os três falharam antes da correção. Depois dela, `node --test tests/configuracoes.test.mjs`: **22 aprovados**, zero falhas. A simulação de componentes auxiliares é complementada pela sequência real de navegador abaixo, não comprova isoladamente a integração HTTP.

| Gate | Resultado desta rodada |
| --- | --- |
| `npm.cmd run lint` | Aprovado, exit 0; 38 avisos preexistentes |
| `npm.cmd run typecheck` | Aprovado, exit 0 |
| `npm.cmd test` | 282 aprovados; zero falhas, cancelados ou ignorados |
| `npm.cmd run build` | Aprovado, exit 0; aviso preexistente de chunk grande |
| `git diff --check` e verificação dos novos arquivos | Aprovados |

Os 279 testes Front-End e 119 testes Back-End documentados anteriormente pertencem às rodadas anteriores. O Back-End não foi reexecutado nesta correção exclusivamente de interface.

### Reprodução real no navegador

Ambiente exclusivo da auditoria: Front-End `http://audit130.localhost:5180`, API na porta 18030, PostgreSQL `autosystem-card130-audit-pg` na porta 55430, banco sintético `qa130`, armazenamento tmpfs e nenhum volume persistente montado. Nenhum banco original foi utilizado. Administrador sintético, sem credenciais neste documento.

Sequência observada: nome vazio → erro remoto “Informe o nome da concessionária” → mínimo 31/máximo 30 → novo submit localmente inválido. Ambos os erros permaneceram; ambos os campos tinham `aria-invalid="true"` e `aria-describedby` apontando às respectivas mensagens. Corrigir o nome removeu somente seu erro; alterar o mínimo para 32 manteve o erro local. Restaurar mínimo 21 (valor anterior deste ambiente) permitiu salvar: mensagem “Alterações salvas”, zero campos com `aria-invalid="true"`, sem erros obsoletos. Nome e limites do ambiente foram restaurados; sessão encerrada, serviços mantidos.

Evidências na pasta de visualizações desta conversa: `card130-config-erros-corrigidos.png` e `card130-config-sucesso-corrigido.png`. Esta rodada verificou a sequência funcional e associações acessíveis no navegador; não repetiu a matriz de temas/responsividade nem realizou teste formal com leitor de tela.

### Pendência financeira separada — NÃO RESOLVIDA

A auditoria anterior reproduziu por HTTP, no banco descartável: criar carta de R$ 0,02 com lance fixo de 25% retorna lance arredondado de R$ 0,01 e percentual reconstruído de 50%. Reenviar esse percentual em alteração de status recebe 422 por exceder a faixa 20–30%. A resposta do Back-End reconstrói o percentual a partir do valor monetário arredondado; esta correção não altera esse comportamento.

Permanece pendente decisão do Back-End/Product Owner sobre representação/persistência e regra aplicável. Nenhum mínimo arbitrário foi introduzido e nenhum contrato foi contornado. Não declarar esse achado resolvido.

### Situação atual

Correção de preservação de erros pronta para nova auditoria independente. A publicação integral continua condicionada à avaliação da pendência financeira e à autorização explícita. Branch e HEAD preservados; trabalho local, sem commit, push ou PR.

## Ajuste financeiro integrado autorizado — 13/10/2026

### Diagnóstico e estratégia

Antes desta rodada, `ConsorcioResponse` reconstruía o percentual dividindo o lance arredondado
pela carta. A entidade não guardava o original. A decisão aprovada foi implementar carta mínima
de R$ 10.000,00 para criação/alteração efetiva e persistência explícita do percentual, sem
aplicar o mínimo retroativamente a cartas históricas inalteradas.

`Consorcio.percentualLance` usa BigDecimal e NUMERIC(5,2). A V15 adiciona coluna nullable e CHECK
de coerência, sem backfill nem UPDATE financeiro. A resposta usa exclusivamente o persistido;
null significa original desconhecido. Na criação sem percentual, a compatibilidade existente
com o padrão efetivo do grupo foi preservada e esse percentual passa a ser persistido. O formulário
solicita percentual explícito para novas cotas fixas.

Histórico fixo sem percentual: PUT sem percentual mantém o lance registrado se carta, grupo e
modalidade permanecem iguais; o lance recebido pode ser nulo ou igual ao persistido. Alterar
carta/grupo/lance sem informar percentual recebe 422 contextual. Percentual novo explicitamente
informado autoriza recálculo e persistência. Não é tratado como recuperação do original perdido.
O Front-End exibe esse aviso e não preenche um percentual estimado. Status/cancelamento mantêm
o valor histórico. Todas as demais regras permanecem, inclusive cotas encerradas e faixa vigente
para percentuais conhecidos. Regras e contrato atualizados em docs/03 e docs/04; estratégia da
migration em `docs/migration-v15-percentual-lance.md`.

### Gates desta rodada

| Execução | Resultado efetivamente observado |
| --- | --- |
| `node --test tests/consorcio-lances.test.mjs` | 32 aprovados, zero falhas |
| `npm.cmd run lint` | exit 0; 38 avisos preexistentes |
| `npm.cmd run typecheck` | exit 0 |
| `npm.cmd test` | 288 aprovados, zero falhas/ignorados/cancelados; inclui Configurações e suas regressões |
| `npm.cmd run build` | exit 0; chunk principal 1.188,37 kB, aviso de tamanho preexistente |
| `.\mvnw.cmd -Pskip-frontend verify` | BUILD SUCCESS, exit 0; 654 testes, zero falhas/erros/ignorados |
| `.\mvnw.cmd -Pskip-frontend -Dtest=MigracaoV15PercentualTest test` | BUILD SUCCESS, exit 0; um teste aprovado |
| `git diff --check`, inclusive verificação dos arquivos novos | Aprovado |

O teste V15 foi adicionado após o início da suíte completa e executado separadamente: 655 testes
Back-End distintos verificados, não uma única execução de 655. A suíte completa registrou
`Surefire is going to kill self fork JVM` após 30 segundos no encerramento; resultado dos testes
e código do Maven foram zero. Houve avisos de conexões do pool fechadas durante a execução, sem
falhas de teste. Não instalaram-se dependências. Não foi executado o perfil Maven que roda `npm ci`;
o Front-End foi validado separadamente pelos quatro gates oficiais.

Regressões novas: seis testes de componente para mínimo/histórico; quatro métodos de contrato
HTTP MockMvc com PostgreSQL real para mínimo, POST→PUT→GET, status/cancelamento, precisão e
histórico sem percentual; um teste V14→V15 com schema isolado, valores preservados e CHECKs.
Mocks de UI/hooks não substituem a validação integrada abaixo.

### QA HTTP real — ambiente novo e descartável

Container `autosystem-card130-financeiro-pg`, PostgreSQL 16, porta 55431, banco `qa130`, label
`autosystem.qa=card130-financeiro`, tmpfs `/var/lib/postgresql/data`, `Mounts=[]`. API local porta
18031, perfil prod, sem seed dev. Vite porta 5181, origin `http://financeiro130.localhost:5181`.
Base testada `ba690aea86aa1d8269be7fb8bc6c2e09226cb6c2` mais alterações locais desta entrega;
classes compiladas desta rodada, V15 aplicada só neste banco novo e nos bancos Testcontainers.
Serviços anteriores foram preservados. Credenciais e scripts temporários ficam fora do repositório.

| Cenário HTTP | Evidência |
| --- | --- |
| POST 9.999,99 / 10.000,00 | 422 em `valor_carta` / 201 |
| POST carta 100.000, percentual 22,50 | 201, lance 22.500 |
| PUT contemplado → cancelado → ativo, GET após cada | 200; GET manteve 22,50 e 22.500 em todos |
| Percentual 22,555 | 422 |
| Histórico sintético 8.000, lance 1.999,99, percentual null | PUT contemplado/cancelado/ativo 200; lance e null preservados |
| Histórico alterado para 9.000 | 422 |
| Histórico alterado para 10.000 sem percentual / com 25% | 422 contextual / 200, lance 2.500 e percentual 25 |
| Livre 100.000 / 100.000,01 em carta 100.000 | 201 / 422 |
| Embutido 30.000 / 30.000,01 em carta 100.000 | 201 / 422 |
| Embutido: crédito e plano | crédito 70.000, plano 119.000, 80 parcelas de 1.487,50 |
| Venda 80.000 com crédito 70.000 | 422 em `consorcio_id`, sem venda criada |
| Venda 70.000 com crédito 70.000 | 201; cota encerrada; PUT posterior 409 |
| Gerente/vendedor alterando Configurações | 403 para ambos |
| Vendedor alterando cota de outro responsável | 403 |
| GET sem sessão | 401 |

Para simular históricos, somente registros sintéticos criados nesta pilha tiveram seus campos
ajustados diretamente, após conferir label e ausência de volumes do container. Não houve acesso
destrutivo a banco existente.

### QA real no navegador nesta rodada

Administrador sintético na nova pilha: criação com 9.999,99 bloqueada com mensagem contextual;
correção para 10.000 e fixo 22,50 mostrou prévia 2.250 e salvou. Mudar status para contemplado e
reabrir detalhes mostrou 22,50% e 2.250. GET independente confirmou os valores (id sintético 5).

Histórico sintético id 6, carta 8.000, lance 1.999,99 e percentual null: edição mostrou campo vazio
e orientação explícita. Alterar status para cancelado e salvar funcionou; GET posterior confirmou
carta 8.000, lance 1.999,99, percentual null, plano 9.520 e parcela 119. Nenhum padrão foi aplicado.

Capturas: `card130-minimo-carta.png`, `card130-percentual-persistido-v15.png` e
`card130-historico-percentual-ausente.png`, fora do repositório, na pasta de visualizações.
Houve um timeout de CDP ao selecionar status; a seleção já constava aplicada e o estado foi
conferido antes de salvar. Isso não foi tratado como falha da aplicação.

Venda real e permissões foram testadas por HTTP, não por envio no navegador nesta rodada.
Não foi repetida a matriz completa de temas, móvel, leitor de tela ou contraste; permanecem
as evidências anteriores e suas limitações. A mudança não introduz layout/tema novos.

### Inventário final do Card #130

17 arquivos rastreados modificados:

- docs/03-regras-e-calculos.md
- docs/04-contrato-de-api.md
- frontend/src/api/tipos.ts
- frontend/src/features/configuracoes/configuracoes-page.tsx
- frontend/src/features/consorcios/consorcio-helpers.ts
- frontend/src/features/consorcios/consorcio-sheet.tsx
- frontend/src/features/consorcios/consorcios-page.tsx
- frontend/src/features/vendas/venda-detalhes-sheet.tsx
- frontend/src/features/vendas/venda-dialog.tsx
- frontend/tests/configuracoes.test.mjs
- frontend/tests/consorcios-perfis.test.mjs
- frontend/tests/ux-qa.test.mjs
- src/main/java/br/com/autosystem/consorcio/Consorcio.java
- src/main/java/br/com/autosystem/consorcio/ConsorcioService.java
- src/main/java/br/com/autosystem/consorcio/dto/ConsorcioRequest.java
- src/main/java/br/com/autosystem/consorcio/dto/ConsorcioResponse.java
- src/test/java/br/com/autosystem/consorcio/ConsorcioContratoTest.java

Sete arquivos novos:

- docs/migration-v15-percentual-lance.md
- docs/qa-card-130.md
- frontend/src/features/consorcios/lance-consorcio.ts
- frontend/src/features/consorcios/resumo-credito-consorcio.tsx
- frontend/tests/consorcio-lances.test.mjs
- src/main/resources/db/migration/V15__percentual_original_lance_fixo.sql
- src/test/java/br/com/autosystem/consorcio/MigracaoV15PercentualTest.java

### Prontidão atual e riscos

**PRONTO PARA AUDITORIA.** A decisão financeira autorizada foi implementada e verificada; substitui
a pendência de decisão da rodada anterior. Não se afirma recuperar percentuais históricos
desconhecidos. V15 não desfaz possíveis alterações feitas por migrations antigas, especialmente
V13. Publicar Back-End/migration antes ou junto do Front-End; conferir colisão de numeração V15
com a main antes da publicação. Histórico com percentual conhecido fora da faixa atual continua
sujeito às validações existentes. Não houve alterações em autenticação, WordPress ou dependências.
Tudo permanece local na branch original, sem commit, push, PR, merge ou rebase.

## Conferência final da retomada — preservação integral do plano histórico

A revisão final encontrou e reproduziu por HTTP outra transição relevante: a atualização
reaplicava taxas atuais do grupo mesmo ao mudar apenas o status. No registro sintético id 6,
taxas históricas 10% + 1%, plano 8.880 e parcela 111 foram substituídos por 17% + 2%, plano 9.520
e parcela 119. O lance 1.999,99 e percentual null já eram preservados, mas o plano não era.

Correção diretamente relacionada à regra aprovada: `ConsorcioService` preserva taxas, total do
plano e parcela quando carta, grupo e quantidade de parcelas não mudam. Quando esses dados mudam,
o recálculo existente continua. `ConsorcioSheet` mostra “Plano registrado” e valores persistidos
nesse caso, sem sugerir recálculo automático. Adicionados um teste de contrato de status/cancelamento
com taxas históricas distintas e um teste do componente para a apresentação do plano registrado.

### Validação após o último ajuste funcional

- `npm.cmd run lint`: exit 0, avisos preexistentes.
- `npm.cmd run typecheck`: exit 0.
- `npm.cmd test`: **289 aprovados**, zero falhas/ignorados/cancelados.
- `npm.cmd run build`: exit 0; permanece aviso de chunk grande.
- `.\mvnw.cmd -Pskip-frontend -Dtest=LanceConsorcioTest,PlanoConsorcioTest,ConsorcioContratoTest,ConsorcioEscopoContratoTest,ConsorcioRequestValidationTest,LimitesDoPoContratoTest,MigracaoV12LanceTest,MigracaoV13LimitesTest,MigracaoV15PercentualTest,VendaCompletaContratoTest test`:
  **130 testes aprovados**, zero falhas/erros/ignorados, BUILD SUCCESS e exit 0. Inclui 37 contratos
  de Consórcios, 43 de Vendas e o teste V14→V15. Não houve necessidade de repetir os módulos
  não afetados da suíte completa de 654 executada anteriormente.
- `git diff --check` e arquivos novos: aprovados na conferência final.

A API isolada criada nesta tarefa foi reiniciada com as classes recompiladas, na mesma porta
18031 e no mesmo banco descartável. As outras instâncias locais não foram interrompidas.
HTTP real após a correção: PUT contemplado e PUT cancelado retornaram 200; GET após cada um
confirmou carta 8.000, taxas 10% + 1%, plano 8.880, parcela 111, lance 1.999,99 e percentual null.

Navegador após essa confirmação: lista e edição exibiram carta 8.000, plano registrado 8.880,
80 parcelas de 111 e orientação de percentual desconhecido. Não foi necessário repetir criação
ou venda destrutivamente; os contratos financeiros foram reexecutados. Captura adicional:
`card130-plano-historico-preservado.png`. Sessão de QA encerrada; serviços preservados.

Inventário permanece **24 arquivos: 17 modificados e sete novos**, relacionados na seção anterior.
Nenhuma migration anterior foi alterada; V15 é a única nova e não conflita com a base local V14.
A pesquisa direcionada não encontrou chaves privadas, padrões de tokens ou código de depuração
nos arquivos alterados. Logs/runtime/credenciais de QA estão fora do repositório. Nenhuma
dependência ou arquivo de autenticação foi modificado. A base remota não foi atualizada nesta
retomada; colisão de numeração V15 deve ser reconferida antes da publicação.

**Veredito final: PRONTO PARA AUDITORIA.** O original desconhecido permanece null por decisão
explícita, sem valores inventados. Permanecem as limitações de QA visual/assistivo e de implantação
coordenada documentadas acima. Nenhum commit, push, PR, merge ou rebase foi realizado.
