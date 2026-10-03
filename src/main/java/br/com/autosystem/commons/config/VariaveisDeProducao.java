package br.com.autosystem.commons.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Profiles;
import org.springframework.util.StringUtils;

import java.util.List;

// Perfil prod (card E2): as variaveis do banco sao obrigatorias e nao tem valor padrao. O Boot nao
// reclama de variavel ausente no application-prod.yml: deixa o texto "${DB_HOST}" na URL e a subida
// morre adiante, num erro de conexao que nao diz o que faltou. Aqui a falta e apontada pelo nome,
// antes de qualquer bean ser criado. Registrado em META-INF/spring.factories.
public class VariaveisDeProducao implements EnvironmentPostProcessor {

    static final List<String> OBRIGATORIAS = List.of("DB_HOST", "DB_NAME", "DB_USER", "DB_PASS");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment ambiente, SpringApplication aplicacao) {
        if (!ambiente.acceptsProfiles(Profiles.of("prod"))) {
            return;
        }
        List<String> ausentes = OBRIGATORIAS.stream()
                .filter(variavel -> !StringUtils.hasText(ambiente.getProperty(variavel)))
                .toList();
        if (!ausentes.isEmpty()) {
            throw new ConfiguracaoDeProducaoException(
                    "Perfil prod: faltam variáveis de ambiente obrigatórias: " + String.join(", ", ausentes) + ".",
                    "Defina as variáveis do banco (DB_HOST, DB_NAME, DB_USER, DB_PASS) antes de subir. "
                            + "Guia: docs/15-operacao-em-producao.md.");
        }
    }
}
