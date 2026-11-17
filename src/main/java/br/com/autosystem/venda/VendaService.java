package br.com.autosystem.venda;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.cliente.ClienteService;
import br.com.autosystem.cliente.dto.ClienteRequest;
import br.com.autosystem.commons.exception.AcessoNegadoException;
import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.commons.security.EscopoVendas;
import br.com.autosystem.configuracao.ConfiguracaoService;
import br.com.autosystem.consorcio.Consorcio;
import br.com.autosystem.consorcio.ConsorcioRepository;
import br.com.autosystem.consorcio.StatusConsorcio;
import br.com.autosystem.financeiro.FormaPagamento;
import br.com.autosystem.financeiro.LancamentoService;
import br.com.autosystem.financeiro.VendaNoCaixa;
import br.com.autosystem.financiamento.Financiamento;
import br.com.autosystem.financiamento.FinanciamentoRepository;
import br.com.autosystem.financiamento.FinanciamentoService;
import br.com.autosystem.financiamento.StatusFinanciamento;
import br.com.autosystem.financiamento.dto.FinanciamentoDaVendaRequest;
import br.com.autosystem.funcionario.Cargo;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.funcionario.StatusFuncionario;
import br.com.autosystem.funcionario.VendedorAtivo;
import br.com.autosystem.indicador.IndicadorService;
import br.com.autosystem.reserva.Reserva;
import br.com.autosystem.reserva.ReservaService;
import br.com.autosystem.veiculo.StatusVeiculo;
import br.com.autosystem.veiculo.Veiculo;
import br.com.autosystem.veiculo.VeiculoRepository;
import br.com.autosystem.venda.dto.ClienteDaVenda;
import br.com.autosystem.venda.dto.VendaComFinanciamentoRequest;
import br.com.autosystem.venda.dto.VendaDetalheResponse;
import br.com.autosystem.venda.dto.VendaRegistradaResponse;
import br.com.autosystem.venda.dto.VendaRequest;
import br.com.autosystem.venda.dto.VendaResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static br.com.autosystem.commons.Dinheiro.dinheiro;
import static br.com.autosystem.commons.Dinheiro.emReais;

@Service
public class VendaService {

    private static final String ACESSO_NEGADO_VENDA =
            "Você não tem permissão para acessar uma venda de outro vendedor.";
    private static final String SEM_VINCULO =
            "Sua conta não está vinculada a um funcionário, então não é possível registrar vendas.";
    private static final String VENDEDOR_INVALIDO = "Selecione um vendedor ativo cadastrado.";

    private static final LocalDate DATA_MINIMA = LocalDate.of(2000, 1, 1);
    private static final LocalDate DATA_MAXIMA = LocalDate.of(2100, 12, 31);

    // Teto de desconto (em %): vem de configuracoes.comercial.limite_desconto, que so o admin
    // altera e que a propria API limita a 10% (decisao do P.O. de 18/09/2026).
    private static final BigDecimal CEM = new BigDecimal("100");
    // Mesma tolerancia do front (store.validarDescontoVenda) na comparacao com o teto.
    private static final BigDecimal TOLERANCIA_DESCONTO = new BigDecimal("0.000001");
    // Mesma tolerancia do FinanciamentoService ao conferir valor do contrato x valor da venda.
    private static final BigDecimal TOLERANCIA_CONTRATO = new BigDecimal("0.01");

    private final VendaRepository vendaRepository;
    private final VeiculoRepository veiculoRepository;
    private final ClienteRepository clienteRepository;
    private final ClienteService clienteService;
    private final FuncionarioRepository funcionarioRepository;
    private final FinanciamentoRepository financiamentoRepository;
    private final FinanciamentoService financiamentoService;
    private final ConsorcioRepository consorcioRepository;
    private final LancamentoService lancamentoService;
    private final IndicadorService indicadorService;
    private final ConfiguracaoService configuracaoService;
    private final ReservaService reservaService;
    private final Clock clock;

    public VendaService(VendaRepository vendaRepository,
                        VeiculoRepository veiculoRepository,
                        ClienteRepository clienteRepository,
                        ClienteService clienteService,
                        FuncionarioRepository funcionarioRepository,
                        FinanciamentoRepository financiamentoRepository,
                        FinanciamentoService financiamentoService,
                        ConsorcioRepository consorcioRepository,
                        LancamentoService lancamentoService,
                        IndicadorService indicadorService,
                        ConfiguracaoService configuracaoService,
                        ReservaService reservaService,
                        Clock clock) {
        this.vendaRepository = vendaRepository;
        this.veiculoRepository = veiculoRepository;
        this.clienteRepository = clienteRepository;
        this.clienteService = clienteService;
        this.funcionarioRepository = funcionarioRepository;
        this.financiamentoRepository = financiamentoRepository;
        this.financiamentoService = financiamentoService;
        this.consorcioRepository = consorcioRepository;
        this.lancamentoService = lancamentoService;
        this.indicadorService = indicadorService;
        this.configuracaoService = configuracaoService;
        this.reservaService = reservaService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<VendaResponse> listar(LocalDate de, LocalDate ate) {
        return listar(de, ate, EscopoVendas.todas());
    }

    // Filtra-vendedor do card B3, por vendedor_id. Vendedor sem vinculo nao ve nada.
    @Transactional(readOnly = true)
    public List<VendaResponse> listar(LocalDate de, LocalDate ate, EscopoVendas escopo) {
        EscopoVendas alvo = escopo != null ? escopo : EscopoVendas.todas();
        if (alvo.semVinculoDefinido()) {
            return List.of();
        }

        boolean semPeriodo = de == null && ate == null;
        LocalDate ini = de != null ? de : DATA_MINIMA;
        LocalDate fim = ate != null ? ate : DATA_MAXIMA;

        List<Venda> vendas;
        if (alvo.irrestrito()) {
            vendas = semPeriodo
                    ? vendaRepository.findAllByOrderByDataVendaDescIdDesc()
                    : vendaRepository.findByDataVendaBetweenOrderByDataVendaDescIdDesc(ini, fim);
        } else {
            Long vendedorId = alvo.funcionarioId();
            vendas = semPeriodo
                    ? vendaRepository.findByVendedorIdOrderByDataVendaDescIdDesc(vendedorId)
                    : vendaRepository.findByVendedorIdAndDataVendaBetweenOrderByDataVendaDescIdDesc(vendedorId, ini, fim);
        }
        return vendas.stream().map(VendaResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public VendaDetalheResponse buscarPorId(Long id) {
        return buscarPorId(id, EscopoVendas.todas());
    }

    // Mesmo escopo da listagem: vendedor so alcanca as proprias vendas; pedir a de outro da 403
    // (e nao 404, que mentiria sobre a venda nao existir). Autorizacao por vendedor_id.
    @Transactional(readOnly = true)
    public VendaDetalheResponse buscarPorId(Long id, EscopoVendas escopo) {
        EscopoVendas alvo = escopo != null ? escopo : EscopoVendas.todas();
        // Sem vinculo, nenhuma venda e dele: nega antes de consultar, senao id existente daria 403 e
        // id inexistente daria 404, revelando quais vendas existem.
        if (alvo.semVinculoDefinido()) {
            throw new AcessoNegadoException(ACESSO_NEGADO_VENDA);
        }
        Venda venda = vendaRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Venda não encontrada."));
        if (!alvo.alcanca(venda.getVendedor().getId())) {
            throw new AcessoNegadoException(ACESSO_NEGADO_VENDA);
        }
        return VendaDetalheResponse.from(venda, LocalDate.now(clock));
    }

    @Transactional
    public VendaRegistradaResponse registrar(VendaRequest req) {
        return registrar(req, EscopoVendas.todas());
    }

    // POST /api/vendas (store.registrarVenda, regras e mensagens na mesma ordem). Tudo numa
    // transacao: cliente novo, venda, veiculo vendido, contrato/cota atualizados, os 2 lancamentos e a
    // leitura dos indicadores da resposta; qualquer erro desfaz tudo. Escopo irrestrito = admin/gerente, que registram em nome de quem
    // quiserem; escopo vinculado = vendedor logado, e ai a venda sai obrigatoriamente no nome dele
    // (o campo do corpo e ignorado, senao daria para transferir a comissao para outra pessoa).
    @Transactional
    public VendaRegistradaResponse registrar(VendaRequest req, EscopoVendas escopo) {
        EscopoVendas alvo = exigirVinculo(escopo);
        FormaPagamentoVenda forma = req.formaPagamento();

        Veiculo veiculo = veiculoVendavel(req.veiculoId());
        BigDecimal valorVenda = dinheiro(req.valorVenda());
        validarDesconto(veiculo.getPreco(), valorVenda, forma);
        validarAcrescimoEData(veiculo.getPreco(), valorVenda, req.dataVenda());
        Funcionario vendedor = vendedorDaVenda(req.vendedor(), req.vendedorId(), alvo);
        Cliente clienteExistente = clienteExistente(req.clienteId(), req.cliente());
        Reserva reserva = reservaDoComprador(veiculo, clienteExistente);

        if (forma == FormaPagamentoVenda.AVISTA
                && (req.financiamentoId() != null || req.consorcioId() != null)) {
            throw new ValidacaoException("forma_pagamento",
                    "Venda à vista não deve possuir financiamento ou consórcio vinculado.");
        }
        Financiamento financiamento = forma == FormaPagamentoVenda.FINANCIAMENTO
                ? financiamentoUsavel(req, clienteExistente, vendedor, valorVenda) : null;
        Consorcio consorcio = forma == FormaPagamentoVenda.CONSORCIO
                ? consorcioUsavel(req, clienteExistente, valorVenda) : null;

        Cliente cliente = clienteExistente != null ? clienteExistente : clienteService.criar(req.cliente());

        // store.ts:1060-1084: o contrato ganha o vendedor da venda quando nao tinha e passa a aguardar a 1a parcela;
        // a cota fica com o veiculo e e encerrada (a carta foi usada).
        if (financiamento != null) {
            if (financiamento.getVendedor() == null) {
                financiamento.setVendedor(vendedor);
            }
            financiamento.setStatus(StatusFinanciamento.AGUARDANDO_PRIMEIRA_PARCELA);
        }
        if (consorcio != null) {
            consorcio.setVeiculo(veiculo);
            consorcio.setStatus(StatusConsorcio.ENCERRADO);
        }

        return gravar(veiculo, cliente, vendedor, valorVenda, req.dataVenda(), forma, financiamento, consorcio,
                reserva, alvo);
    }

    // POST /api/vendas/com-financiamento (store.registrarVendaComNovoFinanciamento): cria o contrato
    // (ativo) e a venda financiada por ele, e depois grava igual ao POST /api/vendas. Uma transacao.
    @Transactional
    public VendaRegistradaResponse registrarComFinanciamento(VendaComFinanciamentoRequest req, EscopoVendas escopo) {
        EscopoVendas alvo = exigirVinculo(escopo);

        Veiculo veiculo = veiculoVendavel(req.veiculoId());
        BigDecimal valorVenda = dinheiro(req.valorVenda());
        validarDesconto(veiculo.getPreco(), valorVenda, FormaPagamentoVenda.FINANCIAMENTO);
        validarAcrescimoEData(veiculo.getPreco(), valorVenda, req.dataVenda());
        Cliente clienteExistente = clienteExistente(req.clienteId(), req.cliente());
        Funcionario vendedor = vendedorDaVenda(req.vendedor(), req.vendedorId(), alvo);
        Reserva reserva = reservaDoComprador(veiculo, clienteExistente);

        // O cliente novo so e criado depois das regras do contrato, como no POST /api/vendas.
        Financiamento financiamento = financiamentoService.criarParaVenda(req.financiamento(), valorVenda, veiculo,
                vendedor, () -> clienteExistente != null ? clienteExistente : clienteService.criar(req.cliente()));

        return gravar(veiculo, financiamento.getCliente(), vendedor, valorVenda, req.dataVenda(),
                FormaPagamentoVenda.FINANCIAMENTO, financiamento, null, reserva, alvo);
    }

    // Antes de qualquer consulta: quem nao pode registrar nao descobre por 404/409/422 se o
    // veiculo existe ou se ja foi vendido.
    private static EscopoVendas exigirVinculo(EscopoVendas escopo) {
        EscopoVendas alvo = escopo != null ? escopo : EscopoVendas.todas();
        if (alvo.semVinculoDefinido()) {
            throw new AcessoNegadoException(SEM_VINCULO);
        }
        return alvo;
    }

    // Trava a linha do veiculo ate o fim da transacao: duas vendas simultaneas do mesmo carro passam
    // uma de cada vez, e a segunda recebe o 409 abaixo.
    private Veiculo veiculoVendavel(Long veiculoId) {
        Veiculo veiculo = veiculoRepository.travarPorId(veiculoId)
                .orElseThrow(() -> new EntityNotFoundException("Veículo não encontrado."));
        if (veiculo.getStatus() == StatusVeiculo.VENDIDO) {
            throw new BusinessException("Este veículo já foi vendido.");
        }
        return veiculo;
    }

    // Veiculo reservado so vai para o cliente da reserva (decisao do P.O. de 05/11/2026); devolve a reserva,
    // que a venda converte. Cliente novo nunca e o da reserva. Reserva vencida nao segura mais o carro.
    private Reserva reservaDoComprador(Veiculo veiculo, Cliente clienteExistente) {
        Reserva reserva = reservaService.vigente(veiculo).orElse(null);
        if (reserva != null && (clienteExistente == null
                || !reserva.getCliente().getId().equals(clienteExistente.getId()))) {
            String mensagem = "Este veículo está reservado para outro cliente até "
                    + reserva.getValidaAte().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ".";
            // campos.cliente_id: o front destaca o campo do cliente sem depender do texto da mensagem.
            throw new BusinessException(mensagem, "cliente_id", mensagem);
        }
        return reserva;
    }

    // cliente_id OU cliente (decisao do P.O. de 18/09/2026), nunca os dois nem nenhum: o
    // @ClienteDaVenda ja barra no controller; aqui vale para quem chama o service direto. Devolve o
    // cliente existente, ou null quando a venda traz um cliente novo (criado so depois de todas as
    // regras passarem, para um cadastro rapido nao virar insert desfeito a cada erro de digitacao).
    private Cliente clienteExistente(Long clienteId, ClienteRequest novo) {
        String erro = ClienteDaVenda.Validador.erro(clienteId, novo);
        if (erro != null) {
            throw new ValidacaoException("cliente_id", erro);
        }
        if (clienteId == null) {
            return null;
        }
        return clienteRepository.findById(clienteId)
                .orElseThrow(() -> new EntityNotFoundException("Cliente não encontrado."));
    }

    // Vendedor da venda: funcionario de cargo vendedor e status ativo. Vendedor logado e sempre ele
    // proprio (se foi desligado, nao registra); admin/gerente informam o vendedor_id ou o nome, que
    // precisa resolver para exatamente um vendedor ativo (com homonimos, so o vendedor_id resolve:
    // pelo nome a venda poderia nascer no vendedor errado).
    private Funcionario vendedorDaVenda(String nomeDoCorpo, Long idDoCorpo, EscopoVendas escopo) {
        if (!escopo.irrestrito()) {
            return funcionarioRepository.findById(escopo.funcionarioId())
                    .filter(f -> f.getCargo() == Cargo.VENDEDOR && f.getStatus() == StatusFuncionario.ATIVO)
                    .orElseThrow(() -> new ValidacaoException("vendedor", VENDEDOR_INVALIDO));
        }
        if (idDoCorpo == null && (nomeDoCorpo == null || nomeDoCorpo.isBlank())) {
            throw new ValidacaoException("vendedor", "O vendedor é obrigatório");
        }
        return VendedorAtivo.porIdOuNome(
                funcionarioRepository.findByCargoAndStatusOrderByNomeAsc(Cargo.VENDEDOR, StatusFuncionario.ATIVO),
                idDoCorpo, nomeDoCorpo, VENDEDOR_INVALIDO);
    }

    // Regras do financiamento existente (store.ts:1025-1067), na ordem do front. Trava o contrato:
    // duas vendas simultaneas com ele passam uma de cada vez.
    private Financiamento financiamentoUsavel(VendaRequest req, Cliente clienteExistente, Funcionario vendedor,
                                              BigDecimal valorVenda) {
        if (req.financiamentoId() == null) {
            throw new ValidacaoException("financiamento_id", "Selecione o financiamento utilizado na venda.");
        }
        Financiamento f = financiamentoRepository.travarPorId(req.financiamentoId())
                .orElseThrow(() -> new EntityNotFoundException("Financiamento não encontrado."));
        if (!doCliente(f.getCliente(), clienteExistente)) {
            throw new ValidacaoException("financiamento_id", "O financiamento selecionado pertence a outro cliente.");
        }
        if (!f.getVeiculo().getId().equals(req.veiculoId())) {
            throw new ValidacaoException("financiamento_id", "O financiamento selecionado pertence a outro veículo.");
        }
        if (f.getVendedor() != null && !f.getVendedor().getId().equals(vendedor.getId())) {
            throw new ValidacaoException("financiamento_id", "Este financiamento está vinculado a outro vendedor.");
        }
        if (f.getStatus() != StatusFinanciamento.APROVADO
                && f.getStatus() != StatusFinanciamento.AGUARDANDO_PRIMEIRA_PARCELA) {
            throw new ValidacaoException("financiamento_id",
                    "O financiamento precisa estar aprovado ou aguardando a 1ª parcela para concluir a venda.");
        }
        // Mesma regra da venda com financiamento novo: o contrato financia o valor negociado.
        if (f.getValorVeiculo().subtract(valorVenda).abs().compareTo(TOLERANCIA_CONTRATO) > 0) {
            throw new ValidacaoException("financiamento_id", "O valor do veículo no financiamento ("
                    + emReais(f.getValorVeiculo()) + ") deve ser igual ao valor negociado na venda ("
                    + emReais(valorVenda) + ").");
        }
        if (req.consorcioId() != null) {
            throw new ValidacaoException("consorcio_id", "Uma venda financiada não pode usar consórcio ao mesmo tempo.");
        }
        return f;
    }

    // Regras da cota de consorcio (store.ts:1069-1110), na ordem do front, com a cota travada.
    private Consorcio consorcioUsavel(VendaRequest req, Cliente clienteExistente, BigDecimal valorVenda) {
        if (req.consorcioId() == null) {
            throw new ValidacaoException("consorcio_id", "Selecione a cota de consórcio utilizada na venda.");
        }
        Consorcio c = consorcioRepository.travarPorId(req.consorcioId())
                .orElseThrow(() -> new EntityNotFoundException("Consórcio não encontrado."));
        if (!doCliente(c.getCliente(), clienteExistente)) {
            throw new ValidacaoException("consorcio_id", "A cota selecionada pertence a outro cliente.");
        }
        if (c.getStatus() != StatusConsorcio.CONTEMPLADO) {
            throw new ValidacaoException("consorcio_id", "Somente uma cota contemplada pode ser utilizada na venda.");
        }
        if (c.getVeiculo() != null && !c.getVeiculo().getId().equals(req.veiculoId())) {
            throw new ValidacaoException("consorcio_id", "Esta cota já está vinculada a outro veículo.");
        }
        // O lance embutido saiu da propria carta: o que paga o veiculo e o credito que sobrou.
        BigDecimal credito = c.getCreditoLiquido();
        if (credito.compareTo(valorVenda) < 0) {
            throw new ValidacaoException("consorcio_id", credito.compareTo(c.getValorCarta()) < 0
                    ? "O crédito disponível da carta (" + emReais(credito)
                            + ", já descontado o lance embutido) é menor que o valor desta venda."
                    : "O valor da carta de crédito é menor que o valor desta venda.");
        }
        if (req.financiamentoId() != null) {
            throw new ValidacaoException("financiamento_id",
                    "Uma venda por consórcio não pode usar financiamento ao mesmo tempo.");
        }
        return c;
    }

    // Cliente novo (clienteExistente nulo) ainda nao tem contrato nem cota: tudo e "de outro cliente".
    private static boolean doCliente(Cliente dono, Cliente clienteExistente) {
        return clienteExistente != null && dono.getId().equals(clienteExistente.getId());
    }

    // O que as duas rotas gravam depois das regras (store.ts:1026-1105): a venda, o veiculo vendido
    // e os lancamentos de caixa (entrada paga + comissao pendente). Devolve o envelope com os
    // indicadores lidos na mesma transacao, ja com a venda: se a leitura falhar, nada fica gravado
    // (uma venda salva com resposta 500 levaria o usuario a repetir e receber "ja foi vendido").
    private VendaRegistradaResponse gravar(Veiculo veiculo, Cliente cliente, Funcionario vendedor,
                                           BigDecimal valorVenda, LocalDate dataVenda, FormaPagamentoVenda forma,
                                           Financiamento financiamento, Consorcio consorcio, Reserva reserva,
                                           EscopoVendas escopo) {
        Venda venda = new Venda();
        venda.setVeiculo(veiculo);
        venda.setCliente(cliente);
        venda.setVendedor(vendedor);
        venda.setValorVenda(valorVenda);
        venda.setDataVenda(dataVenda);
        venda.setFormaPagamento(forma);
        venda.setFinanciamento(financiamento);
        venda.setConsorcio(consorcio);
        Venda salva = vendaRepository.save(venda);

        // Regra: registrar a venda muda o status do veiculo automaticamente.
        veiculo.setStatus(StatusVeiculo.VENDIDO);
        if (reserva != null) {
            reservaService.converter(reserva);
        }

        lancamentoService.registrarVenda(new VendaNoCaixa(
                salva.getId(), veiculo.getId(), veiculo.getMarca(), veiculo.getModelo(), valorVenda, dataVenda,
                formaNoCaixa(forma), vendedor.getId(), vendedor.getNome(), vendedor.getComissao()));

        // As consultas dos indicadores sao SQL direto: o flush leva para o banco o que o JPA ainda segura.
        vendaRepository.flush();
        return new VendaRegistradaResponse(VendaDetalheResponse.from(salva, LocalDate.now(clock)), indicadorService.indicadores(escopo));
    }

    // Forma da entrada no caixa: financiamento e consorcio se repetem; a vista entra como pix.
    private static FormaPagamento formaNoCaixa(FormaPagamentoVenda forma) {
        return switch (forma) {
            case FINANCIAMENTO -> FormaPagamento.FINANCIAMENTO;
            case CONSORCIO -> FormaPagamento.CONSORCIO;
            case AVISTA -> FormaPagamento.PIX;
        };
    }

    // Limites das Configuracoes (decisao do P.O.): o valor negociado pode passar do preco de tabela em
    // no maximo venda_acrescimo_maximo % (agio), e a data da venda pode estar no maximo
    // venda_dias_retroativos dias no passado. Erros 422 em valor_venda e data_venda.
    private void validarAcrescimoEData(BigDecimal preco, BigDecimal valorVenda, LocalDate dataVenda) {
        var limites = configuracaoService.limites();
        if (preco != null && preco.signum() > 0) {
            BigDecimal maximo = dinheiro(preco.multiply(BigDecimal.valueOf(100).add(limites.vendaAcrescimoMaximo()))
                    .divide(BigDecimal.valueOf(100)));
            if (valorVenda.compareTo(maximo) > 0) {
                throw new ValidacaoException("valor_venda", "O valor da venda pode ser no máximo "
                        + formatarPercentual(limites.vendaAcrescimoMaximo()) + "% acima do preço do veículo ("
                        + emReais(maximo) + ").");
            }
        }
        LocalDate maisAntiga = LocalDate.now(clock).minusDays(limites.vendaDiasRetroativos());
        if (dataVenda.isBefore(maisAntiga)) {
            throw new ValidacaoException("data_venda", "A data da venda pode ser de no máximo "
                    + limites.vendaDiasRetroativos() + " dias atrás (a partir de "
                    + maisAntiga.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ").");
        }
    }

    // Desconto = preco de tabela menos o valor negociado (so quando ha desconto de fato;
    // venda a tabela ou acima dela -- agio -- e sempre livre). Regra: desconto so em venda
    // a vista. Erro 422 no campo valor_venda, como o formulario do front espera.
    private void validarDesconto(BigDecimal preco, BigDecimal valorVenda, FormaPagamentoVenda forma) {
        boolean temDesconto = preco != null && valorVenda != null
                && preco.signum() > 0 && valorVenda.compareTo(preco) < 0;
        if (!temDesconto) {
            return;
        }
        if (forma != FormaPagamentoVenda.AVISTA) {
            throw new ValidacaoException("valor_venda", "Desconto é permitido somente em vendas à vista.");
        }
        // Regra: desconto (a vista) nao pode passar do teto. Mesma mensagem/formato do front
        // (store.validarDescontoVenda): mostra o percentual com 2 casas e virgula.
        BigDecimal percentual = preco.subtract(valorVenda)
                .multiply(CEM)
                .divide(preco, 6, RoundingMode.HALF_UP);
        BigDecimal limite = configuracaoService.limiteDesconto();
        if (percentual.compareTo(limite.add(TOLERANCIA_DESCONTO)) > 0) {
            throw new ValidacaoException("valor_venda",
                    "O desconto de " + formatarPercentual(percentual)
                            + "% ultrapassa o limite permitido de "
                            + formatarPercentual(limite) + "%.");
        }
    }

    // Percentual com 2 casas e virgula decimal, como o front exibe (ex.: "15,00").
    private String formatarPercentual(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }

}
