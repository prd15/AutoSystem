# ADR 0002 — Usuários, funcionários e perfis

**Status:** Aceito · **Data:** 2026-09-21  
**Referências:** [modelo de dados](../modelo-de-dados.md) e
[matriz de acesso por rota](../contrato-de-api.md#autenticação-e-controle-de-acesso)

## Contexto

O sistema precisa representar duas responsabilidades diferentes:

- a **pessoa funcionária**, que participa do negócio como vendedor, gerente ou outro cargo;
- a **credencial de acesso**, usada para autenticação e autorização na aplicação.

Esses conceitos não são equivalentes. Uma pessoa pode existir no cadastro de funcionários sem
ter acesso ao sistema, enquanto uma credencial administrativa pode não representar um vendedor.
Também é necessário manter o histórico das vendas mesmo quando o acesso de alguém é revogado.

O modelo anterior permitia interpretar o vendedor como um usuário. Isso misturava identidade de
negócio com autenticação e tornava ambíguas as referências usadas por vendas, comissões e
auditoria.

## Decisão

1. `funcionarios` é a entidade principal das pessoas que atuam no negócio.
2. `usuarios` representa somente a credencial e o perfil de acesso.
3. `usuarios.funcionario_id` é opcional e único. Assim, uma pessoa funcionária pode não ter
   acesso, mas não pode possuir mais de uma credencial.
4. Uma credencial administrativa pode existir sem vínculo com `funcionarios`.
5. `vendas.vendedor_id` e `lancamentos.vendedor_id` referenciam `funcionarios`, não `usuarios`.
6. Os perfis de acesso são `admin`, `gerente` e `vendedor`.
7. A matriz de permissões por rota permanece como fonte única no
   [contrato da API](../contrato-de-api.md#autenticação-e-controle-de-acesso). Ela não é duplicada neste
   ADR.
8. `criado_por` e `atualizado_por` registram o identificador da credencial autenticada. As colunas
   continuam sem chave estrangeira nesta etapa para não impedir exclusões e recriações usadas nos
   testes e na carga de desenvolvimento.

9. **Funcionário inativo não tem acesso ativo.** Inativar o funcionário desativa a conta de login dele na mesma
   operação; a sessão aberta cai na próxima chamada e o login passa a responder `403`. **Reativar o
   funcionário não reativa o acesso sozinho**: a pessoa que gerencia o acesso decide se o login volta, por
   `PUT /api/funcionarios/{id}/acesso`. Ativar o acesso de funcionário inativo é recusado (`409`), e quem
   edita não inativa o próprio funcionário.
10. **O e-mail de acesso e o e-mail cadastral não se cruzam entre pessoas.** O e-mail de login não pode ser o
    e-mail cadastral de outro funcionário, e o e-mail cadastral não pode ser o login de outra conta (`409` em
    `campos.email`). O funcionário pode usar o mesmo e-mail nos dois campos.

## Consequências

- Desativar uma credencial não apaga a pessoa funcionária nem o histórico comercial.
- Vendas e comissões continuam ligadas ao vendedor correto mesmo após alterações de login.
- Funcionários sem acesso podem ser cadastrados normalmente.
- A autorização fica concentrada em `usuarios.perfil` e na matriz do contrato da API.
- Consultas que precisam exibir dados de acesso e de negócio devem relacionar `usuarios` e
  `funcionarios` por `funcionario_id`.
- Integrações antigas que tratavam vendedor como usuário precisam usar o identificador de
  `funcionarios`.

## Alternativas descartadas

### Usar apenas `usuarios`

Foi descartado porque obrigaria toda pessoa funcionária a possuir login e misturaria o histórico
do negócio com o ciclo de vida da autenticação.

### Duplicar a matriz de permissões neste ADR

Foi descartado para evitar duas fontes de verdade. Mudanças de rota ou perfil devem ser feitas no
contrato da API, que já contém a matriz operacional.
