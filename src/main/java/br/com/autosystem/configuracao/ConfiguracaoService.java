package br.com.autosystem.configuracao;

import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.configuracao.dto.ConfiguracaoRequest;
import br.com.autosystem.configuracao.dto.ConfiguracaoResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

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
        c.setEmail(vazioParaNull(dados.email()) == null ? null : dados.email().trim().toLowerCase(Locale.ROOT));
        c.setCidade(vazioParaNull(dados.cidade()));
        c.setUf(vazioParaNull(dados.uf()) == null ? null : dados.uf().trim().toUpperCase(Locale.ROOT));

        var comercial = req.comercial();
        c.setComissaoPadrao(comercial.comissaoPadrao().setScale(2, RoundingMode.HALF_UP));
        c.setLimiteDesconto(comercial.limiteDesconto().setScale(2, RoundingMode.HALF_UP));
        // Os limites novos sao opcionais no PUT: ausente = mantem o atual.
        if (comercial.comissaoMaxima() != null) {
            c.setComissaoMaxima(comercial.comissaoMaxima().setScale(2, RoundingMode.HALF_UP));
        }
        if (comercial.vendaDiasRetroativos() != null) {
            c.setVendaDiasRetroativos(comercial.vendaDiasRetroativos());
        }
        if (comercial.vendaAcrescimoMaximo() != null) {
            c.setVendaAcrescimoMaximo(comercial.vendaAcrescimoMaximo().setScale(2, RoundingMode.HALF_UP));
        }
        if (comercial.prazoReservaDias() != null) {
            c.setPrazoReservaDias(comercial.prazoReservaDias());
        }
        if (c.getComissaoPadrao().compareTo(c.getComissaoMaxima()) > 0) {
            throw new ValidacaoException("comercial.comissao_padrao",
                    "A comissão padrão não pode passar do teto de comissão (" + percentual(c.getComissaoMaxima()) + "%).");
        }

        c.setDiaPagamentoComissao(req.financeiro().diaPagamentoComissao());
        c.setPrazoPrimeiraParcela(req.financeiro().prazoPrimeiraParcela());
        if (req.financeiro().descontoPrimeiraParcela() != null) {
            c.setDescontoPrimeiraParcelaFinanciamento(
                    req.financeiro().descontoPrimeiraParcela().setScale(2, RoundingMode.HALF_UP));
        }

        var consorcio = req.consorcio();
        if (consorcio != null) {
            if (consorcio.lanceFixoMinimo() != null) {
                c.setLanceFixoMinimo(consorcio.lanceFixoMinimo().setScale(2, RoundingMode.HALF_UP));
            }
            if (consorcio.lanceFixoMaximo() != null) {
                c.setLanceFixoMaximo(consorcio.lanceFixoMaximo().setScale(2, RoundingMode.HALF_UP));
            }
            if (consorcio.lanceEmbutidoMaximo() != null) {
                c.setLanceEmbutidoMaximo(consorcio.lanceEmbutidoMaximo().setScale(2, RoundingMode.HALF_UP));
            }
            if (consorcio.descontoPrimeiraParcela() != null) {
                c.setDescontoPrimeiraParcelaConsorcio(consorcio.descontoPrimeiraParcela().setScale(2, RoundingMode.HALF_UP));
            }
        }
        if (c.getLanceFixoMinimo().compareTo(c.getLanceFixoMaximo()) > 0) {
            throw new ValidacaoException("consorcio.lance_fixo_minimo",
                    "O lance fixo mínimo não pode ser maior que o máximo.");
        }

        return ConfiguracaoResponse.from(repository.save(c));
    }

    private static String percentual(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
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

    // Comissao com que um vendedor novo nasce quando o cadastro nao informa a dele (FuncionarioService).
    @Transactional(readOnly = true)
    public BigDecimal comissaoPadrao() {
        return carregar().getComissaoPadrao();
    }

    // Dia do mes em que vence a comissao gerada pela venda (LancamentoService).
    @Transactional(readOnly = true)
    public int diaPagamentoComissao() {
        return carregar().getDiaPagamentoComissao();
    }

    // Prazo da reserva de veiculo, em dias: validade padrao e maxima (ReservaService).
    @Transactional(readOnly = true)
    public int prazoReservaDias() {
        return carregar().getPrazoReservaDias();
    }

    // Desconto da 1a parcela (em %) com que um contrato de financiamento nasce (FinanciamentoService).
    @Transactional(readOnly = true)
    public BigDecimal descontoPrimeiraParcelaFinanciamento() {
        return carregar().getDescontoPrimeiraParcelaFinanciamento();
    }

    // Desconto da 1a parcela (em %) com que uma cota de consorcio nasce (ConsorcioService).
    @Transactional(readOnly = true)
    public BigDecimal descontoPrimeiraParcelaConsorcio() {
        return carregar().getDescontoPrimeiraParcelaConsorcio();
    }

    // Limites das decisoes do P.O., lidos a cada operacao (so o admin os altera, em PUT /api/configuracoes).
    @Transactional(readOnly = true)
    public Limites limites() {
        Configuracao c = carregar();
        return new Limites(c.getComissaoMaxima(), c.getVendaDiasRetroativos(), c.getVendaAcrescimoMaximo(),
                c.getPrazoPrimeiraParcela(), c.getLanceFixoMinimo(), c.getLanceFixoMaximo(),
                c.getLanceEmbutidoMaximo());
    }

    public record Limites(BigDecimal comissaoMaxima, int vendaDiasRetroativos, BigDecimal vendaAcrescimoMaximo,
                          int prazoPrimeiraParcela, BigDecimal lanceFixoMinimo, BigDecimal lanceFixoMaximo,
                          BigDecimal lanceEmbutidoMaximo) {
    }
}
