package br.com.autosystem.financiamento;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.commons.exception.AcessoNegadoException;
import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.commons.security.EscopoVendas;
import br.com.autosystem.financiamento.dto.FinanciamentoRequest;
import br.com.autosystem.financiamento.dto.FinanciamentoResponse;
import br.com.autosystem.financiamento.dto.SimulacaoRequest;
import br.com.autosystem.financiamento.dto.SimulacaoResponse;
import br.com.autosystem.funcionario.Cargo;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.funcionario.StatusFuncionario;
import br.com.autosystem.funcionario.VendedorAtivo;
import br.com.autosystem.veiculo.Veiculo;
import br.com.autosystem.veiculo.VeiculoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Set;

// Financiamentos (card C3). Regras e mensagens do front (store.criarFinanciamento,
// registrarParcelaPaga); parcela e total sempre calculados aqui pela Tabela Price.
@Service
public class FinanciamentoService {

    private static final Set<Integer> PARCELAS_VALIDAS = Set.of(12, 24, 36, 48, 60, 72);
    // Mesma tolerancia do front ao conferir financiado = valor do veiculo − entrada.
    private static final BigDecimal TOLERANCIA = new BigDecimal("0.01");

    private final FinanciamentoRepository repository;
    private final ClienteRepository clienteRepository;
    private final VeiculoRepository veiculoRepository;
    private final FuncionarioRepository funcionarioRepository;

    public FinanciamentoService(FinanciamentoRepository repository, ClienteRepository clienteRepository,
                                VeiculoRepository veiculoRepository, FuncionarioRepository funcionarioRepository) {
        this.repository = repository;
        this.clienteRepository = clienteRepository;
        this.veiculoRepository = veiculoRepository;
        this.funcionarioRepository = funcionarioRepository;
    }

    // Vendedor logado vê só os próprios contratos (por vendedor_id); admin/gerente veem todos.
    @Transactional(readOnly = true)
    public List<FinanciamentoResponse> listar(EscopoVendas escopo) {
        EscopoVendas alvo = escopo != null ? escopo : EscopoVendas.todas();
        List<Financiamento> contratos;
        if (alvo.irrestrito()) {
            contratos = repository.findAllByOrderByInicioDescIdDesc();
        } else if (alvo.semVinculoDefinido()) {
            contratos = List.of();
        } else {
            contratos = repository.findByVendedorIdOrderByInicioDescIdDesc(alvo.funcionarioId());
        }
        return contratos.stream().map(FinanciamentoResponse::from).toList();
    }

    @Transactional
    public FinanciamentoResponse criar(FinanciamentoRequest req, EscopoVendas escopo) {
        EscopoVendas alvo = escopo != null ? escopo : EscopoVendas.todas();
        // Antes de qualquer consulta, como na venda: quem não pode registrar não descobre nada.
        if (alvo.semVinculoDefinido()) {
            throw new AcessoNegadoException(
                    "Sua conta não está vinculada a um funcionário, então não é possível registrar financiamentos.");
        }
        validarValores(req.valorVeiculo(), req.entrada(), req.valorFinanciado(), req.parcelas(), req.taxaMensal());
        StatusFinanciamento status = req.status() != null ? req.status() : StatusFinanciamento.EM_ANALISE;
        if (!StatusFinanciamento.INICIAIS.contains(status)) {
            throw new ValidacaoException("status", "A situação inicial deve ser em análise, aprovado ou ativo.");
        }

        Cliente cliente = clienteRepository.findById(req.clienteId())
                .orElseThrow(() -> new EntityNotFoundException("Cliente não encontrado."));
        Veiculo veiculo = veiculoRepository.findById(req.veiculoId())
                .orElseThrow(() -> new EntityNotFoundException("Veículo não encontrado."));
        if (repository.existsByVeiculoIdAndStatusNot(veiculo.getId(), StatusFinanciamento.CANCELADO)) {
            throw new BusinessException("Este veículo já possui um financiamento ativo.");
        }

        Financiamento f = new Financiamento();
        f.setCliente(cliente);
        f.setVeiculo(veiculo);
        f.setVendedor(vendedorDo(req, alvo));
        f.setBanco(req.banco().trim());
        f.setValorVeiculo(dinheiro(req.valorVeiculo()));
        f.setEntrada(dinheiro(req.entrada()));
        f.setValorFinanciado(dinheiro(req.valorFinanciado()));
        f.setParcelas(req.parcelas());
        f.setTaxaMensal(req.taxaMensal().setScale(6, RoundingMode.HALF_UP));
        BigDecimal parcela = TabelaPrice.parcelaDoContrato(f.getValorFinanciado(), f.getTaxaMensal(), f.getParcelas());
        f.setValorParcela(parcela);
        f.setValorTotalFinanciamento(TabelaPrice.totalDoContrato(parcela, f.getParcelas()));
        f.setInicio(req.inicio());
        f.setParcelasPagas(0);
        f.setStatus(status);
        return FinanciamentoResponse.from(repository.save(f));
    }

    // store.registrarParcelaPaga: +1 parcela; na última o contrato fica quitado, senão ativo.
    @Transactional
    public FinanciamentoResponse registrarParcela(Long id) {
        Financiamento f = travar(id);
        if (f.getStatus().isFinal() || f.getParcelasPagas() >= f.getParcelas()) {
            throw new BusinessException("Este contrato não aceita mais pagamento de parcelas.");
        }
        int pagas = f.getParcelasPagas() + 1;
        f.setParcelasPagas(pagas);
        f.setStatus(pagas >= f.getParcelas() ? StatusFinanciamento.QUITADO : StatusFinanciamento.ATIVO);
        return FinanciamentoResponse.from(repository.save(f));
    }

    // Quitado e cancelado são finais. "Quitado" não se escolhe: só vem da última parcela paga.
    @Transactional
    public FinanciamentoResponse atualizarStatus(Long id, StatusFinanciamento novo) {
        Financiamento f = travar(id);
        if (f.getStatus().isFinal()) {
            throw new BusinessException("Este contrato não pode mais mudar de status.");
        }
        if (novo == StatusFinanciamento.QUITADO) {
            throw new ValidacaoException("status", "O contrato só é quitado pelo pagamento da última parcela.");
        }
        f.setStatus(novo);
        return FinanciamentoResponse.from(repository.save(f));
    }

    // Mesmas validações do cadastro (menos a do financiado, que aqui é calculado); nada é gravado.
    public SimulacaoResponse simular(SimulacaoRequest req) {
        validarValores(req.valorVeiculo(), req.entrada(), null, req.parcelas(), req.taxaMensal());
        return TabelaPrice.simular(req.valorVeiculo(), req.entrada(), req.parcelas(), req.taxaMensal());
    }

    // Regras de store.criarFinanciamento, na mesma ordem (a primeira que falhar é a devolvida).
    // valorFinanciado nulo = simulação (o financiado é derivado de valor − entrada).
    private void validarValores(BigDecimal valorVeiculo, BigDecimal entrada, BigDecimal valorFinanciado,
                                int parcelas, BigDecimal taxa) {
        if (valorVeiculo.signum() <= 0) {
            throw new ValidacaoException("valor_veiculo", "Informe um valor de veículo válido.");
        }
        if (entrada.signum() < 0 || entrada.compareTo(valorVeiculo) >= 0) {
            throw new ValidacaoException("entrada", "A entrada deve ser menor que o valor do veículo.");
        }
        if (valorFinanciado != null) {
            if (valorFinanciado.signum() <= 0) {
                throw new ValidacaoException("valor_financiado", "O valor financiado deve ser maior que zero.");
            }
            if (valorFinanciado.subtract(valorVeiculo.subtract(entrada)).abs().compareTo(TOLERANCIA) > 0) {
                throw new ValidacaoException("valor_financiado",
                        "O valor financiado deve corresponder ao valor do veículo menos a entrada.");
            }
        }
        if (!PARCELAS_VALIDAS.contains(parcelas)) {
            throw new ValidacaoException("parcelas", "Selecione uma quantidade de parcelas válida.");
        }
        if (taxa.signum() < 0) {
            throw new ValidacaoException("taxa_mensal", "A taxa mensal não pode ser negativa.");
        }
    }

    // Vendedor logado registra sempre em nome próprio (o campo do corpo é ignorado, como na venda);
    // admin/gerente informam o nome, que precisa resolver para um vendedor ativo, ou deixam vazio.
    private Funcionario vendedorDo(FinanciamentoRequest req, EscopoVendas escopo) {
        if (!escopo.irrestrito()) {
            return funcionarioRepository.findById(escopo.funcionarioId())
                    .orElseThrow(() -> new AcessoNegadoException(
                            "Sua conta não está vinculada a um funcionário, então não é possível registrar financiamentos."));
        }
        if (req.vendedor() == null || req.vendedor().isBlank()) {
            return null;
        }
        return VendedorAtivo.porNome(
                funcionarioRepository.findByCargoAndStatusOrderByNomeAsc(Cargo.VENDEDOR, StatusFuncionario.ATIVO),
                req.vendedor().trim());
    }

    private Financiamento travar(Long id) {
        return repository.travarPorId(id)
                .orElseThrow(() -> new EntityNotFoundException("Financiamento não encontrado."));
    }

    private static BigDecimal dinheiro(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }
}
