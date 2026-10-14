package br.com.autosystem;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Card E2: o que o perfil prod promete, lido direto dos arquivos (application-prod.yml por cima do
// application.yml), sem subir a aplicacao. A subida de verdade esta no PerfilProdIntegrationTest, e
// a recusa de subir sem as variaveis do banco, no VariaveisDeProducaoTest.
class PerfilProdConfigTest {

    private static final Map<String, Object> BANCO = Map.of(
            "DB_HOST", "db.interno", "DB_NAME", "autosystem", "DB_USER", "app", "DB_PASS", "segredo-do-ambiente");

    // Sem as variaveis e propriedades da maquina, para o teste nao depender de onde roda.
    private static ConfigurableEnvironment prod(Map<String, Object> variaveis) throws IOException {
        StandardEnvironment ambiente = new StandardEnvironment();
        MutablePropertySources fontes = ambiente.getPropertySources();
        fontes.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        fontes.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        fontes.addLast(new MapPropertySource("variaveis", variaveis));
        YamlPropertySourceLoader yaml = new YamlPropertySourceLoader();
        for (String arquivo : new String[]{"application-prod.yml", "application.yml"}) {
            for (PropertySource<?> fonte : yaml.load(arquivo, new ClassPathResource(arquivo))) {
                fontes.addLast(fonte);
            }
        }
        return ambiente;
    }

    // No application.yml as mesmas propriedades tem o padrao de desenvolvimento (localhost,
    // autosystem/autosystem). No perfil prod nao ha padrao: sem a variavel, nao ha valor.
    @ParameterizedTest
    @CsvSource({"DB_HOST,spring.datasource.url", "DB_NAME,spring.datasource.url",
            "DB_USER,spring.datasource.username", "DB_PASS,spring.datasource.password"})
    void variavelDoBanco_naoTemValorPadraoNoPerfilProd(String variavel, String propriedade) throws IOException {
        Map<String, Object> incompleto = new HashMap<>(BANCO);
        incompleto.remove(variavel);
        ConfigurableEnvironment ambiente = prod(incompleto);

        assertThatThrownBy(() -> ambiente.getProperty(propriedade))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(variavel);
    }

    @Test
    void comAsVariaveis_montaAConexao_eAPortaTemPadrao() throws IOException {
        ConfigurableEnvironment ambiente = prod(BANCO);

        assertThat(ambiente.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://db.interno:5432/autosystem");
        assertThat(ambiente.getProperty("spring.datasource.username")).isEqualTo("app");
        assertThat(ambiente.getProperty("spring.datasource.password")).isEqualTo("segredo-do-ambiente");
    }

    @Test
    void flyway_validaAsMigrations_naoApagaOBanco_eNaoCarregaOSeedDeExemplo() throws IOException {
        ConfigurableEnvironment ambiente = prod(BANCO);

        assertThat(ambiente.getProperty("spring.flyway.validate-on-migrate")).isEqualTo("true");
        assertThat(ambiente.getProperty("spring.flyway.clean-disabled")).isEqualTo("true");
        assertThat(ambiente.getProperty("spring.flyway.locations")).isEqualTo("classpath:db/migration");
    }

    @Test
    void swaggerDesligado_eActuatorSoComHealth_comDetalheSoParaAdmin() throws IOException {
        ConfigurableEnvironment ambiente = prod(BANCO);

        assertThat(ambiente.getProperty("springdoc.api-docs.enabled")).isEqualTo("false");
        assertThat(ambiente.getProperty("springdoc.swagger-ui.enabled")).isEqualTo("false");
        assertThat(ambiente.getProperty("management.endpoints.web.exposure.include")).isEqualTo("health");
        assertThat(ambiente.getProperty("management.endpoint.health.show-details")).isEqualTo("when_authorized");
        assertThat(ambiente.getProperty("management.endpoint.health.roles")).isEqualTo("ADMIN");
    }

    @Test
    void corpoDeErro_nuncaLevaDetalheTecnico() throws IOException {
        ConfigurableEnvironment ambiente = prod(BANCO);

        assertThat(ambiente.getProperty("server.error.include-stacktrace")).isEqualTo("never");
        assertThat(ambiente.getProperty("server.error.include-message")).isEqualTo("never");
        assertThat(ambiente.getProperty("server.error.include-exception")).isEqualTo("false");
    }

    // As do administrador inicial sao opcionais na configuracao: so sao exigidas (pelo AdminInicial)
    // enquanto a tabela de usuarios estiver vazia.
    @Test
    void variaveisDoAdminInicial_saoOpcionaisNaConfiguracao() throws IOException {
        ConfigurableEnvironment ambiente = prod(BANCO);

        assertThat(ambiente.getProperty("autosystem.admin-inicial.email")).isEmpty();
        assertThat(ambiente.getProperty("autosystem.admin-inicial.senha")).isEmpty();
    }

    // Atras de proxy com HTTPS os cookies de sessao e CSRF precisam sair Secure: o Tomcat so sabe que
    // a requisicao veio por HTTPS se ler os cabecalhos X-Forwarded-* do proxy.
    @Test
    void perfilProd_leOsCabecalhosDoProxy_paraOsCookiesSairemSecureEmHttps() throws IOException {
        assertThat(prod(BANCO).getProperty("server.forward-headers-strategy")).isEqualTo("native");
    }
}
