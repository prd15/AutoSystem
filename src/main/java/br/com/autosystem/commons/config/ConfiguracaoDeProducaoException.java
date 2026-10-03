package br.com.autosystem.commons.config;

// Configuracao de producao incompleta: impede a subida. Carrega o que fazer para corrigir, que o
// ConfiguracaoDeProducaoFailureAnalyzer mostra no lugar do stack trace.
public class ConfiguracaoDeProducaoException extends RuntimeException {

    private final String acao;

    public ConfiguracaoDeProducaoException(String descricao, String acao) {
        super(descricao);
        this.acao = acao;
    }

    public String getAcao() {
        return acao;
    }
}
