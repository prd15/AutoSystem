# Documentação do AutoSystem

Tudo o que é preciso para entender, desenvolver, operar e evoluir o AutoSystem, o sistema web de
gestão para concessionárias. Para rodar o sistema rapidamente, comece pelo [README do projeto](../README.md).

## Por onde começar

| Você quer... | Leia |
|---|---|
| Entender o que o sistema faz e para quem | [Visão geral](visao-geral.md) |
| Rodar o projeto na sua máquina | [Desenvolvimento](desenvolvimento.md) |
| Contribuir com código | [Contribuição](CONTRIBUTING.md) e [Desenvolvimento](desenvolvimento.md) |
| Integrar o front com a API | [Contrato da API](contrato-de-api.md) |
| Colocar em produção | [Operação em produção](operacao.md) |
| Saber o significado de um termo | [Glossário](glossario.md) |

## Índice

### Produto

| Documento | Conteúdo |
|---|---|
| [Visão geral](visao-geral.md) | O que é, perfis de usuário, módulos, o que o sistema não faz e requisitos não funcionais |
| [Regras de negócio](regras-de-negocio.md) | Regras, validações e cálculos de cada módulo, com onde estão implementados |
| [Glossário](glossario.md) | Termos do negócio e seus nomes no código |

### Técnico

| Documento | Conteúdo |
|---|---|
| [Arquitetura](arquitetura.md) | Monólito, pacotes do back-end, caminho de uma requisição, build e perfis |
| [Modelo de dados](modelo-de-dados.md) | Tabelas, colunas, restrições e histórico das migrations |
| [Contrato da API](contrato-de-api.md) | Rotas, permissões por perfil, formatos e erros |
| [Diagramas](diagramas.md) | Casos de uso, classes do domínio e modelagem do banco |
| [Front-end](frontend.md) | Estrutura, telas por perfil, integração com a API e design |
| [Segurança](seguranca.md) | Autenticação, autorização, CSRF, cookies, HTTPS e dados pessoais |
| [Decisões de arquitetura](adr/README.md) | ADRs: por que o sistema é como é |

### Desenvolvimento e operação

| Documento | Conteúdo |
|---|---|
| [Desenvolvimento](desenvolvimento.md) | Pré-requisitos, rodar localmente, estrutura do repositório e onde mexer |
| [Testes](testes.md) | Tipos de teste, comandos e CI |
| [Contribuição](CONTRIBUTING.md) | Branches, commits, PRs, migrations e segredos |
| [Operação em produção](operacao.md) | Docker, HTTPS, variáveis, primeira subida, logs, backup e atualização |
| [Histórico de versões](changelog.md) | O que mudou em cada versão |

`assets/` guarda as figuras dos diagramas.

## Como manter esta documentação

- **Atualize no mesmo PR.** Mudou uma rota, uma tabela, uma regra, uma tela ou uma variável? O
  documento correspondente muda junto. A tabela "Onde mexer" do [guia de desenvolvimento](desenvolvimento.md#onde-mexer)
  diz qual.
- **Uma fonte por assunto.** A matriz de acesso vive no contrato da API; o esquema, nas migrations e
  no modelo de dados; as decisões, nos ADRs. Os outros documentos apontam para lá em vez de copiar.
- **Documente o que existe.** Plano de sprint, relatório de QA e material de entrega ficam no Trello,
  no PR ou no Drive. Decisão nova vira ADR.
- **Escreva para quem chega agora.** Português claro, frases curtas, exemplos reais e o caminho do
  código quando ajudar a achar a regra.

Os documentos antigos (inventário do protótipo, planos de sprint, auditoria de setembro, cards de QA
e os `.docx` de entrega) saíram da pasta, mas continuam no histórico do Git até o commit `ab90d2d`.
