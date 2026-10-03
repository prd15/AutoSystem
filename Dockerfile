# Imagem de producao do AutoSystem (card E3): um JAR com a tela e a API, rodando so com a JRE.
# Tres estagios: front (Node), JAR (JDK + Maven) e a imagem final (JRE, usuario sem privilegio).
# Uso normal: docker compose -f compose.prod.yaml up -d --build (docs/15-operacao-em-producao.md).

# 1) Front: gera o dist/. Mesma versao de Node do pom.xml (node.version).
FROM node:24.21.0-bookworm-slim AS front
WORKDIR /front
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

# 2) JAR: o Maven nao gera o front de novo (perfil skip-frontend). O dist/ do estagio anterior vai
#    para onde o build normal o colocaria e entra no JAR em static/.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY src/ src/
COPY --from=front /front/dist/ target/classes/static/
# O repositorio do Maven fica num cache do BuildKit: as dependencias so sao baixadas na primeira vez.
# O perfil skip-frontend desliga a trava do pom; a conferencia de que o front entrou no JAR e feita aqui.
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -q -Pskip-frontend -DskipTests package \
    && jar tf target/autosystem-*.jar | grep -q 'BOOT-INF/classes/static/index.html'

# 3) Imagem final: so a JRE e o JAR.
FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S autosystem && adduser -S -G autosystem autosystem
WORKDIR /app
COPY --from=build /app/target/autosystem-*.jar autosystem.jar
USER autosystem
# Sem o perfil prod a aplicacao usaria o banco e a senha de exemplo do desenvolvimento.
ENV SPRING_PROFILES_ACTIVE=prod
# Mesmo fuso da aplicacao (Fuso.PADRAO). A imagem base roda em UTC, e ai o "hoje" da JVM (usado na
# validacao da data da venda) viraria o dia seguinte entre 21h e meia-noite de Brasilia.
ENV TZ=America/Sao_Paulo
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=40s --retries=5 \
    CMD wget -q -O /dev/null http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "/app/autosystem.jar"]
