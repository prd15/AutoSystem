package br.com.autosystem.reserva;

import br.com.autosystem.cliente.Cliente;
import br.com.autosystem.cliente.ClienteRepository;
import br.com.autosystem.commons.exception.AcessoNegadoException;
import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.commons.security.EscopoVendas;
import br.com.autosystem.configuracao.ConfiguracaoService;
import br.com.autosystem.funcionario.Cargo;
import br.com.autosystem.funcionario.Funcionario;
import br.com.autosystem.funcionario.FuncionarioRepository;
import br.com.autosystem.funcionario.StatusFuncionario;
import br.com.autosystem.funcionario.VendedorAtivo;
import br.com.autosystem.reserva.dto.ReservaRequest;
import br.com.autosystem.reserva.dto.ReservaResponse;
import br.com.autosystem.veiculo.StatusVeiculo;
import br.com.autosystem.veiculo.Veiculo;
import br.com.autosystem.veiculo.VeiculoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

import static br.com.autosystem.commons.Dinheiro.dinheiro;
import static br.com.autosystem.commons.Dinheiro.emReais;

// Reserva de veiculo. Mesmo escopo da venda: vendedor reserva em nome proprio e so enxerga e cancela
// as proprias reservas; admin/gerente fazem tudo. Toda operacao que mexe na reserva trava antes a linha
// do veiculo, como a venda: reserva, cancelamento e venda do mesmo carro passam um de cada vez.
@Service
public class ReservaService {

    private static final String ACESSO_NEGADO =
            "Você não tem permissão para acessar uma reserva de outro vendedor.";
    private static final String SEM_VINCULO =
            "Sua conta não está vinculada a um funcionário, então não é possível registrar reservas.";
    private static final String VENDEDOR_INVALIDO = "Selecione um vendedor ativo cadastrado.";
    private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ReservaRepository repository;
    private final VeiculoRepository veiculoRepository;
    private final ClienteRepository clienteRepository;
    private final FuncionarioRepository funcionarioRepository;
    private final ConfiguracaoService configuracaoService;
    private final Clock clock;

    public ReservaService(ReservaRepository repository,
                          VeiculoRepository veiculoRepository,
                          ClienteRepository clienteRepository,
                          FuncionarioRepository funcionarioRepository,
                          ConfiguracaoService configuracaoService,
                          Clock clock) {
        this.repository = repository;
        this.veiculoRepository = veiculoRepository;
        this.clienteRepository = clienteRepository;
        this.funcionarioRepository = funcionarioRepository;
        this.configuracaoService = configuracaoService;
        this.clock = clock;
    }

    // GET /api/reservas. Antes de ler, expira as vencidas (conferencia na leitura, alem da rotina diaria).
    // Vendedor ve so as proprias, qualquer que seja o vendedor_id pedido; admin/gerente filtram por ele.
    @Transactional
    public List<ReservaResponse> listar(StatusReserva status, Long vendedorId, Long veiculoId, EscopoVendas escopo) {
        EscopoVendas alvo = escopo != null ? escopo : EscopoVendas.todas();
        if (alvo.semVinculoDefinido()) {
            return List.of();
        }
        expirarVencidas();
        LocalDate hoje = LocalDate.now(clock);
        Long doVendedor = alvo.irrestrito() ? vendedorId : alvo.funcionarioId();
        return repository.listar(doVendedor, veiculoId).stream()
                .filter(r -> status == null || r.situacaoEm(hoje) == status)
                .map(r -> ReservaResponse.from(r, hoje))
                .toList();
    }

    // GET /api/veiculos/{id}/reserva: a reserva ativa do veiculo, conferindo a validade antes. Reserva de
    // outro vendedor da 403 (e nao 404), como na venda. O 404 nao desfaz a transacao: se a conferencia
    // acabou de expirar a reserva vencida, essa expiracao fica gravada.
    @Transactional(noRollbackFor = EntityNotFoundException.class)
    public ReservaResponse reservaDoVeiculo(Long veiculoId, EscopoVendas escopo) {
        EscopoVendas alvo = escopo != null ? escopo : EscopoVendas.todas();
        if (alvo.semVinculoDefinido()) {
            throw new AcessoNegadoException(ACESSO_NEGADO);
        }
        Veiculo veiculo = veiculoRepository.travarPorId(veiculoId)
                .orElseThrow(() -> new EntityNotFoundException("Veículo não encontrado."));
        Reserva reserva = vigente(veiculo)
                .orElseThrow(() -> new EntityNotFoundException("Este veículo não tem reserva ativa."));
        if (!alvo.alcanca(reserva.getVendedor().getId())) {
            throw new AcessoNegadoException(ACESSO_NEGADO);
        }
        return ReservaResponse.from(reserva, LocalDate.now(clock));
    }

    // POST /api/reservas: confere o veiculo (travado), o cliente, o vendedor, o sinal e a validade;
    // grava a reserva e passa o veiculo para reservado, na mesma transacao.
    @Transactional
    public ReservaResponse criar(ReservaRequest req, EscopoVendas escopo) {
        EscopoVendas alvo = escopo != null ? escopo : EscopoVendas.todas();
        // Antes de qualquer consulta: quem nao pode reservar nao descobre se o veiculo existe.
        if (alvo.semVinculoDefinido()) {
            throw new AcessoNegadoException(SEM_VINCULO);
        }
        LocalDate hoje = LocalDate.now(clock);

        Veiculo veiculo = veiculoRepository.travarPorId(req.veiculoId())
                .orElseThrow(() -> new EntityNotFoundException("Veículo não encontrado."));
        if (veiculo.getStatus() == StatusVeiculo.VENDIDO) {
            throw new BusinessException("Este veículo já foi vendido.");
        }
        vigente(veiculo).ifPresent(atual -> {
            throw new BusinessException("Este veículo já está reservado até "
                    + atual.getValidaAte().format(DATA_BR) + ".");
        });
        if (veiculo.getStatus() != StatusVeiculo.DISPONIVEL) {
            throw new BusinessException("Só é possível reservar um veículo disponível.");
        }
        Cliente cliente = clienteRepository.findById(req.clienteId())
                .orElseThrow(() -> new EntityNotFoundException("Cliente não encontrado."));
        Funcionario vendedor = vendedorDaReserva(req.vendedor(), req.vendedorId(), alvo);

        BigDecimal sinal = dinheiro(req.valorSinal());
        if (sinal.compareTo(veiculo.getPreco()) > 0) {
            throw new ValidacaoException("valor_sinal",
                    "O sinal não pode passar do preço do veículo (" + emReais(veiculo.getPreco()) + ").");
        }

        Reserva reserva = new Reserva();
        reserva.setVeiculo(veiculo);
        reserva.setCliente(cliente);
        reserva.setVendedor(vendedor);
        reserva.setValorSinal(sinal);
        reserva.setValidaAte(validade(req.validaAte(), hoje));
        reserva.setStatus(StatusReserva.ATIVA);
        Reserva salva = repository.save(reserva);

        veiculo.setStatus(StatusVeiculo.RESERVADO);
        return ReservaResponse.from(salva, hoje);
    }

    // POST /api/reservas/{id}/cancelar: so a ativa; o veiculo volta a disponivel. Vendedor so cancela as
    // proprias. Trava o veiculo antes de ler a reserva (mesma ordem da venda, sem risco de deadlock): se a
    // venda converteu a reserva nesse meio-tempo, o cancelamento ja a le convertida e recusa.
    @Transactional(noRollbackFor = BusinessException.class)
    public ReservaResponse cancelar(Long id, String motivo, EscopoVendas escopo) {
        EscopoVendas alvo = escopo != null ? escopo : EscopoVendas.todas();
        if (alvo.semVinculoDefinido()) {
            throw new AcessoNegadoException(ACESSO_NEGADO);
        }
        Long veiculoId = repository.veiculoDaReserva(id)
                .orElseThrow(() -> new EntityNotFoundException("Reserva não encontrada."));
        Veiculo veiculo = veiculoRepository.travarPorId(veiculoId)
                .orElseThrow(() -> new EntityNotFoundException("Reserva não encontrada."));
        Reserva reserva = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Reserva não encontrada."));
        if (!alvo.alcanca(reserva.getVendedor().getId())) {
            throw new AcessoNegadoException(ACESSO_NEGADO);
        }
        if (reserva.getStatus() == StatusReserva.ATIVA && !reserva.vigenteEm(LocalDate.now(clock))) {
            expirar(reserva, veiculo);
        }
        if (reserva.getStatus() != StatusReserva.ATIVA) {
            throw new BusinessException(switch (reserva.getStatus()) {
                case CANCELADA -> "Esta reserva já foi cancelada.";
                case CONVERTIDA -> "Esta reserva já virou venda e não pode ser cancelada.";
                default -> "Esta reserva já expirou.";
            });
        }
        reserva.setStatus(StatusReserva.CANCELADA);
        reserva.setMotivoCancelamento(motivo == null || motivo.isBlank() ? null : motivo.trim());
        liberar(veiculo);
        return ReservaResponse.from(reserva, LocalDate.now(clock));
    }

    // Reserva que segura o veiculo hoje, para a venda e para a edicao e exclusao do veiculo. O chamador ja
    // travou a linha do veiculo. Uma ativa que venceu e gravada como expirada aqui mesmo (o veiculo volta
    // a disponivel) e nao conta.
    @Transactional
    public Optional<Reserva> vigente(Veiculo veiculo) {
        Optional<Reserva> ativa = repository.findByVeiculoIdAndStatus(veiculo.getId(), StatusReserva.ATIVA);
        if (ativa.isEmpty() || ativa.get().vigenteEm(LocalDate.now(clock))) {
            return ativa;
        }
        expirar(ativa.get(), veiculo);
        return Optional.empty();
    }

    // A venda do veiculo reservado fecha a reserva.
    @Transactional
    public void converter(Reserva reserva) {
        reserva.setStatus(StatusReserva.CONVERTIDA);
    }

    // Rotina diaria (ReservaExpiracao) e conferencia na leitura: grava como expiradas as ativas vencidas e
    // devolve os veiculos ao estoque. Trava cada veiculo e so entao le a reserva, como o cancelamento: uma
    // reserva cancelada ou vendida nesse meio-tempo nao volta a ser marcada. Devolve quantas expirou.
    @Transactional
    public int expirarVencidas() {
        LocalDate hoje = LocalDate.now(clock);
        int expiradas = 0;
        for (Long veiculoId : repository.veiculosComReservaVencida(StatusReserva.ATIVA, hoje).stream().sorted().toList()) {
            Veiculo veiculo = veiculoRepository.travarPorId(veiculoId).orElse(null);
            Reserva vencida = veiculo == null ? null : repository
                    .findByVeiculoIdAndStatus(veiculoId, StatusReserva.ATIVA)
                    .filter(r -> !r.vigenteEm(hoje))
                    .orElse(null);
            if (vencida != null) {
                expirar(vencida, veiculo);
                expiradas++;
            }
        }
        return expiradas;
    }

    private void expirar(Reserva reserva, Veiculo veiculo) {
        reserva.setStatus(StatusReserva.EXPIRADA);
        liberar(veiculo);
        // O flush grava a expiracao antes de um eventual INSERT de reserva nova do mesmo veiculo: o
        // Hibernate faz os INSERTs antes dos UPDATEs, e o indice unico parcial veria duas ativas.
        repository.flush();
    }

    // Reservado volta a disponivel; vendido fica como esta.
    private void liberar(Veiculo veiculo) {
        if (veiculo.getStatus() == StatusVeiculo.RESERVADO) {
            veiculo.setStatus(StatusVeiculo.DISPONIVEL);
        }
    }

    // Ausente = hoje + prazo das Configuracoes (padrao 7 dias). Informada, vai de hoje ate esse mesmo limite.
    private LocalDate validade(LocalDate informada, LocalDate hoje) {
        int dias = configuracaoService.prazoReservaDias();
        LocalDate limite = hoje.plusDays(dias);
        if (informada == null) {
            return limite;
        }
        if (informada.isBefore(hoje)) {
            throw new ValidacaoException("valida_ate", "A validade da reserva não pode estar no passado.");
        }
        if (informada.isAfter(limite)) {
            throw new ValidacaoException("valida_ate", "A reserva pode valer no máximo " + dias
                    + (dias == 1 ? " dia" : " dias") + " (até " + limite.format(DATA_BR) + ").");
        }
        return informada;
    }

    // Mesma regra do vendedor da venda: o vendedor logado e sempre ele proprio (ativo); admin/gerente
    // informam vendedor_id ou um nome que resolva para exatamente um vendedor ativo.
    private Funcionario vendedorDaReserva(String nome, Long id, EscopoVendas escopo) {
        if (!escopo.irrestrito()) {
            return funcionarioRepository.findById(escopo.funcionarioId())
                    .filter(f -> f.getCargo() == Cargo.VENDEDOR && f.getStatus() == StatusFuncionario.ATIVO)
                    .orElseThrow(() -> new ValidacaoException("vendedor", VENDEDOR_INVALIDO));
        }
        if (id == null && (nome == null || nome.isBlank())) {
            throw new ValidacaoException("vendedor", "O vendedor é obrigatório");
        }
        return VendedorAtivo.porIdOuNome(
                funcionarioRepository.findByCargoAndStatusOrderByNomeAsc(Cargo.VENDEDOR, StatusFuncionario.ATIVO),
                id, nome, VENDEDOR_INVALIDO);
    }
}
