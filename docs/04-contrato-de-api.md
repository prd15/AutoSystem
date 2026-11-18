# 04 — Contrato de API
Contrato da API do AutoSystem, organizado por recursos e operações HTTP. As referências de implementação

apontam para os controllers e services do back-end Java; o antigo armazenamento local do protótipo não é a fonte de verdade.

Convenções: JSON em todas as respostas, datas em ISO `yyyy-mm-dd`, dinheiro como número

no JSON (`129900.00`) — `BigDecimal` no Java, `NUMERIC(12,2)` no Postgres, serializado como número.

A precisão é garantida no back: todo cálculo monetário usa `BigDecimal`, nunca `double`.

## Autenticação e controle de acesso
Login por **sessão** (cookie `JSESSIONID` `HttpOnly`), não JWT. **CSRF ligado**: o servidor

manda o cookie `XSRF-TOKEN` (não-`HttpOnly`) e o front reenvia o valor no header `X-XSRF-TOKEN`

em toda escrita (`POST`/`PUT`/`PATCH`/`DELETE`). O `POST /api/auth/login` é isento de CSRF

(é a primeira chamada, ainda sem cookie).

| Rota | Acesso | Notas |
|---|---|---|
| `POST` `/api/auth/login` | público | Corpo `{email, senha}` (e-mail sem diferenciar maiúsculas; até 150 e 200 caracteres). `401` "E-mail ou senha incorretos." (inexistente, senha errada, ou conta inativa com a senha errada) · `403` "Este usuário está inativo." (só com a senha certa) · `429` depois de 5 senhas erradas (ver abaixo) · `503` se o banco estiver fora do ar. `200` cria a sessão (com ID novo) e devolve o usuário logado |
| `POST` `/api/auth/logout` | público | Encerra a sessão. `204` |
| `GET` `/api/auth/eu` | logado | Usuário da sessão; `401` sem sessão |
| `PUT` `/api/auth/conta` | logado | Corpo `{nome, email}`. `422` `campos.nome`/`campos.email` · `409` `campos.email` "Este e-mail já está sendo utilizado." · `200` |
| `PUT` `/api/auth/senha` | logado | Corpo `{senha_atual, nova_senha}`. `422` `campos.senha_atual` "A senha atual está incorreta." · `422` `campos.nova_senha` (mín. 6 / diferente da atual) · `204`. A sessão que fez a troca continua; as outras do mesmo usuário são encerradas |

Usuário logado (retorno de `login` e `eu`):

```json

{ "id": 1, "nome": "Administrador", "email": "admin@autosystem.com.br", "perfil": "admin",

  "ativo": true, "funcionario_id": null, "funcionario": null }

```

`funcionario` (quando a conta é de um funcionário) traz `{id, nome, cargo, comissao}`. `perfil`

em minúsculo (`admin` \| `gerente` \| `vendedor`).

**Matriz de acesso** — todas as rotas `/api/**` exigem login, exceto `/api/auth/login` e

`/actuator/health`. Restrições por perfil:

| Recurso | admin | gerente | vendedor |
|---|:---:|:---:|:---:|
| `GET /api/funcionarios/vendedores-ativos` | ✔ | ✔ | ✔ |
| `/api/funcionarios/**` (resto, incl. `/{id}/acesso`) | ✔ | ✔ | 403 |
| `/api/usuarios/**` | ✔ | 403 | 403 |
| `/api/lancamentos`, `/api/financeiro/**`, `/api/comissoes/**`, `/api/relatorios` | ✔ | ✔ | 403 |
| `POST`/`PUT`/`DELETE` `/api/veiculos` | ✔ | ✔ | 403 (só lê) |
| `PUT /api/configuracoes` | ✔ | 403 | 403 |
| demais rotas de `/api/**` | ✔ | ✔ | ✔ |

**Login protegido.**

- **Sessão e token novos a cada login.** Se o navegador já tinha uma sessão (aberta antes de entrar),

  ela ganha um ID novo, e o cookie `XSRF-TOKEN` também é trocado na própria resposta do login: quem

  conhecia os valores de antes não entra junto. O front não precisa fazer nada — ele já relê o cookie

  a cada escrita.

- **Conta inativa não se revela.** A senha é conferida antes da situação da conta: com a senha errada,

  conta inativa responde igual a qualquer senha errada (`401`). Só com a senha certa vem o `403`

  "Este usuário está inativo.".

- **Freio contra adivinhação de senha.** Depois de **5 senhas erradas em 15 minutos** para o mesmo

  e-mail, o login desse e-mail fica bloqueado por **15 minutos**, mesmo com a senha certa:

  `429 { "erro": "Muitas tentativas de login sem sucesso. Tente novamente em 15 minutos." }`, com o

  cabeçalho `Retry-After` em segundos. Vale igual para e-mail cadastrado e inexistente; login certo

  zera a contagem. Os números são ajustáveis (`autosystem.login.falhas-maximas`, `.janela`,

  `.bloqueio`) e a contagem fica na memória da aplicação (zera ao reiniciar).

- **Banco fora do ar não é senha errada.** Se não for possível consultar a conta, a resposta é

  `503` "Não foi possível entrar agora. Tente novamente em instantes." — e não `401`. Qualquer rota

  que não consiga falar com o banco responde `503` "O sistema está temporariamente indisponível.

  Tente novamente em instantes.".

- **Senha cabe no BCrypt.** Senha nova (criar acesso, redefinir, trocar a própria) vai de 6

  caracteres até **72 bytes**, o teto do BCrypt: letra com acento ocupa 2. Acima disso,

  `422` "A senha deve ter no máximo 72 caracteres (letras com acento contam como dois)." no campo

  (`campos.senha` ou `campos.nova_senha`).

**A sessão acompanha a conta.** A cada requisição o servidor confere a sessão com o cadastro do

usuário, então o que se muda em [gerenciar o acesso](#gerenciar-o-acesso-put-apifuncionariosidacesso)

vale na hora, sem esperar a sessão expirar:

| O que mudou na conta | Efeito na sessão já aberta |
|---|---|
| Conta desativada (ou removida) | Encerrada: a próxima chamada responde `401`; novo login responde `403` "Este usuário está inativo." |
| Senha redefinida ou trocada | Encerrada (`401`); só entra de novo com a senha nova. Quem trocou a própria senha segue na sessão em que fez a troca |
| Perfil alterado | Continua aberta, já com as permissões do perfil novo (`GET /api/auth/eu` devolve o perfil atual) |
| E-mail alterado | Continua aberta; `GET /api/auth/eu` devolve o e-mail novo |

O front trata esse `401` como qualquer sessão expirada (volta para o login).

Sem sessão em rota protegida → `401 { "erro": "Autenticação necessária." }`. Logado sem

permissão → `403 { "erro": "Você não tem permissão para acessar este recurso." }`. Escrita com o

token CSRF ausente ou vencido → `403 { "erro": "Não foi possível validar a sua sessão. Recarregue a

página e tente novamente." }`. Os três saem no mesmo `ProblemDetail` (`application/problem+json`)

dos demais erros da API (ver [Padrão de erro](#padrão-de-erro)), embora sejam barrados antes dos

controllers. Swagger (`/swagger-ui`, `/v3/api-docs`) e `/actuator/**` (menos `health`) exigem login.

No perfil `prod` o Swagger fica desligado (`404`) e o actuator expõe só o `health`, com o detalhe

por componente apenas para administrador ([15 — Operação em produção](15-operacao-em-producao.md)).

> O cadastro público de usuários (`POST /api/usuarios`) foi **removido**: contas nascem por
> `POST /api/funcionarios/{id}/acesso` (card B2). `GET /api/usuarios` é só admin.

**Filtra-vendedor:** quando o logado é `vendedor`, `GET /api/vendas` traz só as vendas dele e os

indicadores (`vendas_no_mes`, `faturamento_mes`, mês anterior e a série mensal) contam só as

dele — o **estoque continua da loja inteira**. Admin e gerente veem tudo. A venda guarda o

vendedor só por id (`vendas.vendedor_id`, V11); a API devolve o id e o nome do funcionário

(`vendedor_id`, `vendedor`).

**Auditoria:** as tabelas mutáveis (veículos, clientes, funcionários, usuários, configurações, reservas, parceiros)

gravam `criado_por`/`atualizado_por` (id do usuário logado, via `@CreatedBy`/`@LastModifiedBy`);

nulos quando a operação não tem sessão (seed).

**Valores de enum** (`status`, `combustivel`, `cambio`, `forma_pagamento`): valor fora da lista

devolve `422` com `campos.\<campo>` = "Valor inválido. Valores aceitos: a, b, c." — igual a

qualquer outra validação de campo. **Tipo errado no corpo** também é erro de campo (`422`):

data fora do formato → "Informe uma data no formato AAAA-MM-DD."; texto num campo numérico →

"Informe um número."; booleano → "Informe true ou false.". JSON realmente malformado (ou com o

tipo errado na raiz, sem campo para apontar) continua `400`.

**Parâmetro de query/path com tipo errado** → `400`, dizendo qual parâmetro e o que ele espera:

`GET /api/veiculos/abc` → "O parâmetro 'id' deve ser um número."; `?de=31/12/2026` → "O

parâmetro 'de' deve ser uma data no formato AAAA-MM-DD.".

**Filtros de período** (`de`/`ate` em vendas, relatórios, lançamentos, comissões e no painel

financeiro): opcionais e inclusivos. Data inicial depois da final → `422` com `erro` e

`campos.ate` = "A data final não pode ser anterior à data inicial." (antes devolvia lista vazia,

que passava por "não houve movimento").

## Veículos
### `GET /api/veiculos`
Query params — todos opcionais e combináveis (`VeiculoService.java`, método `listar`; `VeiculoSpecification.java`):

| Param | Tipo | Efeito |
|---|---|---|
| `busca` | string | Casa com marca, modelo **ou placa**, sem distinção de caixa |
| `status` | `disponivel` \| `reservado` \| `vendido` | Filtra por status |
| `marca` | string | Igualdade exata |
| `preco_min` | decimal | `preco >= valor` |
| `preco_max` | decimal | `preco <= valor` |
| `ordem` | `veiculo` \| `ano` \| `quilometragem` \| `preco` \| `status` \| `dias` | Padrão: `dias`. `veiculo` = marca+modelo; `dias` = `criado_em` (asc = mais dias em estoque primeiro). Valor inválido → `400` |
| `dir` | `asc` \| `desc` | Padrão: `asc`. Valor inválido → `400` |
| `vendavel` | bool | `true` traz só o que **não** está `vendido` (status ≠ vendido) |
| `pagina`, `tamanho` | int | **Ignorados** (decisão do P.O.: sem paginação nesta entrega) |

Resposta:

```json

{

  "itens": [

    {

      "id": 1, "marca": "Honda", "modelo": "Civic EXL", "ano": 2021,

      "cor": "Prata", "quilometragem": 42300, "preco": 129900.00,

      "placa": "RKA2B31", "status": "disponivel",

      "criado_em": "2026-08-22", "dias_em_estoque": 18

    }

  ],

  "total": 15,

  "resumo": { "valor_em_estoque": 1136700.00, "por_status": { "disponivel": 9, "reservado": 2, "vendido": 4 } }

}

```

`dias_em_estoque` pode vir calculado do servidor ou do cliente. Vindo do servidor, o valor

não muda se a máquina do usuário estiver com a data errada — preferível.

O bloco `resumo` evita uma segunda chamada: a tela precisa da contagem por status **antes**

de aplicar o filtro de status (`estoque-page.tsx:266`).

### `GET /api/veiculos/{id}`
Devolve o veículo ou 404.

### `POST /api/veiculos`
Corpo: marca, modelo, ano, cor, quilometragem, preco, placa, status e (opcionais)

`versao` (até 50 caracteres), `combustivel` (`gasolina` \| `etanol` \| `flex` \| `diesel` \| `hibrido` \| `eletrico`)

e `cambio` (`manual` \| `automatico` \| `automatizado` \| `cvt`).

`preco` aceita no máximo 2 casas decimais (o servidor arredonda o que grava para 2 casas; formato inválido → `422`).

`cor` só com letras (com acento), espaço e hífen: "Prata", "Cinza chumbo", "Azul-marinho" passam; "Preto 2" ou "123" →

`422` `campos.cor` "A cor deve ter apenas letras e espaços". `marca` e `modelo` precisam de ao menos uma letra

(o modelo pode ter números: "320i", "Onix 1.0" passam; "1234" → `422` `campos.modelo` "O modelo deve ter pelo menos uma

letra", e o mesmo para `campos.marca`).

`quilometragem` vai de `0` a `9.999.999`: acima disso → `422` `campos.quilometragem` "A quilometragem deve ser de

no máximo 9.999.999 km" (protege de erro de digitação; vale também no `PUT`).

`status` não aceita `vendido` nem `reservado` no cadastro: o primeiro vem da venda e o segundo da

[reserva](#reservas) → `422` `campos.status` "Um veículo só pode ficar reservado pelo registro de uma reserva."

Respostas: `201` com o veículo criado (inclui os três campos, também no envelope de `GET /api/veiculos`) ·

`422` com erros por campo · `409` se a placa já existe.

```json

{ "erros": { "placa": "Já existe um veículo cadastrado com esta placa." } }

```

### `PUT /api/veiculos/{id}`
Mesmos campos. `200` · `404` · `422` · `409`.

`status` `vendido` só é aceito quando o veículo já tem venda registrada (manter o status na edição);

sem venda → `422` com `campos.status` "Um veículo só pode ficar vendido pelo registro de uma venda."

e nada é gravado. Veículo com venda e `status` ≠ `vendido` → `409` "Este veículo possui uma venda

registrada e não pode voltar ao estoque.".

`status` `reservado` também não se põe à mão: veículo que não está reservado e recebe `reservado` →

`422` `campos.status` "Um veículo só pode ficar reservado pelo registro de uma reserva." (a reserva

vem de `POST /api/reservas`). Manter o `reservado` de um carro reservado vale (editar preço ou cor);

tirar do `reservado` com a reserva valendo → `409` "Este veículo tem uma reserva ativa. Cancele a reserva

antes de mudar o status.".

### `DELETE /api/veiculos/{id}`
`204` em sucesso. **`409` quando existe venda registrada** (`VeiculoService.java`, método `excluir`), com o motivo:

```json

{ "erro": "Este veículo possui uma venda registrada em 03/09/2026.",

  "venda": { "id": 1, "data_venda": "2026-09-03", "valor_venda": 109500.00, "cliente": "Marina Alves Ribeiro" } }

```

A tela usa esses dados para montar o diálogo de bloqueio, então vale devolvê-los.

Veículo com **contrato de financiamento** (de qualquer situação, inclusive cancelado) também não é

excluído: `409` "Este veículo tem contrato de financiamento registrado e não pode ser excluído.". Com

reserva ativa → `409` "Este veículo tem uma reserva ativa. Cancele a reserva antes de excluir."; as

reservas encerradas (canceladas, expiradas) saem junto com o veículo. A

exclusão e a edição (`PUT`) travam a linha do veículo como o registro de venda faz, então uma venda

simultânea não é desfeita por uma edição que leu o carro antes dela.

### `GET /api/veiculos/marcas`
Lista de marcas distintas em ordem alfabética (`VeiculoController.java` / `VeiculoService.java`), para o filtro.

### `GET /api/veiculos/vendaveis`
Veículos com status ≠ `vendido` (`VeiculoService.java`, método `listarVendaveis`), para a seleção no registro de venda.

Pode ser `GET /api/veiculos?vendavel=true` — decisão de estilo.

## Clientes
| Método | Rota | Notas |
|---|---|---|
| `GET` | `/api/clientes?busca=` | Busca por nome, e-mail ou CPF; o termo do CPF é normalizado (só dígitos), então acha mesmo digitado com máscara (`482.113.900-27`) |
| `GET` | `/api/clientes/{id}` | |
| `POST` | `/api/clientes` | Aceita CPF com ou sem máscara (`@CPF` valida o dígito; guarda só dígitos). `telefone` exige DDD e 10 ou 11 dígitos (máscara é aceita). `nome` é [nome de pessoa](#nome-de-pessoa): com número ou símbolo → `422` `campos.nome` "O nome não pode conter números nem símbolos" (vale no `PUT` e no cliente embutido da venda, em `campos["cliente.nome"]`). `409` com `campos.cpf` "Já existe um cliente com este CPF." quando o CPF já existe; `422` com erros por campo |

Toda resposta de cliente (listagem, `GET /{id}`, `POST`, `PUT`) traz os campos derivados

(`clientes-page.tsx:29`):

```json

{ "id": 1, "nome": "...", "cpf": "48211390027", "telefone": "...", "email": "...",

  "criado_em": "2026-07-01", "compras": 2, "total_gasto": 226500.00, "ultima_compra": "2026-09-03" }

```

Calculados com **`LEFT JOIN` em vendas** (`count`/`sum`/`max`) numa única consulta — sem N+1.

Cliente sem compra vem com `compras: 0`, `total_gasto: 0.00` e `ultima_compra: null` (campos presentes).

## Funcionários
Implementação: `FuncionarioController.java` e `FuncionarioService.java`; interface em `funcionarios-page.tsx`. **Não há DELETE** — desligar é

mudar o `status` para `inativo`.

| Método | Rota | Quem | Notas |
|---|---|---|---|
| `GET` | `/api/funcionarios` | admin, gerente | Todos, ordenados por nome |
| `GET` | `/api/funcionarios/vendedores-ativos` | todos | Cargo `vendedor` e status `ativo`; item `{id, nome, comissao}` |
| `POST` | `/api/funcionarios` | admin, gerente | `201` com o funcionário; `409` `campos.cpf`; `422` por campo |
| `PUT` | `/api/funcionarios/{id}` | admin, gerente | `200` · `404` · `409` `campos.cpf` · `422` |
| `POST` | `/api/funcionarios/{id}/acesso` | admin, gerente | Cria a conta de login do funcionário (ver abaixo) |
| `PUT` | `/api/funcionarios/{id}/acesso` | admin, gerente | Edita a conta que o funcionário já tem: e-mail, perfil e situação (ver abaixo) |
| `PUT` | `/api/funcionarios/{id}/acesso/senha` | admin, gerente | Define uma senha nova para a conta do funcionário (ver abaixo) |

Corpo de `POST`/`PUT`: `{nome, cpf, telefone, email, cargo, comissao, status, data_admissao}`.

`cargo` ∈ (`gerente` \| `vendedor` \| `financeiro` \| `administrativo` \| `mecanico`);

`status` ∈ (`ativo` \| `inativo`), padrão `ativo`. `nome`, `cpf`, `telefone`, `cargo` e

`data_admissao` são obrigatórios; `cpf` aceita máscara e é guardado só com os 11 dígitos

(unicidade comparada pelos dígitos); se `cargo ≠ vendedor`, a `comissao` é gravada como `0`.

`409` com `campos.cpf` "Já existe um funcionário cadastrado com este CPF." (no `PUT`, "…outro

funcionário…"). `409` `campos.email` "Este e-mail já é o acesso de outra pessoa." quando o `email` cadastral é o

e-mail de login de outra conta (o do próprio funcionário pode repetir o e-mail cadastral). Valor de `cargo`/`status` fora da lista → `422` (ver "Valores de enum" acima).

Validações por campo (todas `422`, com a mensagem em `campos.\<campo>`):

| Campo | Regra | Mensagem |
|---|---|---|
| `nome` | [Nome de pessoa](#nome-de-pessoa), até 100 caracteres | "O nome não pode conter números nem símbolos" |
| `cpf` | 11 dígitos **e dígito verificador correto** | "O CPF deve ter 11 dígitos" · "CPF inválido" |
| `telefone` | DDD + 10 (fixo) ou 11 (celular) dígitos; máscara aceita | "O telefone deve ter DDD e 10 ou 11 dígitos" |
| `comissao` | De `0` ao **teto de comissão** das [Configurações](#configurações) (`comercial.comissao_maxima`, inicial **10%**); só vale para vendedor | "A comissão não pode ser negativa" · "A comissão não pode passar de 10,00%." (o teto vigente) |
| `data_admissao` | De 01/01/1950 até hoje (fuso da aplicação) | "A data de admissão deve ser a partir de 01/01/1950." · "A data de admissão não pode ser futura" |

**Inativar o funcionário bloqueia o login dele.** No `PUT`, `status: inativo` desativa também a conta de login do

funcionário (`acesso.ativo` passa a `false` na resposta): a sessão aberta cai na próxima chamada (`401`) e um novo

login responde `403` "Este usuário está inativo.". **Reativar o funcionário não reativa o acesso**: quem gerencia o

acesso o reativa depois, por `PUT /api/funcionarios/{id}/acesso` (decisão registrada no

[ADR 14](14-adr-usuarios-funcionarios-perfis.md)). Quem edita não inativa o próprio funcionário (`409`

`campos.status` "Você não pode inativar o próprio funcionário: isso bloquearia o seu acesso."), e gerente não inativa

funcionário com acesso de administrador (`403` "Somente administradores podem inativar funcionários com acesso de

Administrador."). Conta de quem já estava inativo antes desta regra foi desativada pela migration V14.

No `PUT`, a comissão que já estava gravada continua aceita mesmo acima do teto, se o admin baixou o

teto depois (o cadastro não fica preso); só um valor **novo** acima do teto recebe o `422`. O dígito

verificador do CPF só é conferido **quando o CPF muda**: funcionário cadastrado

antes desta regra, com CPF inválido gravado, continua podendo ser editado e inativado (a tela reenvia

o CPF que já estava lá). Trocar para outro CPF inválido é recusado.

#### Nome de pessoa
Regra única para o `nome` de cliente e de funcionário: começa por letra e só tem letras (com

acento), espaço, apóstrofo, hífen e ponto. Passam "João D'Ávila", "Ana-Maria" e "José Silva Jr.";

não passam "Vendedor 2", "Ana_Souza" nem "Ana@Souza". Um nome só (sem sobrenome) é aceito.

```json

{ "id": 1, "nome": "Patrícia Gomes", "cpf": "24681357928", "telefone": "(34) 99999-1001",

  "email": "patricia@autosystem.com.br", "cargo": "vendedor", "comissao": 1.50,

  "status": "ativo", "data_admissao": "2025-02-10",

  "acesso": { "email": "patricia@autosystem.com.br", "perfil": "vendedor", "ativo": true } }

```

`acesso` descreve a conta de login do funcionário (`{email, perfil, ativo}`) ou `null` quando

ele ainda não tem acesso. `perfil` sai em minúsculo (`admin` \| `gerente` \| `vendedor`).

**Conta administrativa protegida.** Para quem não é administrador, a conta de login com perfil

`admin` vem com `"email": null` (perfil e situação continuam), e o cadastro do funcionário dono

dessa conta não é alterado: `PUT /api/funcionarios/{id}` → `403` "Somente administradores podem

alterar o cadastro de funcionários com acesso de Administrador.". O administrador vê e altera tudo.

### `POST /api/funcionarios/{id}/acesso`
Cria a conta de login do funcionário (card B2). O nome da conta é o nome do funcionário e a

senha é guardada como **hash BCrypt** (nunca texto puro). Corpo `{email, senha, perfil, ativo}`

— `perfil` (padrão `vendedor`) e `ativo` (padrão `true`) são opcionais. `201` com

`{email, perfil, ativo}`. Gerentes podem atribuir os perfis `gerente` e `vendedor`; o perfil

`admin` só pode ser atribuído por um usuário autenticado como administrador.

Erros: `404` "Funcionário não encontrado." · `409` "Este funcionário já possui acesso ao

sistema." · `409` `campos.email` "Este e-mail é o e-mail cadastral de outro funcionário." · `409` `campos.ativo`

"Este funcionário está inativo. Reative o funcionário antes de ativar o acesso." (para funcionário inativo só se cria

a conta com `ativo: false`) · `409` `campos.email` "Este e-mail já está sendo utilizado por outro usuário." ·

`422` `campos.email` "Informe o e-mail de acesso." · `422` `campos.senha` "A senha inicial deve

ter pelo menos 6 caracteres." · `403` "Somente administradores podem criar contas com perfil de

Administrador." quando um gerente tenta atribuir o perfil `admin`.

### Gerenciar o acesso: `PUT /api/funcionarios/{id}/acesso`
Edita a conta de login que o funcionário **já tem**. Corpo `{email, perfil, ativo}`, os três

obrigatórios (o `PUT` substitui tudo o que é editável; a senha tem rota própria, abaixo). `200`

com `{email, perfil, ativo}`. O e-mail é gravado em minúsculas.

```json

{ "email": "patricia@autosystem.com.br", "perfil": "gerente", "ativo": false }

```

`ativo: false` desativa o acesso sem apagar a conta nem o funcionário (o histórico de vendas e

comissões continua ligado a ele); `ativo: true` reativa. O efeito sobre quem está logado com a

conta está em [A sessão acompanha a conta](#autenticação-e-controle-de-acesso).

Quem pode o quê:

- **Conta com perfil `admin`** só é gerenciada por administrador. Gerente recebe `403` "Somente

  administradores podem gerenciar contas com perfil de Administrador." (vale também para a senha).

- **Atribuir o perfil `admin`** só por administrador: `403` "Somente administradores podem

  atribuir o perfil de Administrador.". Gerente atribui `gerente` e `vendedor`, como na criação.

- **A própria conta**: ninguém desativa o próprio acesso (`409` `campos.ativo` "Você não pode

  desativar o próprio acesso.") nem troca o próprio perfil (`409` `campos.perfil` "Você não pode

  alterar o próprio perfil."). Trocar o próprio e-mail por esta rota é permitido.

Demais erros: `404` "Funcionário não encontrado." · `404` "Este funcionário ainda não possui

acesso ao sistema." (use o `POST` para criar) · `409` `campos.email` "Este e-mail já está sendo

utilizado por outro usuário." · `409` `campos.email` "Este e-mail é o e-mail cadastral de outro funcionário." (o e-mail

cadastral do próprio funcionário pode ser o de acesso) · `409` `campos.ativo` "Este funcionário está inativo. Reative o

funcionário antes de ativar o acesso." · `422` `campos.email` "Informe o e-mail de acesso." / "E-mail em

formato inválido" · `422` `campos.perfil` "Informe o perfil de acesso." (ou valor fora da lista,

ver "Valores de enum") · `422` `campos.ativo` "Informe se o acesso está ativo.".

### Redefinir a senha: `PUT /api/funcionarios/{id}/acesso/senha`
Para quando o funcionário esqueceu a senha: admin ou gerente define uma nova, sem precisar da

atual. Corpo `{nova_senha}` (6 a 72 caracteres). `204` sem corpo; a senha é guardada como hash

BCrypt e as sessões abertas com a senha antiga são encerradas.

Erros: `404` (funcionário inexistente ou sem acesso, mesmas mensagens acima) · `403` em conta de

administrador quando quem pede é gerente · `422` `campos.nova_senha` "A nova senha deve ter pelo

menos 6 caracteres." · `409` "Para trocar a própria senha, use a opção de alterar senha da sua

conta." quando o alvo é a conta de quem está logado (a própria senha se troca em

`PUT /api/auth/senha`, que confere a senha atual).

## Vendas
### `GET /api/vendas`
| Param | Efeito |
|---|---|
| `de`, `ate` | Intervalo de `data_venda`, inclusivo |

Ordem: mais recente primeiro, desempate por id decrescente (`VendaService.java`, método `listar`; `VendaRepository.java`).

**Escopo por perfil:** vendedor logado recebe só as próprias vendas; admin e gerente recebem todas.

O vínculo usado é `vendas.vendedor_id` (FK para `funcionarios`), nunca o nome: homônimos são pessoas

diferentes e renomear um funcionário não muda o que ele enxerga. Toda venda

tem `vendedor_id` (NOT NULL desde a V11). Conta de vendedor sem funcionário

vinculado recebe `403` no detalhe **antes de qualquer consulta**, para que id existente e id

inexistente respondam igual e não dê para descobrir quais vendas existem.

Cada item precisa trazer veículo e cliente embutidos — a tela mostra marca, modelo, ano,

placa, preço de tabela e nome do cliente (`vendas-page.tsx:181`):

```json

{ "id": 3, "data_venda": "2026-09-07", "vendedor_id": 2, "vendedor": "Alan Ferreira", "valor_venda": 129900.00,

  "forma_pagamento": "financiamento", "financiamento_id": 4, "consorcio_id": null,

  "veiculo": { "id": 1, "marca": "Honda", "modelo": "Civic EXL", "ano": 2021, "placa": "RKA2B31", "preco": 129900.00 },

  "cliente": { "id": 2, "nome": "Rodrigo Pacheco Lima" },

  "diferenca": 0.00, "criado_em": "2026-09-07" }

```

`vendedor_id` e `vendedor` são o id e o nome do funcionário vinculado (renomear o funcionário

reflete nas vendas dele). É o id que identifica a pessoa: dois vendedores podem ter o mesmo nome.

`diferenca` = `valor_venda` − `preco` de tabela: **negativo é desconto**, positivo é ágio e zero é

venda no preço de tabela. A tela de Vendas usa o sinal para rotular "Desconto" ou "Acima da tabela".

### `GET /api/vendas/{id}`
Devolve a venda ou `404`, com os campos do item da listagem e mais `financiamento` (objeto no

formato do `GET /api/financiamentos`) e `consorcio` (formato do `GET /api/consorcios`), `null`

quando a forma de pagamento não os usa — é o que o `venda-detalhes-sheet` exibe.

**O mesmo escopo da listagem vale aqui:** vendedor pedindo a venda de

outro recebe `403` (e não `404`, que mentiria sobre a venda não existir):

```json

{ "erro": "Você não tem permissão para acessar uma venda de outro vendedor." }

```

Admin e gerente leem qualquer venda.

### `POST /api/vendas` — endpoint transacional
Implementação: `VendaService.java`, método `registrar`. Todos os perfis; o vendedor logado registra sempre

em nome próprio. Corpo:

```json

{ "veiculo_id": 1, "cliente_id": 2, "vendedor_id": 2, "valor_venda": 129900.00,

  "data_venda": "2026-09-07", "forma_pagamento": "financiamento", "financiamento_id": 4, "consorcio_id": null }

```

- **Cliente:** `cliente_id` (cadastrado) **ou** `cliente: { nome, cpf, telefone, email }` (cadastro

  rápido), exatamente um → senão `422` `campos.cliente_id`. O cliente novo passa pelas mesmas

  validações do `POST /api/clientes` (`422` `campos["cliente.cpf"]` etc.; `409` `campos.cpf` para CPF

  já cadastrado) e é criado **na mesma transação**: se a venda falhar, ele não fica órfão.

- **`forma_pagamento`:** `avista` | `financiamento` | `consorcio`. `financiamento_id` só com

  financiamento, `consorcio_id` só com consórcio.

Executa **em uma transação** (`VendaService.java`, métodos `registrar` e `gravar`) — qualquer erro desfaz tudo:

1. Cliente novo (quando veio embutido)

2. A venda (com `vendedor_id`, `forma_pagamento`, `financiamento_id`, `consorcio_id`)

3. Veículo → `vendido`

4. Financiamento: vendedor do contrato = vendedor da venda quando vazio; status `ativo`

5. Consórcio: `veiculo_id` da cota = veículo da venda; status `encerrado`

6. Lançamento **entrada**: categoria `venda`, "Venda {marca} {modelo}", valor = `valor_venda`,

   data = `data_venda`, `pago`, forma `financiamento` | `consorcio` | `pix` (à vista = pix)

7. Lançamento **saída**: categoria `comissao`, "Comissão {vendedor} · {marca} {modelo}", valor =

   `valor_venda` × comissão % do vendedor (2 casas), `pendente`, com o vendedor. Vence no

   **dia de pagamento das Configurações** (`financeiro.dia_pagamento_comissao`) do mês da venda —

   ou no último dia, se o mês for mais curto; `31` = sempre o último dia, que é o padrão (a

   decisão do P.O. de 18/09). Venda feita depois desse dia: vence no mesmo dia do mês seguinte (a

   comissão não nasce vencida). Vendedor com 0 % não gera comissão (não há o que pagar).

Resposta `201` em envelope, com os KPIs já recalculados (mesmo escopo do `GET /api/indicadores`):

```json

{ "venda": { "...": "formato do GET /api/vendas/{id}" },

  "indicadores": { "...": "formato do GET /api/indicadores" } }

```

Regras e erros, na ordem do front (a primeira que falhar é a devolvida):

| Regra | Resposta |
|---|---|
| Veículo inexistente | `404` "Veículo não encontrado." |
| Veículo já vendido | `409` "Este veículo já foi vendido." |
| Desconto fora da regra (abaixo) | `422` `campos.valor_venda` |
| Vendedor não é funcionário de cargo vendedor e ativo | `422` `campos.vendedor` "Selecione um vendedor ativo cadastrado." |
| Nome de vendedor com homônimo ativo | `422` `campos.vendedor` "Há mais de um vendedor ativo com este nome. Selecione pelo identificador." |
| Cliente inexistente | `404` "Cliente não encontrado." |
| Veículo com [reserva](#reservas) ativa de outro cliente (cliente novo também é "outro") | `409` "Este veículo está reservado para outro cliente até dd/MM/aaaa.", com a mesma frase em `campos.cliente_id`. Vendido ao cliente da reserva, a reserva vira `convertida`; reserva vencida não segura o carro (fica `expirada`). Vale também em `POST /api/vendas/com-financiamento` |
| À vista com financiamento ou consórcio | `422` `campos.forma_pagamento` "Venda à vista não deve possuir financiamento ou consórcio vinculado." |
| Financiamento sem id | `422` `campos.financiamento_id` "Selecione o financiamento utilizado na venda." |
| Financiamento inexistente | `404` "Financiamento não encontrado." |
| De outro cliente / outro veículo | `422` `campos.financiamento_id` "O financiamento selecionado pertence a outro cliente." / "...a outro veículo." |
| Vinculado a outro vendedor | `422` `campos.financiamento_id` "Este financiamento está vinculado a outro vendedor." |
| Nem aprovado nem aguardando a 1ª parcela | `422` `campos.financiamento_id` "O financiamento precisa estar aprovado ou aguardando a 1ª parcela para concluir a venda." A venda passa o contrato para `aguardando_primeira_parcela` |
| Valor do contrato ≠ valor da venda (tolerância 0,01) | `422` `campos.financiamento_id` "O valor do veículo no financiamento (R$ 100.000,00) deve ser igual ao valor negociado na venda (R$ 105.000,00)." — a mesma regra da venda com financiamento novo |
| Financiamento + consórcio | `422` `campos.consorcio_id` "Uma venda financiada não pode usar consórcio ao mesmo tempo." |
| Consórcio sem id | `422` `campos.consorcio_id` "Selecione a cota de consórcio utilizada na venda." |
| Consórcio inexistente | `404` "Consórcio não encontrado." |
| Cota de outro cliente | `422` `campos.consorcio_id` "A cota selecionada pertence a outro cliente." |
| Cota não contemplada | `422` `campos.consorcio_id` "Somente uma cota contemplada pode ser utilizada na venda." |
| Cota ligada a outro veículo | `422` `campos.consorcio_id` "Esta cota já está vinculada a outro veículo." |
| Carta menor que a venda | `422` `campos.consorcio_id` "O valor da carta de crédito é menor que o valor desta venda." |
| Cota com lance embutido e crédito líquido menor que a venda | `422` `campos.consorcio_id` "O crédito disponível da carta (R$ 90.000,00, já descontado o lance embutido) é menor que o valor desta venda." O que paga o veículo é o `credito_liquido` da cota (carta − lance embutido) |
| Consórcio + financiamento | `422` `campos.financiamento_id` "Uma venda por consórcio não pode usar financiamento ao mesmo tempo." |

Com cliente novo, qualquer financiamento ou cota existente é "de outro cliente". `valor_venda` > 0

com no máximo 2 casas (o servidor arredonda para 2 casas antes de validar e gravar) e `data_venda`

não futura são validados com os demais campos (`422`). "Futura" é em relação ao dia de hoje no fuso

da aplicação (`America/Sao_Paulo`), qualquer que seja o fuso do servidor.

**Limites da venda** (decisão do P.O., lidos das [Configurações](#configurações) a cada venda; valem

também em `POST /api/vendas/com-financiamento`), logo depois da regra de desconto:

| Regra | Configuração (inicial) | Erro |
|---|---|---|
| Valor da venda no máximo X % **acima** do preço do veículo | `comercial.venda_acrescimo_maximo` (**20%**) | `422` `campos.valor_venda` "O valor da venda pode ser no máximo 20,00% acima do preço do veículo (R$ 120.000,00)." |
| Data da venda de no máximo N dias **atrás** | `comercial.venda_dias_retroativos` (**30**) | `422` `campos.data_venda` "A data da venda pode ser de no máximo 30 dias atrás (a partir de dd/MM/aaaa)." |

**Quem fica como vendedor da venda:** se o usuário logado for **vendedor**, a venda sai sempre no

nome dele e o vendedor do corpo é ignorado (não precisa mandar) — senão daria para registrar no nome

de outra pessoa e transferir a comissão; se ele foi desligado, recebe o `422` de vendedor. Admin e

gerente escolhem o vendedor pelo corpo:

- **`vendedor_id`** (recomendado): o `id` de `GET /api/funcionarios/vendedores-ativos`. Identifica a

  pessoa mesmo entre homônimos e tem prioridade sobre o nome. Id que não é de vendedor ativo →

  `422` `campos.vendedor_id` "Selecione um vendedor ativo cadastrado.".

- **`vendedor`** (nome, aceito para compatibilidade): resolvido entre os vendedores ativos. Nome

  inexistente → `422` `campos.vendedor` "Selecione um vendedor ativo cadastrado."; nome de mais de um

  vendedor ativo → `422` `campos.vendedor` "Há mais de um vendedor ativo com este nome. Escolha o

  vendedor na lista (vendedor_id).".

- Nenhum dos dois → `422` `campos.vendedor` "O vendedor é obrigatório".

Vale igual no `POST /api/vendas/com-financiamento`, no `POST /api/financiamentos` e no

`POST`/`PUT /api/consorcios`. Conta de vendedor sem funcionário vinculado recebe `403` antes de

qualquer consulta:

```json

{ "erro": "Sua conta não está vinculada a um funcionário, então não é possível registrar vendas." }

```

**Regras de desconto** (`desconto = (preço de tabela − valor_venda) / preço`; venda acima da

tabela — ágio — é sempre livre):

- desconto só é permitido em venda **à vista** → senão `422` `campos.valor_venda`

  "Desconto é permitido somente em vendas à vista.";

- desconto limitado ao teto de `configuracoes.comercial.limite_desconto` → acima disso `422`

  `campos.valor_venda` "O desconto de {X}% ultrapassa o limite permitido de {teto}%." (percentual

  com 2 casas e vírgula). O teto é lido a cada venda; só o admin altera, e o `PUT /api/configuracoes`

  recusa valor acima de **10 %**, que é o máximo da regra de negócio.

> A validação de desconto é aplicada no servidor por `VendaService.java` (`validarDesconto`); o front apenas antecipa a validação para orientar o usuário.*

**Concorrência:** a venda trava a linha do veículo (e do contrato ou da cota usados) até o fim da

transação; duas vendas simultâneas do mesmo carro passam uma de cada vez e a segunda recebe o

`409`. As constraints `venda_unica_por_veiculo`, `venda_unica_por_financiamento`,

`venda_unica_por_consorcio` e `venda_forma_coerente` seguram o banco mesmo fora da API.

**Este é o endpoint que define a exigência de banco transacional.**

### `POST /api/vendas/com-financiamento`
Implementação: `VendaService.java`, método `registrarComFinanciamento`. Venda criando o financiamento

na hora. Todos os perfis; vendedor logado registra em nome próprio. Corpo:

```json

{ "veiculo_id": 1, "cliente_id": 2, "vendedor_id": 2, "valor_venda": 112000.00,

  "data_venda": "2026-09-07",

  "financiamento": { "banco_id": 1, "valor_veiculo": 112000.00, "entrada": 25000.00,

                     "parcelas": 48, "taxa_mensal": 0.0189, "inicio": "2026-10-05" } }

```

`cliente_id` ou `cliente`, como no `POST /api/vendas`. Cria o contrato com status `aguardando_primeira_parcela`

(`valor_financiado = valor_veiculo − entrada`; parcela pela Tabela Price, 2 casas; total = parcela ×

n) e a venda com `forma_pagamento = financiamento`; depois grava igual ao `POST /api/vendas`

(veículo vendido, entrada com forma `financiamento` e comissão). Tudo numa transação; resposta

`201 { venda, indicadores }`.

Regras extras (na ordem do front; erros de campo em `campos["financiamento.\<campo>"]`):

venda financiada não aceita desconto (`422` `campos.valor_venda`) · "Cliente não encontrado." (`404`)

· "Selecione o banco parceiro." / banco inexistente, de outro tipo ou inativo (ver [Instituições parceiras](#instituições-parceiras)), em `campos["financiamento.banco_id"]` · "Informe um valor de veículo válido." · "O valor do veículo

no financiamento deve ser igual ao valor negociado na venda." (tolerância R$ 0,01) · "A entrada deve

ser menor que o valor do veículo." · "Selecione uma quantidade de parcelas válida." (12, 24, 36, 48,

60 ou 72) · "A taxa mensal não pode ser negativa." · "Informe a data da primeira parcela." · a

primeira parcela segue a [regra do contrato](#financiamentos), em `campos["financiamento.inicio"]` · `409`

"Este veículo já possui um financiamento ativo.".

## Reservas
Reserva de veículo (decisões do P.O. de 05/11/2026, migration `V17`): o cliente segura o carro por

alguns dias com um sinal; enquanto a reserva vale, só ele pode comprar. Todos os perfis logados

acessam; **vendedor** reserva sempre em nome próprio (o vendedor do corpo é ignorado, como na venda) e

só vê e cancela as próprias reservas (a de outro → `403`); **gerente e admin**, todas. Conta de vendedor

sem funcionário vinculado não reserva (`403`) e lista vazio.

| Método | Rota | Notas |
|---|---|---|
| `GET` | `/api/reservas` | Filtros opcionais `status`, `vendedor_id`, `veiculo_id` |
| `POST` | `/api/reservas` | `201` com a reserva; o veículo passa para `reservado` |
| `POST` | `/api/reservas/{id}/cancelar` | Corpo opcional `{ "motivo": "..." }`; o veículo volta para `disponivel` |
| `GET` | `/api/veiculos/{id}/reserva` | Reserva ativa do veículo |

**Situações** (`status`): `ativa` (segura o veículo), `convertida` (virou venda), `cancelada` e

`expirada` (passou de `valida_ate`). Só a ativa muda; as outras são finais. No máximo uma ativa por

veículo (índice único parcial no banco).

```json

{ "id": 3, "status": "ativa", "valida_ate": "2026-11-23", "dias_restantes": 7, "valor_sinal": 5000.00,

  "motivo_cancelamento": null, "vendedor_id": 1, "vendedor": "Patrícia Gomes",

  "veiculo": { "id": 2, "marca": "Toyota", "modelo": "Corolla XEi", "ano": 2020, "placa": "PQT7C09", "preco": 118500.00 },

  "cliente": { "id": 5, "nome": "Letícia Barbosa Faria" }, "criado_em": "2026-11-16" }

```

`valida_ate` é o último dia em que a reserva vale (inclusive). `dias_restantes` só vem na ativa

(`0` = vence hoje; nas demais é `null`).

### `POST /api/reservas`
Corpo: `veiculo_id`, `cliente_id`, `valor_sinal`, `vendedor_id` (ou `vendedor`, o nome; regras do

vendedor iguais às da venda) e `valida_ate` opcional (ausente = hoje + `comercial.prazo_reserva_dias`,

inicial **7**). Regras, na ordem:

| Regra | Resposta |
|---|---|
| `veiculo_id` / `cliente_id` ausentes | `422` `campos.veiculo_id` "O veículo é obrigatório" / `campos.cliente_id` "O cliente é obrigatório" |
| Sinal ausente | `422` `campos.valor_sinal` "Informe o valor do sinal." |
| Sinal zero ou negativo | `422` `campos.valor_sinal` "O sinal deve ser maior que zero." |
| Veículo inexistente | `404` "Veículo não encontrado." |
| Veículo vendido | `409` "Este veículo já foi vendido." |
| Veículo com reserva ativa | `409` "Este veículo já está reservado até dd/MM/aaaa." |
| Veículo que não está `disponivel` | `409` "Só é possível reservar um veículo disponível." |
| Cliente inexistente | `404` "Cliente não encontrado." |
| Vendedor (admin/gerente sem `vendedor_id` nem nome, ou que não é vendedor ativo) | `422` `campos.vendedor` |
| Sinal acima do preço do veículo | `422` `campos.valor_sinal` "O sinal não pode passar do preço do veículo (R$ 100.000,00)." |
| `valida_ate` no passado | `422` `campos.valida_ate` "A validade da reserva não pode estar no passado." |
| `valida_ate` além do prazo | `422` `campos.valida_ate` "A reserva pode valer no máximo 7 dias (até dd/MM/aaaa)." |

O veículo fica travado durante a reserva, como no registro de venda: duas reservas (ou uma reserva e

uma venda) do mesmo carro passam uma de cada vez.

### `GET /api/reservas`
Mais recentes primeiro. `status` filtra pela situação (`ativa` \| `convertida` \| `cancelada` \|

`expirada`; outro valor → `400`), `vendedor_id` pelo vendedor (para o vendedor logado é ignorado: ele

vê só as próprias) e `veiculo_id` pelo veículo.

### `POST /api/reservas/{id}/cancelar`
Só a ativa: `200` com a reserva `cancelada` (e o `motivo_cancelamento`, até 200 caracteres; mais que

isso → `422` `campos.motivo`). Já encerrada → `409` "Esta reserva já foi cancelada." / "Esta reserva já

virou venda e não pode ser cancelada." / "Esta reserva já expirou.". Inexistente → `404` "Reserva não

encontrada.". Vendedor cancelando a de outro → `403`.

### `GET /api/veiculos/{id}/reserva`
`200` com a reserva ativa do veículo. `404` "Veículo não encontrado." ou "Este veículo não tem reserva

ativa.". Reserva de outro vendedor, para o vendedor logado → `403`.

### Expiração
Reserva com `valida_ate` no passado expira sozinha (fica `expirada` e o veículo volta para

`disponivel`): por uma rotina diária às 00h05 de Brasília (que também roda quando a aplicação sobe) e

pela conferência na leitura, em `GET /api/reservas`, `GET /api/veiculos/{id}/reserva`, nas leituras de

veículo (`GET /api/veiculos`, `GET /api/veiculos/{id}`, `GET /api/veiculos/vendaveis`), em

`GET /api/indicadores` e em toda operação que confere a reserva do veículo (nova reserva, venda,

edição e exclusão do veículo). Assim nenhuma tela mostra como `reservado` um carro de reserva vencida.

### O que a reserva muda em outras rotas
- `POST`/`PUT /api/veiculos`: `reservado` não se põe à mão (`422`); com a reserva ativa, o status não

  sai do `reservado` (`409`). `DELETE` com reserva ativa → `409`. Ver [Veículos](#veículos).

- `POST /api/vendas` e `/com-financiamento`: veículo reservado só para o cliente da reserva (`409`); a

  venda converte a reserva. Ver [Vendas](#vendas).

- Legado: a `V17` devolveu para `disponivel` os veículos que estavam `reservado` sem dados de reserva.

O sinal **não** entra no caixa (`lancamentos`): o caixa recebe o valor inteiro da venda quando ela é

registrada.

## Indicadores e séries
| Rota | Devolve | Origem |
|---|---|---|
| `GET /api/indicadores` | Os 8 números da visão geral, incluindo mês anterior | `IndicadorService.java` (`indicadores`) |
| `GET /api/indicadores/faturamento-mensal?meses=6` | Série com mês, rótulo, faturamento e nº de vendas. `meses` entre 1 e 36 (padrão 6); fora da faixa → `400` | `IndicadorService.java` (série mensal) |
| `GET /api/indicadores/estoque-por-marca` | Marca, quantidade e valor, ordenado por valor | `IndicadorService.java` (estoque por marca) |

```json

// GET /api/indicadores

{ "veiculos_em_estoque": 11, "disponiveis": 9, "reservados": 2,

  "valor_estoque": 1136700.00,

  "vendas_no_mes": 2, "vendas_mes_anterior": 1,

  "faturamento_mes": 226500.00, "faturamento_mes_anterior": 101900.00 }

```

Meses sem movimento precisam aparecer na série com zero, não sumir.

## Relatórios
### `GET /api/relatorios?de=&ate=`
Admin e gerente (vendedor → `403`). Origem: `relatorios-page.tsx:150-330`. `de` e `ate` são

opcionais, inclusivos e no formato `yyyy-mm-dd` (fora do formato → `400`); sem os dois, todo o

período. O período filtra `data_venda` das vendas; o estoque é sempre o atual.

- `ticket_medio` = `faturamento / vendas` em 2 casas; `0` sem venda no período.

- `veiculos_em_estoque` e `valor_estoque`: veículos com status ≠ `vendido`, sem período.

- `ranking`: **todos** os funcionários de cargo `vendedor` (ativos ou não, inclusive com 0

  venda), casados com a venda por `vendedor_id` (nunca pelo nome), ordem `total` desc e nome no

  empate. `comissao` é o % cadastrado no funcionário. A tela mostra os 5 primeiros.

- `por_pagamento`: sempre as 3 formas, nesta ordem, mesmo com 0. A "forma mais usada" a tela

  deriva daqui.

- Venda registrada para funcionário de outro cargo entra nos totais, mas em nenhuma linha do ranking.

```json

// GET /api/relatorios?de=2026-09-01&ate=2026-09-30

{ "vendas": 2, "faturamento": 226500.00, "ticket_medio": 113250.00,

  "veiculos_em_estoque": 11, "valor_estoque": 1091800.00,

  "ranking": [

    { "vendedor_id": 1, "nome": "Patrícia Gomes", "quantidade": 2, "total": 226500.00, "comissao": 1.50 },

    { "vendedor_id": 2, "nome": "Alan Ferreira",  "quantidade": 0, "total": 0, "comissao": 1.80 }

  ],

  "por_pagamento": [

    { "forma": "avista", "quantidade": 1 },

    { "forma": "financiamento", "quantidade": 1 },

    { "forma": "consorcio", "quantidade": 0 }

  ] }

```

## Configurações
Registro **único** da concessionária (dados cadastrais + parâmetros comerciais/financeiros),

agrupado como a tela consome (`configuracoes-page.tsx`):

| Método | Rota | Notas |
|---|---|---|
| `GET` | `/api/configuracoes` | Todos os perfis logados |
| `PUT` | `/api/configuracoes` | **Só admin** (403 p/ gerente e vendedor); corpo completo (os limites novos e o bloco `consorcio` são opcionais: ausentes, mantêm o valor atual); `200` com o salvo; `422` por campo. `comercial.limite_desconto` aceita no máximo **10,00** — acima disso `422` "O limite de desconto não pode passar de 10%". `comercial.comissao_padrao` não passa de `comercial.comissao_maxima` e `consorcio.lance_fixo_minimo` não passa do máximo (`422`) |

```json

{

  "concessionaria": { "nome": "Concessionária Central", "cnpj": null, "telefone": null, "email": null, "cidade": null, "uf": null },

  "comercial": { "comissao_padrao": 1.50, "limite_desconto": 10.00, "comissao_maxima": 10.00,

                 "venda_dias_retroativos": 30, "venda_acrescimo_maximo": 20.00, "prazo_reserva_dias": 7 },

  "financeiro": { "dia_pagamento_comissao": 31, "prazo_primeira_parcela": 30, "desconto_primeira_parcela": 5.00 },

  "consorcio": { "lance_fixo_minimo": 20.00, "lance_fixo_maximo": 30.00, "lance_embutido_maximo": 30.00,
                 "desconto_primeira_parcela": 5.00 }

}

```

`comissao_padrao`/`limite_desconto` em % (número, 2 casas). `limite_desconto` é o teto usado pelo

`POST /api/vendas` (card D1). Semente inicial com esses valores. O que cada um faz:

- `comercial.comissao_padrao`: comissão com que um vendedor nasce quando o cadastro do funcionário

  não informa a dele (antes nascia com 0%). Quem já era vendedor e é editado sem comissão mantém a

  que tinha.

- `financeiro.dia_pagamento_comissao` (1 a 31): dia em que vence a comissão gerada pela venda (ver

  "Venda completa", item 7). Padrão `31` = último dia do mês (migration `V16`; a linha que ninguém

  editou pela tela passou de 30 para 31, para o comportamento continuar o da decisão do P.O.).

- `financeiro.prazo_primeira_parcela`: prazo máximo, em dias, da primeira parcela do financiamento.

**Limites das decisões do P.O.** (migration `V13`, valores iniciais da decisão; o admin muda pelo `PUT`):

| Campo | Inicial | Onde vale |
|---|---|---|
| `comercial.comissao_maxima` (%) | 10,00 | Teto da `comissao` do funcionário vendedor |
| `comercial.venda_dias_retroativos` (dias, 0–365) | 30 | Quantos dias atrás a `data_venda` pode estar |
| `comercial.venda_acrescimo_maximo` (%) | 20,00 | Quanto o `valor_venda` pode passar do preço do veículo |
| `comercial.prazo_reserva_dias` (dias, 1–30) | 7 | Validade da [reserva](#reservas): padrão quando o cadastro não informa `valida_ate` e teto quando informa (decisão do P.O. de 05/11/2026, migration `V17`) |
| `financeiro.prazo_primeira_parcela` (dias, 1–365) | 30 | Primeira parcela do financiamento: depois de hoje e até este prazo. Card #129: mínimo de 1 dia autorizado pelo P.O.; PUT com zero retorna 422 |
| `consorcio.lance_fixo_minimo` / `lance_fixo_maximo` (%) | 20,00 / 30,00 | Faixa que limita o percentual de lance fixo do grupo |
| `consorcio.lance_embutido_maximo` (%) | 30,00 | Teto do lance embutido (vale o menor entre este e o do grupo) |
| `financeiro.desconto_primeira_parcela` (%, 0–10) | 5,00 | Desconto na 1ª parcela do financiamento, custeado pela loja; gravado no contrato na criação (migration `V18`; percentual e teto a confirmar com o P.O.). Opcional no `PUT`; fora da faixa → `422` "O desconto da 1ª parcela do financiamento deve ficar entre 0% e 10%" |
| `consorcio.desconto_primeira_parcela` (%, 0–10) | 5,00 | O mesmo para a 1ª parcela da cota de consórcio |

A admissão mínima (01/01/1950) e a quilometragem máxima (9.999.999 km) continuam fixas no código: são

proteção contra erro de digitação, não regra de negócio, e não foram para as Configurações.

## Financeiro (Gestão Financeira)
Card C1 (implementado). Todas as rotas exigem **admin ou gerente** (matriz do B3). `data` é

derivada: **`pago_em` quando pago, senão `vencimento`** (o back guarda os dois separados). Ao

criar/editar, `data` vira `vencimento` (pendente) ou `pago_em` (pago). Cada lançamento traz o

vendedor por id e por nome (`vendedor_id`, `vendedor`), nulos quando não há vendedor (lançamento

manual).

### Lançamentos
| Método | Rota | Notas |
|---|---|---|
| `GET` | `/api/lancamentos` | Params: `de`, `ate` (sobre `data`), `tipo`, `categoria`, `status` (`pago`\|`pendente`\|`atrasado`), `busca` (descrição + rótulo da categoria + vendedor, sem diferenciar maiúsculas). Ordem: `data` desc, id desc |
| `POST` | `/api/lancamentos` | Lançamento manual. Corpo `{tipo, categoria, descricao, valor, data, status, forma, veiculo_id}`. `data` a partir de 01/01/2000 (`422` "A data deve ser a partir de 01/01/2000."); lançamento `pago` não pode ter data futura (`422` "Um lançamento pago não pode ter data futura.") — pendente pode. `veiculo_id` inexistente → `404` "Veículo não encontrado.". `venda_id`/`vendedor` sempre nulos |
| `PUT` | `/api/lancamentos/{id}` | Mesmo corpo. Se `venda_id` != null, aplica **só** `status`, `forma` e `data` — com as mesmas regras de situação e data do manual (pago sem forma → `422`). `404` · `422` |
| `PATCH` | `/api/lancamentos/{id}/quitar` | Corpo `{ "forma": "pix" }`; `status`=pago e `pago_em`=**hoje** (o dia em que o dinheiro saiu ou entrou, vencido ou não; o vencimento não muda). `404` · `409` "Este lançamento já está pago." · `422` `campos.forma` |
| `DELETE` | `/api/lancamentos/{id}` | `204`; `404` "Lançamento não encontrado."; `409` "Este lançamento foi gerado por uma venda. Para removê-lo, a venda precisaria ser cancelada." quando `venda_id` != null |

Item: `{id, tipo, categoria, descricao, valor, data, status, forma, venda_id, veiculo_id, vendedor_id, vendedor}`.

`tipo` ∈ (`entrada`\|`saida`); `categoria` compatível com o tipo (entrada: `venda`, `oficina`,

`financiamento`, `outros`; saída: `compra_veiculo`, `comissao`, `despesa_fixa`, `oficina`,

`marketing`, `impostos`, `outros`, `subsidio`) — senão `422` `campos.categoria`. `subsidio` ("Subsídio da 1ª
parcela") é a saída que a loja lança ao confirmar a 1ª parcela com desconto (ver [Financiamentos](#financiamentos)). `forma` obrigatória quando

pago (`422` `campos.forma` "Informe como foi pago.") e gravada nula quando pendente.

`422`: `campos.descricao` "Descreva o lançamento." / "A descrição deve ter pelo menos uma letra" (não aceita só números ou

símbolos; "IPVA 2026" passa) · `campos.valor` "Informe o valor." /

"O valor deve ser maior que zero." · `campos.data` "Informe a data.". `status=atrasado` é

derivado: pendente com `data` (= vencimento) anterior a hoje.

### Resumo e séries
| Rota | Devolve |
|---|---|
| `GET /api/financeiro/resumo?de=&ate=` | `{entradas, saidas, saldo, a_receber, a_pagar, atrasados, pendentes, previsto_entradas, previsto_saidas}`. **Assimetria proposital:** `entradas`/`saidas`/`saldo` e `previsto\_*` olham os **pagos do período** (previsto = pagos + pendentes do período); `a_receber`/`a_pagar`/`atrasados`/`pendentes` olham **todos os pendentes** (ignoram o período) |
| `GET /api/financeiro/fluxo-mensal?meses=6` | Últimos N meses até o atual (mês sem movimento incluído), só **pagos**. `meses` de 1 a 36 (fora disso, `400` "O parâmetro 'meses' deve estar entre 1 e 36"). Item `{mes, rotulo, entradas, saidas, saldo, acumulado}`; `acumulado` = soma corrida desde o 1º mês |
| `GET /api/financeiro/saidas-por-categoria?de=&ate=` | Só saídas **pagas** do período, somadas por categoria, `{categoria, valor}`, valor desc |

### Comissões
Card C2 (implementado). **Admin e gerente** (matriz do B3). Lê os lançamentos de categoria

`comissao` — gerados por venda, com `vendedor_id`/`venda_id` — sem tabela própria.

| Método | Rota | Notas |
|---|---|---|
| `GET` | `/api/comissoes?de=&ate=` | Comissões do período (sobre `data`) agrupadas **pelo `vendedor_id`** (`"—"` e `vendedor_id: null` quando não há vendedor), ordem `gerada` desc. Item `{vendedor_id, vendedor, vendas, faturamento, gerada, paga, pendente, itens}`. Dois vendedores com o mesmo nome aparecem em grupos separados |
| `POST` | `/api/comissoes/pagar` | Corpo `{ "vendedor_id": 2, "forma": "pix" }`. Numa transação, **todas** as comissões pendentes daquele vendedor (qualquer período) viram pagas com a forma e `pago_em` = hoje. `200 { "total_pago": 1800.00 }` — `0.00` se não havia pendente. O nome (`"vendedor": "Alan Ferreira"`) ainda é aceito no lugar do id quando é de um vendedor só; com homônimos → `422` `campos.vendedor` "Há mais de um vendedor com este nome. Informe o vendedor_id de quem vai receber.", e nada é pago. `422` `campos.vendedor` "Informe o vendedor." (sem id nem nome) · `campos.forma` "Informe como foi pago." (ou forma fora da lista) |

`vendas` = quantidade de lançamentos de comissão; `faturamento` = soma do `valor_venda` das vendas

ligadas; `gerada` = soma de todos; `paga`/`pendente` por status; `itens` no formato do

`GET /api/lancamentos` (ordem `data` desc). O pagamento trava as linhas (`FOR UPDATE`): duas

chamadas simultâneas não pagam nem somam a mesma comissão duas vezes.

### Instituições parceiras
Card das instituições parceiras (revisão com o professor, nov/2026; migration `V18`). Quem financia é o

**banco** e quem administra o consórcio é a **administradora**; a loja intermedia e acompanha o contrato

ou a cota **só até a 1ª parcela**. Parceiro não se exclui: quem deixa de trabalhar com a loja fica

inativo e não entra em contrato nem cota nova.

| Método | Rota | Quem | Notas |
|---|---|---|---|
| `GET` | `/api/parceiros` | todos | Filtros opcionais `tipo` (`banco`\|`administradora`; outro valor → `400`) e `ativo` (`true`\|`false`). Ordem por nome |
| `GET` | `/api/parceiros/{id}` | todos | `404` "Parceiro não encontrado." |
| `POST` | `/api/parceiros` | **só admin** | `201`. Corpo `{nome, tipo, cnpj, ativo}`; `ativo` ausente = `true` |
| `PUT` | `/api/parceiros/{id}` | **só admin** | Mesmo corpo. Inativar sempre pode; mudar o `tipo` de parceiro já usado em contrato, cota ou grupo → `409` `campos.tipo` "Este parceiro já está em uso e não pode mudar de tipo." |

```json

{ "id": 1, "nome": "Banco Horizonte", "tipo": "banco", "cnpj": "11222333000181", "ativo": true }

```

Regras: `nome` obrigatório (até 80) e único por tipo, sem diferenciar maiúsculas → `409` `campos.nome`

"Já existe um banco parceiro com este nome." / "Já existe uma administradora parceira com este nome.";

`tipo` obrigatório (`422`); `cnpj` opcional, com ou sem máscara, gravado só com os 14 caracteres (12

letras ou números e 2 dígitos: aceita o CNPJ alfanumérico da Receita) → fora disso `422` `campos.cnpj`

"CNPJ inválido: informe os 14 caracteres (ex.: 12.345.678/0001-90)."; repetido → `409` `campos.cnpj`

"Já existe um parceiro com este CNPJ.". O dígito verificador do CNPJ fica para o card do CNPJ.

**Parceiro em contrato ou cota novos** (financiamento, venda com financiamento, cota de consórcio):

precisa existir, ser do tipo certo e estar ativo → `422` no campo de quem usa ("Selecione o banco

parceiro." · "Selecione um banco parceiro cadastrado." · "O banco X está inativo e não pode ser usado

em contratos novos." · "A administradora X está inativa e não pode ser usada em cotas novas.").

### Financiamentos
Card C3, revisto pelo card das instituições parceiras (`V18`). Contrato de financiamento de um **banco

parceiro**, pela **Tabela Price**: `valor_parcela` e `valor_total_financiamento` são **sempre calculados

no servidor** (nunca aceitos do cliente) — parcela = P·i / (1 − (1+i)^−n) (taxa 0 → P/n) com 2 casas;

total = parcela × n. A loja acompanha o contrato **só até a 1ª parcela**: depois dela a dívida é entre o

cliente e o banco. Não há mais pagamento parcela a parcela nem status `quitado`.

**Situações** (`status`): `em_analise` → `aprovado` → `aguardando_primeira_parcela` →

`primeira_parcela_paga` (final), ou `cancelado` (final).

| Método | Rota | Quem | Notas |
|---|---|---|---|
| `GET` | `/api/financiamentos` | todos, **filtra vendedor** | `inicio` desc, id desc. Vendedor vê só os contratos dele (por `vendedor_id`). Filtro opcional `em_atraso` (`true`\|`false`) |
| `POST` | `/api/financiamentos` | todos, **força vendedor** | Cadastra o contrato (`201`). Vendedor logado registra sempre em nome próprio |
| `POST` | `/api/financiamentos/{id}/primeira-parcela` | admin, gerente | Confirma a 1ª parcela. Corpo `{data_pagamento}`. Só contrato `aguardando_primeira_parcela`: em análise ou aprovado → `409` "Só contratos aguardando a 1ª parcela podem ter a 1ª parcela confirmada."; já confirmado → `409` "A 1ª parcela deste contrato já foi confirmada e ele não muda mais de status."; cancelado → `409` "Este contrato foi cancelado e não muda mais de status.". `data_pagamento` obrigatória, não futura e não anterior ao cadastro do contrato (`422` `campos.data_pagamento`) |
| `PATCH` | `/api/financiamentos/{id}/status` | admin, gerente | Corpo `{status}` (`em_analise`\|`aprovado`\|`aguardando_primeira_parcela`\|`cancelado`). `primeira_parcela_paga` → `422` (só pela confirmação); contrato com a 1ª parcela confirmada ou cancelado → `409` · cancelar o contrato que pagou uma venda → `409` "Este contrato pagou uma venda e não pode ser cancelado." · contrato que pagou uma venda não volta para `em_analise` nem `aprovado` → `409` "Este contrato pagou uma venda e não volta para em análise nem para aprovado." |
| `POST` | `/api/financiamentos/simular` | todos | Não grava. Mesmas contas de `lib/financeiro.ts#simular`, mais a 1ª parcela com desconto |

`PATCH /api/financiamentos/{id}/parcela` **saiu** (`V18`).

Corpo do `POST`: `{cliente_id, veiculo_id, vendedor, banco_id, valor_veiculo, entrada, valor_financiado,

parcelas, taxa_mensal, inicio, status}`. `banco_id` é um banco parceiro ativo (`GET

/api/parceiros?tipo=banco&ativo=true`): ausente → `422` `campos.banco_id` "Selecione o banco parceiro.";

inexistente ou administradora → "Selecione um banco parceiro cadastrado."; inativo → "O banco X está

inativo e não pode ser usado em contratos novos.". `taxa_mensal` é **fração mensal** (`0.0189` = 1,89% a.m.).

`vendedor_id` ou `vendedor` (nome) escolhe o vendedor (admin/gerente, mesmas regras da venda), ou

nenhum dos dois para contrato sem vendedor. O vendedor logado registra sempre em nome próprio e

precisa ser **vendedor ativo**: conta de vendedor ligada a funcionário de outro cargo (ou inativo) →

`403` "Sua conta não é de um vendedor ativo, então não é possível registrar financiamentos em seu

nome.".

`status` inicial ∈ (`em_analise`\|`aprovado`\|`aguardando_primeira_parcela`), padrão `em_analise`; outro →

`422` "A situação inicial deve ser em análise, aprovado ou aguardando a 1ª parcela.". Regras (`422` no campo,

mensagens do front): "Informe um valor de veículo válido." · "A entrada deve ser menor que o valor

do veículo." · "O valor financiado deve ser maior que zero." · "O valor financiado deve corresponder

ao valor do veículo menos a entrada." (tolerância 0,01) · "Selecione uma quantidade de parcelas

válida." (12, 24, 36, 48, 60, 72) · "A taxa mensal não pode ser negativa." · "A taxa mensal deve ser

de no máximo 10% (0.10). Informe em fração: 1,89% a.m. = 0.0189." (teto contra digitar `1.89` querendo

dizer 1,89%; vale também na simulação e no contrato criado com a venda) · "O valor financiado é baixo

demais para esse número de parcelas." (a parcela arredondaria para R$ 0,00). `404` cliente/veículo ·

`409` "Este veículo já foi vendido." · `409` "Este veículo já possui um financiamento ativo." (existe

contrato não cancelado do veículo).

**Primeira parcela** (`inicio` = vencimento da 1ª parcela): depois de hoje e até o prazo das

[Configurações](#configurações) (`financeiro.prazo_primeira_parcela`, inicial **30 dias**), no `POST` do

contrato e no contrato criado com a venda → `422` `campos.inicio` "A data da primeira parcela deve ser

depois de hoje." ou "A primeira parcela deve ser em até 30 dias (até dd/MM/aaaa).".

**Desconto na 1ª parcela** (custeado pela loja): o percentual de `financeiro.desconto_primeira_parcela`

das Configurações (inicial **5%**) é gravado no contrato na criação e não muda se as Configurações

mudarem depois. Na confirmação, paga **até o vencimento** (inclusive) → vale o desconto (parcela ×

percentual, 2 casas) e a loja lança no caixa uma saída **pendente** "Subsídio da 1ª parcela · Financiamento

#id · banco · cliente", categoria `subsidio`, com vencimento no dia do pagamento (o gerente quita quando

acertar com o banco); paga **depois** do vencimento → sem desconto e sem lançamento.

**Atraso:** contrato `aguardando_primeira_parcela` com o vencimento (`inicio`) já passado vem com

`em_atraso: true` e `dias_em_atraso` (no próprio dia do vencimento ainda não há atraso).

```json

{ "id": 1, "cliente_id": 1, "veiculo_id": 3, "vendedor_id": 1, "vendedor": "Patrícia Gomes",

  "banco_id": 1, "banco": "Banco Horizonte",

  "valor_veiculo": 109500.00, "entrada": 25000.00, "valor_financiado": 84500.00, "parcelas": 48,

  "taxa_mensal": 0.018900, "valor_parcela": 2693.56, "valor_total_financiamento": 129290.88,

  "inicio": "2026-12-05", "status": "aguardando_primeira_parcela",

  "desconto_primeira_parcela": 5.00, "primeira_parcela_com_desconto": 2558.88,

  "primeira_parcela_paga_em": null, "primeira_parcela_desconto": null, "primeira_parcela_valor_pago": null,

  "em_atraso": false, "dias_em_atraso": 0,

  "veiculo": { "id": 3, "marca": "Volkswagen", "modelo": "Nivus Highline", "ano": 2022, "cor": "Branco", "placa": "SDF4J77" },

  "cliente": { "id": 1, "nome": "Marina Alves Ribeiro" } }

```

A resposta traz os campos do contrato conforme o contrato da API **e** `veiculo`/`cliente` embutidos

(formato do `FinanciamentoDTO` de `frontend/src/api/tipos.ts`). `vendedor_id` e `vendedor` são o id e o

nome do vendedor do contrato, ou `null` quando não há. Depois da confirmação, `primeira_parcela_paga_em`,

`primeira_parcela_desconto` (zero se pagou atrasado) e `primeira_parcela_valor_pago` dizem o que valeu.

Contratos convertidos do histórico pela `V18` não têm a data nem o desconto registrados (`null`); a

coluna antiga `parcelas_pagas` fica no banco como registro e não sai mais na API.

Simulação — corpo `{valor_veiculo, entrada, parcelas, taxa_mensal}`, mesmas validações (menos a do

financiado, que é derivado). Resposta no formato do `SimulacaoDTO` do front:

`{financiado, parcela, total, juros, cet_anual, desconto_primeira_parcela, primeira_parcela_com_desconto,

tabela: [{n, parcela, juros, amortizacao, saldo}]}` com **todas** as parcelas (a tela mostra as 5

primeiras); `cet_anual` ≈ (1+i)^12 − 1, em fração. `parcela` e `total` são os mesmos que o `POST

/api/financiamentos` grava em `valor_parcela` e `valor_total_financiamento` (parcela com 2 casas; total =

parcela × n); `juros` = total − financiado, nunca negativo. `desconto_primeira_parcela` é o percentual

atual das Configurações e `primeira_parcela_com_desconto` a 1ª parcela com ele.

### Consórcios
Card C4, revisto pelo card das instituições parceiras (`V18`). Cotas de consórcio em **grupos** (dado de
referência), cada grupo de uma **administradora parceira**; a loja acompanha a cota **só até a 1ª parcela**
(depois dela a cota segue com a administradora). Taxas, total e

parcela **não vêm do cliente**: as taxas são as do grupo (copiadas para a cota na adesão) e

`valor_total_plano` = carta + carta×adm% + carta×fundo% + carta×seguro%; `valor_parcela` =

total / parcelas (2 casas) — `calcularPlanoConsorcio` do front.

| Método | Rota | Quem | Notas |
|---|---|---|---|
| `GET` | `/api/consorcios/grupos` | todos | `{codigo, descricao, limite_carta, taxa_administracao, fundo_reserva, seguro, lance_fixo_percentual, lance_embutido_maximo, administradora_id, administradora, administradora_ativa}` (taxas e regras de lance em %; administradora `null` enquanto não vinculada), do menor limite ao maior |
| `PUT` | `/api/consorcios/grupos/{codigo}/administradora` | **só admin** | Corpo `{administradora_id}`: o grupo passa a ser desta administradora parceira ativa (`422` `campos.administradora_id` se ausente, inexistente, banco ou inativa; `404` "Grupo de consórcio não encontrado."). As cotas já feitas continuam com a administradora com que foram feitas |
| `GET` | `/api/consorcios` | todos, **filtra vendedor** | `data_adesao` desc, id desc. Vendedor vê só as cotas dele. Filtro opcional `em_atraso` (`true`\|`false`) |
| `POST` | `/api/consorcios` | todos, **força vendedor** | `201`. `numero_cota` sorteado (5 dígitos, único); `valor_lance` conforme o tipo de lance (ver "Lance", abaixo); `veiculo_id` nulo |
| `PUT` | `/api/consorcios/{id}` | todos, **força vendedor** | Mesmo corpo e regras; recalcula taxas/total/parcela e o lance; `numero_cota` e `veiculo_id` não mudam. Vendedor alterando cota de outro → `403`. Encerrada → `409` "Consórcios encerrados não podem ser alterados." |
| `POST` | `/api/consorcios/{id}/primeira-parcela` | admin, gerente | Confirma a 1ª parcela: corpo `{data_pagamento}`; a cota passa a `ativo`. Só cota `aguardando_primeira_parcela` (`409` "Só cotas aguardando a 1ª parcela podem ter a 1ª parcela confirmada." / "A 1ª parcela desta cota já foi confirmada."). `data_pagamento` obrigatória, não futura e não anterior à adesão (`422`) |
| `DELETE` | `/api/consorcios/{id}` | admin, gerente | `204` · `404` "Consórcio não encontrado." · `409` "Consórcios com a 1ª parcela confirmada não podem ser excluídos." (ativa, contemplada ou encerrada) |

Corpo: `{cliente_id, vendedor, grupo, valor_carta, parcelas, data_adesao, vencimento_primeira_parcela,

status, tipo_lance, valor_lance, percentual_lance}`. A **administradora** não vem mais no corpo (`V18`): é

a do grupo, que precisa estar vinculada e ativa na adesão ou quando a cota muda de grupo (`422`

`campos.grupo` "Este grupo ainda não tem administradora parceira. Peça ao administrador para vincular

uma." / "A administradora X está inativa e não pode ser usada em cotas novas."); na edição sem trocar de

grupo, a cota segue com a administradora com que foi feita.

**Situações** (`status`): `em_analise` → `aguardando_primeira_parcela` → `ativo` (1ª parcela confirmada) →

`contemplado` (informado pela administradora; continua liberando a venda por consórcio), ou `cancelado`;

`encerrado` é a cota usada numa venda (não se escolhe). Inicial ∈ (`em_analise`\|`aguardando_primeira_parcela`),

padrão `em_analise`. No `PUT`, antes da confirmação a cota circula entre `em_analise`,

`aguardando_primeira_parcela` e `cancelado` (`ativo` → `422` "A cota fica ativa pela confirmação da 1ª

parcela."; `contemplado` → `422` "Só a cota ativa, com a 1ª parcela confirmada, pode ser contemplada.");

depois dela a única mudança é `ativo` → `contemplado` (outra → `409` "Depois de confirmada a 1ª parcela, a

cota só muda de situação para contemplada.").

**Vencimento da 1ª parcela** (`vencimento_primeira_parcela`): opcional; ausente no cadastro = a data de

adesão; na edição fica o que estava (acompanhando a adesão, com a mesma distância em dias, se ela mudar).

Não pode ser anterior à adesão nem passar do prazo `financeiro.prazo_primeira_parcela` depois dela (`422`

`campos.vencimento_primeira_parcela`). Desconto, subsídio e atraso seguem as regras do financiamento, com

`consorcio.desconto_primeira_parcela` (inicial **5%**) e o vencimento da cota; o lançamento sai como

"Subsídio da 1ª parcela · Consórcio cota N · administradora · cliente".

`tipo_lance` ∈

(`sem_lance`\|`livre`\|`fixo`\|`embutido`), padrão `sem_lance`. `parcelas` ∈ 36, 48, 60, 72, 80, 100, 120.

`vendedor_id` ou `vendedor` (nome): um vendedor ativo (admin/gerente; obrigatório, mesmas regras da

venda) — na edição, o vendedor já ligado à cota continua valendo mesmo se foi desligado. O vendedor

logado é sempre ele mesmo e precisa ser **vendedor ativo** (`403` "Sua conta não é de um vendedor

ativo, então não é possível registrar consórcios em seu nome."). Regras (`422` no campo, mensagens da tela): "Selecione um cliente." · "Selecione um

vendedor." · "Selecione um grupo de consórcio." · "Informe o valor da

carta." · "O valor da carta ultrapassa o limite deste grupo." · "Informe a quantidade de parcelas." ·

"Informe a data de adesão." · "Informe o valor do lance.". `404` cliente.

**Adesão.** No cadastro (`POST`), `data_adesao` não pode ser anterior a hoje (fuso da aplicação) →

`422` `campos.data_adesao` "A data de adesão não pode ser anterior a hoje.". Na edição (`PUT`) a regra

não vale: cota antiga continua editável.

**Lance.** O percentual do lance fixo e o teto do lance embutido são regras **do grupo**

(`lance_fixo_percentual` e `lance_embutido_maximo`), como as taxas, **ajustadas pelas

[Configurações](#configurações)** (decisão do P.O.): o percentual do grupo vale dentro da faixa

`consorcio.lance_fixo_minimo`–`lance_fixo_maximo` (inicial **20% a 30%**; fora dela, a faixa limita), e o

teto do embutido é o **menor** entre o do grupo e `consorcio.lance_embutido_maximo` (inicial **30%**).

`GET /api/consorcios/grupos` já devolve os dois percentuais ajustados, que são os que o servidor aplica:

| `tipo_lance` | `valor_lance` | `credito_liquido` |
|---|---|---|
| `sem_lance` | Sempre `null` (o que vier no corpo é descartado) | = `valor_carta` |
| `livre` | Obrigatório, maior que zero e **no máximo o `valor_carta`** (acima → `422` `campos.valor_lance` "O lance livre não pode ser maior que o valor da carta (R$ 100.000,00)."); pago com recursos próprios, sem teto do grupo | = `valor_carta` |
| `fixo` | **Calculado pelo servidor**: carta × percentual, HALF_UP em duas casas. `percentual_lance` aceita até duas casas, é persistido e deve respeitar a faixa de Configurações (fora → `422 campos.percentual_lance`). Ausente na criação: usa e persiste padrão do grupo limitado à faixa. Ausente na edição: mantém o percentual persistido. Histórico sem percentual: tratamento abaixo. | = `valor_carta` |
| `embutido` | Obrigatório, maior que zero e no máximo `valor_carta` × `lance_embutido_maximo` (menor teto entre grupo e Configurações). Acima disso → `422` `campos.valor_lance` "O lance embutido deste grupo é de no máximo 30,00% da carta (R$ 36.000,00)." | `valor_carta` − `valor_lance` |

**Card #130 — carta mínima e histórico (V15).** Criação ou alteração efetiva de `valor_carta`

exige pelo menos R$ 10.000,00; abaixo → `422 campos.valor_carta`: "O valor mínimo da carta é

R$ 10.000,00 para novas cotas ou alteração do valor." Comparação monetária, não de escala:

8000 e 8000.00 são o mesmo valor. Cotas históricas abaixo do mínimo podem manter a carta

em edição, status e cancelamento, sujeitas às demais regras existentes.

`percentual_lance` da resposta lê a coluna persistida, nunca a divisão do lance arredondado

pela carta. `null` em fixo significa **original desconhecido**, não zero nem padrão do grupo.

V15 adiciona coluna nullable sem backfill. No histórico fixo com percentual ausente no PUT,

mesma carta, mesmo grupo e lance ausente ou igual ao registrado preservam o valor monetário.

Alterar carta/grupo/lance nesse fluxo sem informar percentual retorna `422 campos.percentual_lance`

com orientação contextual. Informar explicitamente percentual válido autoriza recalcular o lance

e persiste esse percentual. Sair da modalidade fixa limpa o percentual. Nenhum histórico é

ajustado automaticamente. Consulte `docs/migration-v15-percentual-lance.md`.

PUT com carta, grupo e quantidade de parcelas inalterados preserva taxas, `valor_total_plano`

e `valor_parcela` persistidos. Status/cancelamento não reaplicam taxas atuais sobre o histórico.

Alterar carta/grupo/parcelas continua recalculando o plano no servidor.

O lance embutido sai da própria carta, então reduz o crédito que sobra para a compra:

`credito_liquido` é o valor que a venda por consórcio confere contra o valor do veículo. Total e

parcela do plano continuam calculados sobre a carta cheia. Exemplo (grupo com fixo de 25% e teto de

30%, carta de R$ 120.000): lance fixo = R$ 30.000; lance embutido de até R$ 36.000; com R$ 30.000

embutidos, `credito_liquido` = R$ 90.000.

```json

{ "id": 1, "numero_cota": 18427, "cliente_id": 5, "vendedor_id": 3, "vendedor": "Beatriz Ramos",

  "administradora_id": 5, "administradora": "Consórcio Aurora", "grupo": "GRP-2026-02", "valor_carta": 120000.00,

  "taxa_administracao": 17.00, "fundo_reserva": 2.00, "seguro": 0.00, "valor_total_plano": 142800.00,

  "parcelas": 80, "valor_parcela": 1785.00, "data_adesao": "2026-09-04",

  "vencimento_primeira_parcela": "2026-09-09", "desconto_primeira_parcela": 5.00,

  "primeira_parcela_com_desconto": 1695.75, "primeira_parcela_paga_em": "2026-09-08",

  "primeira_parcela_desconto": 89.25, "primeira_parcela_valor_pago": 1695.75,

  "em_atraso": false, "dias_em_atraso": 0, "status": "ativo",

  "tipo_lance": "sem_lance", "valor_lance": null, "percentual_lance": null, "credito_liquido": 120000.00,

  "veiculo_id": null,

  "cliente": { "id": 5, "nome": "Letícia Barbosa Faria" } }

```

`vendedor_id` e `vendedor` são o id e o nome do vendedor da cota, mesmo que ele tenha sido desligado.

Com homônimos, é pelo id que a tela de edição sabe quem está na cota: devolver o mesmo `vendedor_id`

no `PUT` mantém o vendedor.

## Paginação — decisão pendente
O protótipo renderiza a lista inteira, sem paginação. Com 15 veículos funciona; com 300 a

tabela fica pesada e a resposta grande.

Três opções:

| Opção | Quando faz sentido |
|---|---|
| Sem paginação | Estoque real da loja fica abaixo de \~200 veículos e o time aceita a listagem completa |
| Paginação clássica (`pagina`, `tamanho`, `total`) | Escolha segura, casa com tabela e com o rodapé de contagem que já existe |
| Rolagem infinita (cursor) | Melhor no quadro/kanban, mais trabalho no front |

Recomendado: paginação clássica com `tamanho` padrão de 50, e o front pedindo tudo enquanto

o volume for pequeno. Definir isso **antes** de escrever os endpoints evita retrabalho.

## Padrão de erro
Um formato só, para o front tratar de forma uniforme:

```json

{

  "erro": "Mensagem em linguagem natural, pronta para exibir",

  "campos": { "placa": "Já existe um veículo cadastrado com esta placa." }

}

```

Requisito do escopo: "mensagens de erro claras e em linguagem natural, nunca códigos

técnicos expostos ao usuário". O `erro` vai para o toast; `campos` vai para os campos do

formulário, que já sabem exibir mensagem com `role="alert"`.

| Código | Uso |
|---|---|
| `200` / `201` / `204` | Sucesso |
| `400` | Requisição inválida: parâmetro de query/path fora da faixa (`meses`), com tipo errado ou ausente, ou JSON malformado |
| `404` | Registro inexistente |
| `409` | Conflito de regra: placa duplicada, CPF duplicado, veículo já vendido, exclusão bloqueada |
| `422` | Validação de campo |
| `500` | Erro inesperado — mensagem genérica para o usuário, detalhe no log |

Quando duas requisições ao mesmo tempo passam pela conferência da regra e o banco recusa a segunda,

a resposta é a mesma mensagem da regra (e não "registro duplicado"): placa, CPF de cliente e de

funcionário, e-mail de login, funcionário que já tem acesso, veículo já vendido, financiamento ou

cota já usados em outra venda, veículo com financiamento ativo. Sem regra própria, chave estrangeira

violada responde "Este registro está ligado a outros dados e não pode ser removido ou alterado." e

unicidade, "Já existe um registro com esses dados.".
