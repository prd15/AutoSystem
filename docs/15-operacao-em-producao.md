# 15 — Operação em produção

Como subir o AutoSystem fora do ambiente de desenvolvimento: o perfil `prod`, as variáveis de
ambiente, a primeira subida, o que aparece no log e a política de backup. Card E2 do
[plano do back-end](12-plano-implementacao-backend.md).

## Perfil `prod`

Liga-se com `SPRING_PROFILES_ACTIVE=prod` (ou `--spring.profiles.active=prod`). O arquivo é
`src/main/resources/application-prod.yml`, aplicado por cima do `application.yml`.

| Assunto | Desenvolvimento (`dev`) | Produção (`prod`) |
|---|---|---|
| Banco | Postgres do `compose.yaml`, com usuário e senha de exemplo | Só por variável de ambiente, **sem valor padrão** |
| Dados | Migrations + seed de exemplo (`db/dev`) | Só as migrations; banco começa vazio |
| Flyway | Padrão | `validate-on-migrate` e `clean-disabled`: migration aplicada que mudou no código impede a subida, e nenhum comando do Flyway apaga o banco |
| Swagger (`/swagger-ui.html`, `/v3/api-docs`) | Disponível para usuário logado | **Desligado** (404) |
| Actuator | `health` e `info` | Só `health`; anônimo vê apenas `{"status":"UP"}`, o detalhe (banco, disco) só para administrador logado |
| Corpo de erro | Mensagem em linguagem natural (`{ erro, campos }`) | Igual; nunca leva stack trace, nome de exceção nem mensagem técnica |
| Log | `INFO` | `INFO` na aplicação, `WARN` no Hibernate |
| Primeiro usuário | Contas do seed | Administrador criado na primeira subida a partir das variáveis (abaixo) |

## Variáveis de ambiente

Nenhum segredo fica no repositório. Em produção, tudo vem do ambiente.

| Variável | Obrigatória | Para quê |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | sim | `prod` |
| `DB_HOST` | sim | Endereço do PostgreSQL |
| `DB_PORT` | não (padrão `5432`) | Porta do PostgreSQL |
| `DB_NAME` | sim | Nome do banco |
| `DB_USER` | sim | Usuário do banco |
| `DB_PASS` | sim | Senha do banco |
| `ADMIN_EMAIL` | só na primeira subida | E-mail do administrador inicial |
| `ADMIN_SENHA` | só na primeira subida | Senha do administrador inicial (6 a 72 caracteres) |

Faltando uma variável obrigatória do banco, a aplicação **não sobe** e diz qual falta, antes de
tentar qualquer conexão:

```text
***************************
APPLICATION FAILED TO START
***************************

Description:

Perfil prod: faltam variáveis de ambiente obrigatórias: DB_HOST, DB_PASS.

Action:

Defina as variáveis do banco (DB_HOST, DB_NAME, DB_USER, DB_PASS) antes de subir. Guia: docs/15-operacao-em-producao.md.
```

Isso existe porque o Spring Boot não reclama sozinho de variável ausente no YAML: ele deixaria o texto
`${DB_HOST}` na URL do banco e a subida morreria adiante, num erro de conexão que não diz o que faltou.

## Primeira subida: o administrador inicial

Produção não tem seed, então a tabela de usuários nasce vazia, e as contas só são criadas por um
administrador logado (`POST /api/funcionarios/{id}/acesso`). Para sair desse impasse, na subida com a
tabela **vazia** a aplicação cria um administrador com `ADMIN_EMAIL` e `ADMIN_SENHA`:

- a senha é gravada com BCrypt e nunca aparece no log (o log registra só o e-mail criado);
- sem essas variáveis e sem nenhum usuário, a aplicação não sobe e explica o motivo;
- com qualquer usuário já cadastrado, as variáveis são **ignoradas**: mudar `ADMIN_SENHA` depois não
  troca a senha de ninguém. Podem (e devem) ser removidas do ambiente depois da primeira subida;
- a conta nasce sem funcionário vinculado. Trocar a senha no primeiro acesso, em Configurações.

```bash
SPRING_PROFILES_ACTIVE=prod \
DB_HOST=localhost DB_NAME=autosystem DB_USER=autosystem DB_PASS='...' \
ADMIN_EMAIL=dono@loja.com.br ADMIN_SENHA='...' \
java -jar target/autosystem-0.0.1-SNAPSHOT.jar
```

## Saúde e log

- `GET /actuator/health` é público e responde `{"status":"UP"}` (ou `DOWN` com 503): é o que um
  monitor ou o `healthcheck` do Docker precisa. O detalhe por componente só aparece para administrador.
- **Erro de cliente (4xx) não gera stack trace nem linha `ERROR`.** Validação, regra de negócio, rota
  inexistente e JSON malformado são respondidos sem nada no log, ou com uma linha `WARN`. Requisição
  que o Tomcat nem consegue ler (scanner de porta, HTTPS batendo na porta HTTP) também não despeja
  stack trace.
- **Erro inesperado (500) fica no log como `ERROR`, com stack trace**; o cliente recebe só
  `{"erro":"Erro interno do servidor."}`. Stack trace no log, portanto, é problema do servidor.
- Um caso de cliente ainda deixa uma linha `ERROR` (sem stack trace): duas gravações simultâneas que o
  banco barra por restrição (ex.: o mesmo veículo vendido duas vezes ao mesmo tempo). A resposta é
  `409`, e o Hibernate registra a mensagem do banco.
- Falha de configuração na subida aparece no formato acima, sem stack trace.

## Backup

O único estado do sistema é o banco PostgreSQL. Não há upload de arquivo, e o front sai de dentro do
JAR. Perder o banco é perder tudo; perder a aplicação é só subir de novo.

| Item | Definição |
|---|---|
| O quê | Dump completo do banco, com `pg_dump` em formato custom (`-Fc`) |
| Quando | Todo dia, fora do horário de loja (02h00), **e** antes de cada atualização de versão, porque as migrations rodam na subida |
| Retenção | 7 diários e 4 semanais (o de domingo) |
| Onde | Fora do volume do banco e fora da máquina (pasta sincronizada, disco externo ou bucket). Cópia no mesmo disco não protege de falha de disco |
| Perda máxima aceita (RPO) | 24 horas |
| Tempo para voltar (RTO) | 1 hora |
| Teste de restauração | A cada entrega, e no mínimo uma vez por mês: restaurar o dump mais recente num banco vazio e subir a aplicação contra ele |
| Responsável | Quem opera a instalação (no projeto, o responsável pelo back-end) |

Backup que nunca foi restaurado não é backup: o teste de restauração faz parte da política.

### Fazer o backup

```bash
pg_dump -h "$DB_HOST" -p "${DB_PORT:-5432}" -U "$DB_USER" -d "$DB_NAME" -Fc \
  -f "autosystem-$(date +%F).dump"
```

Com o banco em contêiner, o mesmo comando roda por dentro dele:

```bash
docker exec <container-do-postgres> pg_dump -U "$DB_USER" -d "$DB_NAME" -Fc > "autosystem-$(date +%F).dump"
```

A senha vai por `PGPASSWORD` ou `~/.pgpass`, nunca escrita em script versionado.

### Restaurar

Sempre num banco **vazio** (o dump traz as tabelas e o histórico do Flyway):

```bash
createdb -h "$DB_HOST" -U "$DB_USER" autosystem_restaurado
pg_restore -h "$DB_HOST" -U "$DB_USER" -d autosystem_restaurado --no-owner "autosystem-AAAA-MM-DD.dump"
```

Depois, subir a aplicação com `DB_NAME=autosystem_restaurado`. A restauração está boa quando:

1. a aplicação sobe (o Flyway valida que as migrations do dump são as do código);
2. `GET /actuator/health` responde `UP`;
3. um usuário existente consegue entrar e os números da Visão geral batem com o esperado.

## O que fica de fora deste card

- **HTTPS.** A aplicação fala HTTP. Para expor fora da rede local é preciso um proxy com TLS na
  frente; aí o cookie de sessão deve passar a ser `Secure`.
- **Agendamento do backup** (cron ou equivalente) e o `compose` de produção: card E3.
- **Métricas e alertas**: só o `health` está exposto.
