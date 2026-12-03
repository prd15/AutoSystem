# Segurança

Como o AutoSystem autentica, autoriza e protege os dados. As mensagens e os códigos de cada caso
estão no [Contrato da API](contrato-de-api.md#autenticação-e-controle-de-acesso); a configuração de
produção está em [Operação](operacao.md#https).

## Autenticação

- **Sessão no servidor**, com o cookie `JSESSIONID` (`HttpOnly`). Não há JWT nem token guardado no
  navegador; o front só guarda o tema escolhido.
- **Login** por e-mail (sem diferenciar maiúsculas) e senha. Cada login gera uma sessão nova e um
  token CSRF novo, o que impede a fixação de sessão.
- **Senhas** guardadas com BCrypt (`commons/config/CriptografiaConfig`). Senha nova tem de 6 caracteres
  a 72 bytes, o limite do BCrypt. A senha nunca sai em resposta da API.
- **Conta inativa não se revela:** com a senha errada, ela responde como qualquer senha errada (`401`).
  Só com a senha certa vem o `403` de conta inativa.
- **Freio contra adivinhação de senha** (`commons/security/TentativasDeLogin`): 5 senhas erradas em
  15 minutos para o mesmo e-mail bloqueiam o login desse e-mail por 15 minutos (`429`, com
  `Retry-After`). Vale também para e-mail inexistente. A contagem fica na memória da aplicação, o que
  serve para uma instância só, que é o desenho atual.
- **Administrador inicial:** no perfil `prod`, com o banco vazio, a aplicação cria a primeira conta a
  partir de `ADMIN_EMAIL` e `ADMIN_SENHA` e recusa subir sem elas (`usuario/AdminInicial`).

## Sessão sempre atual

O filtro `RevalidacaoDeSessaoFilter` confere a sessão com o banco a cada requisição autenticada:

| Mudou na conta | Efeito na sessão aberta |
|---|---|
| Conta desativada, removida ou senha trocada | Encerrada na próxima requisição (`401`) |
| Perfil, e-mail ou vínculo com funcionário | Atualizada na hora, sem novo login |

Inativar um funcionário desativa a conta dele, então o efeito é o mesmo.

## Autorização

Três perfis: `admin`, `gerente` e `vendedor` ([ADR 0002](adr/0002-usuarios-funcionarios-e-perfis.md)).
A checagem acontece em duas camadas, ambas no servidor:

1. **Por rota**, no `SegurancaConfig`: quem pode chamar cada caminho e método. Toda rota `/api/**`
   exige login, exceto o login, o logout e o `/actuator/health`.
2. **Por dado**, nos services: o vendedor só vê e altera o que é dele (vendas, reservas,
   financiamentos, consórcios e indicadores), identificado pelo id do funcionário. Contas `admin` só
   são geridas por administradores, e ninguém desativa o próprio acesso ou muda o próprio perfil.

O front esconde botões e telas conforme o perfil, mas isso é só conforto: a regra vale no servidor.
A matriz completa está no contrato e é protegida por teste: toda rota nova precisa constar do
`AcessoPorRotaContratoTest`, ou o build falha.

## CSRF

Proteção ligada em toda escrita (`POST`, `PUT`, `PATCH`, `DELETE`). O servidor envia o cookie
`XSRF-TOKEN` (legível pelo front) e o front devolve o valor no cabeçalho `X-XSRF-TOKEN`
(`frontend/src/api/client.ts`). Só o login fica isento, porque é a primeira chamada. Token ausente ou
vencido responde `403`.

## Transporte e cookies em produção

- HTTPS pelo Caddy, com certificado Let's Encrypt em domínio público ou da autoridade interna do Caddy
  em `localhost` e IP da rede local. HTTP redireciona para HTTPS.
- Cookie de sessão `Secure`, `HttpOnly` e `SameSite=Lax`; cookie do CSRF `Secure`.
- HSTS de 1 ano em domínio público. Em `localhost` o cabeçalho não sai, para não prender o navegador
  da máquina de desenvolvimento em HTTPS.
- A aplicação não publica porta no compose de produção: só o proxy a alcança.
- A imagem Docker roda a aplicação com usuário sem privilégios de root.

## Dados e erros

- Todo SQL é parametrizado (JPA ou `JdbcClient` com parâmetros nomeados); nada de concatenar texto
  vindo da requisição.
- Em produção, as respostas de erro não trazem mensagem interna, stack trace nem nome de exceção; o
  corpo é sempre o `ProblemDetail` com `erro` e `campos`.
- Swagger UI e OpenAPI ficam desligados em produção; o `/actuator/health` só mostra detalhes para
  administrador.
- Erro de cliente (4xx) não gera stack trace no log; só erro inesperado (500) é registrado como `ERROR`
  ([Operação](operacao.md#saúde-e-log)).
- Segredos (`DB_PASS`, `ADMIN_SENHA`) vêm de variáveis de ambiente no `.env`, que fica fora do Git.
  Segredo que entrar num commit precisa ser trocado, não só apagado ([Contribuição](CONTRIBUTING.md#segredos)).

## Dados pessoais

O sistema guarda nome, CPF, telefone e e-mail de clientes e funcionários, além do histórico de
compras. Esses dados só aparecem para quem está logado. O backup do banco contém esses dados e
deve ser guardado com o mesmo cuidado ([Operação](operacao.md#backup)).

## Como reportar um problema de segurança

Fale direto com o P.O. ou com o responsável pelo back-end, sem abrir issue pública. Se for um segredo
exposto, troque o segredo primeiro e avise o time em seguida.
