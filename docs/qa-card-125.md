# QA — Card 125 Gerenciamento de acesso de funcionários

Branch: `feature/125-gerenciamento-acesso-funcionarios`.
Base: `02da04a6eb05784ebc94d20c00918e4973ecac25`, main com PR #78 integrado.
Implementação local, sem commit, push ou PR. Data da execução: 12/10/2026.

## Escopo e contratos

A seção Acesso ao AutoSystem mantém a criação existente e acrescenta gerenciamento
de e-mail, perfil e situação e redefinição administrativa de senha. Os componentes
locais GerenciarAcessoDialog e RedefinirSenhaDialog reutilizam Dialog, Button, Input
e Label existentes. O hook local useOperacaoAcesso reaproveita useErrosFormulario
e a geração de sessão existente para impedir duplo envio e publicação tardia.

- GET /api/funcionarios: acesso `{email, perfil, ativo}` ou null.
- PUT /api/funcionarios/{id}/acesso: corpo completo `{email, perfil, ativo}`, 200.
- PUT /api/funcionarios/{id}/acesso/senha: `{nova_senha}`, 6 a 72 caracteres, 204.
- Confirmação de senha é somente local. Nenhum hash/senha consta das respostas.

Não foram alterados Back-End, migrations, seeds, contratos, dependências, cliente
HTTP compartilhado, autenticação, AuthProvider, polling, marca ou layout do login.
O PR #78 continua responsável pela atualização de identidade e permissões.

## Regras e comportamento

| Critério do escopo aprovado | Implementação e evidência |
| --- | --- |
| Visualizar acesso, perfil e situação | Seção existente preservada; navegador exibiu vendedor e acesso ativo |
| Editar e-mail | PUT completo; teste de componente sem confirmação adicional; HTTP 200 e 409 reais |
| Alterar perfil | Confirmação antes do PUT; gerente sem opção admin; servidor recusa atribuição indevida com 403 |
| Ativar/desativar acesso | Confirmação; conta separada do cadastro; sessão antiga recebe 401 após desativação |
| Redefinir senha | Diálogo próprio, confirmação, limite 6–72; HTTP 204, nova senha aceita e sessão antiga invalidada |
| Erros contextuais | Mensagem geral em alert e campos associados por aria-describedby/aria-invalid; 409 real no navegador |
| Própria conta | Identificada por funcionarioId; apenas e-mail editável; senha orienta Configurações; 409 real para operações proibidas |
| Conta administrativa | Gerente sem ações de gerenciamento; servidor recusa com 403; administrador pode gerenciar outra conta admin |
| Funcionário inativo | Ativação bloqueada; aviso de impacto no login; 409 real; reativação cadastral manteve acesso false |

Alteração isolada de e-mail não pede confirmação adicional. Mudança de perfil ou
situação apresenta resumo e confirmação. Redefinição sempre pede confirmação.
Campos ficam bloqueados durante envio, com bloqueio síncrono de duplo submit.
Cancelar/fechar desmonta o formulário; senha é limpa e reabertura cria estado novo.
Fechar durante envio não garante desfazer a operação no servidor: a resposta é
descartada pela interface, e a listagem deve ser consultada para verificar o estado.
403/404 não anunciam sucesso e solicitam recarga; 403 continua acionando a
sincronização existente do PR #78. Falhas recuperáveis preservam os dados digitados.
Erros por campo não são duplicados no alerta geral: a edição remove somente a
mensagem daquele campo, sem manter uma acusação antiga no topo. A revisão final
identificou e corrigiu essa duplicação; o teste de erros independentes foi reforçado
e os gates Front-End repetidos. Erros gerais sem campos continuam em role=alert.

## Testes automatizados

`frontend/tests/gerenciamento-acesso.test.mjs`: 15 novos testes, todos aprovados.
Exercitam código de produção dos dois diálogos, hook local, hook compartilhado de
erros, geração de sessão e métodos reais da camada de API, com transporte controlado.

Cobertura: payloads/rotas, e-mail sem confirmação, perfil/situação com confirmação,
administrador/gerente/vendedor, conta administrativa, própria conta, funcionário
inativo, preservação de erros independentes, 403 tardio, duplo envio na mesma tarefa,
campos desabilitados, desmontagem com sucesso/erro tardios, troca de sessão, limites
de senha, confirmação divergente, erro 422 e limpeza/reabertura.

O harness simula hooks, contexto, serviços e primitivas visuais. Ele não é React DOM
nem comprova sozinho foco, CSS ou rede. A página completa foi exercitada no navegador;
as operações HTTP abaixo usaram a API real, separadamente dos testes de componentes.

## Gates executados

| Comando | Resultado |
| --- | --- |
| npm.cmd run lint | Exit 0, 38 avisos preexistentes, nenhum aviso novo nos arquivos criados |
| npm.cmd run typecheck | Exit 0 |
| npm.cmd test | Exit 0, 251 aprovados: 236 anteriores + 15 novos; zero falhas/ignorados |
| npm.cmd run build | Exit 0 na repetição final; JS 1.181,53 kB, gzip 328,13 kB; aviso de bundle acima de 500 kB e informação de tempo do plugin Tailwind |
| git diff --check | Exit 0, conferido novamente na entrega |
| Maven com cinco classes relevantes, perfil skip-frontend, goal test | BUILD SUCCESS, 52 testes, zero falhas/erros/ignorados |

Comando Maven:
`mvnw.cmd -Pskip-frontend -Dtest=AcessoGerenciamentoContratoTest,AcessoGerenciamentoRequestValidationTest,AcessoPerfilAdminContratoTest,FuncionarioInativoAcessoContratoTest,RevalidacaoDeSessaoContratoTest test`.

A primeira execução restrita falhou por AccessDeniedException no pipe do Docker:
52 testes contabilizados, 43 erros de infraestrutura. Repetida com acesso ao Docker,
passou 52/52 em Testcontainers, sem mudança de código. Não foi executado verify
completo nem npm ci nesta rodada; não houve encerramento de serviços existentes.

## Ambiente isolado e HTTP real

PostgreSQL 16 `autosystem-acesso-qa-pg`, porta 127.0.0.1:55428, banco qa_acesso,
tmpfs em /var/lib/postgresql/data, Mounts vazio confirmado. Ambiente descartável
previamente criado; nenhuma migration/seed foi executada contra banco existente.
API na porta 18028, código Back-End equivalente à base (PR #78 contém apenas Front-End).
Front-End Vite da branch na porta 5178, origem acesso-qa.localhost para isolar cookies.
Serviços preservados. Três funcionários/contas novos, exclusivamente sintéticos,
foram usados nesta rodada. Nenhuma credencial ou dado de desenvolvimento foi alterado.

HTTP real aprovado: gerente altera e-mail/perfil; /eu de sessão aberta reflete o novo
perfil; gerente não concede admin nem edita admin (403); vendedor não gerencia acesso
(403); conflito de e-mail (409); e-mail inválido (422); própria conta não troca perfil
nem redefine senha administrativamente (409); senha redefinida (204), sessão antiga
401 e nova senha válida; desativação invalida sessão; funcionário inativo não ativa
acesso (409); reativação cadastral preserva acesso inativo; ativação explícita funciona.
Ao final desses testes, a conta alvo sintética voltou a vendedor ativo para QA visual.
Senhas, cookies e runtime temporário não são incluídos no repositório ou relatório.

## Navegador e acessibilidade

Verificado com administrador sintético: detalhe integrado, ações, foco inicial no
e-mail, erro HTTP 409 no campo com aria-invalid=true, bloqueio dos campos em envio,
sucesso e retorno do foco ao acionador, seleção de perfil com teclado, confirmação
de alteração sensível e cancelamento sem envio. Diálogo de senha apresentou limite,
validação de senha vazia e fechamento por Escape retornando foco ao acionador.

Gerente: conta administrativa exibiu proteção sem ações; formulário de conta comum
ofereceu apenas Vendedor/Gerente. Vendedor: menu Funcionários ausente e acesso direto
a #/funcionarios normalizado para #/visao-geral. Login/logout reais exercitados nos
três perfis, com sessão encerrada no final. Tema anterior Sistema e viewport foram
restaurados. Seção e formulário conferidos visualmente nos temas claro/escuro;
viewport 375 x 812 apresentou scrollWidth 375 e diálogo de aproximadamente 346 px,
sem overflow horizontal. Não foram testadas todas as alturas ou níveis de zoom.

Capturas fora do repositório: card125-erro-email.png, card125-confirmacao.png e
card125-senha-validacao.png, card125-mobile.png, card125-claro.png e
card125-escuro.png, na pasta de visualizações desta conversa.
Ocorreram timeouts pontuais da automação CDP; as ações foram verificadas antes de
repetir, e o controle por árvore de acessibilidade permitiu continuar.

Limitações: redefinição efetiva de senha foi comprovada por HTTP e componentes,
não por envio de nova senha no navegador. Não foi realizado leitor de tela nem
medição formal de contraste; herdam-se os tokens semânticos e componentes existentes.
Não se declara repetição integral do QA dos Cards #124/#126/#127; suas suítes
automatizadas continuam aprovadas. Verificações visuais adicionais são registradas
somente quando efetivamente executadas.

## Entrega

O DOCX específico foi gerado com o runtime de documentos. O renderizador padrão
render_docx.py falhou por ausência de LibreOffice (e cleanup restrito do sandbox).
Alternativa: exportação somente leitura por uma instância separada e invisível do
Microsoft Word, PDF intermediário fora do projeto e conversão em PNG por pdf2image.
As duas páginas foram inspecionadas; uma borda herdada no título foi removida e a
exportação repetida para a conferência final. Nenhuma instância/documento existente
do Word foi alterada. Intermediários permanecem fora do repositório.

Arquivos funcionais: tipos/API de funcionários, página de Funcionários, dois
diálogos e hook local. Novos testes e documentação específica preservam entregas
anteriores. Sem alterações em outros módulos ou dependências. Publicação depende
de auditoria independente e autorização explícita. Merge permanece com Pedro.
