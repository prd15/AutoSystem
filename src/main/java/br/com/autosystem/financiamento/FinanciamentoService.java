package br.com.autosystem.financiamento;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.commons.Fuso;
import br.com.autosystem.commons.exception.AcessoNegadoException;
import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.commons.security.EscopoVendas;
import br.com.autosystem.commons.DescontoPrimeiraParcela;
import br.com.autosystem.configuracao.ConfiguracaoService;
import br.com.autosystem.financeiro.LancamentoService;
import br.com.autosystem.financeiro.SubsidioNoCaixa;
import br.com.autosystem.financiamento.dto.FinanciamentoDaVendaRequest;
import br.com.autosystem.financiamento.dto.FinanciamentoRequest;
import br.com.autosystem.financiamento.dto.FinanciamentoResponse;
import br.com.autosystem.financiamento.dto.SimulacaoRequest;
import br.com.autosystem.financiamento.dto.SimulacaoResponse;
import br.com.autosystem.funcionario.Cargo;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.funcionario.StatusFuncionario;
import br.com.autosystem.funcionario.VendedorAtivo;
import br.com.autosystem.parceiro.Parceiro;
import br.com.autosystem.parceiro.ParceiroService;
import br.com.autosystem.parceiro.TipoParceiro;
import br.com.autosystem.veiculo.StatusVeiculo;
import br.com.autosystem.veiculo.Veiculo;
import br.com.autosystem.veiculo.VeiculoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import static br.com.autosystem.commons.Dinheiro.dinheiro;

// Financiamentos (card C3). Regras e mensagens do front (store.criarFinanciamento); parcela e total sempre
// calculados aqui pela Tabela Price. Desde a V18 o contrato e de um banco parceiro e a loja so o acompanha
// ate a 1a parcela: nao ha mais pagamento parcela a parcela nem quitacao.
@Service
public class FinanciamentoService {

    private static final Set<Integer> PARCELAS_VALIDAS = Set.of(12, 24, 36, 48, 60, 72);
    // Mesma tolerancia do front ao conferir financiado = valor do veiculo − entrada e, no contrato
    // criado com a venda, valor do veiculo = valor da venda.
    private static final BigDecimal TOLERANCIA = new BigDecimal("0.01");
    private static final BigDecimal TAXA_MAXIMA = new BigDecimal("0.10");

    private final FinanciamentoRepository repository;
    private final ClienteRepository clienteRepository;
    private final VeiculoRepository veiculoRepository;
    private final FuncionarioRepository funcionarioRepository;
    private final ConfiguracaoService configuracaoService;
    private final ParceiroService parceiroService;
    private final LancamentoService lancamentoService;
    private final Clock clock;

    public FinanciamentoService(FinanciamentoRepository repository, ClienteRepository clienteRepository,
                                VeiculoRepository veiculoRepository, FuncionarioRepository funcionarioRepository,
                                ConfiguracaoService configuracaoService, ParceiroService parceiroService,
                                LancamentoService lancamentoService, Clock clock) {
        this.repository = repository;
        this.clienteRepository = clienteRepository;
        this.veiculoRepository = veiculoRepository;
        this.funcionarioRepository = funcionarioRepository;
        this.configuracaoService = configuracaoService;
        this.parceiroService = parceiroService;
        this.lancamentoService = lancamentoService;
        this.clock = clock;
    }

    // Vendedor logado vê só os próprios contratos (por vendedor_id); admin/gerente veem todos. emAtraso
    // (opcional) filtra pela 1a parcela vencida e nao confirmada.
    @Transactional(readOnly = true)
    public List<FinanciamentoResponse> listar(EscopoVendas escopo, Boolean emAtraso) {
        EscopoVendas alvo = escopo != null ? escopo : EscopoVendas.todas();
        List<Financiamento> contratos;
        if (alvo.irrestrito()) {
            contratos = repository.findAllByOrderByInicioDescIdDesc();
        } else if (alvo.semVinculoDefinido()) {
            contratos = List.of();
        } else {
            contratos = repository.findByVendedorIdOrderByInicioDescIdDesc(alvo.funcionarioId());
        }
        LocalDate hoje = LocalDate.now(clock);
        return contratos.stream()
                .map(f -> FinanciamentoResponse.from(f, hoje))
                .filter(r -> emAtraso == null || r.emAtraso() == emAtraso)
                .toList();
    }

    @Transactional
    public FinanciamentoResponse criar(FinanciamentoRequest req, EscopoVendas escopo) {
        EscopoVendas alvo = escopo != null ? escopo : EscopoVendas.todas();
        // Antes de qualquer consulta, como na venda: quem não pode registrar não descobre nada.
        if (alvo.semVinculoDefinido()) {
            throw new AcessoNegadoException(
                    "Sua conta não está vinculada a um funcionário, então não é possível registrar financiamentos.");
        }
        validarValores("", req.valorVeiculo(), null, req.entrada(), req.valorFinanciado(), req.parcelas(),
                req.taxaMensal());
        validarPrimeiraParcela("", req.inicio());
        StatusFinanciamento status = req.status() != null ? req.status() : StatusFinanciamento.EM_ANALISE;
        if (!StatusFinanciamento.INICIAIS.contains(status)) {
            throw new ValidacaoException("status",
                    "A situação inicial deve ser em análise, aprovado ou aguardando a 1ª parcela.");
        }
        Parceiro banco = parceiroService.parceiroAtivo(req.bancoId(), TipoParceiro.BANCO, "banco_id");

        Cliente cliente = clienteRepository.findById(req.clienteId())
                .orElseThrow(() -> new EntityNotFoundException("Cliente não encontrado."));
        Veiculo veiculo = veiculoRepository.findById(req.veiculoId())
                .orElseThrow(() -> new EntityNotFoundException("Veículo não encontrado."));
        // Contrato para financiar a compra de um carro que ja foi vendido nao tem o que pagar (a venda
        // com financiamento novo ja confere isso ao travar o veiculo).
        if (veiculo.getStatus() == StatusVeiculo.VENDIDO) {
            throw new BusinessException("Este veículo já foi vendido.");
        }
        exigirVeiculoSemFinanciamento(veiculo);

        Financiamento f = novoContrato(cliente, veiculo, vendedorDo(req, alvo), banco, req.valorVeiculo(),
                req.entrada(), dinheiro(req.valorFinanciado()), req.parcelas(), req.taxaMensal(), req.inicio());
        f.setStatus(status);
        f.setDescontoPrimeiraParcela(configuracaoService.descontoPrimeiraParcelaFinanciamento());
        return FinanciamentoResponse.from(repository.save(f), LocalDate.now(clock));
    }

    // Contrato criado junto com a venda (store.registrarVendaComNovoFinanciamento): mesmas regras do
    // cadastro, mais valor do veículo = valor da venda; financiado = valor − entrada e aguardando a 1a parcela.
    // Roda dentro da transação da venda, então se a venda falhar depois daqui o contrato também é
    // desfeito. O cliente só é obtido (e, se for novo, criado) depois que todas as regras passaram.
    // Erros de campo vêm prefixados com "financiamento.", que é onde o campo está no corpo da venda.
    @Transactional
    public Financiamento criarParaVenda(FinanciamentoDaVendaRequest req, BigDecimal valorVenda, Veiculo veiculo,
                                        Funcionario vendedor, Supplier<Cliente> cliente) {
        validarValores("financiamento.", req.valorVeiculo(), valorVenda, req.entrada(), null, req.parcelas(),
                req.taxaMensal());
        validarPrimeiraParcela("financiamento.", req.inicio());
        Parceiro banco = parceiroService.parceiroAtivo(req.bancoId(), TipoParceiro.BANCO, "financiamento.banco_id");
        exigirVeiculoSemFinanciamento(veiculo);

        BigDecimal financiado = dinheiro(req.valorVeiculo()).subtract(dinheiro(req.entrada()));
        Financiamento f = novoContrato(cliente.get(), veiculo, vendedor, banco, req.valorVeiculo(), req.entrada(),
                financiado, req.parcelas(), req.taxaMensal(), req.inicio());
        f.setStatus(StatusFinanciamento.AGUARDANDO_PRIMEIRA_PARCELA);
        f.setDescontoPrimeiraParcela(configuracaoService.descontoPrimeiraParcelaFinanciamento());
        return repository.save(f);
    }

    // Primeira parcela: depois de hoje e ate o prazo das Configuracoes (prazo_primeira_parcela, em dias).
    private void validarPrimeiraParcela(String prefixo, LocalDate inicio) {
        LocalDate hoje = LocalDate.now(clock);
        if (!inicio.isAfter(hoje)) {
            throw new ValidacaoException(prefixo + "inicio", "A data da primeira parcela deve ser depois de hoje.");
        }
        int prazo = configuracaoService.limites().prazoPrimeiraParcela();
        LocalDate limite = hoje.plusDays(prazo);
        if (inicio.isAfter(limite)) {
            throw new ValidacaoException(prefixo + "inicio", "A primeira parcela deve ser em até " + prazo
                    + " dias (até " + limite.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ").");
        }
    }

    private void exigirVeiculoSemFinanciamento(Veiculo veiculo) {
        if (repository.existsByVeiculoIdAndStatusNot(veiculo.getId(), StatusFinanciamento.CANCELADO)) {
            throw new BusinessException("Este veículo já possui um financiamento ativo.");
        }
    }

    // Parcela e total sempre pela Tabela Price, a partir do financiado já arredondado.
    private static Financiamento novoContrato(Cliente cliente, Veiculo veiculo, Funcionario vendedor, Parceiro banco,
                                              BigDecimal valorVeiculo, BigDecimal entrada, BigDecimal financiado,
                                              int parcelas, BigDecimal taxa, LocalDate inicio) {
        Financiamento f = new Financiamento();
        f.setCliente(cliente);
        f.setVeiculo(veiculo);
        f.setVendedor(vendedor);
        f.setBanco(banco);
        f.setValorVeiculo(dinheiro(valorVeiculo));
        f.setEntrada(dinheiro(entrada));
        f.setValorFinanciado(financiado);
        f.setParcelas(parcelas);
        f.setTaxaMensal(taxa.setScale(6, RoundingMode.HALF_UP));
        BigDecimal parcela = TabelaPrice.parcelaDoContrato(f.getValorFinanciado(), f.getTaxaMensal(), f.getParcelas());
        f.setValorParcela(parcela);
        f.setValorTotalFinanciamento(TabelaPrice.totalDoContrato(parcela, f.getParcelas()));
        f.setInicio(inicio);
        return f;
    }

    // primeira_parcela_paga so vem da confirmacao; ela e cancelado sao finais (409).
    @Transactional
    public FinanciamentoResponse atualizarStatus(Long id, StatusFinanciamento novo) {
        Financiamento f = travar(id);
        exigirNaoFinal(f);
        if (novo == StatusFinanciamento.PRIMEIRA_PARCELA_PAGA) {
            throw new ValidacaoException("status", "A 1ª parcela é marcada como paga pela confirmação da 1ª parcela.");
        }
        // Cancelar o contrato que pagou uma venda deixaria a venda "financiada" por um contrato que
        // nao existe mais (e o carro vendido livre para outro financiamento).
        if (novo == StatusFinanciamento.CANCELADO && repository.pagouUmaVenda(id)) {
            throw new BusinessException("Este contrato pagou uma venda e não pode ser cancelado.");
        }
        // Com a venda feita o banco ja liberou o dinheiro: o contrato nao volta para analise nem para aprovado.
        if ((novo == StatusFinanciamento.EM_ANALISE || novo == StatusFinanciamento.APROVADO)
                && repository.pagouUmaVenda(id)) {
            throw new BusinessException("Este contrato pagou uma venda e não volta para em análise nem para aprovado.");
        }
        f.setStatus(novo);
        return FinanciamentoResponse.from(repository.save(f), LocalDate.now(clock));
    }

    // POST /api/financiamentos/{id}/primeira-parcela (admin e gerente): o cliente pagou a 1a parcela ao banco.
    // Daqui em diante a divida e entre o cliente e o banco e o contrato nao muda mais de status. Paga ate o
    // vencimento (inicio), vale o desconto gravado no contrato e a loja lanca o subsidio no caixa.
    @Transactional
    public FinanciamentoResponse confirmarPrimeiraParcela(Long id, LocalDate dataPagamento) {
        Financiamento f = travar(id);
        exigirNaoFinal(f);
        if (f.getStatus() != StatusFinanciamento.AGUARDANDO_PRIMEIRA_PARCELA) {
            throw new BusinessException("Só contratos aguardando a 1ª parcela podem ter a 1ª parcela confirmada.");
        }
        validarDataDoPagamento(dataPagamento, Fuso.dataDe(f.getCriadoEm()));
        BigDecimal desconto = DescontoPrimeiraParcela.naConfirmacao(f.getValorParcela(),
                f.getDescontoPrimeiraParcela(), f.getInicio(), dataPagamento);
        if (desconto.signum() > 0) {
            lancamentoService.registrarSubsidio(new SubsidioNoCaixa(
                    "Financiamento #" + f.getId() + " · " + f.getBanco().getNome() + " · " + f.getCliente().getNome(),
                    desconto, dataPagamento, f.getVeiculo().getId()));
        }
        f.setPrimeiraParcelaDesconto(desconto);
        f.setPrimeiraParcelaPagaEm(dataPagamento);
        f.setStatus(StatusFinanciamento.PRIMEIRA_PARCELA_PAGA);
        return FinanciamentoResponse.from(repository.save(f), LocalDate.now(clock));
    }

    private static void exigirNaoFinal(Financiamento f) {
        if (f.getStatus() == StatusFinanciamento.PRIMEIRA_PARCELA_PAGA) {
            throw new BusinessException("A 1ª parcela deste contrato já foi confirmada e ele não muda mais de status.");
        }
        if (f.getStatus() == StatusFinanciamento.CANCELADO) {
            throw new BusinessException("Este contrato foi cancelado e não muda mais de status.");
        }
    }

    // Nao futura (no fuso da loja) nem anterior ao cadastro do contrato.
    private void validarDataDoPagamento(LocalDate dataPagamento, LocalDate cadastro) {
        if (dataPagamento.isAfter(LocalDate.now(clock))) {
            throw new ValidacaoException("data_pagamento", "A data do pagamento não pode ser futura.");
        }
        if (cadastro != null && dataPagamento.isBefore(cadastro)) {
            throw new ValidacaoException("data_pagamento", "A data do pagamento não pode ser anterior ao cadastro do "
                    + "contrato (" + cadastro.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ").");
        }
    }

    // Mesmas validações do cadastro (menos a do financiado, que aqui é calculado); nada é gravado.
    public SimulacaoResponse simular(SimulacaoRequest req) {
        validarValores("", req.valorVeiculo(), null, req.entrada(), null, req.parcelas(), req.taxaMensal());
        return TabelaPrice.simular(req.valorVeiculo(), req.entrada(), req.parcelas(), req.taxaMensal(),
                configuracaoService.descontoPrimeiraParcelaFinanciamento());
    }

    // Regras de store.criarFinanciamento, na mesma ordem (a primeira que falhar é a devolvida).
    // valorFinanciado nulo = o financiado é derivado de valor − entrada (simulação e venda).
    // valorVenda: só no contrato criado com a venda, que tem de financiar o valor negociado.
    // prefixo: onde os campos ficam no corpo ("" no cadastro, "financiamento." na venda).
    private void validarValores(String prefixo, BigDecimal valorVeiculo, BigDecimal valorVenda, BigDecimal entrada,
                                BigDecimal valorFinanciado, int parcelas, BigDecimal taxa) {
        if (valorVeiculo.signum() <= 0) {
            throw new ValidacaoException(prefixo + "valor_veiculo", "Informe um valor de veículo válido.");
        }
        if (valorVenda != null && valorVeiculo.subtract(valorVenda).abs().compareTo(TOLERANCIA) > 0) {
            throw new ValidacaoException(prefixo + "valor_veiculo",
                    "O valor do veículo no financiamento deve ser igual ao valor negociado na venda.");
        }
        if (entrada.signum() < 0 || entrada.compareTo(valorVeiculo) >= 0) {
            throw new ValidacaoException(prefixo + "entrada", "A entrada deve ser menor que o valor do veículo.");
        }
        if (valorFinanciado != null) {
            if (valorFinanciado.signum() <= 0) {
                throw new ValidacaoException(prefixo + "valor_financiado", "O valor financiado deve ser maior que zero.");
            }
            if (valorFinanciado.subtract(valorVeiculo.subtract(entrada)).abs().compareTo(TOLERANCIA) > 0) {
                throw new ValidacaoException(prefixo + "valor_financiado",
                        "O valor financiado deve corresponder ao valor do veículo menos a entrada.");
            }
        }
        if (!PARCELAS_VALIDAS.contains(parcelas)) {
            throw new ValidacaoException(prefixo + "parcelas", "Selecione uma quantidade de parcelas válida.");
        }
        if (taxa.signum() < 0) {
            throw new ValidacaoException(prefixo + "taxa_mensal", "A taxa mensal não pode ser negativa.");
        }
        // A taxa e fracao mensal (0.0189 = 1,89% a.m.). Teto de 10% a.m. contra o erro mais comum:
        // digitar 1.89 querendo dizer 1,89% (seria 189% ao mes).
        if (taxa.compareTo(TAXA_MAXIMA) > 0) {
            throw new ValidacaoException(prefixo + "taxa_mensal",
                    "A taxa mensal deve ser de no máximo 10% (0.10). Informe em fração: 1,89% a.m. = 0.0189.");
        }
        // Financiado pequeno demais para o prazo: a parcela arredondaria para R$ 0,00.
        BigDecimal financiado = valorVeiculo.subtract(entrada);
        if (TabelaPrice.parcelaDoContrato(financiado, taxa, parcelas).signum() <= 0) {
            throw new ValidacaoException(prefixo + "valor_financiado",
                    "O valor financiado é baixo demais para esse número de parcelas.");
        }
    }

    // Vendedor logado registra sempre em nome próprio (o campo do corpo é ignorado, como na venda);
    // admin/gerente informam o vendedor_id ou o nome, que precisa resolver para um vendedor ativo,
    // ou deixam vazio.
    private Funcionario vendedorDo(FinanciamentoRequest req, EscopoVendas escopo) {
        if (!escopo.irrestrito()) {
            Funcionario proprio = funcionarioRepository.findById(escopo.funcionarioId())
                    .orElseThrow(() -> new AcessoNegadoException(
                            "Sua conta não está vinculada a um funcionário, então não é possível registrar financiamentos."));
            // Como na venda: so vendedor ativo registra em nome proprio (um mecanico com perfil de
            // vendedor, por exemplo, nao).
            if (proprio.getCargo() != Cargo.VENDEDOR || proprio.getStatus() != StatusFuncionario.ATIVO) {
                throw new AcessoNegadoException(
                        "Sua conta não é de um vendedor ativo, então não é possível registrar financiamentos em seu nome.");
            }
            return proprio;
        }
        if (req.vendedorId() == null && (req.vendedor() == null || req.vendedor().isBlank())) {
            return null;
        }
        return VendedorAtivo.porIdOuNome(
                funcionarioRepository.findByCargoAndStatusOrderByNomeAsc(Cargo.VENDEDOR, StatusFuncionario.ATIVO),
                req.vendedorId(), req.vendedor(), "Nenhum vendedor ativo com este nome.");
    }

    private Financiamento travar(Long id) {
        return repository.travarPorId(id)
                .orElseThrow(() -> new EntityNotFoundException("Financiamento não encontrado."));
    }
}
