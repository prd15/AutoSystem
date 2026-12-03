package br.com.autosystem.veiculo;

import br.com.autosystem.commons.exception.BusinessException;
import br.com.autosystem.commons.exception.EntityNotFoundException;
import br.com.autosystem.commons.exception.ValidacaoException;
import br.com.autosystem.reserva.ReservaService;
import br.com.autosystem.veiculo.dto.VeiculoListaResponse;
import br.com.autosystem.veiculo.dto.VeiculoRequest;
import br.com.autosystem.veiculo.dto.VeiculoResponse;
import br.com.autosystem.veiculo.dto.VeiculoResumo;
import br.com.autosystem.venda.VendaRepository;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.Year;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class VeiculoService {

    private static final String RESERVADO_SO_PELA_RESERVA =
            "Um veículo só pode ficar reservado pelo registro de uma reserva.";

    private final VeiculoRepository repository;
    private final VendaRepository vendaRepository;
    private final ReservaService reservaService;
    private final Clock clock;

    public VeiculoService(VeiculoRepository repository, VendaRepository vendaRepository,
                          ReservaService reservaService, Clock clock) {
        this.repository = repository;
        this.vendaRepository = vendaRepository;
        this.reservaService = reservaService;
        this.clock = clock;
    }

    // As leituras de veiculo expiram antes as reservas vencidas (como GET /api/reservas): sem isso, entre a
    // meia-noite e a rotina diaria um carro de reserva vencida apareceria reservado. Por isso nao sao readOnly.
    @Transactional
    public VeiculoListaResponse listar(String busca, StatusVeiculo status, String marca,
                                       BigDecimal precoMin, BigDecimal precoMax,
                                       String ordem, String dir, boolean vendavel) {
        reservaService.expirarVencidas();
        Specification<Veiculo> spec = VeiculoSpecification.comFiltros(busca, status, marca, precoMin, precoMax, vendavel);
        Sort ordenacao = montarOrdenacao(ordem, dir);
        List<VeiculoResponse> itens = repository.findAll(spec, ordenacao).stream().map(this::toResponse).toList();
        return new VeiculoListaResponse(itens, itens.size(), montarResumo());
    }

    // Ordenacao do estoque. 'dias' mapeia para criado_em (asc = mais dias em estoque primeiro,
    // ou seja, criado ha mais tempo). ordem/dir invalidos -> 400 (IllegalArgumentException).
    private Sort montarOrdenacao(String ordem, String dir) {
        Sort.Direction direcao;
        if (dir == null || "asc".equalsIgnoreCase(dir)) {
            direcao = Sort.Direction.ASC;
        } else if ("desc".equalsIgnoreCase(dir)) {
            direcao = Sort.Direction.DESC;
        } else {
            throw new IllegalArgumentException("Parametro 'dir' invalido (use asc ou desc).");
        }
        return switch (ordem == null ? "dias" : ordem.toLowerCase(Locale.ROOT)) {
            case "veiculo" -> Sort.by(direcao, "marca", "modelo");
            case "ano" -> Sort.by(direcao, "ano");
            case "quilometragem" -> Sort.by(direcao, "quilometragem");
            case "preco" -> Sort.by(direcao, "preco");
            case "status" -> Sort.by(direcao, "status");
            case "dias" -> Sort.by(direcao, "criadoEm");
            default -> throw new IllegalArgumentException("Parametro 'ordem' invalido.");
        };
    }

    @Transactional
    public VeiculoResponse buscarPorId(Long id) {
        reservaService.expirarVencidas();
        return repository.findById(id)
                .map(this::toResponse)
                .orElseThrow(() -> new EntityNotFoundException("Veículo não encontrado."));
    }

    @Transactional(readOnly = true)
    public List<String> listarMarcas() {
        return repository.buscarMarcas();
    }

    @Transactional
    public List<VeiculoResponse> listarVendaveis() {
        reservaService.expirarVencidas();
        return repository.findByStatusNotOrderByMarcaAscModeloAsc(StatusVeiculo.VENDIDO)
                .stream().map(this::toResponse).toList();
    }

    @Transactional
    public VeiculoResponse criar(VeiculoRequest req) {
        // Um veiculo nao nasce vendido: 'vendido' e consequencia de uma venda, nao status inicial.
        if (req.status() == StatusVeiculo.VENDIDO) {
            throw new ValidacaoException("status", "Um veículo não pode ser cadastrado como vendido.");
        }
        // O mesmo vale para reservado: so a reserva (POST /api/reservas), com cliente, sinal e validade.
        if (req.status() == StatusVeiculo.RESERVADO) {
            throw new ValidacaoException("status", RESERVADO_SO_PELA_RESERVA);
        }
        Veiculo veiculo = new Veiculo();
        aplicar(req, veiculo);
        validarPlacaDisponivel(veiculo.getPlaca(), null);
        return toResponse(repository.save(veiculo));
    }

    @Transactional
    public VeiculoResponse atualizar(Long id, VeiculoRequest req) {
        // Trava a linha como o registro de venda: uma edicao ao mesmo tempo que a venda espera a venda
        // terminar e ja enxerga o carro vendido (sem a trava, gravava o status antigo por cima).
        Veiculo veiculo = repository.travarPorId(id)
                .orElseThrow(() -> new EntityNotFoundException("Veículo não encontrado."));
        boolean temVenda = vendaRepository.findByVeiculoId(id).isPresent();
        // Regra: veiculo com venda registrada nao volta ao estoque -> so pode continuar 'vendido'.
        if (req.status() != StatusVeiculo.VENDIDO && temVenda) {
            throw new BusinessException(
                    "Este veículo possui uma venda registrada e não pode voltar ao estoque.");
        }
        // E o inverso: sem venda registrada o veiculo nao vira 'vendido' pela edicao (mesma regra do
        // cadastro). 'vendido' so vem do registro da venda (POST /api/vendas).
        if (req.status() == StatusVeiculo.VENDIDO && !temVenda) {
            throw new ValidacaoException("status",
                    "Um veículo só pode ficar vendido pelo registro de uma venda.");
        }
        // Reservado tambem nao se poe a mao (vem do POST /api/reservas). Manter o reservado que ja esta
        // vale, para editar preco ou cor de um carro reservado.
        StatusVeiculo atual = veiculo.getStatus();
        StatusVeiculo novo = req.status() != null ? req.status() : StatusVeiculo.DISPONIVEL;
        if (novo == StatusVeiculo.RESERVADO && atual != StatusVeiculo.RESERVADO) {
            throw new ValidacaoException("status", RESERVADO_SO_PELA_RESERVA);
        }
        // E sair do reservado com a reserva valendo seria largar a reserva ativa num carro disponivel.
        if (atual == StatusVeiculo.RESERVADO && novo != StatusVeiculo.RESERVADO
                && reservaService.vigente(veiculo).isPresent()) {
            throw new BusinessException("Este veículo tem uma reserva ativa. Cancele a reserva antes de mudar o status.");
        }
        aplicar(req, veiculo);
        validarPlacaDisponivel(veiculo.getPlaca(), id);
        return toResponse(repository.save(veiculo));
    }

    @Transactional
    public void excluir(Long id) {
        // Travado, como na edicao: uma venda do mesmo carro nao entra entre a conferencia e a exclusao.
        Veiculo veiculo = repository.travarPorId(id)
                .orElseThrow(() -> new EntityNotFoundException("Veículo não encontrado."));
        // Regra 3: veiculo com venda registrada nao pode ser excluido. Devolve os dados da
        // venda no 409 (a FK ON DELETE RESTRICT ainda protege o banco como ultima linha).
        vendaRepository.findByVeiculoId(id).ifPresent(venda -> {
            throw new VeiculoComVendaException(
                    venda.getId(), venda.getDataVenda(), venda.getValorVenda(), venda.getCliente().getNome());
        });
        // Contrato de financiamento tambem prende o veiculo (FK RESTRICT): antes caia no 409 generico
        // "registro duplicado ou em uso".
        if (repository.temFinanciamento(id)) {
            throw new BusinessException(
                    "Este veículo tem contrato de financiamento registrado e não pode ser excluído.");
        }
        // Reserva ativa tambem segura o veiculo; o historico (canceladas, expiradas) sai junto (CASCADE).
        if (reservaService.vigente(veiculo).isPresent()) {
            throw new BusinessException("Este veículo tem uma reserva ativa. Cancele a reserva antes de excluir.");
        }
        repository.deleteById(id);
    }

    // ---- apoio ----

    private void aplicar(VeiculoRequest req, Veiculo v) {
        validarAno(req.ano());
        v.setMarca(req.marca().trim());
        v.setModelo(req.modelo().trim());
        v.setAno(req.ano());
        v.setCor(req.cor().trim());
        v.setQuilometragem(req.quilometragem());
        v.setPreco(req.preco().setScale(2, RoundingMode.HALF_UP));
        v.setPlaca(normalizarPlaca(req.placa()));
        v.setStatus(req.status() != null ? req.status() : StatusVeiculo.DISPONIVEL);
        v.setVersao(req.versao() == null || req.versao().isBlank() ? null : req.versao().trim());
        v.setCombustivel(req.combustivel());
        v.setCambio(req.cambio());
    }

    private String normalizarPlaca(String placa) {
        if (placa == null || placa.isBlank()) {
            return null;
        }
        return placa.trim().toUpperCase(Locale.ROOT);
    }

    // save com idAtual=null (bloqueia qualquer placa igual); update passa o id (permite manter a propria).
    // Ano entre 1950 e o ano seguinte (limite superior dinamico usa o Clock). Erro no campo 'ano'.
    private void validarAno(Integer ano) {
        if (ano == null) {
            return; // @NotNull no request ja trata o obrigatorio
        }
        int anoMaximo = Year.now(clock).getValue() + 1;
        if (ano < 1950 || ano > anoMaximo) {
            throw new ValidacaoException("ano", "O ano deve estar entre 1950 e o ano seguinte.");
        }
    }

    private void validarPlacaDisponivel(String placa, Long idAtual) {
        if (placa == null) {
            return;
        }
        repository.findByPlaca(placa)
                .filter(existente -> idAtual == null || !existente.getId().equals(idAtual))
                .ifPresent(existente -> {
                    // Mesma mensagem do contrato (docs/contrato-de-api.md) e no campo placa.
                    String msg = "Já existe um veículo cadastrado com esta placa.";
                    throw new BusinessException(msg, "placa", msg);
                });
    }

    private VeiculoResumo montarResumo() {
        Map<String, Long> porStatus = new LinkedHashMap<>();
        porStatus.put(StatusVeiculo.DISPONIVEL.getValor(), repository.countByStatus(StatusVeiculo.DISPONIVEL));
        porStatus.put(StatusVeiculo.RESERVADO.getValor(), repository.countByStatus(StatusVeiculo.RESERVADO));
        porStatus.put(StatusVeiculo.VENDIDO.getValor(), repository.countByStatus(StatusVeiculo.VENDIDO));
        BigDecimal valorEmEstoque = repository.somarPrecoExcetoStatus(StatusVeiculo.VENDIDO);
        return new VeiculoResumo(valorEmEstoque, porStatus);
    }

    private VeiculoResponse toResponse(Veiculo v) {
        return VeiculoResponse.from(v, diasEmEstoque(v));
    }

    private long diasEmEstoque(Veiculo v) {
        if (v.getCriadoEm() == null) {
            return 0;
        }
        LocalDate criado = LocalDate.ofInstant(v.getCriadoEm(), clock.getZone());
        long dias = ChronoUnit.DAYS.between(criado, LocalDate.now(clock));
        return Math.max(0, dias);
    }
}
