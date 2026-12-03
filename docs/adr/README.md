# Registros de decisão de arquitetura (ADR)

Cada ADR registra uma decisão que muda a forma do sistema e que seria cara de desfazer: o contexto,
o que foi decidido, as consequências e as alternativas descartadas. Antes de propor uma mudança
grande, leia os ADRs aceitos para não reabrir uma discussão já resolvida sem motivo novo.

| ADR | Decisão | Status |
|---|---|---|
| [0001](0001-stack-do-back-end.md) | Java 21, Spring Boot 3.5, PostgreSQL e Flyway num monólito que também serve o front | Aceito |
| [0002](0002-usuarios-funcionarios-e-perfis.md) | Pessoa funcionária separada da credencial de acesso; perfis admin, gerente e vendedor | Aceito |
| [0003](0003-financiamento-e-consorcio-ate-a-primeira-parcela.md) | Bancos e administradoras parceiros; financiamento e consórcio acompanhados só até a 1ª parcela | Aceito |

## Como registrar uma decisão nova

1. Copie a estrutura de um ADR existente para `NNNN-titulo-curto.md`, com o próximo número.
2. Preencha **Status** (`Proposto`, `Aceito`, `Substituído por NNNN`), **Data**, **Contexto**,
   **Decisão**, **Consequências** e, se houver, **Alternativas descartadas**.
3. Abra o PR com o ADR junto da mudança que ele justifica.
4. ADR aceito não é reescrito. Se a decisão mudar, escreva um ADR novo e marque o antigo como
   `Substituído por NNNN`.
