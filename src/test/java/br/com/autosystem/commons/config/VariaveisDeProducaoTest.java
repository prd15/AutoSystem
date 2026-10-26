package br.com.autosystem.commons.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.diagnostics.FailureAnalysis;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

// Card E2: no perfil prod a falta de uma variavel do banco impede a subida, apontando a variavel
// pelo nome. Fora dele nada e exigido (dev e teste tem os proprios valores).
class VariaveisDeProducaoTest {

    private final VariaveisDeProducao verificacao = new VariaveisDeProducao();

    private static MockEnvironment prodCompleto() {
        MockEnvironment ambiente = new MockEnvironment()
                .withProperty("DB_HOST", "db.interno")
                .withProperty("DB_NAME", "autosystem")
                .withProperty("DB_USER", "app")
                .withProperty("DB_PASS", "segredo-do-ambiente");
        ambiente.setActiveProfiles("prod");
        return ambiente;
    }

    private ConfiguracaoDeProducaoException falhaAoSubir(MockEnvironment ambiente) {
        return catchThrowableOfType(ConfiguracaoDeProducaoException.class,
                () -> verificacao.postProcessEnvironment(ambiente, null));
    }

    @Test
    void prodComTodasAsVariaveis_sobe() {
        assertThatCode(() -> verificacao.postProcessEnvironment(prodCompleto(), null)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"DB_HOST", "DB_NAME", "DB_USER", "DB_PASS"})
    void prodSemUmaVariavel_impedeASubida_apontandoQualFalta(String variavel) {
        MockEnvironment ambiente = prodCompleto().withProperty(variavel, "");

        ConfiguracaoDeProducaoException falha = falhaAoSubir(ambiente);

        assertThat(falha).hasMessage("Perfil prod: faltam variáveis de ambiente obrigatórias: " + variavel + ".");
        assertThat(falha.getAcao()).contains("docs/15-operacao-em-producao.md");
    }

    @Test
    void prodSemNenhuma_listaTodasDeUmaVez() {
        MockEnvironment ambiente = new MockEnvironment();
        ambiente.setActiveProfiles("prod");

        assertThat(falhaAoSubir(ambiente))
                .hasMessage("Perfil prod: faltam variáveis de ambiente obrigatórias: DB_HOST, DB_NAME, DB_USER, DB_PASS.");
    }

    @Test
    void variavelSoComEspacos_contaComoAusente() {
        assertThat(falhaAoSubir(prodCompleto().withProperty("DB_PASS", "   "))).hasMessageContaining("DB_PASS");
    }

    // A senha nunca aparece na falha: so o nome da variavel.
    @Test
    void falha_naoCarregaValorDeVariavel() {
        ConfiguracaoDeProducaoException falha = falhaAoSubir(prodCompleto().withProperty("DB_HOST", ""));

        assertThat(falha.getMessage() + falha.getAcao()).doesNotContain("segredo-do-ambiente");
    }

    @ParameterizedTest
    @ValueSource(strings = {"dev", "test"})
    void foraDoPerfilProd_nadaEExigido(String perfil) {
        MockEnvironment ambiente = new MockEnvironment();
        ambiente.setActiveProfiles(perfil);

        assertThatCode(() -> verificacao.postProcessEnvironment(ambiente, null)).doesNotThrowAnyException();
    }

    // O que o Boot imprime no lugar do stack trace: descricao e acao, mesmo com a falha embrulhada
    // (e o caso do AdminInicial, que roda como ApplicationRunner).
    @Test
    void falhaDeConfiguracao_viraDescricaoEAcaoNaSaidaDoBoot() {
        ConfiguracaoDeProducaoException falha = falhaAoSubir(prodCompleto().withProperty("DB_USER", ""));

        FailureAnalysis analise = new ConfiguracaoDeProducaoFailureAnalyzer()
                .analyze(new IllegalStateException("Failed to execute ApplicationRunner", falha));

        assertThat(analise.getDescription()).isEqualTo(falha.getMessage());
        assertThat(analise.getAction()).isEqualTo(falha.getAcao());
    }

    // O perfil demo (seed de exemplo e senha 123456) nunca vale junto com o prod, nem por engano.
    @Test
    void prodComDemo_impedeASubida() {
        MockEnvironment ambiente = prodCompleto();
        ambiente.setActiveProfiles("prod", "demo");

        ConfiguracaoDeProducaoException falha = falhaAoSubir(ambiente);

        assertThat(falha).hasMessage("Os perfis prod e demo não podem ficar ativos juntos.");
        assertThat(falha.getAcao()).contains("SPRING_PROFILES_ACTIVE=prod");
    }

    @Test
    void demoSozinho_naoExigeNada() {
        MockEnvironment ambiente = new MockEnvironment();
        ambiente.setActiveProfiles("demo");

        assertThatCode(() -> verificacao.postProcessEnvironment(ambiente, null)).doesNotThrowAnyException();
    }
}
