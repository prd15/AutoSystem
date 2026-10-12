# Card #127 — Nova tela de login Fluxo / proposta 06

Implementação local e QA em 12/10/2026. Branch
`feature/127-nova-tela-login-fluxo`, baseada no commit publicado do #126
`feeae4b3609407855d1d8a22239df8c3ec4769a4`. Nenhum commit, push, PR, merge ou
rebase foi realizado nesta implementação. A branch e o PR #74 do #126 foram preservados.

## Escopo e implementação

Requisitos usados: prompt de implementação fornecido pelo usuário e SVG oficial
`AutoSystem_Login_Referencia.svg`, SHA-256
`7D5419F70816DA4D33DAD66D0DFABBB8A98D9199750C588EA005501518F0D139`.

A apresentação do login foi substituída por dois painéis. No viewport de referência
1344 × 872, a medição real retornou painel institucional de 680 × 872 e painel de
acesso de 664 × 872. A coluna do formulário tem limite de 400 px; logo de 213 × 34,
padding institucional de 56 px na horizontal e 48 px no topo, título de até 42 px,
blocos de até 94 px com deslocamentos de 42 e 84 px. Após a revisão de altura,
espaçamentos e altura mínima dos blocos se adaptam ao viewport, com limites que
preservam a composição de referência em 872 px. Textos e hierarquia seguem a proposta.
Inputs de 44 px, botão principal de 48 px e controle de senha com área de 44 px
preservam áreas de toque. O controle de recuperação tem altura mínima de 44 px.

Abaixo de 1024 px, a apresentação institucional fica compacta: logo e descrição
permanecem, os blocos e rodapé decorativo deixam de ocupar espaço. O h1 continua
acessível com `sr-only`; o formulário é priorizado no topo do painel de acesso.
Não há larguras rígidas de página; o grid muda para uma coluna e permite scroll vertical.

“Esqueci minha senha” expande orientação textual para procurar o administrador.
É um botão `type="button"`, com `aria-expanded` e `aria-controls`, ligado a uma
mensagem `role="status"`. Não move o foco, não apaga valores, não envia formulário
e não chama API. Não há recuperação automática, e-mail ou cadastro público.

## Marca e fidelidade

Novo asset: `frontend/public/brand/logo-login.svg`, extraído do grupo
`clip1_2028_65` do SVG oficial. Preserva integralmente os cinco paths, preenchimentos,
contornos e clipPath; root `viewBox="56 48 213 34"`, correspondente ao recorte original.
Não há rasterização, redesenho, recoloração por CSS ou dependência externa.

A comparação XML direta retornou grupo original idêntico e clipPath original
idêntico. O teste portátil fixa a impressão SHA-256 dos atributos dos paths:
`fd65be7f8945fa24b7ab906e569902335c08161ad8df5e5424edca75965e8883`.

`AutoSystemLogo` ganhou a variante aditiva `login`, de proporção 213/34, para o
painel institucional fixo escuro. As variantes e consumidores existentes do #126
continuam funcionando e seus testes foram preservados. Não foram alterados tokens
globais ou ThemeProvider. O painel esquerdo permanece `#101928` nos dois temas;
o painel direito usa `#FDFDFD` no claro e tokens semânticos existentes no escuro.

A referência usa texto convertido em curvas e não identifica sua fonte. O texto
da interface continua HTML, com a pilha tipográfica existente do projeto. A
fidelidade vetorial da assinatura é exata; não se declara equivalência pixel a pixel
de toda a tela, fonte ou antialiasing. O controle de exibir senha e estados de foco
necessários permanecem mesmo quando não aparecem na referência estática.

## Preservação funcional e testes

O trecho `fazerLogin` foi comparado ao commit base, normalizando apenas quebras
de linha: resultado idêntico. AuthProvider, cliente HTTP, cookies/CSRF, APIs,
roteamento e permissões não foram alterados. Avisos de logout incerto, confirmação
de saída, bloqueio de envio repetido, estados pendentes e toasts foram preservados.

Testes atualizados em `autosystem-logo.test.mjs`: integridade do asset novo,
variante aditiva, estrutura do novo login, um h1, marca decorativa e formulário.
Os testes de sidebar e de todas as variantes anteriores permanecem.

Três novos testes em `login-fluxo.test.mjs` executam o componente de produção:

1. Abrir/fechar orientação com atributos acessíveis, mantendo e-mail/senha e sem
   qualquer chamada de login.
2. Labels associados, mostrar/ocultar senha, envio único com promessa controlada,
   estado pendente, parâmetros enviados, mensagem de usuário inativo e liberação
   do botão após a resposta.
3. Conteúdo institucional e informação de acesso, aviso de logout incerto, submit
   bloqueado e acionamento da confirmação existente. Após o ajuste de altura,
   verifica também que os três blocos, rodapé e campos permanecem na árvore ao
   expandir a orientação. A geometria é verificada no navegador, não por esse harness.

Na primeira rodada completa, uma asserção nova falhou porque o fixture não fornecia
as flags booleanas `transicaoPendente`/`logoutIncerto`: `disabled` resultava em
`undefined`, enquanto o teste esperava `false`. O fixture foi corrigido para
representar o contrato real; não foi alterado código de autenticação para fazer o
teste passar. As rodadas seguintes passaram integralmente.

O harness simula hooks, contextos e primitivas de UI; esses testes não comprovam
CSS responsivo nem equivalem ao React DOM real. Foram complementados pelo navegador.
A suíte existente inclui restauração, 401/403, usuário inativo, concorrência,
logout offline/incerto, respostas tardias e proteção por perfil; permaneceu verde.

## Gates finais

Executados em `frontend/`, após o último ajuste de layout:

| Comando | Resultado |
| --- | --- |
| `npm.cmd run lint` | Exit 0; 38 avisos preexistentes |
| `npm.cmd run typecheck` | Exit 0 |
| `npm.cmd test` | Exit 0; 224 aprovados, zero falhas/cancelados/ignorados |
| `npm.cmd run build` | Exit 0; JS 1169,57 kB, gzip 325,24 kB; CSS 100,87 kB |
| `git diff --check` (raiz) | Exit 0 |

O aviso de chunk maior que 500 kB já existia e foi observado em uma rodada de
build desta implementação; nenhuma configuração foi alterada para ocultá-lo.
Não foram adicionadas dependências. Maven não foi executado nesta entrega visual.

## QA observado no navegador

Vite existente: `http://127.0.0.1:5175/#/login`. Foram usados os serviços isolados
anteriores do #124, com conta sintética já preenchida. Login e logout reais
concluíram, com dashboard e retorno a `#/login`; não foram criados/editados dados
de negócio nem alteradas credenciais, migrations ou seeds. Serviços não foram reiniciados.

| Cenário | Resultado observado |
| --- | --- |
| Desktop 1344 × 872, claro/escuro | Dois painéis, assinatura oficial, conteúdos, proporção 680/664 e coluna de 400 px |
| Tablet 768 × 1024, claro/escuro | Painel institucional de 114 px; conteúdo compacto e formulário priorizado |
| Celular 390 × 844, claro/escuro | Uma coluna; campos e ações visíveis, logo proporcional |
| Celular estreito 320 × 640, escuro | Texto quebra, formulário acessível com scroll vertical; sem overflow horizontal |
| Reflow 672 × 436, claro | Layout compacto, orientação aberta sem overflow horizontal; dimensões CSS equivalentes à redução do viewport desktop em 200% |
| Teclado | Tab de e-mail para senha, controle de visualização e recuperação; Enter abre/fecha orientação e mantém foco no botão |
| Semântica | Um h1; h2 para acesso e blocos; marca decorativa com alt vazio/aria-hidden, labels associados |
| Console | Nenhum erro retornado na consulta final |

Nos viewports acima, `document.documentElement.scrollWidth <= innerWidth`.
As capturas foram revisadas visualmente. O atalho Control+plus não mudou viewport
ou escala no navegador integrado; portanto, não se declara teste de zoom nativo
de 200% aprovado. A verificação executada foi o reflow equivalente, explicitado acima.
Não foi usado leitor de tela, nem teclado virtual de dispositivo físico, nem
realizada matriz de outros navegadores.

Contrastes calculados para os pares fixos de texto/fundo: `#FDFDFD/#101928` 17,32:1;
`#8F99AA/#101928` 6,13:1; `#8F99AA/#1D2635` 5,29:1;
`#FFFFFF/#0361F5` 5,21:1; `#565C67/#FDFDFD` 6,61:1;
`#1496FC/#1D2635` 4,92:1. O escuro do formulário reutiliza tokens existentes e foi
inspecionado visualmente; não se declara auditoria WCAG completa de todos os estados.

Evidências fora do repositório, na pasta de visualizações desta conversa:
`card127-desktop-claro.png`, `card127-desktop-escuro.png`,
`card127-tablet-claro.png`, `card127-tablet-escuro.png`,
`card127-mobile-claro.png`, `card127-mobile-escuro.png`,
`card127-mobile-320-escuro.png` e `card127-reflow-200-claro.png`.
Ao terminar, tema restaurado para sistema, override de viewport removido e aba no login.

## Revisão pontual de altura e responsividade

O excesso foi reproduzido antes da correção em 1366 × 768: o documento tinha
872 px, o `min-height` computado do grid era 872 px e o rodapé terminava em
804 px, abaixo dos 768 px úteis. A causa era `lg:min-h-[max(100svh,872px)]`,
com margens verticais, paddings e blocos dimensionados rigidamente para a prancha.
A aba sem override tinha `innerHeight` de 668 px (largura de 370 px). Essas são
medidas da área de conteúdo do navegador, sem as barras do navegador e do Windows;
a captura original do usuário não foi fornecida e sua altura útil não foi inferida.

Correção restrita à apresentação de `login-page.tsx`: `min-h-dvh`, seção
institucional em coluna flexível, rodapé com `mt-auto`, espaços e altura mínima
dos blocos com `clamp()` em função de `dvh`. Os limites preservam a referência
de 872 px e comprimem espaços antes de afetar o conteúdo. Foi removido o
deslocamento vertical fixo do formulário; ele fica centralizado com padding
proporcional. Não foram reduzidos os tamanhos das fontes, alterados handlers,
adicionados breakpoints de altura ou usados `overflow: hidden`/cortes de conteúdo.
A apresentação compacta abaixo de 1024 px permanece a já implementada.

Medições após a correção, realizadas **em ambos os temas**, em CSS px:

| Viewport útil | Altura do documento | Rolagem vertical | Três blocos / rodapé / formulário completos na área inicial |
| --- | --- | --- | --- |
| 1920 × 1080 | 1080 | Não | Sim / Sim / Sim |
| 1366 × 768 | 768 | Não | Sim / Sim / Sim |
| 1440 × 900 | 900 | Não | Sim / Sim / Sim |
| 1280 × 720 | 720 | Não | Sim / Sim / Sim |
| 1280 × 500 | 578 | Sim, necessária | Terceiro bloco parcial / Não / Não; conteúdo completo acessível por rolagem |
| 1536 × 864 (reflow equivalente a 125% de 1920 × 1080) | 864 | Não | Sim / Sim / Sim |
| 1280 × 720 (reflow equivalente a 150% de 1920 × 1080) | 720 | Não | Sim / Sim / Sim |

Nenhum desses cenários apresentou rolagem horizontal. Em 1280 × 500 no claro,
a rolagem real alcançou `scrollY=78,4`, rodapé até `y=476,1` e formulário até
`y=456,3`, dentro da área útil de 500 px: não há conteúdo mascarado. Em
1366 × 768 no claro, a orientação de recuperação expandida também coube:
documento de 768 px e formulário terminando em `y=657,4`.
Login e logout reais foram repetidos no serviço isolado existente.

As capturas foram inspecionadas e as medições salvas fora do repositório em
`card127-alturas.json`, junto de `card127-altura-{claro,escuro}-{resolução}.png`,
`card127-altura-{claro,escuro}-zoom125-equivalente.png` e
`card127-altura-claro-1280x500-rolado.png`, na pasta de visualizações da conversa.
As capturas listadas na seção anterior registram a rodada anterior ao ajuste.
O navegador integrado não aplicou zoom nativo pelo atalho testado; 125% e 150%
foram verificados por viewport equivalente, **não** por zoom nativo. Mantém-se
a pendência de conferência manual do zoom nativo no navegador do usuário.

Lint, typecheck, todos os 224 testes e build foram reexecutados após o ajuste,
com os resultados da tabela de gates. Nenhum serviço foi interrompido e nenhuma
gravação de dados de negócio foi necessária. As limitações de integração abaixo
continuam válidas.

## Limitação de integração com a main atualizada

Referência remota consultada nesta etapa: `origin/main`
`f7631abb0ed5316a0bee7d04793e6419e89550f9`. Inclui #71, #72 e #73, sem mudanças
Front-End em relação à base anterior ao #126. O #71 adiciona revalidação de sessão
por conta ativa, senha e mudanças de perfil/dados; contratos de login e usuário
retornado permanecem iguais. O #72 acrescenta validações de cadastro. O #73
acrescenta consórcios e migration V12.

O Back-End atualizado não foi integrado nem iniciado sobre o banco existente.
O QA real acima usa o serviço anterior: **não comprova** a combinação com #71/#72/#73.
Para validá-la, será necessária instância isolada já preparada com a main atual,
sem atualizar o banco original nem reutilizar silenciosamente o banco de QA antigo.
Desativação/redefinição de senha durante sessão, rebaixamento de perfil e novas
regras do Back-End devem ser conferidos nessa integração antes de aprovação plena.
Não se introduziu lógica paralela de sessão para contornar essa pendência.

## Estado para auditoria

Arquivos modificados: `autosystem-logo.tsx`, `login-page.tsx` e
`autosystem-logo.test.mjs`. Novos: `brand/logo-login.svg`, `login-fluxo.test.mjs`
e este relatório. Sem alterações em Back-End, banco, WordPress, contratos,
AuthProvider, cliente HTTP, temas globais ou branch #126.

Pronto para auditoria independente da implementação local, com a limitação de
integração atualizada e de zoom nativo explicitadas. Não há autorização de publicação;
nenhum commit, push ou PR do #127 foi criado.
