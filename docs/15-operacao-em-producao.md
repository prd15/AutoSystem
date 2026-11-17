# 15 — Operação em produção

Como subir o AutoSystem fora do ambiente de desenvolvimento: o compose de produção, o HTTPS, o perfil
`prod`, as variáveis de ambiente, a primeira subida, o que aparece no log e a política de backup.
Cards E2 e E3 do [plano do back-end](12-plano-implementacao-backend.md) e o card do HTTPS com cookie
de sessão `Secure`.

## Subir com Docker

É o caminho recomendado: a máquina só precisa do Docker (com o Compose). Não precisa de Java, Node
nem PostgreSQL instalados.

```bash
cp .env.example .env        # preencher DB_PASS, ADMIN_EMAIL e ADMIN_SENHA (e DOMINIO, ver HTTPS)
docker compose -f compose.prod.yaml up -d --build
docker compose -f compose.prod.yaml ps      # banco e aplicação "healthy", proxy "running"
```

Depois, abrir `https://localhost` (ou `https://<DOMINIO>`) e entrar com o e-mail e a senha do
administrador inicial. Com o primeiro acesso feito, `ADMIN_EMAIL` e `ADMIN_SENHA` podem sair do `.env`.

O que o `compose.prod.yaml` sobe:

| Serviço | O que é | Detalhes |
|---|---|---|
| `postgres` | PostgreSQL 16 | Dados no volume nomeado `dados-postgres`; **sem porta publicada**, só a aplicação o alcança; `healthcheck` com `pg_isready` |
| `app` | A imagem do `Dockerfile` | Só sobe depois que o banco está `healthy`; **sem porta publicada**, só o proxy a alcança; `healthcheck` em `/actuator/health` |
| `proxy` | Caddy 2 (`Caddyfile`) | Só sobe depois que a aplicação está `healthy`; publica as portas 80 e 443 (`HTTP_PORT`/`HTTPS_PORT`); certificados no volume `dados-caddy` |

Os três reiniciam sozinhos se caírem ou se a máquina reiniciar (`restart: unless-stopped`), e o log
de cada contêiner é limitado a 3 arquivos de 10 MB. Sem `DB_NAME`, `DB_USER` ou `DB_PASS` no `.env`,
o próprio Compose recusa subir e diz qual falta.

A imagem é construída em três estágios: o front (Node 24), o JAR (JDK 21 e Maven) e a imagem final,
que leva só a JRE 21 e o JAR e roda com um usuário sem privilégio. Ela já sai com
`SPRING_PROFILES_ACTIVE=prod`: rodar a imagem sem as variáveis do banco falha com a mensagem do
perfil `prod`, em vez de cair nos valores de desenvolvimento. Opções da JVM, se um dia forem
necessárias, vão por `JAVA_TOOL_OPTIONS`.

Dia a dia:

```bash
docker compose -f compose.prod.yaml logs -f app            # acompanhar o log
docker compose -f compose.prod.yaml up -d --build          # atualizar para a versão do código atual
docker compose -f compose.prod.yaml down                   # parar (os dados ficam no volume)
```

`down -v` apaga o volume e, com ele, o banco. Antes de atualizar a versão, fazer um backup: as
migrations rodam na subida.

### Atualizar e voltar para a versão anterior

Atualizar, guardando antes a imagem que está rodando para poder voltar sem rebuild:

```bash
docker compose -f compose.prod.yaml exec -T postgres \
  sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' > "autosystem-antes-da-atualizacao.dump"
docker tag autosystem:latest autosystem:anterior
git pull
docker compose -f compose.prod.yaml up -d --build
```

Se a versão nova der problema, voltar:

- **A atualização não trouxe migration nova** (o log de subida não mostra `Migrating schema`): basta
  subir a imagem anterior, o banco serve às duas versões.

  ```bash
  docker tag autosystem:anterior autosystem:latest
  docker compose -f compose.prod.yaml up -d --no-build
  ```

- **A atualização trouxe migration nova**: o Flyway só anda para a frente, então o banco precisa
  voltar junto. Parar a aplicação, restaurar o backup feito antes da atualização num banco vazio
  (passo a passo em [Restaurar](#restaurar)) e só então subir a imagem anterior como acima. O que foi
  gravado depois da atualização se perde.

Sem a imagem anterior guardada, o caminho é voltar o código (`git checkout <versão anterior>`) e subir
com `--build`.

## HTTPS

Quem chega de fora entra sempre pelo proxy (`proxy`, configurado no `Caddyfile`), em HTTPS. A
aplicação não publica porta: só o proxy a alcança, pela rede interna do compose. O proxy:

- responde em HTTPS na 443 e redireciona o HTTP da porta 80 para o HTTPS (`308`);
- repassa a requisição para a aplicação com os cabeçalhos `X-Forwarded-*`. O perfil `prod` confia
  neles (`server.forward-headers-strategy: native`, só vindos de endereço interno) e trata a
  requisição como HTTPS;
- guarda certificados e a própria autoridade interna no volume `dados-caddy`, que sobrevive ao `down`.

O certificado depende do `DOMINIO` do `.env`:

| `DOMINIO` | Certificado | O que precisa |
|---|---|---|
| Nome público (ex.: `loja.exemplo.com.br`) | Let's Encrypt, tirado e renovado pelo Caddy sozinho | O nome apontando (DNS) para esta máquina e as portas **80 e 443** abertas para a internet: o Let's Encrypt confere o domínio pela 80 |
| `localhost` (padrão) ou o IP da máquina na rede da loja (ex.: `192.168.0.10`) | Autoridade interna do Caddy | Nada para subir. O navegador mostra aviso de certificado até a raiz dessa autoridade ser instalada no computador |

Para tirar o aviso no uso dentro da loja, copiar a raiz da autoridade interna e instalá-la em cada
computador que acessa o sistema (no Windows, em "Autoridades de Certificação Raiz Confiáveis"; no
macOS, no Acesso às Chaves, marcada como "Confiar sempre"):

```bash
docker compose -f compose.prod.yaml cp proxy:/data/caddy/pki/authorities/local/root.crt autosystem-raiz.crt
```

A raiz só muda se o volume `dados-caddy` for apagado (`down -v`).

**Cookies.** No perfil `prod`, o cookie de sessão (`JSESSIONID`) sai `Secure`, `HttpOnly` e
`SameSite=Lax`, e o do CSRF (`XSRF-TOKEN`) sai `Secure`. Isso vale mesmo que o proxy deixe de mandar
`X-Forwarded-Proto`: o navegador nunca os envia por HTTP. `COOKIE_SEGURO=false` desliga o `Secure` e
serve só para rodar a aplicação **sem** o proxy, em HTTP puro (por exemplo com `java -jar`). Sem isso,
fora do `localhost` o navegador descarta o cookie e o login não se mantém.

**HSTS.** Em domínio público, toda resposta por HTTPS leva `Strict-Transport-Security` (1 ano, com
subdomínios): depois da primeira visita, o navegador nem tenta mais o HTTP. Em `localhost`, `*.localhost`
e `127.*` o cabeçalho não sai de propósito. Quem testa o compose de produção na própria máquina não
fica com o navegador forçando HTTPS no servidor de desenvolvimento, que também roda em `localhost`.

**Portas.** `HTTP_PORT` e `HTTPS_PORT` mudam as portas publicadas (útil para testar ao lado de outro
serviço que já usa 80/443). Com domínio público, mantenha 80 e 443. Em outra porta, o redirecionamento
do HTTP aponta para a 443, então acesse direto `https://localhost:<HTTPS_PORT>`.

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
| Cookies e HSTS | Sem `Secure` (HTTP local) | Sessão `Secure` + `HttpOnly` + `SameSite=Lax`, CSRF `Secure`; HSTS em domínio público (ver [HTTPS](#https)) |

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
| `COOKIE_SEGURO` | não (padrão `true`) | Cookies de sessão e do CSRF só por HTTPS. `false` apenas para rodar sem o proxy, em HTTP |

No compose de produção elas vêm do `.env` (modelo em `.env.example`, que fica fora do Git).
`SPRING_PROFILES_ACTIVE`, `DB_HOST` e `DB_PORT` o próprio compose define, e há três só dele, para o
proxy: `DOMINIO` (padrão `localhost`), `HTTP_PORT` (padrão 80) e `HTTPS_PORT` (padrão 443). Ver
[HTTPS](#https).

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

Com o compose de produção, o dump sai de dentro do contêiner do banco, que já tem o usuário e o nome
do banco nas próprias variáveis:

```bash
docker compose -f compose.prod.yaml exec -T postgres \
  sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' > "autosystem-$(date +%F).dump"
```

Com o PostgreSQL fora do Docker, o comando é o mesmo, apontando para o servidor (a senha vai por
`PGPASSWORD` ou `~/.pgpass`, nunca escrita em script versionado):

```bash
pg_dump -h "$DB_HOST" -p "${DB_PORT:-5432}" -U "$DB_USER" -d "$DB_NAME" -Fc \
  -f "autosystem-$(date +%F).dump"
```

O agendamento fica no `cron` da máquina. Exemplo que cumpre a política (diário às 02h00, cópia semanal
no domingo, 7 diários e 4 semanais guardados); `/backups` deve ser a pasta que vai para fora da máquina:

```cron
0 2 * * *  cd /caminho/do/AutoSystem && docker compose -f compose.prod.yaml exec -T postgres sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' > /backups/diario/autosystem-$(date +\%F).dump
30 2 * * 0 cp /backups/diario/autosystem-$(date +\%F).dump /backups/semanal/
0 3 * * *  find /backups/diario -name 'autosystem-*.dump' -mtime +7 -delete; find /backups/semanal -name 'autosystem-*.dump' -mtime +28 -delete
```

### Restaurar

Sempre num banco **vazio** (o dump traz as tabelas e o histórico do Flyway). Numa instalação nova,
com o `.env` preenchido, sobe-se só o banco, restaura-se o dump e depois sobe a aplicação:

```bash
docker compose -f compose.prod.yaml up -d postgres
docker compose -f compose.prod.yaml exec -T postgres \
  sh -c 'pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --no-owner' < autosystem-AAAA-MM-DD.dump
docker compose -f compose.prod.yaml up -d
```

Com o PostgreSQL fora do Docker:

```bash
createdb -h "$DB_HOST" -U "$DB_USER" autosystem_restaurado
pg_restore -h "$DB_HOST" -U "$DB_USER" -d autosystem_restaurado --no-owner "autosystem-AAAA-MM-DD.dump"
```

e a aplicação sobe com `DB_NAME=autosystem_restaurado`. A restauração está boa quando:

1. a aplicação sobe (o Flyway valida que as migrations do dump são as do código);
2. `GET /actuator/health` responde `UP`;
3. um usuário existente consegue entrar e os números da Visão geral batem com o esperado.

## O que fica de fora

- **Backup automático dentro do compose.** O agendamento é do `cron` da máquina (exemplo acima), e
  levar os arquivos para fora dela é de quem opera a instalação.
- **Métricas e alertas**: só o `health` está exposto.
- **Bloqueio de login por tentativas** (5 senhas erradas em 15 minutos bloqueiam o e-mail por 15
  minutos, ver `docs/04`) vive na memória da aplicação: vale para uma instância só, que é o deploy
  descrito aqui, e zera ao reiniciar. Com mais de uma instância atrás de um balanceador, cada uma
  contaria as próprias tentativas.
