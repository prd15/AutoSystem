# ADR 0001 — Stack do back-end

**Status:** Aceito · **Data:** 2026-09-09 · **Responsável:** Lucas (back-end)

## Contexto

O AutoSystem nasceu como um protótipo em React com dados em memória. Para virar um sistema de
verdade, o time precisava de um back-end com banco relacional, autenticação e regras de negócio no
servidor. As opções avaliadas foram Node.js e Java com Spring Boot. No porte do projeto (dezenas a
centenas de registros, uso interno de uma loja), as duas atendem em desempenho; a escolha pesa em
manutenção, estrutura e domínio do time.

## Decisão

### Plataforma e persistência

| Item | Escolha |
|---|---|
| Linguagem | **Java 21** (LTS), com virtual threads ligadas |
| Framework | **Spring Boot 3.5** |
| Build | **Maven** com Maven Wrapper (`mvnw`) |
| Banco | **PostgreSQL 16**, `NUMERIC(12,2)` para dinheiro |
| Persistência | **Spring Data JPA** nos cadastros e **`JdbcClient`** nas agregações e séries (`generate_series`) |
| Migrations | **Flyway**, com `ddl-auto=validate` (o Hibernate só confere o esquema) |
| Filtros | **JPA Specifications** para combinar filtros da listagem de veículos |
| DTOs | **`record`** com mapeamento manual, sem ModelMapper |
| Validação | **Bean Validation** no servidor, que é a fonte da verdade; o front valida só para dar retorno rápido |
| Erros | **ProblemDetail (RFC 9457)** com as propriedades `erro` e `campos` |
| Documentação da API | **springdoc 2.x** (Swagger UI e OpenAPI em desenvolvimento) |
| Testes | **JUnit 5**, **MockMvc** e **Testcontainers** com PostgreSQL real |
| Organização | **Monólito**, pacotes por funcionalidade a partir de `br.com.autosystem` |
| Front no monólito | O `frontend-maven-plugin` gera o React e o empacota no JAR; o Spring serve a tela e a API na mesma origem, sem CORS. A navegação é por hash, então não precisa de fallback de rota |
| Auditoria | `@CreatedDate` e `@LastModifiedDate` com `@EnableJpaAuditing`; `criado_por` e `atualizado_por` guardam o id da credencial |

### Convenções da API

- JSON com chaves em **`snake_case`**.
- **Dinheiro como número** no JSON (`129900.00`) e `BigDecimal` no Java. Nenhum cálculo monetário usa `double`.
- **Datas** em `yyyy-mm-dd` (`LocalDate`), fuso `America/Sao_Paulo`. "Hoje" vem de um `Clock` injetado, o que deixa as regras de data testáveis.
- **Status HTTP:** `200`, `201` e `204` para sucesso; `404` para recurso inexistente; `409` para conflito
  (placa ou CPF duplicado, veículo já vendido, exclusão bloqueada); `422` para validação.
- **Enums** gravados como `VARCHAR` com `CHECK`, em vez do `ENUM` nativo do PostgreSQL.
- **CPF** só com os 11 dígitos; **placa** com 7 caracteres, sem máscara.

## Consequências

- Java é mais verboso e exige JDK 21 na máquina de quem mexe no back-end.
- springdoc fica na linha 2.x enquanto o projeto estiver no Spring Boot 3.
- Os tipos TypeScript do front são escritos à mão em `frontend/src/api/tipos.ts`, seguindo o
  [contrato da API](../contrato-de-api.md). A geração automática a partir do OpenAPI foi considerada,
  mas não adotada.
- Os testes de integração precisam de Docker, por causa do Testcontainers.

## Desdobramentos

As questões que este ADR deixou para o time foram resolvidas depois:

- **Módulo financeiro:** entrou no produto (lançamentos, comissões, financiamentos e consórcios).
- **Autenticação:** sessão com cookie e CSRF, com três perfis ([ADR 0002](0002-usuarios-funcionarios-e-perfis.md)
  e [Segurança](../seguranca.md)).
- **Paginação:** fica de fora por decisão do P.O.; as listagens devolvem todos os registros.
