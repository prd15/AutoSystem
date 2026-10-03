package br.com.autosystem.commons.config;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

// Faz a falha de configuracao aparecer no formato do Boot ("APPLICATION FAILED TO START", descricao
// e acao), sem stack trace: quem sobe a aplicacao le o que faltou e o que fazer.
// Registrado em META-INF/spring.factories.
public class ConfiguracaoDeProducaoFailureAnalyzer extends AbstractFailureAnalyzer<ConfiguracaoDeProducaoException> {

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, ConfiguracaoDeProducaoException cause) {
        return new FailureAnalysis(cause.getMessage(), cause.getAcao(), cause);
    }
}
