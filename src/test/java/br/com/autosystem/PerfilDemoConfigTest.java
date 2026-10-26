package br.com.autosystem;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// O que o perfil demo (compose.demo.yaml) promete, lido direto dos arquivos (application-demo.yml por
// cima do application.yml), sem subir a aplicacao. A subida de verdade esta no PerfilDemoIntegrationTest.
class PerfilDemoConfigTest {

    // Sem as variaveis e propriedades da maquina, para o teste nao depender de onde roda.
    private static ConfigurableEnvironment demo(Map<String, Object> variaveis) throws IOException {
        StandardEnvironment ambiente = new StandardEnvironment();
        MutablePropertySources fontes = ambiente.getPropertySources();
        fontes.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        fontes.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        fontes.addLast(new MapPropertySource("variaveis", variaveis));
        YamlPropertySourceLoader yaml = new YamlPropertySourceLoader();
        for (String arquivo : new String[]{"application-demo.yml", "application.yml"}) {
            for (PropertySource<?> fonte : yaml.load(arquivo, new ClassPathResource(arquivo))) {
                fontes.addLast(fonte);
            }
        }
        return ambiente;
    }

    @Test
    void carregaOSeedDeExemplo_eAsMigrations() throws IOException {
        assertThat(demo(Map.of()).getProperty("spring.flyway.locations"))
                .isEqualTo("classpath:db/migration,classpath:db/dev");
    }

    // O banco e um servico do compose.demo.yaml: a conexao vem das variaveis, sem Docker Compose do Boot.
    @Test
    void naoUsaODockerComposeDoBoot_eLeAConexaoDasVariaveis() throws IOException {
        ConfigurableEnvironment ambiente = demo(Map.of("DB_HOST", "postgres", "DB_PORT", "5432"));

        assertThat(ambiente.getProperty("spring.docker.compose.enabled")).isEqualTo("false");
        assertThat(ambiente.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://postgres:5432/autosystem");
    }

    // A demo roda em http://localhost: nada de forcar HTTPS nem cookie Secure.
    @Test
    void naoExigeHttps() throws IOException {
        ConfigurableEnvironment ambiente = demo(Map.of());

        assertThat(ambiente.getProperty("server.forward-headers-strategy")).isNull();
        assertThat(ambiente.getProperty("server.servlet.session.cookie.secure")).isNull();
    }
}
