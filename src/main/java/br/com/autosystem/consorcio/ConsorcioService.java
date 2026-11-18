package br.com.autosystem.consorcio;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.commons.exception.AcessoNegadoException;
import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.commons.security.EscopoVendas;
import br.com.autosystem.commons.DescontoPrimeiraParcela;
import br.com.autosystem.configuracao.ConfiguracaoService;
import br.com.autosystem.configuracao.ConfiguracaoService.Limites;
import br.com.autosystem.consorcio.dto.ConsorcioRequest;
import br.com.autosystem.consorcio.dto.ConsorcioResponse;
import br.com.autosystem.consorcio.dto.GrupoConsorcioResponse;
import br.com.autosystem.financeiro.LancamentoService;
import br.com.autosystem.financeiro.SubsidioNoCaixa;
import br.com.autosystem.funcionario.Cargo;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.funcionario.StatusFuncionario;
import br.com.autosystem.funcionario.VendedorAtivo;
import br.com.autosystem.parceiro.Parceiro;
import br.com.autosystem.parceiro.ParceiroService;
import br.com.autosystem.parceiro.TipoParceiro;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;

import static br.com.autosystem.commons.Dinheiro.dinheiro;
import static br.com.autosystem.commons.Dinheiro.emReais;

// Consórcios (card C4). Regras e mensagens de consorcio-sheet.tsx; taxas sempre do grupo e total/
// parcela calculados aqui (calcularPlanoConsorcio). O lance fixo e o teto do lance embutido também
// são do grupo (LanceConsorcio). Vendedor logado vê, registra e altera só as próprias cotas;
// excluir é de admin/gerente (matriz do SegurancaConfig).
@Service
public class ConsorcioService {

    static final Set<Integer> PARCELAS_VALIDAS = Set.of(36, 48, 60, 72, 80, 100, 120);
    private static final BigDecimal CARTA_MINIMA = new BigDecimal("10000.00");
    private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String SEM_VINCULO =
            "Sua conta não está vinculada a um funcionário, então não é possível registrar consórcios.";

    private final ConsorcioRepository repository;
    private final GrupoConsorcioRepository grupoRepository;
    private final ClienteRepository clienteRepository;
    private final FuncionarioRepository funcionarioRepository;
    private final ConfiguracaoService configuracaoService;
    private final ParceiroService parceiroService;
    private final LancamentoService lancamentoService;
    private final Clock clock;

    public ConsorcioService(ConsorcioRepository repository, GrupoConsorcioRepository grupoRepository,
                            ClienteRepository clienteRepository, FuncionarioRepository funcionarioRepository,
                            ConfiguracaoService configuracaoService, ParceiroService parceiroService,
                            LancamentoService lancamentoService, Clock clock) {
        this.repository = repository;
        this.grupoRepository = grupoRepository;
        this.clienteRepository = clienteRepository;
        this.funcionarioRepository = funcionarioRepository;
        this.configuracaoService = configuracaoService;
        this.parceiroService = parceiroService;
        this.lancamentoService = lancamentoService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<GrupoConsorcioResponse> grupos() {
        Limites limites = configuracaoService.limites();
        return grupoRepository.findAllByOrderByLimiteCartaAsc().stream()
                .map(g -> GrupoConsorcioResponse.from(g,
                        LanceConsorcio.percentualFixo(g.getLanceFixoPercentual(), limites.lanceFixoMinimo(),
                                limites.lanceFixoMaximo()),
                        LanceConsorcio.percentualMaximoEmbutido(g.getLanceEmbutidoMaximo(),
                                limites.lanceEmbutidoMaximo())))
                .toList();
    }

    // PUT /api/consorcios/grupos/{codigo}/administradora (so admin): o grupo passa a pertencer a esta
    // administradora parceira ativa. As cotas ja feitas continuam com a administradora com que foram feitas.
    @Transactional
    public GrupoConsorcioResponse vincularAdministradora(String codigo, Long administradoraId) {
        GrupoConsorcio grupo = grupoRepository.findById(codigo)
                .orElseThrow(() -> new EntityNotFoundException("Grupo de consórcio não encontrado."));
        grupo.setAdministradora(parceiroService.parceiroAtivo(administradoraId, TipoParceiro.ADMINISTRADORA,
                "administradora_id"));
        Limites limites = configuracaoService.limites();
        return GrupoConsorcioResponse.from(grupoRepository.save(grupo),
                LanceConsorcio.percentualFixo(grupo.getLanceFixoPercentual(), limites.lanceFixoMinimo(),
                        limites.lanceFixoMaximo()),
                LanceConsorcio.percentualMaximoEmbutido(grupo.getLanceEmbutidoMaximo(), limites.lanceEmbutidoMaximo()));
    }

    // emAtraso (opcional) filtra pela 1a parcela vencida e nao confirmada.
    @Transactional(readOnly = true)
    public List<ConsorcioResponse> listar(EscopoVendas escopo, Boolean emAtraso) {
        EscopoVendas alvo = escopo != null ? escopo : EscopoVendas.todas();
        List<Consorcio> cotas;
        if (alvo.irrestrito()) {
            cotas = repository.findAllByOrderByDataAdesaoDescIdDesc();
        } else if (alvo.semVinculoDefinido()) {
            cotas = List.of();
        } else {
            cotas = repository.findByVendedorIdOrderByDataAdesaoDescIdDesc(alvo.funcionarioId());
        }
        LocalDate hoje = LocalDate.now(clock);
        return cotas.stream()
                .map(c -> ConsorcioResponse.from(c, hoje))
                .filter(r -> emAtraso == null || r.emAtraso() == emAtraso)
                .toList();
    }

    @Transactional
    public ConsorcioResponse criar(ConsorcioRequest req, EscopoVendas escopo) {
        EscopoVendas alvo = escopo != null ? escopo : EscopoVendas.todas();
        if (alvo.semVinculoDefinido()) {
            throw new AcessoNegadoException(SEM_VINCULO);
        }
        StatusConsorcio status = req.status() != null ? req.status() : StatusConsorcio.EM_ANALISE;
        if (!StatusConsorcio.INICIAIS.contains(status)) {
            throw new ValidacaoException("status", "A situação inicial deve ser em análise ou aguardando a 1ª parcela.");
        }
        // So no cadastro: cota antiga (adesao no passado) continua editavel.
        if (req.dataAdesao().isBefore(LocalDate.now(clock))) {
            throw new ValidacaoException("data_adesao", "A data de adesão não pode ser anterior a hoje.");
        }

        Consorcio cota = new Consorcio();
        aplicar(cota, req, alvo, status);
        cota.setDescontoPrimeiraParcela(configuracaoService.descontoPrimeiraParcelaConsorcio());
        cota.setNumeroCota(sortearNumeroCota(repository.numerosDeCotaEmUso(), ThreadLocalRandom.current()));
        return ConsorcioResponse.from(repository.save(cota), LocalDate.now(clock));
    }

    // Recalcula plano apenas quando carta/grupo/parcelas mudam; status preserva o histórico.
    @Transactional
    public ConsorcioResponse atualizar(Long id, ConsorcioRequest req, EscopoVendas escopo) {
        EscopoVendas alvo = escopo != null ? escopo : EscopoVendas.todas();
        // Travada, como na venda que usa a cota: editar ao mesmo tempo que a venda espera a venda
        // terminar e ja enxerga a cota encerrada (sem a trava, reabria a cota por cima).
        Consorcio cota = repository.travarPorId(id)
                .orElseThrow(() -> new EntityNotFoundException("Consórcio não encontrado."));
        if (!alvo.alcanca(cota.getVendedor() == null ? null : cota.getVendedor().getId())) {
            throw new AcessoNegadoException("Você só pode alterar os consórcios registrados em seu nome.");
        }
        if (cota.getStatus() == StatusConsorcio.ENCERRADO) {
            throw new BusinessException("Consórcios encerrados não podem ser alterados.");
        }
        StatusConsorcio status = req.status() != null ? req.status() : cota.getStatus();
        validarMudancaDeSituacao(cota.getStatus(), status);

        aplicar(cota, req, alvo, status);
        return ConsorcioResponse.from(repository.save(cota), LocalDate.now(clock));
    }

    @Transactional
    public void excluir(Long id) {
        Consorcio cota = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Consórcio não encontrado."));
        // Com a 1a parcela confirmada a cota ja e da administradora (e pode ter subsidio lancado no caixa).
        if (StatusConsorcio.PRIMEIRA_PARCELA_CONFIRMADA.contains(cota.getStatus())) {
            throw new BusinessException("Consórcios com a 1ª parcela confirmada não podem ser excluídos.");
        }
        repository.delete(cota);
    }

    // POST /api/consorcios/{id}/primeira-parcela (admin e gerente): o cliente pagou a 1a parcela a
    // administradora. A cota passa a ativa e daqui em diante so muda para contemplada. Paga ate o vencimento,
    // vale o desconto gravado na cota e a loja lanca o subsidio no caixa.
    @Transactional
    public ConsorcioResponse confirmarPrimeiraParcela(Long id, LocalDate dataPagamento) {
        Consorcio cota = repository.travarPorId(id)
                .orElseThrow(() -> new EntityNotFoundException("Consórcio não encontrado."));
        if (StatusConsorcio.PRIMEIRA_PARCELA_CONFIRMADA.contains(cota.getStatus())) {
            throw new BusinessException("A 1ª parcela desta cota já foi confirmada.");
        }
        if (cota.getStatus() != StatusConsorcio.AGUARDANDO_PRIMEIRA_PARCELA) {
            throw new BusinessException("Só cotas aguardando a 1ª parcela podem ter a 1ª parcela confirmada.");
        }
        if (dataPagamento.isAfter(LocalDate.now(clock))) {
            throw new ValidacaoException("data_pagamento", "A data do pagamento não pode ser futura.");
        }
        if (dataPagamento.isBefore(cota.getDataAdesao())) {
            throw new ValidacaoException("data_pagamento", "A data do pagamento não pode ser anterior à adesão ("
                    + cota.getDataAdesao().format(DATA_BR) + ").");
        }
        BigDecimal desconto = DescontoPrimeiraParcela.naConfirmacao(cota.getValorParcela(),
                cota.getDescontoPrimeiraParcela(), cota.getVencimentoPrimeiraParcela(), dataPagamento);
        if (desconto.signum() > 0) {
            lancamentoService.registrarSubsidio(new SubsidioNoCaixa("Consórcio cota " + cota.getNumeroCota() + " · "
                    + cota.getAdministradora().getNome() + " · " + cota.getCliente().getNome(), desconto, dataPagamento,
                    cota.getVeiculo() == null ? null : cota.getVeiculo().getId()));
        }
        cota.setPrimeiraParcelaDesconto(desconto);
        cota.setPrimeiraParcelaPagaEm(dataPagamento);
        cota.setStatus(StatusConsorcio.ATIVO);
        return ConsorcioResponse.from(repository.save(cota), LocalDate.now(clock));
    }

    // Antes da 1a parcela a cota circula entre em analise, aguardando e cancelada; ativa so pela confirmacao.
    // Depois dela (ativa ou contemplada) a unica mudanca e a contemplacao, informada pela administradora.
    private static void validarMudancaDeSituacao(StatusConsorcio atual, StatusConsorcio nova) {
        if (nova == atual) {
            return;
        }
        if (StatusConsorcio.PRIMEIRA_PARCELA_CONFIRMADA.contains(atual)) {
            if (atual == StatusConsorcio.ATIVO && nova == StatusConsorcio.CONTEMPLADO) {
                return;
            }
            throw new BusinessException("Depois de confirmada a 1ª parcela, a cota só muda de situação para contemplada.");
        }
        if (nova == StatusConsorcio.ATIVO) {
            throw new ValidacaoException("status", "A cota fica ativa pela confirmação da 1ª parcela.");
        }
        if (nova == StatusConsorcio.CONTEMPLADO) {
            throw new ValidacaoException("status", "Só a cota ativa, com a 1ª parcela confirmada, pode ser contemplada.");
        }
        if (!StatusConsorcio.ANTES_DA_PRIMEIRA_PARCELA.contains(nova)) {
            throw new ValidacaoException("status", "Situação inválida para a cota.");
        }
    }

    // Regras da tela, na ordem dela (a primeira que falhar é a devolvida), e plano com as taxas do grupo.
    private void aplicar(Consorcio cota, ConsorcioRequest req, EscopoVendas escopo, StatusConsorcio status) {
        Funcionario vendedor = vendedorDo(req, escopo, cota.getVendedor());
        GrupoConsorcio grupo = grupoRepository.findById(req.grupo().trim())
                .orElseThrow(() -> new ValidacaoException("grupo", "Selecione um grupo de consórcio."));
        Parceiro administradora = administradoraDaCota(cota, grupo);
        if (req.valorCarta().compareTo(grupo.getLimiteCarta()) > 0) {
            throw new ValidacaoException("valor_carta", "O valor da carta ultrapassa o limite deste grupo.");
        }
        if (!PARCELAS_VALIDAS.contains(req.parcelas())) {
            throw new ValidacaoException("parcelas", "Selecione uma quantidade de parcelas válida.");
        }
        TipoLance tipoLance = req.tipoLance() != null ? req.tipoLance() : TipoLance.SEM_LANCE;
        BigDecimal carta = dinheiro(req.valorCarta());
        boolean mesmaCarta = cota.getId() != null && carta.compareTo(cota.getValorCarta()) == 0;
        if (!mesmaCarta && carta.compareTo(CARTA_MINIMA) < 0) {
            throw new ValidacaoException("valor_carta", "O valor mínimo da carta é R$ 10.000,00 para novas cotas ou alteração do valor.");
        }
        Limites limites = configuracaoService.limites();
        boolean fixoHistorico = cota.getId() != null && cota.getTipoLance() == TipoLance.FIXO
                && cota.getPercentualLance() == null && tipoLance == TipoLance.FIXO;
        BigDecimal percentualLance = null;
        BigDecimal valorLance;
        if (fixoHistorico && req.percentualLance() == null) {
            if (!mesmaCarta || !grupo.getCodigo().equals(cota.getGrupo().getCodigo())
                    || (req.valorLance() != null && req.valorLance().compareTo(cota.getValorLance()) != 0)) {
                throw new ValidacaoException("percentual_lance", "Percentual original não registrado. Informe explicitamente o percentual para alterar a carta, o grupo ou o lance; o valor histórico não será recalculado automaticamente.");
            }
            valorLance = cota.getValorLance();
        } else {
            if (tipoLance == TipoLance.FIXO) {
                percentualLance = req.percentualLance() != null ? req.percentualLance()
                        : cota.getTipoLance() == TipoLance.FIXO && cota.getPercentualLance() != null
                        ? cota.getPercentualLance()
                        : LanceConsorcio.percentualFixo(grupo.getLanceFixoPercentual(), limites.lanceFixoMinimo(), limites.lanceFixoMaximo());
            }
            valorLance = valorDoLance(tipoLance, req.valorLance(), percentualLance, carta, grupo, limites);
        }
        LocalDate vencimento = vencimentoDaPrimeiraParcela(cota, req, limites);
        Cliente cliente = clienteRepository.findById(req.clienteId())
                .orElseThrow(() -> new EntityNotFoundException("Cliente não encontrado."));

        boolean preservarPlano = mesmaCarta && grupo.getCodigo().equals(cota.getGrupo().getCodigo())
                && req.parcelas() == cota.getParcelas();
        if (!preservarPlano) {
            PlanoConsorcio plano = PlanoConsorcio.calcular(carta, grupo.getTaxaAdministracao(),
                    grupo.getFundoReserva(), grupo.getSeguro(), req.parcelas());
            cota.setTaxaAdministracao(grupo.getTaxaAdministracao());
            cota.setFundoReserva(grupo.getFundoReserva());
            cota.setSeguro(grupo.getSeguro());
            cota.setValorTotalPlano(plano.valorTotalPlano());
            cota.setValorParcela(plano.valorParcela());
        }

        cota.setCliente(cliente);
        cota.setVendedor(vendedor);
        cota.setAdministradora(administradora);
        cota.setGrupo(grupo);
        cota.setValorCarta(carta);
        cota.setParcelas(req.parcelas());
        cota.setDataAdesao(req.dataAdesao());
        cota.setVencimentoPrimeiraParcela(vencimento);
        cota.setStatus(status);
        cota.setTipoLance(tipoLance);
        cota.setValorLance(valorLance);
        cota.setPercentualLance(percentualLance);
    }

    // Ausente: no cadastro e a data de adesao; na edicao fica o que estava, andando junto com a adesao se ela
    // mudar (mesma distancia em dias). Conferido no cadastro, quando vem no corpo ou quando a adesao muda: nao
    // antes da adesao nem depois do prazo da 1a parcela das Configuracoes.
    private static LocalDate vencimentoDaPrimeiraParcela(Consorcio cota, ConsorcioRequest req, Limites limites) {
        boolean nova = cota.getId() == null;
        if (!nova && req.vencimentoPrimeiraParcela() == null && req.dataAdesao().equals(cota.getDataAdesao())) {
            return cota.getVencimentoPrimeiraParcela();
        }
        LocalDate vencimento;
        if (req.vencimentoPrimeiraParcela() != null) {
            vencimento = req.vencimentoPrimeiraParcela();
        } else if (nova) {
            vencimento = req.dataAdesao();
        } else {
            vencimento = req.dataAdesao().plusDays(
                    ChronoUnit.DAYS.between(cota.getDataAdesao(), cota.getVencimentoPrimeiraParcela()));
        }
        if (vencimento.isBefore(req.dataAdesao())) {
            throw new ValidacaoException("vencimento_primeira_parcela",
                    "O vencimento da 1ª parcela não pode ser anterior à data de adesão.");
        }
        LocalDate limite = req.dataAdesao().plusDays(limites.prazoPrimeiraParcela());
        if (vencimento.isAfter(limite)) {
            throw new ValidacaoException("vencimento_primeira_parcela", "O vencimento da 1ª parcela deve ser em até "
                    + limites.prazoPrimeiraParcela() + " dias depois da adesão (até " + limite.format(DATA_BR) + ").");
        }
        return vencimento;
    }

    // A cota e da administradora do grupo, que precisa estar vinculada e ativa na adesao ou quando a cota muda
    // de grupo. Na edicao sem trocar de grupo, a cota segue com a administradora com que foi feita.
    private Parceiro administradoraDaCota(Consorcio cota, GrupoConsorcio grupo) {
        if (cota.getId() != null && grupo.getCodigo().equals(cota.getGrupo().getCodigo())) {
            return cota.getAdministradora();
        }
        if (grupo.getAdministradora() == null) {
            throw new ValidacaoException("grupo",
                    "Este grupo ainda não tem administradora parceira. Peça ao administrador para vincular uma.");
        }
        return parceiroService.parceiroAtivo(grupo.getAdministradora().getId(), TipoParceiro.ADMINISTRADORA, "grupo");
    }

    // sem_lance: sem valor. fixo: percentual explícito ou preservado, dentro da faixa vigente.
    // O padrão do grupo só inicializa cotas novas/mudança de modalidade. livre e embutido: o valor vem
    // da tela, e o embutido nao passa do menor teto entre o do grupo e o das Configuracoes, porque sai
    // da propria carta.
    private static BigDecimal valorDoLance(TipoLance tipoLance, BigDecimal informado, BigDecimal percentualInformado,
                                           BigDecimal carta, GrupoConsorcio grupo, Limites limites) {
        if (tipoLance == TipoLance.SEM_LANCE) {
            return null;
        }
        if (tipoLance == TipoLance.FIXO && percentualInformado != null) {
            if (percentualInformado.compareTo(limites.lanceFixoMinimo()) < 0
                    || percentualInformado.compareTo(limites.lanceFixoMaximo()) > 0) {
                throw new ValidacaoException("percentual_lance", "O lance fixo deve ficar entre "
                        + percentual(limites.lanceFixoMinimo()) + "% e " + percentual(limites.lanceFixoMaximo())
                        + "% da carta.");
            }
            return LanceConsorcio.fixoInformado(carta, percentualInformado);
        }
        if (tipoLance == TipoLance.FIXO) {
            return LanceConsorcio.fixo(carta, grupo.getLanceFixoPercentual(), limites.lanceFixoMinimo(),
                    limites.lanceFixoMaximo());
        }
        if (informado == null || informado.signum() <= 0) {
            throw new ValidacaoException("valor_lance", "Informe o valor do lance.");
        }
        BigDecimal lance = dinheiro(informado);
        if (tipoLance == TipoLance.LIVRE && lance.compareTo(carta) > 0) {
            throw new ValidacaoException("valor_lance", "O lance livre não pode ser maior que o valor da carta ("
                    + emReais(carta) + ").");
        }
        if (tipoLance == TipoLance.EMBUTIDO) {
            BigDecimal percentualTeto = LanceConsorcio.percentualMaximoEmbutido(grupo.getLanceEmbutidoMaximo(),
                    limites.lanceEmbutidoMaximo());
            BigDecimal teto = LanceConsorcio.maximoEmbutido(carta, percentualTeto);
            if (lance.compareTo(teto) > 0) {
                throw new ValidacaoException("valor_lance", "O lance embutido deste grupo é de no máximo "
                        + percentual(percentualTeto) + "% da carta (" + emReais(teto) + ").");
            }
        }
        return lance;
    }

    // Percentual com 2 casas e virgula, como nas demais mensagens da API ("30,00").
    private static String percentual(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }

    // Vendedor logado: sempre ele mesmo (o corpo é ignorado, como na venda), e precisa ser vendedor
    // ativo. Admin/gerente: vendedor_id ou nome é obrigatório e precisa resolver para um vendedor
    // ativo — salvo na edição, quando é o mesmo vendedor já vinculado à cota (que pode ter sido
    // desligado depois da adesão).
    private Funcionario vendedorDo(ConsorcioRequest req, EscopoVendas escopo, Funcionario atual) {
        if (!escopo.irrestrito()) {
            Funcionario proprio = funcionarioRepository.findById(escopo.funcionarioId())
                    .orElseThrow(() -> new AcessoNegadoException(SEM_VINCULO));
            // Como na venda: so vendedor ativo registra em nome proprio.
            if (proprio.getCargo() != Cargo.VENDEDOR || proprio.getStatus() != StatusFuncionario.ATIVO) {
                throw new AcessoNegadoException(
                        "Sua conta não é de um vendedor ativo, então não é possível registrar consórcios em seu nome.");
            }
            return proprio;
        }
        boolean semNome = req.vendedor() == null || req.vendedor().isBlank();
        if (req.vendedorId() == null && semNome) {
            throw new ValidacaoException("vendedor", "Selecione um vendedor.");
        }
        if (atual != null && (req.vendedorId() != null
                ? req.vendedorId().equals(atual.getId())
                : req.vendedor().trim().equalsIgnoreCase(atual.getNome()))) {
            return atual;
        }
        return VendedorAtivo.porIdOuNome(
                funcionarioRepository.findByCargoAndStatusOrderByNomeAsc(Cargo.VENDEDOR, StatusFuncionario.ATIVO),
                req.vendedorId(), req.vendedor(), "Nenhum vendedor ativo com este nome.");
    }

    // store.gerarNumeroCota: sorteia um número de 5 dígitos livre; se o sorteio insistir em cair em
    // números usados, varre a faixa em ordem.
    static int sortearNumeroCota(Set<Integer> usadas, RandomGenerator random) {
        for (int tentativa = 0; tentativa < 1000; tentativa++) {
            int numero = random.nextInt(10000, 100000);
            if (!usadas.contains(numero)) {
                return numero;
            }
        }
        for (int numero = 10000; numero <= 99999; numero++) {
            if (!usadas.contains(numero)) {
                return numero;
            }
        }
        throw new BusinessException("Não há números de cota disponíveis.");
    }
}
