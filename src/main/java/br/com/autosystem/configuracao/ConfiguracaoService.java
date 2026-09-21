package br.com.autosystem.configuracao;

import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.configuracao.dto.ConfiguracaoRequest;
import br.com.autosystem.configuracao.dto.ConfiguracaoResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
public class ConfiguracaoService {

    private final ConfiguracaoRepository repository;

    public ConfiguracaoService(ConfiguracaoRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public ConfiguracaoResponse buscar() {
        return ConfiguracaoResponse.from(carregar());
    }

    @Transactional
    public ConfiguracaoResponse atualizar(ConfiguracaoRequest req) {
        Configuracao c = carregar();

        var dados = req.concessionaria();
        c.setNome(dados.nome().trim());
        c.setCnpj(vazioParaNull(dados.cnpj()));
        c.setTelefone(vazioParaNull(dados.telefone()));
        c.setEmail(vazioParaNull(dados.email()) == null ? null : dados.email().trim().toLowerCase());
        c.setCidade(vazioParaNull(dados.cidade()));
        c.setUf(vazioParaNull(dados.uf()) == null ? null : dados.uf().trim().toUpperCase());

        c.setComissaoPadrao(req.comercial().comissaoPadrao().setScale(2, RoundingMode.HALF_UP));
        c.setLimiteDesconto(req.comercial().limiteDesconto().setScale(2, RoundingMode.HALF_UP));

        c.setDiaPagamentoComissao(req.financeiro().diaPagamentoComissao());
        c.setPrazoPrimeiraParcela(req.financeiro().prazoPrimeiraParcela());

        return ConfiguracaoResponse.from(repository.save(c));
    }

    // Registro unico (seed da migration). Se sumir, e erro de estado — nao deveria acontecer.
    private Configuracao carregar() {
        return repository.findTopByOrderByIdAsc()
                .orElseThrow(() -> new EntityNotFoundException("Configuracao nao encontrada."));
    }

    private String vazioParaNull(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    // Usado pelo POST /api/vendas (card D1) para validar o teto de desconto.
    @Transactional(readOnly = true)
    public BigDecimal limiteDesconto() {
        return carregar().getLimiteDesconto();
    }
}
